package com.navifield.domain.playback

import com.navifield.domain.model.ResolvedMediaSource
import com.navifield.domain.model.Track

interface PlaybackSourceResolver {
    suspend fun resolve(
        track: Track,
        isOnline: Boolean,
    ): ResolvedMediaSource
}
