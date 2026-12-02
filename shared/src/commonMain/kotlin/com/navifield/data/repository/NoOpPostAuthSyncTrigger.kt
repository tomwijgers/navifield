package com.navifield.data.repository

import com.navifield.domain.repository.PostAuthSyncTrigger

/**
 * Placeholder [PostAuthSyncTrigger] replaced by catalog sync in Feature 1.4.
 */
class NoOpPostAuthSyncTrigger : PostAuthSyncTrigger {
    override suspend fun triggerInitialSync() = Unit
}
