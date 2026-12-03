package com.navifield.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.domain.model.Track
import com.navifield.ui.components.OriginPill
import com.navifield.ui.components.PlaylistCollageArt
import com.navifield.ui.components.TrackOverflowMenu
import com.navifield.ui.components.formatDurationSec
import com.navifield.ui.theme.NavifieldTheme

/**
 * Stateful Playlist detail route displaying playlist artwork/collage, origin pill, and tracks.
 */
@Composable
fun PlaylistDetailScreen(
    viewModel: PlaylistDetailViewModel,
    onNavigateBack: () -> Unit,
    activeTrackId: String? = null,
    activeTrackIndex: Int? = null,
    onPlayTracks: ((tracks: List<Track>, startIndex: Int, shuffle: Boolean) -> Unit)? = null,
    onToggleTrackFavorite: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playlistTracks = (state as? PlaylistDetailUiState.Content)?.detail?.tracks.orEmpty()

    PlaylistDetailScreenContent(
        state = state,
        activeTrackId = activeTrackId,
        activeTrackIndex = activeTrackIndex,
        onNavigateBack = onNavigateBack,
        onPlay = onPlayTracks?.let { play -> { if (playlistTracks.isNotEmpty()) play(playlistTracks, 0, false) } },
        onShuffle = onPlayTracks?.let { play -> { if (playlistTracks.isNotEmpty()) play(playlistTracks, 0, true) } },
        onTrackClick = onPlayTracks?.let { play -> { index, _ -> if (playlistTracks.isNotEmpty()) play(playlistTracks, index, false) } },
        onToggleTrackFavorite = onToggleTrackFavorite,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        modifier = modifier,
    )
}

/**
 * Stateless Playlist detail UI obeying [NavifieldTheme] tokens, Play/Shuffle/track playback hooks,
 * and duplicate-safe track keys.
 */
@Composable
fun PlaylistDetailScreenContent(
    state: PlaylistDetailUiState,
    onNavigateBack: () -> Unit,
    activeTrackId: String? = null,
    activeTrackIndex: Int? = null,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onDownloadOffline: (() -> Unit)? = null,
    onTrackClick: ((Int, Track) -> Unit)? = null,
    onToggleTrackFavorite: ((Track) -> Unit)? = null,
    onTrackOverflowClick: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    var overflowTrack by remember { mutableStateOf<Track?>(null) }
    val effectiveOverflowClick: ((Track) -> Unit)? =
        when {
            onTrackOverflowClick != null -> onTrackOverflowClick
            onPlayNext != null || onAddToQueue != null -> { track -> overflowTrack = track }
            else -> null
        }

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
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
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
                                onPlay = onPlay?.takeIf { detail.tracks.isNotEmpty() },
                                onShuffle = onShuffle?.takeIf { detail.tracks.isNotEmpty() },
                                onDownloadOffline = onDownloadOffline,
                            )
                        }
                    }

                    detailTrackItems(
                        tracks = detail.tracks,
                        keyPrefix = "playlist_track",
                        useTrackNumberLabel = false,
                        isOffline = state.isOffline,
                        activeTrackId = activeTrackId,
                        activeTrackIndex = activeTrackIndex,
                        onTrackClick = onTrackClick,
                        onToggleTrackFavorite = onToggleTrackFavorite,
                        onTrackOverflowClick = effectiveOverflowClick,
                    )
                }
            }
        }
    }

    TrackOverflowMenu(
        track = overflowTrack,
        onDismiss = { overflowTrack = null },
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
    )
}
