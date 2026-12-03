package com.navifield.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.navifield.domain.model.PlaylistOrigin
import com.navifield.ui.theme.NavifieldTheme

/**
 * Compact badge indicating whether a playlist is synced from [PlaylistOrigin.SERVER],
 * stored locally ([PlaylistOrigin.LOCAL]), or AI-generated ([PlaylistOrigin.LOCAL_AI]).
 */
@Composable
fun OriginPill(
    origin: PlaylistOrigin,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    val (label, containerColor, contentColor) =
        when (origin) {
            PlaylistOrigin.SERVER -> Triple("Server", colors.surfaceInteractive, colors.textSecondary)
            PlaylistOrigin.LOCAL -> Triple("Local", colors.surfaceElevated, colors.textPrimary)
            PlaylistOrigin.LOCAL_AI -> Triple("AI", colors.accentSecondary, colors.surfacePrimary)
        }

    Surface(
        modifier = modifier,
        shape = NavifieldTheme.shapes.pill,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = label,
            style = typography.labelMono,
            color = contentColor,
            maxLines = 1,
            modifier =
                Modifier.padding(
                    horizontal = spacing.spaceSM,
                    vertical = spacing.spaceXS,
                ),
        )
    }
}
