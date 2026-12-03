package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.datetime.Instant

@Entity(tableName = "persisted_queue_state")
data class PersistedQueueStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "current_index")
    val currentIndex: Int,
    @ColumnInfo(name = "shuffle_enabled")
    val shuffleEnabled: Boolean,
    @ColumnInfo(name = "repeat_mode")
    val repeatMode: String,
    @ColumnInfo(name = "position_ms")
    val positionMs: Long,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAt: Instant,
    @ColumnInfo(name = "container_id")
    val containerId: String? = null,
    @ColumnInfo(name = "container_type")
    val containerType: String? = null,
) {
    companion object {
        const val SINGLETON_ID = 0
    }
}
