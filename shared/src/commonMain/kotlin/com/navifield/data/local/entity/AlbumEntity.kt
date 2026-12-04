package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.datetime.Instant

@Entity(
    tableName = "albums",
    indices = [
        Index(value = ["artist_id"]),
        Index(value = ["created_at_ms"]),
        Index(value = ["is_starred"]),
    ],
)
data class AlbumEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "artist_id")
    val artistId: String,
    @ColumnInfo(name = "artist_name")
    val artistName: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "year")
    val year: Int?,
    @ColumnInfo(name = "genre")
    val genre: String?,
    @ColumnInfo(name = "song_count")
    val songCount: Int,
    @ColumnInfo(name = "duration_sec")
    val durationSec: Int,
    @ColumnInfo(name = "cover_art_id")
    val coverArtId: String?,
    @ColumnInfo(name = "created_at_ms")
    val createdAt: Instant?,
    @ColumnInfo(name = "is_starred")
    val isStarred: Boolean,
    @ColumnInfo(name = "starred_at_ms")
    val starredAtMs: Long? = null,
)
