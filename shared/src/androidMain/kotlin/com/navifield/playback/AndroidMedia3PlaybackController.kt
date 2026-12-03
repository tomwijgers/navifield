package com.navifield.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.navifield.data.network.isTlsException
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackSnapshot
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackController
import com.navifield.domain.repository.DisconnectCleaner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val POSITION_TICK_MS = 250L
private const val SKIP_PREVIOUS_RESTART_THRESHOLD_MS = 3_000L
private const val EARLY_SKIP_THRESHOLD_MS = 20_000L

/**
 * Media3 [MediaController]-backed [PlaybackController] and [DisconnectCleaner] bridging domain queue
 * commands to [NavifieldPlaybackService] with gapless sync, 250ms position ticks, and event emission.
 */
class AndroidMedia3PlaybackController(
    context: Context,
    private val trackLookupRegistry: TrackLookupRegistry,
    private val resolvedMetadataRegistry: ResolvedTrackMetadataRegistry,
    private val dispatchers: AppDispatchers,
    private val nowProvider: () -> Instant = { Clock.System.now() },
    private val playerConnector: (suspend () -> Player)? = null,
) : PlaybackController, DisconnectCleaner {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
    private val connectionMutex = Mutex()
    private val queueOpMutex = Mutex()

    private var player: Player? = null
    private var positionTickerJob: Job? = null
    @Volatile
    private var currentTracks: List<Track> = emptyList()
    private var lastActiveTrackId: String? = null
    private var lastKnownPositionMs: Long = 0L
    private var pendingExplicitSkipTrackId: String? = null
    private val pendingInternalSeekIndices = ArrayDeque<Int>()

    private val _state =
        MutableStateFlow(
            PlaybackSnapshot(
                currentTrack = null,
                status = PlaybackStatus.Idle,
                positionMs = 0L,
                durationMs = 0L,
                qualityLabel = null,
                sourceTier = null,
            ),
        )
    override val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<PlaybackEvent> = _events.asSharedFlow()

    override val priority: Int
        get() = DisconnectCleaner.PRIORITY_CANCEL_WORK

    private val playerListener =
        object : Player.Listener {
            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int,
            ) {
                val activePlayer = player ?: return
                val previousTrackId = lastActiveTrackId
                val previousPosition = lastKnownPositionMs
                val newIndex = activePlayer.currentMediaItemIndex
                val newTrackId = mediaItem?.mediaId

                if (previousTrackId != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                    _events.tryEmit(PlaybackEvent.TrackCompleted(previousTrackId, nowProvider()))
                } else if (previousTrackId != null && previousTrackId != newTrackId) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        _events.tryEmit(PlaybackEvent.TrackCompleted(previousTrackId, nowProvider()))
                    } else if (
                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK &&
                        pendingExplicitSkipTrackId != previousTrackId &&
                        previousPosition < EARLY_SKIP_THRESHOLD_MS
                    ) {
                        _events.tryEmit(PlaybackEvent.EarlySkip(previousTrackId, previousPosition))
                    }
                }
                pendingExplicitSkipTrackId = null

                val internalSeekMatchIndex =
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                        pendingInternalSeekIndices.indexOf(newIndex)
                    } else {
                        -1
                    }
                if (internalSeekMatchIndex >= 0) {
                    pendingInternalSeekIndices.removeAt(internalSeekMatchIndex)
                }

                if (internalSeekMatchIndex < 0 &&
                    (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) &&
                    newIndex >= 0
                ) {
                    _events.tryEmit(PlaybackEvent.TrackIndexChanged(newIndex))
                }

                if (newTrackId != null &&
                    (newTrackId != previousTrackId || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
                ) {
                    _events.tryEmit(PlaybackEvent.TrackStarted(newTrackId, nowProvider()))
                }
                lastActiveTrackId = newTrackId
                lastKnownPositionMs = activePlayer.currentPosition.coerceAtLeast(0L)
                publishSnapshot(activePlayer)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val activePlayer = player ?: return
                if (playbackState == Player.STATE_ENDED) {
                    val endedTrackId = lastActiveTrackId
                    if (endedTrackId != null) {
                        _events.tryEmit(PlaybackEvent.TrackCompleted(endedTrackId, nowProvider()))
                    }
                }
                updateTickerState(activePlayer)
                publishSnapshot(activePlayer)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val activePlayer = player ?: return
                updateTickerState(activePlayer)
                publishSnapshot(activePlayer)
            }

            override fun onPlayWhenReadyChanged(
                playWhenReady: Boolean,
                reason: Int,
            ) {
                val activePlayer = player ?: return
                updateTickerState(activePlayer)
                publishSnapshot(activePlayer)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                val activePlayer = player ?: return
                val crossedMediaItem =
                    oldPosition.mediaItemIndex != newPosition.mediaItemIndex ||
                        oldPosition.mediaItem?.mediaId != newPosition.mediaItem?.mediaId
                lastKnownPositionMs =
                    if (crossedMediaItem) {
                        oldPosition.positionMs.coerceAtLeast(0L)
                    } else {
                        activePlayer.currentPosition.coerceAtLeast(0L)
                    }
                publishSnapshot(activePlayer)
            }

            override fun onPlayerError(error: PlaybackException) {
                val activePlayer = player ?: return
                val domainError = mapPlaybackError(error)
                val currentId = activePlayer.currentMediaItem?.mediaId ?: lastActiveTrackId
                if (findCause<OfflineTrackUnavailableException>(error) != null && currentId != null) {
                    _events.tryEmit(PlaybackEvent.OfflineTrackUnavailable(currentId))
                }
                stopTicker()
                val currentTrack = resolveCurrentTrack(activePlayer)
                val resolvedInfo = currentTrack?.let { resolvedMetadataRegistry.get(it.id) }
                _state.value =
                    PlaybackSnapshot(
                        currentTrack = currentTrack,
                        status = PlaybackStatus.Error(domainError),
                        positionMs = activePlayer.currentPosition.coerceAtLeast(0L),
                        durationMs = resolveDurationMs(activePlayer, currentTrack),
                        qualityLabel = resolvedInfo?.qualityLabel,
                        sourceTier = resolvedInfo?.sourceTier,
                        playWhenReady = activePlayer.playWhenReady,
                    )
            }
        }

    override suspend fun playTracks(
        tracks: List<Track>,
        startIndex: Int,
    ) {
        if (tracks.isEmpty()) {
            clearPlayback()
            return
        }
        val clamped = startIndex.coerceIn(0, tracks.lastIndex)
        syncQueue(
            tracks = tracks,
            currentIndex = clamped,
            startPositionMs = 0L,
            autoPlay = true,
        )
    }

    override suspend fun syncQueue(
        tracks: List<Track>,
        currentIndex: Int,
        startPositionMs: Long?,
        autoPlay: Boolean?,
    ) {
        queueOpMutex.withLock {
            if (tracks.isEmpty()) {
                clearPlaybackLocked()
                return@withLock
            }
            val safeIndex = currentIndex.coerceIn(0, tracks.lastIndex)
            val activeIds = tracks.mapTo(hashSetOf()) { it.id }
            trackLookupRegistry.register(tracks)
            trackLookupRegistry.retainOnly(activeIds)
            resolvedMetadataRegistry.retainOnly(activeIds)

            val activePlayer = ensureConnected()
            val mediaItems = tracks.map(Media3MetadataMapper::toMediaItem)

            withContext(dispatchers.main) {
                currentTracks = tracks
                val activeId = activePlayer.currentMediaItem?.mediaId
                val targetId = tracks[safeIndex].id
                val canMutateSeamlessly =
                    startPositionMs == null &&
                        activePlayer.mediaItemCount > 0 &&
                        activeId == targetId

                if (canMutateSeamlessly) {
                    syncAroundCurrentItem(activePlayer, mediaItems, safeIndex)
                    if (autoPlay != null) {
                        activePlayer.playWhenReady = autoPlay
                    }
                } else {
                    pendingInternalSeekIndices.clear()
                    val resumePos = (startPositionMs ?: 0L).coerceAtLeast(0L)
                    activePlayer.setMediaItems(mediaItems, safeIndex, resumePos)
                    activePlayer.prepare()
                    if (autoPlay != null) {
                        activePlayer.playWhenReady = autoPlay
                    }
                }
                lastKnownPositionMs = activePlayer.currentPosition.coerceAtLeast(0L)
                updateTickerState(activePlayer)
                publishSnapshot(activePlayer)
            }
        }
    }

    override fun setRepeatMode(repeatMode: RepeatMode) {
        scope.launch {
            val activePlayer = player ?: ensureConnectedOrNull() ?: return@launch
            activePlayer.repeatMode =
                when (repeatMode) {
                    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                }
        }
    }

    override fun togglePlayPause() {
        scope.launch {
            val activePlayer = player ?: return@launch
            val isActivelyPlaying =
                activePlayer.playWhenReady &&
                    activePlayer.playbackState != Player.STATE_ENDED &&
                    activePlayer.playbackState != Player.STATE_IDLE
            if (isActivelyPlaying) {
                activePlayer.pause()
            } else {
                if (activePlayer.playbackState == Player.STATE_ENDED) {
                    activePlayer.seekTo(0L)
                }
                if (activePlayer.playbackState == Player.STATE_IDLE || activePlayer.playbackState == Player.STATE_ENDED) {
                    activePlayer.prepare()
                }
                activePlayer.play()
            }
            publishSnapshot(activePlayer)
        }
    }

    override fun seekTo(positionMs: Long) {
        scope.launch {
            val activePlayer = player ?: return@launch
            val target = positionMs.coerceAtLeast(0L)
            activePlayer.seekTo(target)
            lastKnownPositionMs = target
            publishSnapshot(activePlayer)
        }
    }

    override fun skipNext() {
        scope.launch {
            val activePlayer = player ?: return@launch
            if (activePlayer.hasNextMediaItem()) {
                val currentId = activePlayer.currentMediaItem?.mediaId ?: lastActiveTrackId
                val elapsed = activePlayer.currentPosition.coerceAtLeast(0L)
                if (currentId != null && elapsed < EARLY_SKIP_THRESHOLD_MS) {
                    pendingExplicitSkipTrackId = currentId
                    _events.tryEmit(PlaybackEvent.EarlySkip(currentId, elapsed))
                }
                activePlayer.seekToNextMediaItem()
                publishSnapshot(activePlayer)
            }
        }
    }

    override fun skipPrevious() {
        scope.launch {
            val activePlayer = player ?: return@launch
            val pos = activePlayer.currentPosition.coerceAtLeast(0L)
            if (pos > SKIP_PREVIOUS_RESTART_THRESHOLD_MS) {
                activePlayer.seekTo(0L)
                lastKnownPositionMs = 0L
            } else if (activePlayer.hasPreviousMediaItem()) {
                activePlayer.seekToPreviousMediaItem()
            } else {
                activePlayer.seekTo(0L)
                lastKnownPositionMs = 0L
            }
            publishSnapshot(activePlayer)
        }
    }

    override fun skipToIndex(index: Int) {
        scope.launch {
            val activePlayer = player ?: return@launch
            if (index !in 0 until activePlayer.mediaItemCount) return@launch
            val currentId = activePlayer.currentMediaItem?.mediaId ?: lastActiveTrackId
            val elapsed = activePlayer.currentPosition.coerceAtLeast(0L)
            val currentIdx = activePlayer.currentMediaItemIndex
            if (currentId != null && index != currentIdx && elapsed < EARLY_SKIP_THRESHOLD_MS) {
                pendingExplicitSkipTrackId = currentId
                _events.tryEmit(PlaybackEvent.EarlySkip(currentId, elapsed))
            }
            if (index != currentIdx) {
                pendingInternalSeekIndices.addLast(index)
            }
            activePlayer.seekTo(index, 0L)
            publishSnapshot(activePlayer)
        }
    }

    override suspend fun clearPlayback() {
        queueOpMutex.withLock {
            clearPlaybackLocked()
        }
    }

    override suspend fun clearLocalData() {
        clearPlayback()
    }

    private suspend fun clearPlaybackLocked() {
        stopTicker()
        currentTracks = emptyList()
        lastActiveTrackId = null
        lastKnownPositionMs = 0L
        pendingExplicitSkipTrackId = null
        pendingInternalSeekIndices.clear()
        trackLookupRegistry.clear()
        resolvedMetadataRegistry.clear()

        val activePlayer = player
        if (activePlayer != null) {
            withContext(dispatchers.main) {
                activePlayer.stop()
                activePlayer.clearMediaItems()
            }
        }
        _state.value =
            PlaybackSnapshot(
                currentTrack = null,
                status = PlaybackStatus.Idle,
                positionMs = 0L,
                durationMs = 0L,
                qualityLabel = null,
                sourceTier = null,
            )
    }

    private suspend fun ensureConnected(): Player =
        connectionMutex.withLock {
            player?.let { return@withLock it }
            withContext(dispatchers.main) {
                val connected =
                    if (playerConnector != null) {
                        playerConnector.invoke()
                    } else {
                        val token = SessionToken(appContext, ComponentName(appContext, NavifieldPlaybackService::class.java))
                        MediaController.Builder(appContext, token).buildAsync().await(appContext)
                    }
                connected.addListener(playerListener)
                player = connected
                connected
            }
        }

    private suspend fun ensureConnectedOrNull(): Player? =
        try {
            ensureConnected()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    private fun syncAroundCurrentItem(
        activePlayer: Player,
        targetItems: List<MediaItem>,
        targetCurrentIndex: Int,
    ) {
        val currentIdx = activePlayer.currentMediaItemIndex
        if (currentIdx < 0 || currentIdx >= activePlayer.mediaItemCount) {
            activePlayer.setMediaItems(targetItems, targetCurrentIndex, activePlayer.currentPosition.coerceAtLeast(0L))
            return
        }
        // Diff suffix after active item first so currentIdx stays stable while mutating upcoming items.
        diffRange(
            activePlayer = activePlayer,
            start = currentIdx + 1,
            existingEnd = activePlayer.mediaItemCount,
            targetSlice = targetItems.subList(targetCurrentIndex + 1, targetItems.size),
        )
        // Diff prefix before active item second so active item remains intact.
        diffRange(
            activePlayer = activePlayer,
            start = 0,
            existingEnd = currentIdx,
            targetSlice = targetItems.subList(0, targetCurrentIndex),
        )
    }

    private fun diffRange(
        activePlayer: Player,
        start: Int,
        existingEnd: Int,
        targetSlice: List<MediaItem>,
    ) {
        val currentIds = (start until existingEnd).mapTo(mutableListOf()) { activePlayer.getMediaItemAt(it).mediaId }
        val needed = mutableMapOf<String, Int>()
        targetSlice.forEach { item ->
            val id = item.mediaId
            needed[id] = (needed[id] ?: 0) + 1
        }
        val toRemove = mutableListOf<Int>()
        for (offset in currentIds.indices) {
            val id = currentIds[offset]
            val remaining = needed[id] ?: 0
            if (remaining > 0) {
                needed[id] = remaining - 1
            } else {
                toRemove += offset
            }
        }
        for (offset in toRemove.asReversed()) {
            activePlayer.removeMediaItem(start + offset)
            currentIds.removeAt(offset)
        }
        for (k in targetSlice.indices) {
            val targetItem = targetSlice[k]
            val targetId = targetItem.mediaId
            if (k < currentIds.size && currentIds[k] == targetId) {
                continue
            }
            val existingRelIdx = ((k + 1) until currentIds.size).firstOrNull { currentIds[it] == targetId }
            if (existingRelIdx != null) {
                activePlayer.moveMediaItem(start + existingRelIdx, start + k)
                val movedId = currentIds.removeAt(existingRelIdx)
                currentIds.add(k, movedId)
            } else {
                activePlayer.addMediaItem(start + k, targetItem)
                currentIds.add(k, targetId)
            }
        }
    }

    private fun updateTickerState(activePlayer: Player) {
        val shouldTick = activePlayer.playWhenReady && activePlayer.playbackState == Player.STATE_READY
        if (shouldTick && positionTickerJob?.isActive != true) {
            positionTickerJob =
                scope.launch {
                    while (isActive) {
                        delay(POSITION_TICK_MS)
                        val p = player ?: break
                        lastKnownPositionMs = p.currentPosition.coerceAtLeast(0L)
                        publishSnapshot(p)
                    }
                }
        } else if (!shouldTick) {
            stopTicker()
        }
    }

    private fun stopTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    private fun publishSnapshot(activePlayer: Player) {
        val currentTrack = resolveCurrentTrack(activePlayer)
        val status =
            when {
                currentTrack == null || activePlayer.mediaItemCount == 0 -> PlaybackStatus.Idle
                activePlayer.playerError != null -> PlaybackStatus.Error(mapPlaybackError(activePlayer.playerError!!))
                activePlayer.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.Buffering
                activePlayer.playWhenReady && activePlayer.playbackState == Player.STATE_READY -> PlaybackStatus.Playing
                activePlayer.playbackState == Player.STATE_READY ||
                    activePlayer.playbackState == Player.STATE_ENDED ||
                    activePlayer.playbackState == Player.STATE_IDLE -> PlaybackStatus.Paused
                else -> PlaybackStatus.Idle
            }
        val resolvedInfo = currentTrack?.let { resolvedMetadataRegistry.get(it.id) }
        _state.value =
            PlaybackSnapshot(
                currentTrack = currentTrack,
                status = status,
                positionMs = activePlayer.currentPosition.coerceAtLeast(0L),
                durationMs = resolveDurationMs(activePlayer, currentTrack),
                qualityLabel = resolvedInfo?.qualityLabel,
                sourceTier = resolvedInfo?.sourceTier,
                playWhenReady = activePlayer.playWhenReady,
            )
    }

    private fun resolveCurrentTrack(activePlayer: Player): Track? {
        val idx = activePlayer.currentMediaItemIndex
        val byIndex = currentTracks.getOrNull(idx)
        val mediaId = activePlayer.currentMediaItem?.mediaId ?: return byIndex
        return if (byIndex?.id == mediaId) {
            byIndex
        } else {
            trackLookupRegistry.get(mediaId) ?: currentTracks.firstOrNull { it.id == mediaId }
        }
    }

    private fun resolveDurationMs(
        activePlayer: Player,
        track: Track?,
    ): Long {
        val playerDuration = activePlayer.duration
        if (playerDuration > 0L) return playerDuration
        return (track?.durationSec?.toLong()?.coerceAtLeast(0L) ?: 0L) * 1_000L
    }

    private fun mapPlaybackError(error: PlaybackException): DomainError {
        findCause<OfflineTrackUnavailableException>(error)?.let {
            return DomainError.NetworkUnavailable
        }
        findCause<PlaybackSourceResolutionException>(error)?.let { sourceError ->
            return sourceError.domainError
        }
        findCause<HttpDataSource.InvalidResponseCodeException>(error)?.let { http ->
            return if (http.responseCode == 401 || http.responseCode == 403) {
                DomainError.Unauthorized
            } else {
                DomainError.ServerError(http.responseCode, http.responseMessage ?: "Stream request failed")
            }
        }
        if (isTlsException(error)) {
            return DomainError.TlsError(error.cause?.message ?: "TLS handshake failed")
        }
        if (findCause<IOException>(error) != null) {
            return DomainError.NetworkUnavailable
        }
        return DomainError.ServerError(error.errorCode, error.message ?: "Playback error")
    }

    private inline fun <reified T : Throwable> findCause(root: Throwable?): T? {
        var current = root
        var depth = 0
        while (current != null && depth < 20) {
            if (current is T) return current
            current = current.cause
            depth++
        }
        return null
    }
}

private suspend fun <T> ListenableFuture<T>.await(context: Context): T =
    suspendCancellableCoroutine { continuation ->
        addListener(
            {
                try {
                    continuation.resume(get())
                } catch (t: Throwable) {
                    val cause = t.cause ?: t
                    continuation.resumeWithException(cause)
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        continuation.invokeOnCancellation {
            cancel(false)
        }
    }
