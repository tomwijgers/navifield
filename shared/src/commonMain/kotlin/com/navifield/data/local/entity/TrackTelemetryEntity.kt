package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "track_telemetry")
data class TrackTelemetryEntity(
    @PrimaryKey
    @ColumnInfo(name = "track_id")
    val trackId: String,
    @ColumnInfo(name = "play_count")
    val playCount: Int,
    @ColumnInfo(name = "completed_play_count")
    val completedPlayCount: Int,
    @ColumnInfo(name = "skip_count")
    val skipCount: Int,
    @ColumnInfo(name = "last_played_at_ms")
    val lastPlayedAtMs: Long?,
)
