package com.navifield.domain.playback

import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackSnapshot
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface PlaybackController {
    val state: StateFlow<PlaybackSnapshot>
    val events: SharedFlow<PlaybackEvent>

    suspend fun playTracks(
        tracks: List<Track>,
        startIndex: Int = 0,
    )

    suspend fun syncQueue(
        tracks: List<Track>,
        currentIndex: Int,
        startPositionMs: Long? = null,
        autoPlay: Boolean? = null,
    )

    fun setRepeatMode(repeatMode: RepeatMode)

    fun togglePlayPause()

    fun seekTo(positionMs: Long)

    fun skipNext()

    fun skipPrevious()

    fun skipToIndex(index: Int)

    suspend fun clearPlayback()
}
