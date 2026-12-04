package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "pending_star_mutations",
    primaryKeys = ["item_type", "item_id"],
    indices = [Index(value = ["updated_at_ms"])],
)
data class PendingStarMutationEntity(
    @ColumnInfo(name = "item_type")
    val itemType: String,
    @ColumnInfo(name = "item_id")
    val itemId: String,
    @ColumnInfo(name = "desired_starred")
    val desiredStarred: Boolean,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long,
)
