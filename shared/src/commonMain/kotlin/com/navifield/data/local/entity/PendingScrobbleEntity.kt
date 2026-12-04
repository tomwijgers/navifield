package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pending_scrobbles",
    indices = [Index(value = ["played_at_ms"])],
)
data class PendingScrobbleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "track_id")
    val trackId: String,
    @ColumnInfo(name = "played_at_ms")
    val playedAtMs: Long,
    @ColumnInfo(name = "retry_count", defaultValue = "0")
    val retryCount: Int = 0,
)
