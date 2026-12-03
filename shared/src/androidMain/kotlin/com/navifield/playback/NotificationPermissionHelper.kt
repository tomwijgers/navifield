package com.navifield.playback

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Tracks whether Android 13+ notification permission should be requested once without blocking playback.
 */
class NotificationPermissionHelper(
    private val sdkInt: Int = Build.VERSION.SDK_INT,
    initialPrompted: Boolean = false,
) {
    var hasPromptedThisSession: Boolean = initialPrompted
        private set

    fun shouldRequestOnPlaybackStart(context: Context): Boolean {
        if (sdkInt < Build.VERSION_CODES.TIRAMISU) return false
        if (hasPromptedThisSession) return false
        val granted =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        if (granted) return false
        hasPromptedThisSession = true
        return true
    }
}
