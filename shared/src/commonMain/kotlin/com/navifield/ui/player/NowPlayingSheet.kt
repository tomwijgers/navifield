package com.navifield.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.RepeatMode
import com.navifield.ui.components.CoverArtImage
import com.navifield.ui.components.VerificationBadge
import com.navifield.ui.components.formatDurationMs
import com.navifield.ui.components.toUserMessage
import com.navifield.ui.theme.NavifieldTheme

private const val DISABLED_ALPHA = 0.45f

/**
 * Full-screen modal Now Playing sheet hosting hero artwork, tabular timestamps, transport controls,
 * active quality pill, and Queue / Download Offline slots.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onScrubStart: () -> Unit,
    onScrubChange: (Long) -> Unit,
    onScrubFinish: (Long) -> Unit,
    onScrubCancel: () -> Unit = {},
    onToggleFavorite: (() -> Unit)? = null,
    onOpenQueue: (() -> Unit)? = null,
    onDownloadOffline: (() -> Unit)? = null,
    snackbarHost: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    val animateDismiss: () -> Unit = {
        coroutineScope
            .launch { sheetState.hide() }
            .invokeOnCompletion {
                if (!sheetState.isVisible) {
                    onDismiss()
                }
            }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NavifieldTheme.colors.surfacePrimary,
        contentColor = NavifieldTheme.colors.textPrimary,
        dragHandle = null,
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            NowPlayingSheetContent(
                state = state,
                onDismiss = animateDismiss,
                onTogglePlayPause = onTogglePlayPause,
                onSkipPrevious = onSkipPrevious,
                onSkipNext = onSkipNext,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onScrubStart = onScrubStart,
                onScrubChange = onScrubChange,
                onScrubFinish = onScrubFinish,
                onScrubCancel = onScrubCancel,
                onToggleFavorite = onToggleFavorite,
                onOpenQueue = onOpenQueue,
                onDownloadOffline = onDownloadOffline,
            )
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(NavifieldTheme.spacing.spaceLG),
            ) {
                snackbarHost()
            }
        }
    }
}

/**
 * Stateless full-screen Now Playing layout for reuse and direct Compose UI testing.
 */
@Composable
fun NowPlayingSheetContent(
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onScrubStart: () -> Unit,
    onScrubChange: (Long) -> Unit,
    onScrubFinish: (Long) -> Unit,
    onScrubCancel: () -> Unit = {},
    onToggleFavorite: (() -> Unit)? = null,
    onOpenQueue: (() -> Unit)? = null,
    onDownloadOffline: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    val isPlaying = state.status is PlaybackStatus.Playing || state.status is PlaybackStatus.Buffering
    var pendingScrubMs by remember(track.id) { mutableStateOf<Long?>(null) }
    DisposableEffect(track.id) {
        onDispose {
            if (pendingScrubMs != null) {
                pendingScrubMs = null
                onScrubCancel()
            }
        }
    }
    val displayPositionMs = pendingScrubMs ?: state.positionMs
    val durationFloat = state.durationMs.coerceAtLeast(1L).toFloat()
    val positionFloat = displayPositionMs.coerceIn(0L, state.durationMs.coerceAtLeast(1L)).toFloat()
    val remainingMs = (state.durationMs - displayPositionMs).coerceAtLeast(0L)

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surfacePrimary,
        contentColor = colors.textPrimary,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.spaceLG, vertical = spacing.spaceMD),
            verticalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier =
                        Modifier.sizeIn(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Collapse now playing",
                        tint = colors.textPrimary,
                    )
                }
                Text(
                    text = "Now Playing",
                    style = typography.bodySubtitle,
                    color = colors.textSecondary,
                )
                Box(modifier = Modifier.size(spacing.minTouchTarget), contentAlignment = Alignment.Center) {
                    VerificationBadge(state = state.verificationBadgeState)
                }
            }

            if (state.status is PlaybackStatus.Buffering) {
                LinearProgressIndicator(
                    color = colors.accentPrimary,
                    trackColor = colors.surfaceElevated,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (state.status is PlaybackStatus.Error) {
                Text(
                    text = state.status.error.toUserMessage(),
                    style = typography.bodySubtitle,
                    color = colors.statusError,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceElevated, NavifieldTheme.shapes.coverArt)
                            .padding(spacing.spaceSM),
                )
            }

            CoverArtImage(
                coverArtId = track.coverArtId,
                sizeBucket = CoverArtSizeBucket.HERO,
                contentDescription = "${track.albumTitle} cover art",
                shape = NavifieldTheme.shapes.heroCoverArt,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.spaceSM)
                        .aspectRatio(1f),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
                ) {
                    Text(
                        text = track.title,
                        style = typography.displayHeader,
                        color = colors.textPrimary,
                        maxLines = 2,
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
                IconButton(
                    onClick = { onToggleFavorite?.invoke() },
                    enabled = onToggleFavorite != null,
                    modifier =
                        Modifier.sizeIn(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget,
                        ),
                ) {
                    val alpha = if (onToggleFavorite != null) 1f else DISABLED_ALPHA
                    Icon(
                        imageVector = if (state.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (state.isFavorite) "Remove from favorites" else "Add to favorites",
                        tint =
                            if (state.isFavorite) {
                                colors.accentPrimary.copy(alpha = alpha)
                            } else {
                                colors.textSecondary.copy(alpha = alpha)
                            },
                    )
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = positionFloat,
                    enabled = state.durationMs > 0L,
                    onValueChange = { raw ->
                        val targetMs = raw.toLong()
                        if (pendingScrubMs == null) {
                            onScrubStart()
                        }
                        pendingScrubMs = targetMs
                        onScrubChange(targetMs)
                    },
                    onValueChangeFinished = {
                        val commitMs = pendingScrubMs ?: state.positionMs
                        pendingScrubMs = null
                        onScrubFinish(commitMs)
                    },
                    valueRange = 0f..durationFloat,
                    colors =
                        SliderDefaults.colors(
                            thumbColor = colors.accentPrimary,
                            activeTrackColor = colors.accentPrimary,
                            inactiveTrackColor = colors.surfaceInteractive,
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag("now_playing_scrubber"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDurationMs(displayPositionMs),
                        style = typography.labelMono,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = "-${formatDurationMs(remainingMs)}",
                        style = typography.labelMono,
                        color = colors.textSecondary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onToggleShuffle,
                    modifier =
                        Modifier
                            .sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                            .semantics {
                                stateDescription = if (state.shuffleEnabled) "Shuffle on" else "Shuffle off"
                            },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "Toggle shuffle",
                        tint = if (state.shuffleEnabled) colors.accentPrimary else colors.textSecondary,
                    )
                }

                IconButton(
                    onClick = onSkipPrevious,
                    modifier =
                        Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = colors.textPrimary,
                    )
                }

                FloatingActionButton(
                    onClick = onTogglePlayPause,
                    shape = NavifieldTheme.shapes.pill,
                    containerColor = colors.accentPrimary,
                    contentColor = colors.surfacePrimary,
                    elevation = FloatingActionButtonDefaults.elevation(),
                    modifier =
                        Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                    )
                }

                IconButton(
                    onClick = onSkipNext,
                    modifier =
                        Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next track",
                        tint = colors.textPrimary,
                    )
                }

                val repeatIcon =
                    if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat
                val repeatDesc =
                    when (state.repeatMode) {
                        RepeatMode.OFF -> "Repeat off"
                        RepeatMode.ALL -> "Repeat all"
                        RepeatMode.ONE -> "Repeat one"
                    }
                IconButton(
                    onClick = onCycleRepeat,
                    modifier =
                        Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget),
                ) {
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = repeatDesc,
                        tint = if (state.repeatMode == RepeatMode.OFF) colors.textSecondary else colors.accentPrimary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (!state.qualityLabel.isNullOrBlank()) {
                    Text(
                        text = state.qualityLabel,
                        style = typography.labelMono,
                        color = colors.textPrimary,
                        modifier =
                            Modifier
                                .background(colors.surfaceInteractive, NavifieldTheme.shapes.pill)
                                .padding(horizontal = spacing.spaceMD, vertical = spacing.spaceXS),
                    )
                } else {
                    Spacer(modifier = Modifier.size(spacing.spaceXS))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM)) {
                    IconButton(
                        onClick = { onDownloadOffline?.invoke() },
                        enabled = onDownloadOffline != null,
                        modifier =
                            Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget),
                    ) {
                        val alpha = if (onDownloadOffline != null) 1f else DISABLED_ALPHA
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Download offline",
                            tint = colors.textPrimary.copy(alpha = alpha),
                        )
                    }
                    IconButton(
                        onClick = { onOpenQueue?.invoke() },
                        enabled = onOpenQueue != null,
                        modifier =
                            Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget),
                    ) {
                        val alpha = if (onOpenQueue != null) 1f else DISABLED_ALPHA
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = "Queue",
                            tint = colors.textPrimary.copy(alpha = alpha),
                        )
                    }
                }
            }
        }
    }
}
