package com.navifield.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.navifield.ui.components.CoverArtImage
import com.navifield.ui.components.TrackOverflowMenu
import com.navifield.ui.components.formatDurationSec
import com.navifield.ui.theme.NavifieldTheme

/**
 * Stateful Album detail route displaying synced album metadata, artist link, and tracks grouped by disc.
 */
@Composable
fun AlbumDetailScreen(
    viewModel: AlbumDetailViewModel,
    onNavigateBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    activeTrackId: String? = null,
    activeTrackIndex: Int? = null,
    onPlayTracks: ((tracks: List<Track>, startIndex: Int, shuffle: Boolean) -> Unit)? = null,
    onToggleAlbumFavorite: ((String) -> Unit)? = null,
    onToggleTrackFavorite: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val orderedTracks =
        (state as? AlbumDetailUiState.Content)?.detail?.tracks?.let(::orderTracksByDisc).orEmpty()

    AlbumDetailScreenContent(
        state = state,
        activeTrackId = activeTrackId,
        activeTrackIndex = activeTrackIndex,
        onNavigateBack = onNavigateBack,
        onOpenArtist = onOpenArtist,
        onPlay = onPlayTracks?.let { play -> { if (orderedTracks.isNotEmpty()) play(orderedTracks, 0, false) } },
        onShuffle = onPlayTracks?.let { play -> { if (orderedTracks.isNotEmpty()) play(orderedTracks, 0, true) } },
        onToggleAlbumFavorite = onToggleAlbumFavorite,
        onTrackClick = onPlayTracks?.let { play -> { index, _ -> if (orderedTracks.isNotEmpty()) play(orderedTracks, index, false) } },
        onToggleTrackFavorite = onToggleTrackFavorite,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        modifier = modifier,
    )
}

private fun orderTracksByDisc(tracks: List<Track>): List<Track> {
    val showDiscHeaders = (tracks.maxOfOrNull { it.discNumber } ?: 1) > 1
    if (!showDiscHeaders) return tracks
    val tracksByDisc = tracks.groupBy { it.discNumber.coerceAtLeast(1) }
    return tracksByDisc.keys.sorted().flatMap { tracksByDisc[it].orEmpty() }
}

/**
 * Stateless Album detail UI obeying [NavifieldTheme] tokens, Play/Shuffle/track playback hooks, and 48.dp+ targets.
 */
@Composable
fun AlbumDetailScreenContent(
    state: AlbumDetailUiState,
    onNavigateBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    activeTrackId: String? = null,
    activeTrackIndex: Int? = null,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onDownloadOffline: (() -> Unit)? = null,
    onToggleAlbumFavorite: ((String) -> Unit)? = null,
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
            AlbumDetailUiState.Loading -> {
                DetailLoadingState(onNavigateBack = onNavigateBack)
            }

            AlbumDetailUiState.NotFound -> {
                DetailNotFoundState(
                    itemTypeLabel = "album",
                    onNavigateBack = onNavigateBack,
                )
            }

            is AlbumDetailUiState.Content -> {
                val detail = state.detail
                val album = detail.album
                val metadataSummary =
                    listOfNotNull(
                        album.year?.toString(),
                        album.genre?.takeIf { it.isNotBlank() },
                        "${detail.tracks.size} tracks",
                        formatDurationSec(detail.totalDurationSec),
                    ).joinToString(" • ")

                val tracksByDisc = detail.tracks.groupBy { it.discNumber.coerceAtLeast(1) }
                val discNumbers = tracksByDisc.keys.sorted()
                val showDiscHeaders = (detail.tracks.maxOfOrNull { it.discNumber } ?: 1) > 1

                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .testTag("album_detail_list"),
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
                            CoverArtImage(
                                coverArtId = album.coverArtId,
                                sizeBucket = CoverArtSizeBucket.HERO,
                                contentDescription = "${album.title} cover art",
                                modifier = Modifier.size(spacing.spaceXL * 8),
                            )
                            Text(
                                text = album.title,
                                style = typography.displayHeader,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TextButton(
                                onClick = { onOpenArtist(album.artistId) },
                                enabled = album.artistId.isNotBlank(),
                                modifier =
                                    Modifier.sizeIn(
                                        minWidth = spacing.minTouchTarget,
                                        minHeight = spacing.minTouchTarget,
                                    ),
                            ) {
                                Text(
                                    text = album.artistName,
                                    style = typography.titleSection,
                                    color = if (album.artistId.isNotBlank()) colors.accentPrimary else colors.textSecondary,
                                )
                            }
                            Text(
                                text = metadataSummary,
                                style = typography.labelMono,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                            )
                            DetailActionRow(
                                onPlay = onPlay?.takeIf { detail.tracks.isNotEmpty() },
                                onShuffle = onShuffle?.takeIf { detail.tracks.isNotEmpty() },
                                onDownloadOffline = onDownloadOffline,
                                isAlbumStarred = album.isStarred,
                                onToggleAlbumFavorite = onToggleAlbumFavorite?.let { toggle -> { toggle(album.id) } },
                            )
                        }
                    }

                    if (showDiscHeaders) {
                        var discOffset = 0
                        discNumbers.forEach { disc ->
                            val discTracks = tracksByDisc[disc].orEmpty()
                            item(key = "disc_header_$disc") {
                                DetailSectionHeader(title = "Disc $disc")
                            }
                            detailTrackItems(
                                tracks = discTracks,
                                keyPrefix = "disc_$disc",
                                useTrackNumberLabel = true,
                                isOffline = state.isOffline,
                                activeTrackId = activeTrackId,
                                activeTrackIndex = activeTrackIndex,
                                indexOffset = discOffset,
                                onTrackClick = onTrackClick,
                                onToggleTrackFavorite = onToggleTrackFavorite,
                                onTrackOverflowClick = effectiveOverflowClick,
                            )
                            discOffset += discTracks.size
                        }
                    } else {
                        detailTrackItems(
                            tracks = detail.tracks,
                            keyPrefix = "album_track",
                            useTrackNumberLabel = true,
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
    }

    TrackOverflowMenu(
        track = overflowTrack,
        onDismiss = { overflowTrack = null },
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
    )
}
