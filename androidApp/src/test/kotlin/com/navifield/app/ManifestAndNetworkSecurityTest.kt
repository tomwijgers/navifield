package com.navifield.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = NavifieldApplication::class)
class ManifestAndNetworkSecurityTest {
    @After
    fun tearDown() {
        stopKoin()
    }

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
        assertEquals(28, appInfo.minSdkVersion)
        assertEquals(35, appInfo.targetSdkVersion)
        assertEquals(R.style.Theme_Navifield, appInfo.theme)

        var manifestHasNetworkSecurityConfig = false
        context.assets.openXmlResourceParser("AndroidManifest.xml").use { parser ->
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name == "application") {
                    val resValue =
                        parser.getAttributeResourceValue(
                            "http://schemas.android.com/apk/res/android",
                            "networkSecurityConfig",
                            0,
                        )
                    manifestHasNetworkSecurityConfig = resValue == R.xml.network_security_config
                }
                eventType = parser.next()
            }
        }
        assertTrue("Expected android:networkSecurityConfig in AndroidManifest.xml", manifestHasNetworkSecurityConfig)
    }

    @Test
    fun networkSecurityConfigXmlPermitsCleartextHttpForLanAndTailscaleServers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var foundCleartextBaseConfig = false
        context.resources.getXml(R.xml.network_security_config).use { parser ->
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name == "base-config") {
                    val attr = parser.getAttributeValue(null, "cleartextTrafficPermitted")
                    foundCleartextBaseConfig = attr == "true"
                }
                eventType = parser.next()
            }
        }
        assertTrue("Expected <base-config cleartextTrafficPermitted=\"true\"> in network_security_config.xml", foundCleartextBaseConfig)
    }

    @Test
    fun manifestDeclaresMediaPlaybackForegroundServiceWithSessionIntentFilter() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val serviceComponent = ComponentName(context, "com.navifield.playback.NavifieldPlaybackService")
        val serviceInfo =
            context.packageManager.getServiceInfo(
                serviceComponent,
                PackageManager.GET_META_DATA,
            )

        assertTrue("Expected NavifieldPlaybackService to be exported", serviceInfo.exported)
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            serviceInfo.foregroundServiceType,
        )

        val resolved =
            context.packageManager.queryIntentServices(
                Intent("androidx.media3.session.MediaSessionService"),
                0,
            )
        assertTrue(
            "Expected MediaSessionService intent filter for NavifieldPlaybackService",
            resolved.any { it.serviceInfo.name == "com.navifield.playback.NavifieldPlaybackService" },
        )
    }
}
