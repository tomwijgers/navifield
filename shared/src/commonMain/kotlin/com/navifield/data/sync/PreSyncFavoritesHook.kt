package com.navifield.data.sync

/**
 * Extension hook invoked immediately before catalog sync to flush pending offline favorite mutations.
 */
fun interface PreSyncFavoritesHook {
    suspend fun flushBeforeSync()
}

class NoOpPreSyncFavoritesHook : PreSyncFavoritesHook {
    override suspend fun flushBeforeSync() = Unit
}
