package com.navifield.data.telemetry

import com.navifield.domain.model.PlaybackContainerContext
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackSnapshot
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackController
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.TelemetryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

/**
 * App-scoped observer translating [PlaybackController] state/events into local Room telemetry
 * and extensible [PlaybackTelemetryHook] notifications using a single serialized input channel
 * to preserve FIFO causality between playback events and position snapshots.
 */
class PlaybackTelemetryObserver(
    private val playbackController: PlaybackController,
    private val telemetryRepository: TelemetryRepository,
    private val hooks: List<PlaybackTelemetryHook> = emptyList(),
    private val observerScope: CoroutineScope,
    private val clock: () -> Instant = { Clock.System.now() },
) : DisconnectCleaner {
    /**
     * Runs after playback controllers stop emitting (`PRIORITY_CANCEL_WORK = 0`) and well before
     * table/file deletion (`PRIORITY_STORAGE = 100`) so post-disconnect ticks cannot re-seed telemetry.
     */
    override val priority: Int
        get() = DisconnectCleaner.PRIORITY_CANCEL_WORK + 10

    private sealed interface ObserverInput {
        data class State(val snapshot: PlaybackSnapshot) : ObserverInput

        data class Event(val event: PlaybackEvent) : ObserverInput

        data class SetContainer(val context: PlaybackContainerContext?) : ObserverInput
    }

    private val mutex = Mutex()
    private val tracker = TelemetrySessionTracker()
    private val inputChannel = Channel<ObserverInput>(Channel.UNLIMITED)
    private var started = false
    private var activeContainer: PlaybackContainerContext? = null
    private var nowPlayingNotifiedTrackId: String? = null

    fun start() {
        if (started) return
        started = true
        observerScope.launch {
            for (input in inputChannel) {
                when (input) {
                    is ObserverInput.SetContainer -> {
                        mutex.withLock {
                            activeContainer = input.context
                        }
                    }

                    is ObserverInput.Event -> {
                        val actions =
                            mutex.withLock {
                                if (input.event is PlaybackEvent.TrackStarted) {
                                    nowPlayingNotifiedTrackId = null
                                }
                                tracker.onEvent(input.event)
                            }
                        dispatchActions(actions)
                    }

                    is ObserverInput.State -> {
                        val snapshot = input.snapshot
                        val actions: List<TelemetryAction>
                        var startedTrackToNotify: Pair<Track, Instant>? = null
                        val now = clock()
                        mutex.withLock {
                            val track = snapshot.currentTrack
                            if (track == null) {
                                nowPlayingNotifiedTrackId = null
                                activeContainer = null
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
            }
        }
        observerScope.launch(start = CoroutineStart.UNDISPATCHED) {
            playbackController.state.collect { snapshot ->
                inputChannel.trySend(ObserverInput.State(snapshot))
            }
        }
        observerScope.launch(start = CoroutineStart.UNDISPATCHED) {
            playbackController.events.collect { event ->
                inputChannel.trySend(ObserverInput.Event(event))
            }
        }
    }

    fun setActiveContainer(context: PlaybackContainerContext?) {
        inputChannel.trySend(ObserverInput.SetContainer(context))
    }

    override suspend fun clearLocalData() {
        mutex.withLock {
            while (inputChannel.tryReceive().isSuccess) {
                // Drain pre-disconnect buffered playback inputs before wiping state.
            }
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
                        mutex.withLock { activeContainer }
                            ?: action.track.albumId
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
