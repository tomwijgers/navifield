package com.navifield.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Anchors the initial v1 Room schema and stores database metadata key-value pairs.
 */
@Entity(tableName = "schema_meta")
data class SchemaMetaEntity(
    @PrimaryKey
    val key: String,
    val value: String,
)
