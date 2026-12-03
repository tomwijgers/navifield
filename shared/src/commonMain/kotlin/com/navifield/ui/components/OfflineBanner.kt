package com.navifield.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.navifield.ui.theme.NavifieldTheme

/**
 * Compact non-intrusive status strip rendered when the device has no network connectivity.
 */
@Composable
fun OfflineBanner(
    isOffline: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!isOffline) return

    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.surfaceElevated)
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = spacing.spaceLG, vertical = spacing.spaceSM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
    ) {
        Icon(
            imageVector = Icons.Filled.CloudOff,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(spacing.spaceLG),
        )
        Text(
            text = "Offline mode — showing synced local library",
            style = NavifieldTheme.typography.bodySubtitle,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
