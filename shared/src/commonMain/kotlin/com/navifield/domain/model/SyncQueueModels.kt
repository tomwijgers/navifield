package com.navifield.domain.model

import kotlinx.datetime.Instant

enum class StarItemType {
    TRACK,
    ALBUM,
}

data class PendingScrobble(
    val id: Long,
    val trackId: String,
    val playedAt: Instant,
)

data class PendingStarMutation(
    val itemType: StarItemType,
    val itemId: String,
    val desiredStarred: Boolean,
    val updatedAt: Instant,
)
