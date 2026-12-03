package com.navifield.data.repository

import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.DisconnectCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * App-scoped coordinator observing [ConnectivityObserver.observeIsOnline] and draining all
 * registered [OfflineQueueFlusher] implementations on network transitions or initial online state.
 */
class ReconnectSyncFlusher(
    private val connectivityObserver: ConnectivityObserver,
    private val flushers: List<OfflineQueueFlusher>,
    private val observerScope: CoroutineScope,
) : DisconnectCleaner {
    override val priority: Int
        get() = DisconnectCleaner.PRIORITY_CANCEL_WORK

    private var started = false
    private var wasOnline = false
    private var activeFlushJob: Job? = null

    fun start() {
        if (started) return
        started = true
        observerScope.launch(start = CoroutineStart.UNDISPATCHED) {
            connectivityObserver.observeIsOnline().collect { isOnline ->
                if (isOnline && !wasOnline) {
                    wasOnline = true
                    activeFlushJob?.cancel()
                    activeFlushJob =
                        observerScope.launch {
                            flushers.forEach { flusher ->
                                flusher.flushPending()
                            }
                        }
                } else if (!isOnline) {
                    wasOnline = false
                    activeFlushJob?.cancel()
                    activeFlushJob = null
                }
            }
        }
    }

    override suspend fun clearLocalData() {
        wasOnline = false
        val job = activeFlushJob
        activeFlushJob = null
        job?.cancel()
        job?.join()
    }
}
