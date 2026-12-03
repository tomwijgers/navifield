package com.navifield.playback

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationPermissionHelperTest {
    @Test
    fun promptsOnceOnAndroid13PlusWhenPermissionMissingAndRespectsRestoredState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = NotificationPermissionHelper(sdkInt = Build.VERSION_CODES.TIRAMISU)

        assertTrue(helper.shouldRequestOnPlaybackStart(context))
        assertTrue(helper.hasPromptedThisSession)
        assertFalse(helper.shouldRequestOnPlaybackStart(context))

        val restored = NotificationPermissionHelper(sdkInt = Build.VERSION_CODES.TIRAMISU, initialPrompted = true)
        assertFalse(restored.shouldRequestOnPlaybackStart(context))
    }

    @Test
    fun skipsPromptBelowAndroid13() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = NotificationPermissionHelper(sdkInt = Build.VERSION_CODES.S_V2)

        assertFalse(helper.shouldRequestOnPlaybackStart(context))
    }
}
