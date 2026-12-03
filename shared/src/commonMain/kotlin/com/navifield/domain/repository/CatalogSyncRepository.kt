package com.navifield.domain.repository

import com.navifield.domain.model.AppResult
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.SyncSummary
import kotlinx.coroutines.flow.Flow

interface CatalogSyncRepository {
    fun observeSyncStatus(): Flow<SyncStatus>

    suspend fun syncCatalog(forceFull: Boolean = false): AppResult<SyncSummary>
}
