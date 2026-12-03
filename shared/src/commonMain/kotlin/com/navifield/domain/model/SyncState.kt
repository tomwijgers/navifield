package com.navifield.domain.model

import kotlinx.datetime.Instant

data class SyncState(
    val lastScan: String?,
    val scanCount: Int?,
    val lastSyncedAt: Instant?,
)

data class SyncSummary(
    val artistCount: Int,
    val albumCount: Int,
    val trackCount: Int,
    val playlistCount: Int,
    val genreCount: Int,
    val wasIncremental: Boolean,
    val syncedAt: Instant,
)

sealed interface SyncStatus {
    data object Idle : SyncStatus

    data class Syncing(val completedAlbums: Int, val totalAlbums: Int?) : SyncStatus

    data class Success(val summary: SyncSummary) : SyncStatus

    data object Offline : SyncStatus

    data class Error(val error: DomainError) : SyncStatus
}
