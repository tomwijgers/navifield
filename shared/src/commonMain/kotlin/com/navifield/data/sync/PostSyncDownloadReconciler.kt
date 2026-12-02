package com.navifield.data.sync

/**
 * Extension hook invoked after catalog sync to reconcile offline downloads with updated server tracks.
 */
fun interface PostSyncDownloadReconciler {
    suspend fun onTracksUpdated(updatedTrackIds: Set<String>)
}

class NoOpPostSyncDownloadReconciler : PostSyncDownloadReconciler {
    override suspend fun onTracksUpdated(updatedTrackIds: Set<String>) = Unit
}
