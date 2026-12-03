package com.navifield.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.navifield.data.local.entity.PendingScrobbleEntity
import com.navifield.data.local.entity.PendingStarMutationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineSyncQueueDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScrobble(entity: PendingScrobbleEntity): Long

    @Query("SELECT COUNT(*) FROM pending_scrobbles")
    fun observePendingScrobbleCount(): Flow<Int>

    @Query("SELECT * FROM pending_scrobbles ORDER BY played_at_ms ASC, id ASC")
    suspend fun getPendingScrobblesChronological(): List<PendingScrobbleEntity>

    @Query("DELETE FROM pending_scrobbles WHERE id = :id")
    suspend fun deleteScrobbleById(id: Long)

    @Query("UPDATE pending_scrobbles SET retry_count = retry_count + 1 WHERE id = :id")
    suspend fun incrementScrobbleRetryCount(id: Long)

    @Upsert
    suspend fun upsertStarMutation(entity: PendingStarMutationEntity)

    @Query("SELECT * FROM pending_star_mutations ORDER BY updated_at_ms ASC")
    suspend fun getPendingStarMutationsChronological(): List<PendingStarMutationEntity>

    @Query(
        """
        DELETE FROM pending_star_mutations
        WHERE item_type = :itemType
          AND item_id = :itemId
          AND updated_at_ms = :expectedUpdatedAtMs
        """,
    )
    suspend fun deleteMutationIfTimestampMatches(
        itemType: String,
        itemId: String,
        expectedUpdatedAtMs: Long,
    ): Int

    @Query("DELETE FROM pending_scrobbles")
    suspend fun clearScrobbles()

    @Query("DELETE FROM pending_star_mutations")
    suspend fun clearStarMutations()

    @Transaction
    suspend fun clearAll() {
        clearScrobbles()
        clearStarMutations()
    }
}
