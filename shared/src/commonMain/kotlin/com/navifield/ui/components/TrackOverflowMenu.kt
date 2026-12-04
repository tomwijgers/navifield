package com.navifield.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.navifield.domain.model.Track
import com.navifield.ui.theme.NavifieldTheme
import com.navifield.ui.theme.titleTrackMaxLines
import kotlinx.coroutines.launch

private const val DISABLED_ACTION_ALPHA = 0.45f

/**
 * Reusable modal bottom sheet exposing queue and optional future overflow actions for a [Track].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOverflowMenu(
    track: Track?,
    onDismiss: () -> Unit,
    onPlayNext: ((Track) -> Unit)?,
    onAddToQueue: ((Track) -> Unit)?,
    onDownloadOffline: ((Track) -> Unit)? = null,
    onAddToLocalPlaylist: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (track == null) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    val dismissAnimated: (() -> Unit) -> Unit = { action ->
        coroutineScope
            .launch { sheetState.hide() }
            .invokeOnCompletion {
                if (!sheetState.isVisible) {
                    action()
                    onDismiss()
                }
            }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NavifieldTheme.colors.surfaceElevated,
        contentColor = NavifieldTheme.colors.textPrimary,
        dragHandle = null,
        modifier = modifier,
    ) {
        TrackOverflowMenuContent(
            track = track,
            onPlayNext = onPlayNext?.let { cb -> { item -> dismissAnimated { cb(item) } } },
            onAddToQueue = onAddToQueue?.let { cb -> { item -> dismissAnimated { cb(item) } } },
            onDismiss = {},
            onDownloadOffline = onDownloadOffline?.let { cb -> { dismissAnimated { cb(track) } } },
            onAddToLocalPlaylist = onAddToLocalPlaylist?.let { cb -> { dismissAnimated { cb(track) } } },
        )
    }
}

/**
 * Stateless body for [TrackOverflowMenu] used in both production sheets and UI tests.
 */
@Composable
fun TrackOverflowMenuContent(
    track: Track,
    onPlayNext: ((Track) -> Unit)?,
    onAddToQueue: ((Track) -> Unit)?,
    onDismiss: () -> Unit,
    onDownloadOffline: (() -> Unit)? = null,
    onAddToLocalPlaylist: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    Surface(
        modifier = modifier.fillMaxWidth().testTag("track_overflow_menu"),
        color = colors.surfaceElevated,
        contentColor = colors.textPrimary,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = spacing.spaceSM),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.spaceLG, vertical = spacing.spaceSM),
                verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
            ) {
                Text(
                    text = track.title,
                    style = typography.titleTrack,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${track.artistName} • ${track.albumTitle}",
                    style = typography.bodySubtitle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(color = colors.surfaceInteractive)
            TrackOverflowActionItem(
                label = "Play Next",
                icon = Icons.Filled.PlayArrow,
                enabled = onPlayNext != null,
                onClick = {
                    onPlayNext?.invoke(track)
                    onDismiss()
                },
            )
            TrackOverflowActionItem(
                label = "Add to Queue",
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                enabled = onAddToQueue != null,
                onClick = {
                    onAddToQueue?.invoke(track)
                    onDismiss()
                },
            )
            if (onDownloadOffline != null) {
                TrackOverflowActionItem(
                    label = "Download Offline",
                    icon = Icons.Filled.Download,
                    enabled = true,
                    onClick = {
                        onDownloadOffline()
                        onDismiss()
                    },
                )
            }
            if (onAddToLocalPlaylist != null) {
                TrackOverflowActionItem(
                    label = "Add to Local Playlist",
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    enabled = true,
                    onClick = {
                        onAddToLocalPlaylist()
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun TrackOverflowActionItem(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    val fontScale = LocalDensity.current.fontScale

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = spacing.minTouchTarget)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .alpha(if (enabled) 1f else DISABLED_ACTION_ALPHA)
                .padding(horizontal = spacing.spaceLG, vertical = spacing.spaceSM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accentPrimary,
        )
        Text(
            text = label,
            style = typography.titleTrack,
            color = colors.textPrimary,
            maxLines = titleTrackMaxLines(fontScale),
            overflow = TextOverflow.Ellipsis,
        )
    }
}
