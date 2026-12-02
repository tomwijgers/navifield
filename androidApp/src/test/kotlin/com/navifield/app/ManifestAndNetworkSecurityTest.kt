package com.navifield.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.security.NetworkSecurityPolicy
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = NavifieldApplication::class)
class ManifestAndNetworkSecurityTest {
    @Test
    fun manifestDeclaresRequiredPermissionsAndSdkBaselines() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packageInfo =
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS,
            )
        val requestedPermissions = packageInfo.requestedPermissions?.toSet().orEmpty()

        val expectedPermissions =
            listOf(
                Manifest.permission.INTERNET,
                Manifest.permission.ACCESS_NETWORK_STATE,
                Manifest.permission.FOREGROUND_SERVICE,
                Manifest.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        expectedPermissions.forEach { permission ->
            assertTrue("Missing manifest permission: $permission", requestedPermissions.contains(permission))
        }

        val appInfo = context.applicationInfo
        assertTrue("Expected minSdk >= 28, was ${appInfo.minSdkVersion}", appInfo.minSdkVersion >= 28)
        assertEquals(35, appInfo.targetSdkVersion)
    }

    @Test
    fun networkSecurityConfigPermitsCleartextHttpForLanAndTailscaleServers() {
        val policy = NetworkSecurityPolicy.getInstance()
        assertTrue(policy.isCleartextTrafficPermitted)
        assertTrue(policy.isCleartextTrafficPermitted("192.168.1.50"))
    }
}
