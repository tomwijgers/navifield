package com.navifield.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.domain.model.QueueItem
import com.navifield.domain.model.Track
import com.navifield.ui.components.CoverArtImage
import com.navifield.ui.components.formatDurationSec
import com.navifield.ui.theme.NavifieldTheme
import com.navifield.ui.theme.titleTrackMaxLines
import kotlinx.coroutines.launch

/**
 * Interactive Queue bottom sheet hosting pinned Now Playing and reorderable/removable Up Next items.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    state: QueueSheetUiState,
    onDismiss: () -> Unit,
    onMoveUpcomingItem: (fromUpcomingOffset: Int, toUpcomingOffset: Int) -> Unit,
    onRemoveItem: (queueEntryId: String) -> Unit,
    onSkipToUpcomingItem: (upcomingOffset: Int) -> Unit,
    onSaveQueueAsPlaylist: (() -> Unit)? = null,
    infinitePlayEnabled: Boolean? = null,
    onToggleInfinitePlay: ((Boolean) -> Unit)? = null,
    autoQueuedItems: List<QueueItem> = emptyList(),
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
        containerColor = NavifieldTheme.colors.surfaceElevated,
        contentColor = NavifieldTheme.colors.textPrimary,
        dragHandle = null,
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            QueueBottomSheetContent(
                state = state,
                onDismiss = animateDismiss,
                onMoveUpcomingItem = onMoveUpcomingItem,
                onRemoveItem = onRemoveItem,
                onSkipToUpcomingItem = onSkipToUpcomingItem,
                onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
                infinitePlayEnabled = infinitePlayEnabled,
                onToggleInfinitePlay = onToggleInfinitePlay,
                autoQueuedItems = autoQueuedItems,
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
 * Stateless Queue sheet body for deterministic UI composition and accessibility testing.
 */
@Composable
fun QueueBottomSheetContent(
    state: QueueSheetUiState,
    onMoveUpcomingItem: (fromUpcomingOffset: Int, toUpcomingOffset: Int) -> Unit,
    onRemoveItem: (queueEntryId: String) -> Unit,
    onSkipToUpcomingItem: (upcomingOffset: Int) -> Unit,
    onDismiss: (() -> Unit)? = null,
    onSaveQueueAsPlaylist: (() -> Unit)? = null,
    infinitePlayEnabled: Boolean? = null,
    onToggleInfinitePlay: ((Boolean) -> Unit)? = null,
    autoQueuedItems: List<QueueItem> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    var rowHeightPx by remember { mutableIntStateOf(0) }
    var draggedEntryId by remember { mutableStateOf<String?>(null) }
    var dragTranslationY by remember { mutableFloatStateOf(0f) }
    val currentUpcomingSize by rememberUpdatedState(state.upcomingItems.size)
    val currentMoveCallback by rememberUpdatedState(onMoveUpcomingItem)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surfaceElevated,
        contentColor = colors.textPrimary,
    ) {
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag("queue_sheet_list"),
            contentPadding = PaddingValues(vertical = spacing.spaceMD),
        ) {
            item(key = "queue_header") {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.spaceLG, vertical = spacing.spaceXS),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Queue",
                        style = typography.titleSection,
                        color = colors.textPrimary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.spaceXS),
                    ) {
                        if (onSaveQueueAsPlaylist != null) {
                            TextButton(
                                onClick = onSaveQueueAsPlaylist,
                                modifier =
                                    Modifier.sizeIn(
                                        minWidth = spacing.minTouchTarget,
                                        minHeight = spacing.minTouchTarget,
                                    ),
                            ) {
                                Text(
                                    text = "Save as playlist",
                                    color = colors.accentPrimary,
                                )
                            }
                        }
                        if (onDismiss != null) {
                            IconButton(
                                onClick = onDismiss,
                                modifier =
                                    Modifier.sizeIn(
                                        minWidth = spacing.minTouchTarget,
                                        minHeight = spacing.minTouchTarget,
                                    ),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close queue",
                                    tint = colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }

            if (infinitePlayEnabled != null && onToggleInfinitePlay != null) {
                item(key = "infinite_play_slot") {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = spacing.minTouchTarget)
                                .clickable { onToggleInfinitePlay(!infinitePlayEnabled) }
                                .padding(horizontal = spacing.spaceLG, vertical = spacing.spaceXS)
                                .testTag("queue_infinite_play_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Infinite Play",
                            style = typography.bodySubtitle,
                            color = colors.textPrimary,
                        )
                        Switch(
                            checked = infinitePlayEnabled,
                            onCheckedChange = null,
                            colors =
                                SwitchDefaults.colors(
                                    checkedThumbColor = colors.surfacePrimary,
                                    checkedTrackColor = colors.accentPrimary,
                                ),
                        )
                    }
                }
            }

            if (state.nowPlaying != null) {
                item(key = "now_playing_header") {
                    Text(
                        text = "Now Playing",
                        style = typography.labelMono,
                        color = colors.accentPrimary,
                        modifier =
                            Modifier.padding(
                                horizontal = spacing.spaceLG,
                                vertical = spacing.spaceSM,
                            ),
                    )
                }
                item(key = "now_playing_${state.nowPlaying.queueEntryId}") {
                    QueueTrackRow(
                        track = state.nowPlaying.track,
                        isNowPlaying = true,
                        modifier = Modifier.testTag("queue_now_playing_row"),
                    )
                }
                item(key = "now_playing_divider") {
                    HorizontalDivider(
                        color = colors.surfaceInteractive,
                        modifier = Modifier.padding(vertical = spacing.spaceSM),
                    )
                }
            }

            item(key = "up_next_header") {
                Text(
                    text = "Manual Up Next",
                    style = typography.labelMono,
                    color = colors.textSecondary,
                    modifier =
                        Modifier.padding(
                            horizontal = spacing.spaceLG,
                            vertical = spacing.spaceSM,
                        ),
                )
            }

            if (state.upcomingItems.isEmpty()) {
                item(key = "up_next_empty") {
                    Text(
                        text = "Up Next is empty",
                        style = typography.bodySubtitle,
                        color = colors.textSecondary,
                        modifier =
                            Modifier.padding(
                                horizontal = spacing.spaceLG,
                                vertical = spacing.spaceMD,
                            ),
                    )
                }
            } else {
                itemsIndexed(
                    items = state.upcomingItems,
                    key = { _, item -> item.queueEntryId },
                ) { offset, item ->
                    val currentOffset by rememberUpdatedState(offset)
                    val dismissState = rememberSwipeToDismissBoxState()

                    val actions =
                        buildList {
                            if (offset > 0) {
                                add(
                                    CustomAccessibilityAction(label = "Move up") {
                                        onMoveUpcomingItem(offset, offset - 1)
                                        true
                                    },
                                )
                            }
                            if (offset < state.upcomingItems.lastIndex) {
                                add(
                                    CustomAccessibilityAction(label = "Move down") {
                                        onMoveUpcomingItem(offset, offset + 1)
                                        true
                                    },
                                )
                            }
                        }

                    val isBeingDragged = draggedEntryId == item.queueEntryId
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = true,
                        onDismiss = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                onRemoveItem(item.queueEntryId)
                            }
                        },
                        backgroundContent = {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .background(colors.statusError)
                                        .padding(horizontal = spacing.spaceLG)
                                        .clearAndSetSemantics {},
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = null,
                                    tint = colors.surfacePrimary,
                                )
                            }
                        },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .zIndex(if (isBeingDragged) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (isBeingDragged) dragTranslationY else 0f
                                }
                                .onSizeChanged { size ->
                                    if (size.height > 0) {
                                        rowHeightPx = size.height
                                    }
                                },
                    ) {
                        QueueTrackRow(
                            track = item.track,
                            isNowPlaying = false,
                            onClick = { onSkipToUpcomingItem(currentOffset) },
                            modifier =
                                Modifier
                                    .testTag("queue_upcoming_row_${item.queueEntryId}")
                                    .semantics {
                                        customActions = actions
                                    },
                            trailingContent = {
                                Box(
                                    modifier =
                                        Modifier
                                            .sizeIn(
                                                minWidth = spacing.minTouchTarget,
                                                minHeight = spacing.minTouchTarget,
                                            )
                                            .testTag("queue_drag_handle_${item.queueEntryId}")
                                            .semantics {
                                                contentDescription = "Reorder track"
                                            }
                                            .pointerInput(item.queueEntryId) {
                                                var rawDragPx = 0f
                                                detectVerticalDragGestures(
                                                    onDragStart = {
                                                        rawDragPx = 0f
                                                        draggedEntryId = item.queueEntryId
                                                        dragTranslationY = 0f
                                                    },
                                                    onDragCancel = {
                                                        rawDragPx = 0f
                                                        draggedEntryId = null
                                                        dragTranslationY = 0f
                                                    },
                                                    onDragEnd = {
                                                        val threshold = rowHeightPx.takeIf { it > 0 }?.toFloat() ?: 96f
                                                        val maxIndex = (currentUpcomingSize - 1).coerceAtLeast(0)
                                                        val deltaSteps = kotlin.math.round(rawDragPx / threshold).toInt()
                                                        val targetOffset = (currentOffset + deltaSteps).coerceIn(0, maxIndex)
                                                        draggedEntryId = null
                                                        dragTranslationY = 0f
                                                        rawDragPx = 0f
                                                        if (targetOffset != currentOffset) {
                                                            currentMoveCallback(currentOffset, targetOffset)
                                                        }
                                                    },
                                                    onVerticalDrag = { change, dragAmount ->
                                                        change.consume()
                                                        rawDragPx += dragAmount
                                                        val threshold = rowHeightPx.takeIf { it > 0 }?.toFloat() ?: 96f
                                                        val minOffsetPx = -currentOffset * threshold
                                                        val maxOffsetPx = ((currentUpcomingSize - 1 - currentOffset).coerceAtLeast(0)) * threshold
                                                        dragTranslationY = rawDragPx.coerceIn(minOffsetPx, maxOffsetPx)
                                                    },
                                                )
                                            },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DragHandle,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                    )
                                }
                            },
                        )
                    }
                }
            }

            if (autoQueuedItems.isNotEmpty()) {
                item(key = "auto_queued_header") {
                    Text(
                        text = "Auto-Queued",
                        style = typography.labelMono,
                        color = colors.textSecondary,
                        modifier =
                            Modifier.padding(
                                horizontal = spacing.spaceLG,
                                vertical = spacing.spaceSM,
                            ),
                    )
                }
                itemsIndexed(
                    items = autoQueuedItems,
                    key = { _, item -> "auto_${item.queueEntryId}" },
                ) { _, item ->
                    QueueTrackRow(
                        track = item.track,
                        isNowPlaying = false,
                        modifier = Modifier.testTag("queue_auto_row_${item.queueEntryId}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueTrackRow(
    track: Track,
    isNowPlaying: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    val fontScale = LocalDensity.current.fontScale

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(if (isNowPlaying) colors.surfaceInteractive else colors.surfaceElevated)
                .sizeIn(minHeight = spacing.minTouchTarget)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = spacing.spaceLG, vertical = spacing.spaceSM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
    ) {
        CoverArtImage(
            coverArtId = track.coverArtId,
            sizeBucket = CoverArtSizeBucket.THUMB,
            contentDescription = "${track.albumTitle} cover art",
            modifier = Modifier.size(spacing.minTouchTarget),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = typography.titleTrack,
                color = if (isNowPlaying) colors.accentPrimary else colors.textPrimary,
                maxLines = titleTrackMaxLines(fontScale),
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
        Text(
            text = formatDurationSec(track.durationSec),
            style = typography.labelMono,
            color = colors.textSecondary,
            maxLines = 1,
        )
        trailingContent?.invoke()
    }
}
