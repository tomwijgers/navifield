package com.navifield.domain.model

import kotlinx.datetime.Instant

data class Track(
    val id: String,
    val albumId: String,
    val artistId: String,
    val title: String,
    val artistName: String,
    val albumTitle: String,
    val durationSec: Int,
    val trackNumber: Int,
    val discNumber: Int,
    val genre: String?,
    val year: Int?,
    val bitRateKbps: Int?,
    val suffix: String?,
    val sizeBytes: Long,
    val coverArtId: String?,
    val createdAt: Instant?,
    val isStarred: Boolean,
)
