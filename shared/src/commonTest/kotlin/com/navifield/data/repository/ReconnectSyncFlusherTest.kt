package com.navifield.data.repository

import com.navifield.domain.model.AppResult
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.DisconnectCleaner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ReconnectSyncFlusherTest {
    @Test
    fun triggersFlushOnOnlineTransitionsAndCancelsInFlightWorkOnDisconnect() =
        runTest {
            val connectivity = FakeConnectivity(initialOnline = false)
            val gate = CompletableDeferred<Unit>()
            var flushCalls = 0
            var cancelledDuringFlush = false
            val flusher =
                OfflineQueueFlusher {
                    flushCalls++
                    if (flushCalls == 2) {
                        try {
                            gate.await()
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            cancelledDuringFlush = true
                            throw e
                        }
                    }
                    AppResult.Success(1)
                }

            val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val coordinator =
                ReconnectSyncFlusher(
                    connectivityObserver = connectivity,
                    flushers = listOf(flusher),
                    observerScope = scope,
                )
            assertEquals(DisconnectCleaner.PRIORITY_CANCEL_WORK, coordinator.priority)

            coordinator.start()
            coordinator.start() // Idempotent
            runCurrent()
            assertEquals(0, flushCalls)

            // Offline -> Online triggers flush #1
            connectivity.onlineFlow.value = true
            runCurrent()
            assertEquals(1, flushCalls)

            // Offline then Online triggers in-flight flush #2, cancelled on Disconnect
            connectivity.onlineFlow.value = false
            runCurrent()
            connectivity.onlineFlow.value = true
            runCurrent()
            assertEquals(2, flushCalls)

            coordinator.clearLocalData()
            runCurrent()
            assertTrue(cancelledDuringFlush)

            scope.cancel()
        }

    private class FakeConnectivity(initialOnline: Boolean) : ConnectivityObserver {
        val onlineFlow = MutableStateFlow(initialOnline)
        override fun observeIsOnline(): Flow<Boolean> = onlineFlow
        override suspend fun isCurrentlyOnline(): Boolean = onlineFlow.value
        override fun observeTransport(): Flow<NetworkTransport> = flowOf(NetworkTransport.WIFI)
        override suspend fun currentTransport(): NetworkTransport = NetworkTransport.WIFI
    }
}
