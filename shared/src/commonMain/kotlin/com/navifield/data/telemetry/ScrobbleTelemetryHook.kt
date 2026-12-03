package com.navifield.data.telemetry

import com.navifield.domain.model.Track
import com.navifield.domain.repository.ScrobbleRepository
import kotlinx.datetime.Instant

/**
 * [PlaybackTelemetryHook] bridging local 5-second play starts (`submitNowPlaying`) and
 * single-session track completions (`submitCompletedScrobble`) into [ScrobbleRepository].
 */
class ScrobbleTelemetryHook(
    private val scrobbleRepository: ScrobbleRepository,
) : PlaybackTelemetryHook {
    override suspend fun onPlayStarted(
        track: Track,
        timestamp: Instant,
    ) {
        scrobbleRepository.submitNowPlaying(track.id)
    }

    override suspend fun onTrackCompleted(
        track: Track,
        timestamp: Instant,
    ) {
        scrobbleRepository.submitCompletedScrobble(track.id, timestamp)
    }
}
