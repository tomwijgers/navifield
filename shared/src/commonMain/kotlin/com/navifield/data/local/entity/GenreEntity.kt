package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "genres")
data class GenreEntity(
    @PrimaryKey
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "song_count")
    val songCount: Int,
    @ColumnInfo(name = "album_count")
    val albumCount: Int,
)
