package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.datetime.Instant

@Entity(tableName = "server_playlists")
data class ServerPlaylistEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "song_count")
    val songCount: Int,
    @ColumnInfo(name = "duration_sec")
    val durationSec: Int,
    @ColumnInfo(name = "cover_art_id")
    val coverArtId: String?,
    @ColumnInfo(name = "changed_at_ms")
    val changedAt: Instant?,
    @ColumnInfo(name = "origin")
    val origin: String,
)
