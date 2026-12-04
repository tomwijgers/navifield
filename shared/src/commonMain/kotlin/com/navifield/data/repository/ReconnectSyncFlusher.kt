package com.navifield.data.repository

import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.DisconnectCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * App-scoped coordinator observing [ConnectivityObserver.observeIsOnline] and draining all
 * registered [OfflineQueueFlusher] implementations on network transitions or initial online state.
 */
@OptIn(ExperimentalAtomicApi::class)
class ReconnectSyncFlusher(
    private val connectivityObserver: ConnectivityObserver,
    private val flushers: List<OfflineQueueFlusher>,
    private val observerScope: CoroutineScope,
) : DisconnectCleaner {
    override val priority: Int
        get() = DisconnectCleaner.PRIORITY_CANCEL_WORK

    private val started = AtomicBoolean(false)
    private val stateMutex = Mutex()
    private var wasOnline = false
    private var activeFlushJob: Job? = null

    fun start() {
        if (!started.compareAndSet(expectedValue = false, newValue = true)) return
        observerScope.launch(start = CoroutineStart.UNDISPATCHED) {
            connectivityObserver.observeIsOnline().collect { isOnline ->
                val previousJobToCancel: Job? =
                    stateMutex.withLock {
                        if (isOnline && !wasOnline) {
                            wasOnline = true
                            val previous = activeFlushJob
                            activeFlushJob =
                                observerScope.launch {
                                    flushers.forEach { flusher ->
                                        flusher.flushPending()
                                    }
                                }
                            previous
                        } else if (!isOnline) {
                            wasOnline = false
                            val previous = activeFlushJob
                            activeFlushJob = null
                            previous
                        } else {
                            null
                        }
                    }
                previousJobToCancel?.cancel()
            }
        }
    }

    override suspend fun clearLocalData() {
        while (true) {
            val jobToCancel =
                stateMutex.withLock {
                    wasOnline = false
                    val job = activeFlushJob
                    activeFlushJob = null
                    job
                }
            if (jobToCancel != null && jobToCancel != currentCoroutineContext()[Job]) {
                jobToCancel.cancelAndJoin()
            } else {
                break
            }
        }
    }
}
