package com.navifield.data.telemetry

import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackSnapshot
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.Track
import kotlinx.datetime.Instant

sealed interface TelemetryAction {
    data class PlayStarted(
        val track: Track,
        val timestamp: Instant,
    ) : TelemetryAction

    data class TrackCompleted(
        val track: Track,
        val timestamp: Instant,
    ) : TelemetryAction

    data class EarlySkip(
        val trackId: String,
        val elapsedMs: Long,
    ) : TelemetryAction
}

/**
 * Pure-Kotlin state machine enforcing Navifield listening telemetry thresholds:
 * - Play recorded once per session after `>= 5_000ms` of active playback.
 * - Completion recorded once per session at `>= 80%` of duration or `>= 240_000ms` (`BR-2.6-02`).
 * - Early skip recorded for transitions occurring before `20_000ms` (`BR-2.6-01`).
 */
class TelemetrySessionTracker {
    private var activeTrackId: String? = null
    private var activeTrack: Track? = null
    private var playRecorded: Boolean = false
    private var completionRecorded: Boolean = false
    private var accumulatedListeningMs: Long = 0L
    private var lastPlayingSampleAt: Instant? = null

    private var previousTrackId: String? = null
    private var previousTrack: Track? = null
    private var previousCompletionRecorded: Boolean = false

    fun onSnapshot(
        snapshot: PlaybackSnapshot,
        now: Instant,
    ): List<TelemetryAction> {
        val track = snapshot.currentTrack
        if (track == null) {
            preserveActiveAsPrevious()
            activeTrackId = null
            activeTrack = null
            playRecorded = false
            completionRecorded = false
            accumulatedListeningMs = 0L
            lastPlayingSampleAt = null
            return emptyList()
        }
        if (track.id != activeTrackId) {
            preserveActiveAsPrevious()
            activeTrackId = track.id
            activeTrack = track
            playRecorded = false
            completionRecorded = false
            accumulatedListeningMs = 0L
            lastPlayingSampleAt = null
        } else {
            activeTrack = track
        }

        if (snapshot.status !is PlaybackStatus.Playing) {
            lastPlayingSampleAt = null
            return emptyList()
        }

        val prevSample = lastPlayingSampleAt
        if (prevSample != null) {
            accumulatedListeningMs += (now - prevSample).inWholeMilliseconds.coerceAtLeast(0L)
        }
        lastPlayingSampleAt = now

        val actions = mutableListOf<TelemetryAction>()
        if (!playRecorded && accumulatedListeningMs >= PLAY_THRESHOLD_MS) {
            playRecorded = true
            actions += TelemetryAction.PlayStarted(track, now)
        }

        val completionThreshold = completionThresholdMs(snapshot.durationMs)
        if (!completionRecorded && completionThreshold != null && accumulatedListeningMs >= completionThreshold) {
            completionRecorded = true
            actions += TelemetryAction.TrackCompleted(track, now)
        }

        return actions
    }

    fun onEvent(event: PlaybackEvent): List<TelemetryAction> =
        when (event) {
            is PlaybackEvent.TrackStarted -> {
                if (activeTrackId != event.trackId || completionRecorded || playRecorded || accumulatedListeningMs > 0L) {
                    val preservedTrack = activeTrack?.takeIf { it.id == event.trackId }
                    if (activeTrackId != event.trackId) {
                        preserveActiveAsPrevious()
                    } else {
                        previousTrackId = null
                        previousTrack = null
                        previousCompletionRecorded = false
                    }
                    activeTrackId = event.trackId
                    activeTrack = preservedTrack
                    playRecorded = false
                    completionRecorded = false
                    accumulatedListeningMs = 0L
                    lastPlayingSampleAt = null
                }
                emptyList()
            }

            is PlaybackEvent.TrackCompleted -> {
                when (event.trackId) {
                    activeTrackId -> {
                        val track = activeTrack
                        if (!completionRecorded && track != null) {
                            completionRecorded = true
                            listOf(TelemetryAction.TrackCompleted(track, event.timestamp))
                        } else {
                            emptyList()
                        }
                    }

                    previousTrackId -> {
                        val track = previousTrack
                        if (!previousCompletionRecorded && track != null) {
                            previousCompletionRecorded = true
                            listOf(TelemetryAction.TrackCompleted(track, event.timestamp))
                        } else {
                            emptyList()
                        }
                    }

                    else -> emptyList()
                }
            }

            is PlaybackEvent.EarlySkip -> {
                if (event.elapsedMs in 0L until SKIP_THRESHOLD_MS) {
                    listOf(TelemetryAction.EarlySkip(event.trackId, event.elapsedMs))
                } else {
                    emptyList()
                }
            }

            is PlaybackEvent.TrackIndexChanged,
            is PlaybackEvent.OfflineTrackUnavailable,
            -> emptyList()
        }

    fun reset() {
        activeTrackId = null
        activeTrack = null
        playRecorded = false
        completionRecorded = false
        accumulatedListeningMs = 0L
        lastPlayingSampleAt = null
        previousTrackId = null
        previousTrack = null
        previousCompletionRecorded = false
    }

    private fun preserveActiveAsPrevious() {
        val currentId = activeTrackId ?: return
        previousTrackId = currentId
        previousTrack = activeTrack
        previousCompletionRecorded = completionRecorded
    }

    private fun completionThresholdMs(durationMs: Long): Long? {
        if (durationMs <= 0L) return null
        val percentTarget = (durationMs * COMPLETION_RATIO).toLong().coerceAtLeast(1L)
        return minOf(percentTarget, COMPLETION_CAP_MS)
    }

    private companion object {
        const val PLAY_THRESHOLD_MS = 5_000L
        const val COMPLETION_CAP_MS = 240_000L
        const val COMPLETION_RATIO = 0.80
        const val SKIP_THRESHOLD_MS = 20_000L
    }
}
