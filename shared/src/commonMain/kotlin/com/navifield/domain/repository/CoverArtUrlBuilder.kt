package com.navifield.domain.repository

import com.navifield.domain.model.CoverArtSizeBucket

interface CoverArtUrlBuilder {
    suspend fun buildUrl(
        coverArtId: String,
        sizeBucket: CoverArtSizeBucket,
    ): String?

    fun cacheKey(
        coverArtId: String,
        sizeBucket: CoverArtSizeBucket,
    ): String
}
