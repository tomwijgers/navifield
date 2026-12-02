package com.navifield.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.navifield.data.local.entity.SchemaMetaEntity

/**
 * Data access object for reading and updating [SchemaMetaEntity] entries.
 */
@Dao
interface SchemaMetaDao {
    @Upsert
    suspend fun upsert(entity: SchemaMetaEntity)

    @Query("SELECT * FROM schema_meta WHERE `key` = :key LIMIT 1")
    suspend fun getByKey(key: String): SchemaMetaEntity?
}
