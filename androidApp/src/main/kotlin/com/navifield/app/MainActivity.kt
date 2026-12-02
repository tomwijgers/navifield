package com.navifield.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.navifield.ui.NavifieldApp

/**
 * Root Android activity hosting the Compose Multiplatform application shell.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NavifieldApp(isServerConfigured = false)
        }
    }
}
