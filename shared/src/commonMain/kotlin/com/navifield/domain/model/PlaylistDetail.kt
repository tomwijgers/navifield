package com.navifield.domain.model

data class PlaylistDetail(
    val id: String,
    val name: String,
    val coverArtId: String?,
    val collageCoverArtIds: List<String>,
    val origin: PlaylistOrigin,
    val tracks: List<Track>,
    val totalDurationSec: Int,
)
