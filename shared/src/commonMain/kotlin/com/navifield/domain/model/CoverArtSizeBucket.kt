package com.navifield.domain.model

enum class CoverArtSizeBucket(val px: Int) {
    THUMB(256),
    CARD(512),
    HERO(1024),
}

data class CoverArtRequest(
    val coverArtId: String,
    val sizeBucket: CoverArtSizeBucket,
)
