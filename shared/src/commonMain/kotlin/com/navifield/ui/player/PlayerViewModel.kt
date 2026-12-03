package com.navifield.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackController
import com.navifield.domain.repository.QueueRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Shared playback [ViewModel] coordinating [PlaybackController], [QueueRepository],
 * smooth seekbar scrubbing, and idempotent cold-start queue restoration.
 */
class PlayerViewModel(
    private val playbackController: PlaybackController,
    private val queueRepository: QueueRepository,
    private val dispatchers: AppDispatchers,
) : ViewModel() {
    private val scrubPreviewPositionMs = MutableStateFlow<Long?>(null)
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    private var hasAttemptedRestore = false

    init {
        viewModelScope.launch(dispatchers.io) {
            combine(
                playbackController.state,
                queueRepository.observeQueue(),
                scrubPreviewPositionMs,
            ) { snapshot, queueState, previewPos ->
                val effectivePosition = previewPos ?: snapshot.positionMs
                PlayerUiState(
                    currentTrack = snapshot.currentTrack,
                    status = snapshot.status,
                    positionMs = effectivePosition.coerceAtLeast(0L),
                    durationMs = snapshot.durationMs.coerceAtLeast(0L),
                    qualityLabel = snapshot.qualityLabel,
                    shuffleEnabled = queueState.shuffleEnabled,
                    repeatMode = queueState.repeatMode,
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
            queueRepository.restorePersistedQueue()
        }
    }

    fun playTracks(
        tracks: List<Track>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
    ) {
        viewModelScope.launch(dispatchers.io) {
            queueRepository.setQueue(tracks = tracks, startIndex = startIndex, shuffle = shuffle)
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

    fun toggleShuffle() {
        val target = !_uiState.value.shuffleEnabled
        viewModelScope.launch(dispatchers.io) {
            queueRepository.setShuffle(target)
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
        scrubPreviewPositionMs.value = _uiState.value.positionMs
    }

    fun onScrubChange(positionMs: Long) {
        val maxDuration = _uiState.value.durationMs
        val clamped = if (maxDuration > 0L) positionMs.coerceIn(0L, maxDuration) else positionMs.coerceAtLeast(0L)
        scrubPreviewPositionMs.value = clamped
    }

    fun onScrubFinish(positionMs: Long? = null) {
        val maxDuration = _uiState.value.durationMs
        val rawTarget = positionMs ?: scrubPreviewPositionMs.value ?: _uiState.value.positionMs
        val target = if (maxDuration > 0L) rawTarget.coerceIn(0L, maxDuration) else rawTarget.coerceAtLeast(0L)
        scrubPreviewPositionMs.value = null
        playbackController.seekTo(target)
        viewModelScope.launch(dispatchers.io) {
            queueRepository.savePosition(target)
        }
    }
}
