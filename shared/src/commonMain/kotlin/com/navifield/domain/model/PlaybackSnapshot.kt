package com.navifield.domain.model

sealed interface PlaybackStatus {
    data object Idle : PlaybackStatus

    data object Buffering : PlaybackStatus

    data object Playing : PlaybackStatus

    data object Paused : PlaybackStatus

    data class Error(val error: DomainError) : PlaybackStatus
}

data class PlaybackSnapshot(
    val currentTrack: Track?,
    val status: PlaybackStatus,
    val positionMs: Long,
    val durationMs: Long,
    val qualityLabel: String?,
    val sourceTier: StorageTier? = null,
    val playWhenReady: Boolean = false,
)
