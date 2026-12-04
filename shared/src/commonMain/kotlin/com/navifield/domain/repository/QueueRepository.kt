package com.navifield.domain.repository

import com.navifield.domain.model.PersistedQueueSnapshot
import com.navifield.domain.model.PlaybackContainerContext
import com.navifield.domain.model.PlaybackQueueState
import com.navifield.domain.model.QueueItemSource
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface QueueRepository {
    fun observeQueue(): Flow<PlaybackQueueState>

    suspend fun setQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        containerContext: PlaybackContainerContext? = null,
    )

    suspend fun playNext(track: Track)

    suspend fun addToQueue(track: Track)

    suspend fun appendTracks(
        tracks: List<Track>,
        source: QueueItemSource = QueueItemSource.MANUAL,
    )

    suspend fun moveItem(
        fromIndex: Int,
        toIndex: Int,
    )

    suspend fun removeItem(queueEntryId: String)

    suspend fun skipToIndex(index: Int)

    suspend fun onExternalIndexChanged(newIndex: Int)

    suspend fun setShuffle(enabled: Boolean)

    suspend fun toggleShuffle(): Boolean

    suspend fun cycleRepeat(): RepeatMode

    suspend fun savePosition(positionMs: Long)

    suspend fun restorePersistedQueue(): PersistedQueueSnapshot?
}
