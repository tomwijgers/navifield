package com.navifield.domain.playback

import com.navifield.domain.model.AppResult
import com.navifield.domain.model.StreamQualityConfig
import com.navifield.domain.model.Track

interface StreamUrlBuilder {
    suspend fun buildStreamUrl(
        trackId: String,
        quality: StreamQualityConfig,
    ): AppResult<String>

    fun formatQualityLabel(
        quality: StreamQualityConfig,
        track: Track? = null,
    ): String
}
