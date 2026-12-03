package com.navifield.domain.model

data class ArtistDetail(
    val artist: Artist,
    val albums: List<Album>,
    val tracks: List<Track>,
)
