package com.navifield.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.datetime.Instant

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "last_scan")
    val lastScan: String?,
    @ColumnInfo(name = "scan_count")
    val scanCount: Int?,
    @ColumnInfo(name = "last_synced_at_ms")
    val lastSyncedAt: Instant?,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
