package com.navifield.data.sync

import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.PostAuthSyncTrigger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Triggers an asynchronous background catalog sync right after onboarding or credential updates.
 */
class CatalogPostAuthSyncTrigger(
    private val catalogSyncRepository: CatalogSyncRepository,
    dispatchers: AppDispatchers,
    backgroundScope: CoroutineScope? = null,
) : PostAuthSyncTrigger {
    private val scope = backgroundScope ?: CoroutineScope(SupervisorJob() + dispatchers.io)

    override suspend fun triggerInitialSync() {
        scope.launch {
            catalogSyncRepository.syncCatalog(forceFull = false)
        }
    }
}
