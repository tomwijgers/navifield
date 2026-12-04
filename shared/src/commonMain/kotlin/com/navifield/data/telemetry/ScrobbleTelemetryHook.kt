package com.navifield.data.telemetry

import com.navifield.domain.model.Track
import com.navifield.domain.repository.ScrobbleRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant

/**
 * [PlaybackTelemetryHook] bridging local 5-second play starts (`submitNowPlaying`) and
 * single-session track completions (`submitCompletedScrobble`) into [ScrobbleRepository].
 * Network submissions launch asynchronously into [scrobbleScope] when provided so
 * [PlaybackTelemetryObserver] never stalls local telemetry persistence on HTTP timeouts.
 */
class ScrobbleTelemetryHook(
    private val scrobbleRepository: ScrobbleRepository,
    private val scrobbleScope: CoroutineScope? = null,
) : PlaybackTelemetryHook {
    override suspend fun onPlayStarted(
        track: Track,
        timestamp: Instant,
    ) {
        if (scrobbleScope != null) {
            scrobbleScope.launch {
                scrobbleRepository.submitNowPlaying(track.id)
            }
        } else {
            scrobbleRepository.submitNowPlaying(track.id)
        }
    }

    override suspend fun onTrackCompleted(
        track: Track,
        timestamp: Instant,
    ) {
        if (scrobbleScope != null) {
            scrobbleScope.launch {
                scrobbleRepository.submitCompletedScrobble(track.id, timestamp)
            }
        } else {
            scrobbleRepository.submitCompletedScrobble(track.id, timestamp)
        }
    }
}
