package com.navifield.app

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.playback.PlaybackController
import com.navifield.playback.NotificationPermissionHelper
import com.navifield.ui.NavifieldRoot
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Root Android activity hosting the Compose Multiplatform application shell.
 */
class MainActivity : ComponentActivity() {
    private val playbackController: PlaybackController by inject()
    private lateinit var notificationPermissionHelper: NotificationPermissionHelper
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // Playback continues unaffected regardless of notification grant status.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        notificationPermissionHelper =
            NotificationPermissionHelper(
                initialPrompted = savedInstanceState?.getBoolean(KEY_NOTIFICATION_PROMPTED, false) == true,
            )
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                playbackController.events.collect { event ->
                    if (event is PlaybackEvent.TrackStarted) {
                        requestNotificationPermissionIfNeededOnPlaybackStart()
                    }
                }
            }
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            var isDarkTheme by remember { mutableStateOf(true) }
            DisposableEffect(isDarkTheme) {
                val barStyle =
                    if (isDarkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
                onDispose {}
            }
            NavifieldRoot(
                onDarkThemeChanged = { isDarkTheme = it },
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::notificationPermissionHelper.isInitialized) {
            outState.putBoolean(KEY_NOTIFICATION_PROMPTED, notificationPermissionHelper.hasPromptedThisSession)
        }
    }

    internal fun requestNotificationPermissionIfNeededOnPlaybackStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            notificationPermissionHelper.shouldRequestOnPlaybackStart(this)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private companion object {
        const val KEY_NOTIFICATION_PROMPTED = "notification_permission_prompted"
    }
}
