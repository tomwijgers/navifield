package com.navifield.ui.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.navifield.domain.model.Track
import com.navifield.ui.components.EmptyState
import com.navifield.ui.components.FavoriteHeartButton
import com.navifield.ui.components.LoadingState
import com.navifield.ui.components.TrackRow
import com.navifield.ui.theme.NavifieldTheme

/**
 * Shared top navigation bar for detail screens providing an accessible 48.dp+ Back button.
 */
@Composable
internal fun DetailTopBar(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.spaceSM, vertical = spacing.spaceXS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onNavigateBack,
            colors =
                IconButtonDefaults.iconButtonColors(
                    contentColor = colors.textPrimary,
                ),
            modifier =
                Modifier.sizeIn(
                    minWidth = spacing.minTouchTarget,
                    minHeight = spacing.minTouchTarget,
                ),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
            )
        }
    }
}

/**
 * Shared action slot bar rendered on Album and Playlist detail screens.
 * In Milestone 1, null callbacks render cleanly as disabled slots for future Playback & Offline milestones.
 */
@Composable
internal fun DetailActionRow(
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
    onDownloadOffline: (() -> Unit)?,
    isAlbumStarred: Boolean = false,
    onToggleAlbumFavorite: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(spacing.spaceSM),
    ) {
        Button(
            onClick = { onPlay?.invoke() },
            enabled = onPlay != null,
            shape = NavifieldTheme.shapes.pill,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = colors.accentPrimary,
                    contentColor = colors.surfacePrimary,
                    disabledContainerColor = colors.surfaceInteractive,
                    disabledContentColor = colors.textSecondary,
                ),
            modifier =
                Modifier
                    .align(Alignment.CenterVertically)
                    .sizeIn(
                        minWidth = spacing.minTouchTarget,
                        minHeight = spacing.minTouchTarget,
                    ),
        ) {
            Text(text = "Play")
        }

        OutlinedButton(
            onClick = { onShuffle?.invoke() },
            enabled = onShuffle != null,
            shape = NavifieldTheme.shapes.pill,
            border =
                BorderStroke(
                    width = spacing.spaceXS / 4,
                    color = if (onShuffle != null) colors.accentPrimary else colors.surfaceInteractive,
                ),
            colors =
                ButtonDefaults.outlinedButtonColors(
                    contentColor = colors.textPrimary,
                    disabledContentColor = colors.textSecondary,
                ),
            modifier =
                Modifier
                    .align(Alignment.CenterVertically)
                    .sizeIn(
                        minWidth = spacing.minTouchTarget,
                        minHeight = spacing.minTouchTarget,
                    ),
        ) {
            Text(text = "Shuffle")
        }

        IconButton(
            onClick = { onDownloadOffline?.invoke() },
            enabled = onDownloadOffline != null,
            colors =
                IconButtonDefaults.iconButtonColors(
                    contentColor = colors.accentPrimary,
                    disabledContentColor = colors.textSecondary,
                ),
            modifier =
                Modifier
                    .align(Alignment.CenterVertically)
                    .sizeIn(
                        minWidth = spacing.minTouchTarget,
                        minHeight = spacing.minTouchTarget,
                    ),
        ) {
            Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = "Download offline",
            )
        }

        if (onToggleAlbumFavorite != null) {
            FavoriteHeartButton(
                isFavorite = isAlbumStarred,
                onClick = onToggleAlbumFavorite,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
    }
}

@Composable
internal fun DetailSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    Text(
        text = title,
        style = typography.titleSection,
        color = colors.textPrimary,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.spaceLG, vertical = spacing.spaceSM),
    )
}

@Composable
internal fun DetailLoadingState(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        DetailTopBar(onNavigateBack = onNavigateBack)
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            LoadingState()
        }
    }
}

@Composable
internal fun DetailNotFoundState(
    itemTypeLabel: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        DetailTopBar(onNavigateBack = onNavigateBack)
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            EmptyState(
                title = "Item no longer in library",
                message = "This $itemTypeLabel is not available in your synced library.",
                actionLabel = "Go Back",
                onAction = onNavigateBack,
            )
        }
    }
}

/**
 * Emits indexed [TrackRow] items with composite keys so duplicate track IDs (e.g. playlists) never collide.
 */
internal fun LazyListScope.detailTrackItems(
    tracks: List<Track>,
    keyPrefix: String,
    useTrackNumberLabel: Boolean,
    isOffline: Boolean,
    activeTrackId: String? = null,
    activeTrackIndex: Int? = null,
    indexOffset: Int = 0,
    onTrackClick: ((Int, Track) -> Unit)?,
    onToggleTrackFavorite: ((Track) -> Unit)?,
    onTrackOverflowClick: ((Track) -> Unit)?,
) {
    itemsIndexed(
        items = tracks,
        key = { index, track -> "${keyPrefix}_${index}_${track.id}" },
    ) { index, track ->
        val globalIndex = indexOffset + index
        val label =
            if (useTrackNumberLabel) {
                (track.trackNumber.takeIf { it > 0 } ?: (index + 1)).toString()
            } else {
                (globalIndex + 1).toString()
            }
        val isRowActive =
            if (activeTrackIndex != null) {
                globalIndex == activeTrackIndex && track.id == activeTrackId
            } else {
                track.id == activeTrackId
            }
        TrackRow(
            track = track,
            trackNumberLabel = label,
            isActive = isRowActive,
            isOffline = isOffline,
            isLocallyAvailable = false,
            onClick = onTrackClick?.let { callback -> { callback(globalIndex, track) } },
            onToggleFavorite = onToggleTrackFavorite?.let { callback -> { callback(track) } },
            onOverflowClick = onTrackOverflowClick?.let { callback -> { callback(track) } },
        )
    }
}
