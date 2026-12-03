package com.navifield.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.navifield.domain.model.NetworkTransport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidConnectivityObserverTest {
    @Test
    fun observesWifiCellularVpnAndLossTransitionsAndSharesSingleNetworkCallback() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val cm = context.getSystemService(ConnectivityManager::class.java)!!
            val shadowCm = shadowOf(cm)

            // Start with Wi-Fi active
            val wifiNetwork = cm.activeNetwork!!
            val wifiCaps =
                ShadowNetworkCapabilities.newInstance().apply {
                    shadowOf(this).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }
            shadowCm.setNetworkCapabilities(wifiNetwork, wifiCaps)

            val observer = AndroidConnectivityObserver(context = context, scope = backgroundScope)
            assertEquals(NetworkTransport.WIFI, observer.currentTransport())
            assertTrue(observer.isCurrentlyOnline())

            observer.observeTransport().test {
                assertEquals(NetworkTransport.WIFI, awaitItem())

                // Second concurrent collector should reuse the single shared NetworkCallback
                val secondJob = backgroundScope.launch { observer.observeIsOnline().first() }
                testScheduler.runCurrent()
                assertEquals(1, shadowCm.networkCallbacks.size)
                val callback = shadowCm.networkCallbacks.first()

                // Transition to Cellular
                val cellNetwork = ShadowNetwork.newInstance(200)
                val cellCaps =
                    ShadowNetworkCapabilities.newInstance().apply {
                        shadowOf(this).addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                        shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    }
                callback.onCapabilitiesChanged(cellNetwork, cellCaps)
                assertEquals(NetworkTransport.CELLULAR, awaitItem())

                // Transition to Tailscale/VPN (TRANSPORT_VPN without WIFI/CELLULAR -> OTHER)
                val vpnNetwork = ShadowNetwork.newInstance(300)
                val vpnCaps =
                    ShadowNetworkCapabilities.newInstance().apply {
                        shadowOf(this).addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                        shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    }
                callback.onCapabilitiesChanged(vpnNetwork, vpnCaps)
                assertEquals(NetworkTransport.OTHER, awaitItem())

                // Losing an older inactive network must NOT drop current active VPN transport
                callback.onLost(wifiNetwork)
                expectNoEvents()

                // Losing the active network immediately emits NONE AND updates currentTransport()/isCurrentlyOnline()
                callback.onLost(vpnNetwork)
                assertEquals(NetworkTransport.NONE, awaitItem())
                assertEquals(NetworkTransport.NONE, observer.currentTransport())
                assertFalse(observer.isCurrentlyOnline())
                assertFalse(observer.observeIsOnline().first())

                // onAvailable without capabilities yet must NOT flicker a spurious emission before onCapabilitiesChanged
                val pendingNetwork = ShadowNetwork.newInstance(400)
                callback.onAvailable(pendingNetwork)
                expectNoEvents()
                val restoredCaps =
                    ShadowNetworkCapabilities.newInstance().apply {
                        shadowOf(this).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                        shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    }
                callback.onCapabilitiesChanged(pendingNetwork, restoredCaps)
                assertEquals(NetworkTransport.WIFI, awaitItem())

                secondJob.cancel()
                cancelAndIgnoreRemainingEvents()
            }
        }
}
