package com.navifield.ui.components

import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.navifield.ui.theme.NavifieldTheme

private const val DISABLED_HEART_ALPHA = 0.45f

/**
 * Shared accessible favorite toggle enforcing >= 48.dp touch bounds and paired state labels (`BR-2.8-03`).
 */
@Composable
fun FavoriteHeartButton(
    isFavorite: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val alpha = if (onClick != null) 1f else DISABLED_HEART_ALPHA

    IconButton(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        modifier =
            modifier.sizeIn(
                minWidth = spacing.minTouchTarget,
                minHeight = spacing.minTouchTarget,
            ),
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
            tint =
                if (isFavorite) {
                    colors.accentPrimary.copy(alpha = alpha)
                } else {
                    colors.textSecondary.copy(alpha = alpha)
                },
        )
    }
}
