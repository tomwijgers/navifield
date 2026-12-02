package com.navifield.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.navifield.ui.theme.NavifieldTheme

/**
 * Subtle determinate or indeterminate progress bar displayed below top chrome during catalog sync.
 */
@Composable
fun SyncProgressBar(
    isSyncing: Boolean,
    progress: Float? = null,
    modifier: Modifier = Modifier,
) {
    if (!isSyncing) return

    val colors = NavifieldTheme.colors
    val barModifier =
        modifier
            .fillMaxWidth()
            .height(NavifieldTheme.spacing.spaceXS)
            .semantics {
                contentDescription = "Syncing library"
            }

    if (progress != null && progress.isFinite()) {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = barModifier,
            color = colors.accentPrimary,
            trackColor = colors.surfaceElevated,
        )
    } else {
        LinearProgressIndicator(
            modifier = barModifier,
            color = colors.accentPrimary,
            trackColor = colors.surfaceElevated,
        )
    }
}
