package com.navifield.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.navifield.data.local.entity.PersistedQueueItemEntity
import com.navifield.data.local.entity.PersistedQueueStateEntity
import com.navifield.data.local.entity.TrackEntity
import kotlinx.datetime.Instant

private const val SQLITE_CHUNK_SIZE = 500

@Dao
interface QueuePersistenceDao {
    @Query("SELECT * FROM persisted_queue_items ORDER BY position ASC")
    suspend fun selectQueueItemsOrdered(): List<PersistedQueueItemEntity>

    @Query("SELECT * FROM persisted_queue_state WHERE id = :id LIMIT 1")
    suspend fun getQueueState(id: Int = PersistedQueueStateEntity.SINGLETON_ID): PersistedQueueStateEntity?

    @Upsert
    suspend fun upsertQueueItems(items: List<PersistedQueueItemEntity>)

    @Upsert
    suspend fun upsertQueueState(state: PersistedQueueStateEntity)

    @Query("DELETE FROM persisted_queue_items")
    suspend fun clearQueueItems()

    @Query("DELETE FROM persisted_queue_state")
    suspend fun clearQueueState()

    @Query("UPDATE persisted_queue_state SET position_ms = :positionMs, updated_at_ms = :updatedAt WHERE id = :id")
    suspend fun updatePosition(
        positionMs: Long,
        updatedAt: Instant,
        id: Int = PersistedQueueStateEntity.SINGLETON_ID,
    )

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun selectTracksByIds(ids: List<String>): List<TrackEntity>

    @Transaction
    suspend fun replaceQueueAndState(
        items: List<PersistedQueueItemEntity>,
        state: PersistedQueueStateEntity,
    ) {
        clearQueueItems()
        if (items.isNotEmpty()) {
            upsertQueueItems(items)
        }
        upsertQueueState(state)
    }

    @Transaction
    suspend fun clearAll() {
        clearQueueItems()
        clearQueueState()
    }

    suspend fun selectTracksByIdsChunked(ids: List<String>): List<TrackEntity> {
        if (ids.isEmpty()) return emptyList()
        val distinctIds = ids.distinct()
        val result = ArrayList<TrackEntity>(distinctIds.size)
        distinctIds.chunked(SQLITE_CHUNK_SIZE).forEach { chunk ->
            result.addAll(selectTracksByIds(chunk))
        }
        return result
    }
}
