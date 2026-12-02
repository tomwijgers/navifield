package com.navifield.domain.repository

/**
 * Trigger invoked after saving server credentials to kick off initial catalog synchronization.
 */
fun interface PostAuthSyncTrigger {
    suspend fun triggerInitialSync()
}
