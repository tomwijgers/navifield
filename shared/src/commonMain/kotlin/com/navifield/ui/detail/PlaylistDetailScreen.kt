package com.navifield.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.domain.model.Track
import com.navifield.ui.components.OriginPill
import com.navifield.ui.components.PlaylistCollageArt
import com.navifield.ui.components.TrackRow
import com.navifield.ui.components.formatDurationSec
import com.navifield.ui.theme.NavifieldTheme

/**
 * Stateful Playlist detail route displaying playlist artwork/collage, origin pill, and tracks.
 */
@Composable
fun PlaylistDetailScreen(
    viewModel: PlaylistDetailViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()

    PlaylistDetailScreenContent(
        state = state,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
    )
}

/**
 * Stateless Playlist detail UI obeying [NavifieldTheme] tokens, disabled Milestone 1 action slots,
 * and duplicate-safe track keys.
 */
@Composable
fun PlaylistDetailScreenContent(
    state: PlaylistDetailUiState,
    onNavigateBack: () -> Unit,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onDownloadOffline: (() -> Unit)? = null,
    onTrackClick: ((Track) -> Unit)? = null,
    onToggleTrackFavorite: ((Track) -> Unit)? = null,
    onTrackOverflowClick: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surfacePrimary,
        contentColor = colors.textPrimary,
    ) {
        when (state) {
            PlaylistDetailUiState.Loading -> {
                DetailLoadingState(onNavigateBack = onNavigateBack)
            }

            PlaylistDetailUiState.NotFound -> {
                DetailNotFoundState(
                    itemTypeLabel = "playlist",
                    onNavigateBack = onNavigateBack,
                )
            }

            is PlaylistDetailUiState.Content -> {
                val detail = state.detail

                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .testTag("playlist_detail_list"),
                    contentPadding = PaddingValues(bottom = spacing.spaceXL),
                ) {
                    item(key = "top_bar") {
                        DetailTopBar(onNavigateBack = onNavigateBack)
                    }

                    item(key = "hero") {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = spacing.spaceLG, vertical = spacing.spaceSM),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(spacing.spaceSM),
                        ) {
                            PlaylistCollageArt(
                                coverArtId = detail.coverArtId,
                                collageCoverArtIds = detail.collageCoverArtIds,
                                contentDescription = "${detail.name} playlist artwork",
                                sizeBucket = CoverArtSizeBucket.HERO,
                                modifier = Modifier.size(spacing.spaceXL * 8),
                            )
                            Text(
                                text = detail.name,
                                style = typography.displayHeader,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                            )
                            OriginPill(origin = detail.origin)
                            Text(
                                text =
                                    "${detail.tracks.size} tracks • ${formatDurationSec(detail.totalDurationSec)}",
                                style = typography.labelMono,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                            )
                            DetailActionRow(
                                onPlay = onPlay,
                                onShuffle = onShuffle,
                                onDownloadOffline = onDownloadOffline,
                            )
                        }
                    }

                    itemsIndexed(
                        items = detail.tracks,
                        key = { index, track -> "${index}_${track.id}" },
                    ) { index, track ->
                        TrackRow(
                            track = track,
                            trackNumberLabel = (index + 1).toString(),
                            isOffline = state.isOffline,
                            isLocallyAvailable = false,
                            onClick = onTrackClick?.let { callback -> { callback(track) } },
                            onToggleFavorite =
                                onToggleTrackFavorite?.let { callback -> { callback(track) } },
                            onOverflowClick =
                                onTrackOverflowClick?.let { callback -> { callback(track) } },
                        )
                    }
                }
            }
        }
    }
}
