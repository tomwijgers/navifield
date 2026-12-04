package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "persisted_queue_items",
    indices = [
        Index(value = ["position"]),
        Index(value = ["track_id"]),
    ],
)
data class PersistedQueueItemEntity(
    @PrimaryKey
    @ColumnInfo(name = "queue_entry_id")
    val queueEntryId: String,
    @ColumnInfo(name = "track_id")
    val trackId: String,
    @ColumnInfo(name = "position")
    val position: Int,
    @ColumnInfo(name = "linear_position")
    val linearPosition: Int,
    @ColumnInfo(name = "source")
    val source: String,
)
