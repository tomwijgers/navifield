package com.navifield.data.repository

import com.navifield.domain.model.AppResult

/**
 * Extensible queue flusher invoked automatically on network reconnect by [ReconnectSyncFlusher].
 */
fun interface OfflineQueueFlusher {
    suspend fun flushPending(): AppResult<Int>
}
