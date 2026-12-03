package com.navifield.domain.model

import kotlinx.datetime.Instant

sealed interface PlaybackEvent {
    data class TrackStarted(val trackId: String, val timestamp: Instant) : PlaybackEvent

    data class TrackCompleted(val trackId: String, val timestamp: Instant) : PlaybackEvent

    data class EarlySkip(val trackId: String, val elapsedMs: Long) : PlaybackEvent

    data class TrackIndexChanged(val newIndex: Int) : PlaybackEvent

    data class OfflineTrackUnavailable(val trackId: String) : PlaybackEvent
}
