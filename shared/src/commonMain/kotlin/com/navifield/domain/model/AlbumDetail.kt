package com.navifield.domain.model

data class AlbumDetail(
    val album: Album,
    val tracks: List<Track>,
    val totalDurationSec: Int,
)
