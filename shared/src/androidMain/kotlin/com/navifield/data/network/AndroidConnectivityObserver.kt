package com.navifield.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.repository.ConnectivityObserver
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Android [ConnectivityObserver] inspecting active [ConnectivityManager] capabilities and transports.
 */
class AndroidConnectivityObserver(
    context: Context,
) : ConnectivityObserver {
    private val connectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    override fun observeIsOnline(): Flow<Boolean> =
        observeTransport()
            .map { it != NetworkTransport.NONE }
            .distinctUntilChanged()

    override suspend fun isCurrentlyOnline(): Boolean = currentTransport() != NetworkTransport.NONE

    override fun observeTransport(): Flow<NetworkTransport> =
        callbackFlow {
            trySend(readCurrentTransport())
            val cm = connectivityManager
            if (cm == null) {
                close()
                return@callbackFlow
            }
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        trySend(readCurrentTransport())
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        trySend(readCurrentTransport())
                    }

                    override fun onLost(network: Network) {
                        trySend(readCurrentTransport())
                    }

                    override fun onUnavailable() {
                        trySend(NetworkTransport.NONE)
                    }
                }
            val request =
                NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
            runCatching { cm.registerNetworkCallback(request, callback) }
            awaitClose {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }.distinctUntilChanged()

    override suspend fun currentTransport(): NetworkTransport = readCurrentTransport()

    private fun readCurrentTransport(): NetworkTransport {
        val cm = connectivityManager ?: return NetworkTransport.NONE
        val activeNetwork = runCatching { cm.activeNetwork }.getOrNull() ?: return NetworkTransport.NONE
        val caps = runCatching { cm.getNetworkCapabilities(activeNetwork) }.getOrNull() ?: return NetworkTransport.NONE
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
