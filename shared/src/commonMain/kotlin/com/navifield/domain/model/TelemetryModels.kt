package com.navifield.domain.model

import kotlinx.datetime.Instant

enum class QuickResumeType {
    ALBUM,
    SERVER_PLAYLIST,
    LOCAL_PLAYLIST,
}

data class PlaybackContainerContext(
    val id: String,
    val type: QuickResumeType,
)

data class QuickResumeItem(
    val id: String,
    val type: QuickResumeType,
    val title: String,
    val coverArtId: String?,
    val lastPlayedAt: Instant,
)

data class TrackTelemetry(
    val trackId: String,
    val playCount: Int,
    val completedPlayCount: Int,
    val skipCount: Int,
    val lastPlayedAt: Instant?,
)
