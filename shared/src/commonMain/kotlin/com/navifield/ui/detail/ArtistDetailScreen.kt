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
import com.navifield.ui.components.AlbumListRow
import com.navifield.ui.components.CoverArtImage
import com.navifield.ui.components.TrackOverflowMenu
import com.navifield.ui.theme.NavifieldTheme

/**
 * Stateful Artist detail route displaying artist metadata, synced albums, and synced songs.
 */
@Composable
fun ArtistDetailScreen(
    viewModel: ArtistDetailViewModel,
    onNavigateBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    activeTrackId: String? = null,
    activeTrackIndex: Int? = null,
    onPlayTracks: ((tracks: List<Track>, startIndex: Int, shuffle: Boolean) -> Unit)? = null,
    onToggleTrackFavorite: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val artistTracks = (state as? ArtistDetailUiState.Content)?.detail?.tracks.orEmpty()

    ArtistDetailScreenContent(
        state = state,
        activeTrackId = activeTrackId,
        activeTrackIndex = activeTrackIndex,
        onNavigateBack = onNavigateBack,
        onOpenAlbum = onOpenAlbum,
        onTrackClick = onPlayTracks?.let { play -> { index, _ -> if (artistTracks.isNotEmpty()) play(artistTracks, index, false) } },
        onToggleTrackFavorite = onToggleTrackFavorite,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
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
    activeTrackId: String? = null,
    activeTrackIndex: Int? = null,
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
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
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
                        detailTrackItems(
                            tracks = detail.tracks,
                            keyPrefix = "artist_track",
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
    }

    TrackOverflowMenu(
        track = overflowTrack,
        onDismiss = { overflowTrack = null },
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
    )
}
