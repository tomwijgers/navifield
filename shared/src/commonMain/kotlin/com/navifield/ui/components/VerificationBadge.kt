package com.navifield.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.navifield.ui.navigation.VerificationBadgeState
import com.navifield.ui.theme.NavifieldTheme

/**
 * Color-independent verification badge pairing iconography, theme color pair, and accessibility text.
 */
@Composable
fun VerificationBadge(
    state: VerificationBadgeState,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    if (state == VerificationBadgeState.NONE) return

    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val pair =
        when (state) {
            VerificationBadgeState.NONE -> return
            VerificationBadgeState.OFFLINE_VERIFIED -> colors.statusOfflineVerified
            VerificationBadgeState.LOOKAHEAD_CACHED -> colors.statusLookaheadCached
            VerificationBadgeState.DOWNLOADING -> colors.statusDownloading
            VerificationBadgeState.VERIFICATION_FAILED -> colors.statusVerificationFailed
        }
    val description =
        when (state) {
            VerificationBadgeState.NONE -> return
            VerificationBadgeState.OFFLINE_VERIFIED -> "Downloaded and verified"
            VerificationBadgeState.LOOKAHEAD_CACHED -> "Temporarily cached for lookahead"
            VerificationBadgeState.DOWNLOADING -> "Downloading and verifying"
            VerificationBadgeState.VERIFICATION_FAILED -> "Verification failed"
        }

    val badgeContent: @Composable (Modifier) -> Unit = { pillModifier ->
        Box(
            modifier =
                pillModifier
                    .background(color = pair.fill, shape = NavifieldTheme.shapes.pill)
                    .padding(spacing.spaceXS),
            contentAlignment = Alignment.Center,
        ) {
            when (state) {
                VerificationBadgeState.OFFLINE_VERIFIED ->
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = pair.foreground,
                        modifier = Modifier.size(spacing.spaceLG),
                    )
                VerificationBadgeState.LOOKAHEAD_CACHED ->
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = pair.foreground,
                        modifier = Modifier.size(spacing.spaceLG),
                    )
                VerificationBadgeState.DOWNLOADING ->
                    CircularProgressIndicator(
                        color = pair.foreground,
                        strokeWidth = spacing.spaceXS / 2,
                        modifier = Modifier.size(spacing.spaceLG),
                    )
                VerificationBadgeState.VERIFICATION_FAILED ->
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = pair.foreground,
                        modifier = Modifier.size(spacing.spaceLG),
                    )
                VerificationBadgeState.NONE -> Unit
            }
        }
    }

    if (onClick != null) {
        Box(
            modifier =
                modifier
                    .sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                    .clickable(role = Role.Button, onClick = onClick)
                    .semantics(mergeDescendants = true) {
                        contentDescription = description
                    },
            contentAlignment = Alignment.Center,
        ) {
            badgeContent(Modifier)
        }
    } else {
        badgeContent(
            modifier.semantics(mergeDescendants = true) {
                contentDescription = description
            },
        )
    }
}
