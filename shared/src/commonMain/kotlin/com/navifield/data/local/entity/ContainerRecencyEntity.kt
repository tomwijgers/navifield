package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "container_recency",
    primaryKeys = ["container_id", "container_type"],
    indices = [Index(value = ["last_played_at_ms"])],
)
data class ContainerRecencyEntity(
    @ColumnInfo(name = "container_id")
    val containerId: String,
    @ColumnInfo(name = "container_type")
    val containerType: String,
    @ColumnInfo(name = "last_played_at_ms")
    val lastPlayedAtMs: Long,
)
