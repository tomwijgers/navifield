package com.navifield.data.sync

import com.navifield.data.network.mapper.StarredIds

/**
 * Extension hook invoked before catalog sync to flush pending offline favorite mutations
 * and merge still-unflushed local star/unstar overrides over incoming `getStarred2` state.
 */
interface PreSyncFavoritesHook {
    suspend fun flushBeforeSync()

    suspend fun applyPendingOverrides(serverStarred: StarredIds): StarredIds = serverStarred
}

class NoOpPreSyncFavoritesHook : PreSyncFavoritesHook {
    override suspend fun flushBeforeSync() = Unit
}
