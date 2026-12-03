package com.navifield.data.telemetry

import com.navifield.domain.model.Track
import kotlinx.datetime.Instant

/**
 * Extensible callback invoked by [PlaybackTelemetryObserver] on playback lifecycle milestones.
 * Feature `2.7` attaches remote Now Playing & scrobble syncing without modifying `2.6` core tracking.
 */
interface PlaybackTelemetryHook {
    suspend fun onTrackStarted(
        track: Track,
        timestamp: Instant,
    ) {}

    suspend fun onPlayStarted(
        track: Track,
        timestamp: Instant,
    ) {}

    suspend fun onTrackCompleted(
        track: Track,
        timestamp: Instant,
    ) {}
}

class NoOpPlaybackTelemetryHook : PlaybackTelemetryHook
