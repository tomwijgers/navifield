package com.navifield.data.sync

import com.navifield.data.network.mapper.StarredIds

/**
 * Exposes a monotonic local favorites mutation sequence number so catalog sync can detect
 * concurrent star/unstar toggles while `getStarred2` is in flight.
 */
fun interface FavoritesMutationEpochProvider {
    fun currentMutationEpoch(): Long
}

/**
 * Extension hook invoked before catalog sync to flush pending offline favorite mutations
 * and merge still-unflushed local star/unstar overrides over incoming `getStarred2` state.
 */
interface PreSyncFavoritesHook {
    suspend fun flushBeforeSync()

    suspend fun applyPendingOverrides(serverStarred: StarredIds): StarredIds = serverStarred

    suspend fun currentMutationEpoch(): Long = 0L
}

class NoOpPreSyncFavoritesHook : PreSyncFavoritesHook {
    override suspend fun flushBeforeSync() = Unit
}
