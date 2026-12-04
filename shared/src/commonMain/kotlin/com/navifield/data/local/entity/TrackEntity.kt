package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.datetime.Instant

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["album_id"]),
        Index(value = ["artist_id"]),
        Index(value = ["genre"]),
        Index(value = ["created_at_ms"]),
        Index(value = ["is_starred"]),
    ],
)
data class TrackEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "album_id")
    val albumId: String,
    @ColumnInfo(name = "artist_id")
    val artistId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist_name")
    val artistName: String,
    @ColumnInfo(name = "album_title")
    val albumTitle: String,
    @ColumnInfo(name = "duration_sec")
    val durationSec: Int,
    @ColumnInfo(name = "track_number")
    val trackNumber: Int,
    @ColumnInfo(name = "disc_number")
    val discNumber: Int,
    @ColumnInfo(name = "genre")
    val genre: String?,
    @ColumnInfo(name = "year")
    val year: Int?,
    @ColumnInfo(name = "bit_rate_kbps")
    val bitRateKbps: Int?,
    @ColumnInfo(name = "suffix")
    val suffix: String?,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "cover_art_id")
    val coverArtId: String?,
    @ColumnInfo(name = "created_at_ms")
    val createdAt: Instant?,
    @ColumnInfo(name = "is_starred")
    val isStarred: Boolean,
    @ColumnInfo(name = "starred_at_ms")
    val starredAtMs: Long? = null,
)
