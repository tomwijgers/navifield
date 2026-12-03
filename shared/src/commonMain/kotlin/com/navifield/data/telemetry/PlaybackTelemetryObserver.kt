package com.navifield.data.telemetry

import com.navifield.domain.model.PlaybackContainerContext
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.playback.PlaybackController
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.TelemetryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

/**
 * App-scoped observer translating [PlaybackController] state/events into local Room telemetry
 * and extensible [PlaybackTelemetryHook] notifications.
 */
class PlaybackTelemetryObserver(
    private val playbackController: PlaybackController,
    private val telemetryRepository: TelemetryRepository,
    private val hooks: List<PlaybackTelemetryHook> = emptyList(),
    private val observerScope: CoroutineScope,
    private val clock: () -> Instant = { Clock.System.now() },
) : DisconnectCleaner {
    override val priority: Int
        get() = DisconnectCleaner.PRIORITY_CANCEL_WORK

    private val mutex = Mutex()
    private val tracker = TelemetrySessionTracker()
    private var started = false
    private var activeContainer: PlaybackContainerContext? = null
    private var nowPlayingNotifiedTrackId: String? = null

    fun start() {
        if (started) return
        started = true
        observerScope.launch {
            playbackController.state.collect { snapshot ->
                val actions: List<TelemetryAction>
                var startedTrackToNotify: Pair<com.navifield.domain.model.Track, Instant>? = null
                val now = clock()
                mutex.withLock {
                    val track = snapshot.currentTrack
                    if (track == null) {
                        nowPlayingNotifiedTrackId = null
                    } else if (snapshot.status is PlaybackStatus.Playing && nowPlayingNotifiedTrackId != track.id) {
                        nowPlayingNotifiedTrackId = track.id
                        startedTrackToNotify = track to now
                    }
                    actions = tracker.onSnapshot(snapshot, now)
                }
                startedTrackToNotify?.let { (track, ts) ->
                    notifyHooks { it.onTrackStarted(track, ts) }
                }
                dispatchActions(actions)
            }
        }
        observerScope.launch {
            playbackController.events.collect { event ->
                val actions =
                    mutex.withLock {
                        if (event is com.navifield.domain.model.PlaybackEvent.TrackStarted) {
                            nowPlayingNotifiedTrackId = null
                        }
                        tracker.onEvent(event)
                    }
                dispatchActions(actions)
            }
        }
    }

    fun setActiveContainer(context: PlaybackContainerContext?) {
        activeContainer = context
    }

    override suspend fun clearLocalData() {
        mutex.withLock {
            tracker.reset()
            activeContainer = null
            nowPlayingNotifiedTrackId = null
        }
        telemetryRepository.clearAll()
    }

    private suspend fun dispatchActions(actions: List<TelemetryAction>) {
        actions.forEach { action ->
            when (action) {
                is TelemetryAction.PlayStarted -> {
                    telemetryRepository.recordPlayStarted(action.track.id, action.timestamp)
                    val container =
                        activeContainer ?: action.track.albumId
                            .takeIf { it.isNotBlank() }
                            ?.let { PlaybackContainerContext(it, QuickResumeType.ALBUM) }
                    if (container != null) {
                        telemetryRepository.recordContainerPlayed(container.id, container.type, action.timestamp)
                    }
                    notifyHooks { it.onPlayStarted(action.track, action.timestamp) }
                }

                is TelemetryAction.TrackCompleted -> {
                    telemetryRepository.recordTrackCompleted(action.track.id, action.timestamp)
                    notifyHooks { it.onTrackCompleted(action.track, action.timestamp) }
                }

                is TelemetryAction.EarlySkip -> {
                    telemetryRepository.recordEarlySkip(action.trackId, action.elapsedMs)
                }
            }
        }
    }

    private suspend inline fun notifyHooks(block: (PlaybackTelemetryHook) -> Unit) {
        hooks.forEach { hook ->
            try {
                block(hook)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep telemetry observation isolated from hook failures.
            }
        }
    }
}
