package com.navifield.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.navifield.ui.components.AlbumListRow
import com.navifield.ui.components.CoverArtImage
import com.navifield.ui.components.TrackRow
import com.navifield.ui.theme.NavifieldTheme

/**
 * Stateful Artist detail route displaying artist metadata, synced albums, and synced songs.
 */
@Composable
fun ArtistDetailScreen(
    viewModel: ArtistDetailViewModel,
    onNavigateBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()

    ArtistDetailScreenContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onOpenAlbum = onOpenAlbum,
        modifier = modifier,
    )
}

/**
 * Stateless Artist detail UI obeying [NavifieldTheme] tokens and 48.dp+ interactive targets.
 */
@Composable
fun ArtistDetailScreenContent(
    state: ArtistDetailUiState,
    onNavigateBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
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
            ArtistDetailUiState.Loading -> {
                DetailLoadingState(onNavigateBack = onNavigateBack)
            }

            ArtistDetailUiState.NotFound -> {
                DetailNotFoundState(
                    itemTypeLabel = "artist",
                    onNavigateBack = onNavigateBack,
                )
            }

            is ArtistDetailUiState.Content -> {
                val detail = state.detail
                val artist = detail.artist

                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .testTag("artist_detail_list"),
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
                                coverArtId = artist.coverArtId,
                                sizeBucket = CoverArtSizeBucket.HERO,
                                contentDescription = "${artist.name} artwork",
                                shape = NavifieldTheme.shapes.pill,
                                modifier = Modifier.size(spacing.spaceXL * 7),
                            )
                            Text(
                                text = artist.name,
                                style = typography.displayHeader,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "${detail.albums.size} albums • ${detail.tracks.size} tracks",
                                style = typography.labelMono,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    if (detail.albums.isNotEmpty()) {
                        item(key = "albums_header") {
                            DetailSectionHeader(title = "Albums")
                        }
                        items(
                            items = detail.albums,
                            key = { album -> "album_${album.id}" },
                        ) { album ->
                            Box(modifier = Modifier.padding(horizontal = spacing.spaceLG)) {
                                AlbumListRow(
                                    album = album,
                                    onClick = { onOpenAlbum(album.id) },
                                )
                            }
                        }
                    }

                    if (detail.tracks.isNotEmpty()) {
                        item(key = "songs_header") {
                            DetailSectionHeader(title = "Songs")
                        }
                        itemsIndexed(
                            items = detail.tracks,
                            key = { index, track -> "track_${index}_${track.id}" },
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
}
