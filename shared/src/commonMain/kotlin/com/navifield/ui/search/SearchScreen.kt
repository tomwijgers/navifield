package com.navifield.ui.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.navifield.domain.model.Track
import com.navifield.ui.components.AlbumListRow
import com.navifield.ui.components.ArtistRow
import com.navifield.ui.components.EmptyState
import com.navifield.ui.components.LoadingState
import com.navifield.ui.components.PlaylistListRow
import com.navifield.ui.components.TrackOverflowMenu
import com.navifield.ui.components.TrackSearchRow
import com.navifield.ui.theme.NavifieldTheme

/**
 * Stateful offline catalog Search route wired to [SearchViewModel].
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    activeTrackId: String? = null,
    isOffline: Boolean = false,
    onPlayTrack: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()

    SearchScreenContent(
        state = state,
        onQueryChanged = viewModel::onQueryChanged,
        onGenreSelected = viewModel::onGenreSelected,
        onClearFilters = viewModel::onClearFilters,
        onOpenAlbum = onOpenAlbum,
        onOpenArtist = onOpenArtist,
        onOpenPlaylist = onOpenPlaylist,
        activeTrackId = activeTrackId,
        isOffline = isOffline,
        onPlayTrack = onPlayTrack,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        modifier = modifier,
    )
}

/**
 * Stateless Search layout with pill query field, horizontal genre chips, and grouped local results.
 */
@Composable
fun SearchScreenContent(
    state: SearchUiState,
    onQueryChanged: (String) -> Unit,
    onGenreSelected: (String) -> Unit,
    onClearFilters: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    activeTrackId: String? = null,
    isOffline: Boolean = false,
    onPlayTrack: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    var overflowTrack by remember { mutableStateOf<Track?>(null) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surfacePrimary,
        contentColor = colors.textPrimary,
    ) {
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .testTag("search_results_list"),
            contentPadding = PaddingValues(spacing.spaceLG),
            verticalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        ) {
            item(key = "header") {
                Text(
                    text = "Search",
                    style = typography.displayHeader,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            item(key = "query_field") {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChanged,
                    singleLine = true,
                    shape = NavifieldTheme.shapes.pill,
                    placeholder = { Text("Search tracks, albums, artists...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search",
                            tint = colors.textSecondary,
                        )
                    },
                    trailingIcon =
                        if (state.hasActiveFilter) {
                            {
                                IconButton(
                                    onClick = onClearFilters,
                                    modifier =
                                        Modifier.sizeIn(
                                            minWidth = spacing.minTouchTarget,
                                            minHeight = spacing.minTouchTarget,
                                        ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Clear,
                                        contentDescription = "Clear search",
                                        tint = colors.textSecondary,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag("search_query_field"),
                )
            }

            if (state.genres.isNotEmpty()) {
                item(key = "genre_chips") {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
                    ) {
                        state.genres.forEach { genre ->
                            FilterChip(
                                selected = state.selectedGenre == genre,
                                onClick = { onGenreSelected(genre) },
                                label = { Text(genre) },
                                shape = NavifieldTheme.shapes.pill,
                                colors =
                                    FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.accentPrimary,
                                        selectedLabelColor = colors.surfacePrimary,
                                        containerColor = colors.surfaceInteractive,
                                        labelColor = colors.textPrimary,
                                    ),
                                modifier =
                                    Modifier.sizeIn(
                                        minWidth = spacing.minTouchTarget,
                                        minHeight = spacing.minTouchTarget,
                                    ),
                            )
                        }
                    }
                }
            }

            when {
                !state.hasActiveFilter ->
                    item(key = "empty_prompt") {
                        EmptyState(
                            title = "Search your library",
                            message = "Find tracks, albums, artists, or playlists offline—or pick a genre above.",
                        )
                    }
                state.isSearching && state.result.isEmpty ->
                    item(key = "searching_state") {
                        LoadingState(message = "Searching library...")
                    }
                state.result.isEmpty ->
                    item(key = "empty_results") {
                        EmptyState(
                            title = "No results",
                            message = "No matching tracks, albums, artists, or playlists were found locally.",
                            actionLabel = "Clear Filters",
                            onAction = onClearFilters,
                        )
                    }
                else -> {
                    if (state.result.tracks.isNotEmpty()) {
                        item(key = "tracks_header") {
                            Text(
                                text = "Tracks",
                                style = typography.titleSection,
                                color = colors.textPrimary,
                            )
                        }
                        items(state.result.tracks, key = { "tr_${it.id}" }) { track ->
                            val rowClick: (() -> Unit)? =
                                when {
                                    onPlayTrack != null -> ({ onPlayTrack(track) })
                                    track.albumId.isNotBlank() -> ({ onOpenAlbum(track.albumId) })
                                    else -> null
                                }
                            val overflowClick: (() -> Unit)? =
                                if (onPlayNext != null || onAddToQueue != null) {
                                    { overflowTrack = track }
                                } else {
                                    null
                                }
                            TrackSearchRow(
                                track = track,
                                onClick = rowClick,
                                isActive = track.id == activeTrackId,
                                isOffline = isOffline,
                                isLocallyAvailable = false,
                                onOverflowClick = overflowClick,
                            )
                        }
                    }

                    if (state.result.albums.isNotEmpty()) {
                        item(key = "albums_header") {
                            Text(
                                text = "Albums",
                                style = typography.titleSection,
                                color = colors.textPrimary,
                            )
                        }
                        items(state.result.albums, key = { "al_${it.id}" }) { album ->
                            AlbumListRow(
                                album = album,
                                onClick = { onOpenAlbum(album.id) },
                            )
                        }
                    }

                    if (state.result.artists.isNotEmpty()) {
                        item(key = "artists_header") {
                            Text(
                                text = "Artists",
                                style = typography.titleSection,
                                color = colors.textPrimary,
                            )
                        }
                        items(state.result.artists, key = { "ar_${it.id}" }) { artist ->
                            ArtistRow(
                                artist = artist,
                                onClick = { onOpenArtist(artist.id) },
                            )
                        }
                    }

                    if (state.result.playlists.isNotEmpty()) {
                        item(key = "playlists_header") {
                            Text(
                                text = "Playlists",
                                style = typography.titleSection,
                                color = colors.textPrimary,
                            )
                        }
                        items(state.result.playlists, key = { "pl_${it.id}" }) { playlist ->
                            PlaylistListRow(
                                playlist = playlist,
                                onClick = { onOpenPlaylist(playlist.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    TrackOverflowMenu(
        track = overflowTrack,
        onDismiss = { overflowTrack = null },
        onPlayNext = { onPlayNext?.invoke(it) },
        onAddToQueue = { onAddToQueue?.invoke(it) },
    )
}
