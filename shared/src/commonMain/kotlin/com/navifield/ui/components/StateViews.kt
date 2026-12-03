package com.navifield.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.navifield.domain.model.DomainError
import com.navifield.ui.theme.NavifieldTheme

/**
 * Centered loading indicator with optional status message.
 */
@Composable
fun LoadingState(
    message: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(spacing.spaceXL)
                .semantics(mergeDescendants = true) {
                    if (message.isNullOrBlank()) {
                        contentDescription = "Loading"
                    }
                },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.spaceMD),
    ) {
        CircularProgressIndicator(color = colors.accentPrimary)
        if (!message.isNullOrBlank()) {
            Text(
                text = message,
                style = NavifieldTheme.typography.bodySubtitle,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Centered empty state with icon, explanation, and optional primary action button.
 */
@Composable
fun EmptyState(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing

    Column(
        modifier = modifier.fillMaxWidth().padding(spacing.spaceXL),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.spaceMD),
    ) {
        Icon(
            imageVector = Icons.Filled.LibraryMusic,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(spacing.spaceXL),
        )
        Text(
            text = title,
            style = NavifieldTheme.typography.titleSection,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = NavifieldTheme.typography.bodySubtitle,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Button(
                onClick = onAction,
                shape = NavifieldTheme.shapes.pill,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = colors.accentPrimary,
                        contentColor = colors.surfacePrimary,
                    ),
                modifier =
                    Modifier.sizeIn(
                        minWidth = spacing.minTouchTarget,
                        minHeight = spacing.minTouchTarget,
                    ),
            ) {
                Text(text = actionLabel)
            }
        }
    }
}

/**
 * Centered error state mapping [DomainError] to user-friendly copy with a 48.dp+ Retry button.
 */
@Composable
fun ErrorState(
    error: DomainError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing

    Column(
        modifier = modifier.fillMaxWidth().padding(spacing.spaceXL),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.spaceMD),
    ) {
        Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = "Error",
            tint = colors.statusError,
            modifier = Modifier.size(spacing.spaceXL),
        )
        Text(
            text = error.toUserMessage(),
            style = NavifieldTheme.typography.bodySubtitle,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onRetry,
            shape = NavifieldTheme.shapes.pill,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = colors.accentPrimary,
                    contentColor = colors.surfacePrimary,
                ),
            modifier =
                Modifier.sizeIn(
                    minWidth = spacing.minTouchTarget,
                    minHeight = spacing.minTouchTarget,
                ),
        ) {
            Text(text = "Retry")
        }
    }
}
