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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.domain.model.Track
import com.navifield.ui.components.CoverArtImage
import com.navifield.ui.components.TrackRow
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
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()

    AlbumDetailScreenContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onOpenArtist = onOpenArtist,
        modifier = modifier,
    )
}

/**
 * Stateless Album detail UI obeying [NavifieldTheme] tokens, disabled Milestone 1 action slots, and 48.dp+ targets.
 */
@Composable
fun AlbumDetailScreenContent(
    state: AlbumDetailUiState,
    onNavigateBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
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

                val tracksByDisc = detail.tracks.groupBy { it.discNumber }
                val discNumbers = tracksByDisc.keys.sorted()
                val showDiscHeaders = discNumbers.size > 1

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
                            )
                            TextButton(
                                onClick = { onOpenArtist(album.artistId) },
                                modifier =
                                    Modifier.sizeIn(
                                        minWidth = spacing.minTouchTarget,
                                        minHeight = spacing.minTouchTarget,
                                    ),
                            ) {
                                Text(
                                    text = album.artistName,
                                    style = typography.titleSection,
                                    color = colors.accentPrimary,
                                )
                            }
                            Text(
                                text = metadataSummary,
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

                    if (showDiscHeaders) {
                        discNumbers.forEach { disc ->
                            item(key = "disc_header_$disc") {
                                DetailSectionHeader(title = "Disc $disc")
                            }
                            val discTracks = tracksByDisc[disc].orEmpty()
                            itemsIndexed(
                                items = discTracks,
                                key = { index, track -> "disc_${disc}_${index}_${track.id}" },
                            ) { index, track ->
                                TrackRow(
                                    track = track,
                                    trackNumberLabel =
                                        (track.trackNumber.takeIf { it > 0 } ?: (index + 1)).toString(),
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
                    } else {
                        itemsIndexed(
                            items = detail.tracks,
                            key = { index, track -> "${index}_${track.id}" },
                        ) { index, track ->
                            TrackRow(
                                track = track,
                                trackNumberLabel =
                                    (track.trackNumber.takeIf { it > 0 } ?: (index + 1)).toString(),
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
}
