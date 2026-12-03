package com.navifield.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.repository.ConnectivityObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.util.concurrent.atomic.AtomicReference

/**
 * Android [ConnectivityObserver] inspecting active [ConnectivityManager] capabilities and transports
 * via a single shared default-network callback.
 */
class AndroidConnectivityObserver(
    context: Context,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : ConnectivityObserver {
    private val connectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private val activeNetworkRef = AtomicReference<Network?>(null)
    private val trackedTransportRef = AtomicReference<NetworkTransport?>(null)

    private val sharedTransportFlow: Flow<NetworkTransport> =
        callbackFlow {
            val cm = connectivityManager
            activeNetworkRef.set(runCatching { cm?.activeNetwork }.getOrNull())
            val initial = readCurrentTransport()
            trackedTransportRef.set(initial)
            trySend(initial)
            if (cm == null) {
                close()
                return@callbackFlow
            }

            fun emitTransport(transport: NetworkTransport) {
                trackedTransportRef.set(transport)
                trySend(transport)
            }

            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        activeNetworkRef.set(network)
                        val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                        if (caps != null) {
                            emitTransport(transportFromCapabilities(caps))
                        }
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        activeNetworkRef.set(network)
                        emitTransport(transportFromCapabilities(networkCapabilities))
                    }

                    override fun onLost(network: Network) {
                        val current = activeNetworkRef.get()
                        if (current == null || current == network) {
                            activeNetworkRef.compareAndSet(current, null)
                            emitTransport(NetworkTransport.NONE)
                        }
                    }

                    override fun onUnavailable() {
                        activeNetworkRef.set(null)
                        emitTransport(NetworkTransport.NONE)
                    }
                }
            val registered = runCatching { cm.registerDefaultNetworkCallback(callback) }.isSuccess
            if (!registered) {
                close()
                return@callbackFlow
            }
            awaitClose {
                runCatching { cm.unregisterNetworkCallback(callback) }
                activeNetworkRef.set(null)
                trackedTransportRef.set(null)
            }
        }
            .distinctUntilChanged()
            .shareIn(
                scope = scope,
                started =
                    SharingStarted.WhileSubscribed(
                        stopTimeoutMillis = 5_000L,
                        replayExpirationMillis = 0L,
                    ),
                replay = 1,
            )

    override fun observeIsOnline(): Flow<Boolean> =
        sharedTransportFlow
            .map { it != NetworkTransport.NONE }
            .distinctUntilChanged()

    override suspend fun isCurrentlyOnline(): Boolean = currentTransport() != NetworkTransport.NONE

    override fun observeTransport(): Flow<NetworkTransport> = sharedTransportFlow

    override suspend fun currentTransport(): NetworkTransport = trackedTransportRef.get() ?: readCurrentTransport()

    private fun readCurrentTransport(): NetworkTransport {
        val cm = connectivityManager ?: return NetworkTransport.NONE
        val activeNetwork = runCatching { cm.activeNetwork }.getOrNull() ?: return NetworkTransport.NONE
        val caps = runCatching { cm.getNetworkCapabilities(activeNetwork) }.getOrNull() ?: return NetworkTransport.NONE
        return transportFromCapabilities(caps)
    }

    private fun transportFromCapabilities(caps: NetworkCapabilities): NetworkTransport {
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return NetworkTransport.NONE
        }
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            else -> NetworkTransport.OTHER
        }
    }
}
