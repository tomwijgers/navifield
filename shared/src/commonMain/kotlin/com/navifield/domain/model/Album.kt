package com.navifield.domain.model

import kotlinx.datetime.Instant

data class Album(
    val id: String,
    val artistId: String,
    val artistName: String,
    val title: String,
    val year: Int?,
    val genre: String?,
    val songCount: Int,
    val durationSec: Int,
    val coverArtId: String?,
    val createdAt: Instant?,
    val isStarred: Boolean,
)
