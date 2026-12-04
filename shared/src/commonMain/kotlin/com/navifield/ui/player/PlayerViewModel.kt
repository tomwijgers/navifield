package com.navifield.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.PlaybackContainerContext
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackController
import com.navifield.domain.repository.FavoritesRepository
import com.navifield.domain.repository.QueueRepository
import com.navifield.ui.components.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val SEEK_CATCHUP_TOLERANCE_MS = 1_500L
private const val PENDING_SEEK_TIMEOUT_MS = 1_500L

data class ActiveTrackHighlight(
    val trackId: String? = null,
    val sourceKey: String? = null,
    val sourceIndex: Int = -1,
) {
    fun activeTrackIndexFor(screenSourceKey: String): Int =
        if (sourceKey == screenSourceKey && sourceIndex >= 0) sourceIndex else -1

    fun activeTrackIdFor(screenSourceKey: String): String? =
        if (sourceKey == screenSourceKey && sourceIndex >= 0) trackId else null
}

/**
 * Shared playback [ViewModel] coordinating [PlaybackController], [QueueRepository],
 * smooth seekbar scrubbing, and idempotent cold-start queue restoration.
 */
class PlayerViewModel(
    private val playbackController: PlaybackController,
    private val queueRepository: QueueRepository,
    private val dispatchers: AppDispatchers,
    private val onContainerStarted: (PlaybackContainerContext?) -> Unit = {},
    private val favoritesRepository: FavoritesRepository? = null,
) : ViewModel() {
    private sealed interface PositionOverride {
        val trackId: String?

        data class Scrubbing(override val trackId: String?, val positionMs: Long) : PositionOverride

        data class PendingSeek(override val trackId: String?, val targetMs: Long) : PositionOverride
    }

    private val positionOverride = MutableStateFlow<PositionOverride?>(null)
    private val activeSourceKey = MutableStateFlow<String?>(null)
    private var pendingSeekTimeoutJob: Job? = null
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val hasActiveTrack: StateFlow<Boolean> =
        playbackController.state
            .map { it.currentTrack != null }
            .distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.Eagerly, playbackController.state.value.currentTrack != null)

    val activeHighlight: StateFlow<ActiveTrackHighlight> =
        combine(
            playbackController.state.map { it.currentTrack?.id }.distinctUntilChanged(),
            queueRepository.observeQueue()
                .map { queue -> queue.items.getOrNull(queue.currentIndex)?.let { it.track.id to it.sourceIndex } }
                .distinctUntilChanged(),
            activeSourceKey,
        ) { playingTrackId, activeEntry, sourceKey ->
            val resolvedIndex =
                if (playingTrackId != null && activeEntry != null && activeEntry.first == playingTrackId) {
                    activeEntry.second
                } else {
                    -1
                }
            ActiveTrackHighlight(
                trackId = playingTrackId,
                sourceKey = if (playingTrackId != null) sourceKey else null,
                sourceIndex = resolvedIndex,
            )
        }.distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.Eagerly, ActiveTrackHighlight())

    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    private var hasAttemptedRestore = false

    init {
        viewModelScope.launch(dispatchers.io) {
            playbackController.state
                .map { it.currentTrack?.id }
                .distinctUntilChanged()
                .collect {
                    pendingSeekTimeoutJob?.cancel()
                    positionOverride.value = null
                }
        }

        viewModelScope.launch(dispatchers.io) {
            val favoriteTrackIdsFlow =
                favoritesRepository?.observeFavoriteTrackIds() ?: flowOf(emptySet())
            combine(
                playbackController.state,
                queueRepository.observeQueue(),
                positionOverride,
                favoriteTrackIdsFlow,
            ) { snapshot, queueState, override, favoriteIds ->
                val trackId = snapshot.currentTrack?.id
                val effectivePosition =
                    when {
                        override == null -> snapshot.positionMs
                        override.trackId != trackId -> snapshot.positionMs
                        override is PositionOverride.Scrubbing -> override.positionMs
                        override is PositionOverride.PendingSeek -> {
                            if (abs(snapshot.positionMs - override.targetMs) <= SEEK_CATCHUP_TOLERANCE_MS) {
                                positionOverride.compareAndSet(override, null)
                                snapshot.positionMs
                            } else {
                                override.targetMs
                            }
                        }
                        else -> snapshot.positionMs
                    }
                val isFavorite =
                    if (favoritesRepository != null) {
                        trackId != null && trackId in favoriteIds
                    } else {
                        snapshot.currentTrack?.isStarred == true
                    }
                PlayerUiState(
                    currentTrack = snapshot.currentTrack,
                    status = snapshot.status,
                    positionMs = effectivePosition.coerceAtLeast(0L),
                    durationMs = snapshot.durationMs.coerceAtLeast(0L),
                    qualityLabel = snapshot.qualityLabel,
                    shuffleEnabled = queueState.shuffleEnabled,
                    repeatMode = queueState.repeatMode,
                    isFavorite = isFavorite,
                )
            }.collect { updated ->
                _uiState.value = updated
            }
        }

        viewModelScope.launch(dispatchers.io) {
            playbackController.events.collect { event ->
                if (event is PlaybackEvent.OfflineTrackUnavailable) {
                    _notices.tryEmit("Track is unavailable offline")
                }
            }
        }
    }

    fun restoreQueueIfNeeded() {
        if (hasAttemptedRestore) return
        hasAttemptedRestore = true
        viewModelScope.launch(dispatchers.io) {
            val restored = queueRepository.restorePersistedQueue()
            if (restored?.containerContext != null) {
                onContainerStarted(restored.containerContext)
            }
        }
    }

    fun playTracks(
        tracks: List<Track>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        sourceKey: String? = null,
        containerContext: PlaybackContainerContext? = null,
    ) {
        pendingSeekTimeoutJob?.cancel()
        positionOverride.value = null
        activeSourceKey.value = sourceKey
        viewModelScope.launch(dispatchers.io) {
            onContainerStarted(containerContext)
            queueRepository.setQueue(
                tracks = tracks,
                startIndex = startIndex,
                shuffle = shuffle,
                containerContext = containerContext,
            )
        }
    }

    fun playNext(track: Track) {
        viewModelScope.launch(dispatchers.io) {
            queueRepository.playNext(track)
        }
    }

    fun addToQueue(track: Track) {
        viewModelScope.launch(dispatchers.io) {
            queueRepository.addToQueue(track)
        }
    }

    fun togglePlayPause() {
        playbackController.togglePlayPause()
    }

    fun toggleCurrentTrackFavorite() {
        val trackId = _uiState.value.currentTrack?.id ?: return
        toggleTrackFavorite(trackId)
    }

    fun toggleTrackFavorite(trackId: String) {
        val repo = favoritesRepository ?: return
        viewModelScope.launch(dispatchers.io) {
            val result = repo.toggleTrackFavorite(trackId)
            if (result is AppResult.Failure) {
                _notices.tryEmit(result.error.toUserMessage())
            }
        }
    }

    fun toggleAlbumFavorite(albumId: String) {
        val repo = favoritesRepository ?: return
        viewModelScope.launch(dispatchers.io) {
            val result = repo.toggleAlbumFavorite(albumId)
            if (result is AppResult.Failure) {
                _notices.tryEmit(result.error.toUserMessage())
            }
        }
    }

    fun toggleShuffle() {
        viewModelScope.launch(dispatchers.io) {
            queueRepository.toggleShuffle()
        }
    }

    fun cycleRepeat() {
        viewModelScope.launch(dispatchers.io) {
            queueRepository.cycleRepeat()
        }
    }

    fun skipNext() {
        playbackController.skipNext()
    }

    fun skipPrevious() {
        playbackController.skipPrevious()
    }

    fun onScrubStart() {
        val current = _uiState.value
        if (positionOverride.value is PositionOverride.Scrubbing) return
        pendingSeekTimeoutJob?.cancel()
        positionOverride.value = PositionOverride.Scrubbing(current.currentTrack?.id, current.positionMs)
    }

    fun onScrubChange(positionMs: Long) {
        val current = _uiState.value
        val maxDuration = current.durationMs
        val clamped = if (maxDuration > 0L) positionMs.coerceIn(0L, maxDuration) else positionMs.coerceAtLeast(0L)
        pendingSeekTimeoutJob?.cancel()
        positionOverride.value = PositionOverride.Scrubbing(current.currentTrack?.id, clamped)
    }

    fun onScrubCancel() {
        if (positionOverride.value is PositionOverride.Scrubbing) {
            positionOverride.value = null
        }
    }

    fun onScrubFinish(positionMs: Long? = null) {
        val current = _uiState.value
        val maxDuration = current.durationMs
        val rawTarget =
            positionMs
                ?: (positionOverride.value as? PositionOverride.Scrubbing)?.positionMs
                ?: current.positionMs
        val target = if (maxDuration > 0L) rawTarget.coerceIn(0L, maxDuration) else rawTarget.coerceAtLeast(0L)
        val pending = PositionOverride.PendingSeek(current.currentTrack?.id, target)
        positionOverride.value = pending
        pendingSeekTimeoutJob?.cancel()
        pendingSeekTimeoutJob =
            viewModelScope.launch(dispatchers.io) {
                delay(PENDING_SEEK_TIMEOUT_MS)
                positionOverride.compareAndSet(pending, null)
            }
        playbackController.seekTo(target)
        viewModelScope.launch(dispatchers.io) {
            queueRepository.savePosition(target)
        }
    }
}
