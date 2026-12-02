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

    private val sharedTransportFlow: Flow<NetworkTransport> =
        callbackFlow {
            val cm = connectivityManager
            var activeNetwork: Network? = runCatching { cm?.activeNetwork }.getOrNull()
            trySend(readCurrentTransport())
            if (cm == null) {
                close()
                return@callbackFlow
            }

            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        activeNetwork = network
                        val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                        if (caps != null) {
                            trySend(transportFromCapabilities(caps))
                        } else {
                            trySend(readCurrentTransport())
                        }
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        activeNetwork = network
                        trySend(transportFromCapabilities(networkCapabilities))
                    }

                    override fun onLost(network: Network) {
                        if (activeNetwork == null || activeNetwork == network) {
                            activeNetwork = null
                            trySend(NetworkTransport.NONE)
                        }
                    }

                    override fun onUnavailable() {
                        activeNetwork = null
                        trySend(NetworkTransport.NONE)
                    }
                }
            runCatching { cm.registerDefaultNetworkCallback(callback) }
            awaitClose {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
            .distinctUntilChanged()
            .shareIn(
                scope = scope,
                started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
                replay = 1,
            )

    override fun observeIsOnline(): Flow<Boolean> =
        sharedTransportFlow
            .map { it != NetworkTransport.NONE }
            .distinctUntilChanged()

    override suspend fun isCurrentlyOnline(): Boolean = currentTransport() != NetworkTransport.NONE

    override fun observeTransport(): Flow<NetworkTransport> = sharedTransportFlow

    override suspend fun currentTransport(): NetworkTransport = readCurrentTransport()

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
