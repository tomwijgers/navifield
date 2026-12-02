package com.navifield.ui.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.navifield.ui.components.AlbumListRow
import com.navifield.ui.components.ArtistRow
import com.navifield.ui.components.EmptyState
import com.navifield.ui.components.PlaylistListRow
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
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(spacing.spaceLG),
            verticalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        ) {
            Text(
                text = "Search",
                style = typography.displayHeader,
                color = colors.textPrimary,
            )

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

            if (state.genres.isNotEmpty()) {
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

            when {
                !state.hasActiveFilter ->
                    EmptyState(
                        title = "Search your library",
                        message = "Find tracks, albums, artists, or playlists offline—or pick a genre above.",
                    )
                state.result.isEmpty ->
                    EmptyState(
                        title = "No results",
                        message = "No matching tracks, albums, artists, or playlists were found locally.",
                        actionLabel = "Clear Filters",
                        onAction = onClearFilters,
                    )
                else -> {
                    if (state.result.tracks.isNotEmpty()) {
                        Text(
                            text = "Tracks",
                            style = typography.titleSection,
                            color = colors.textPrimary,
                        )
                        state.result.tracks.forEach { track ->
                            TrackSearchRow(
                                track = track,
                                onClick = { onOpenAlbum(track.albumId) },
                            )
                        }
                    }

                    if (state.result.albums.isNotEmpty()) {
                        Text(
                            text = "Albums",
                            style = typography.titleSection,
                            color = colors.textPrimary,
                        )
                        state.result.albums.forEach { album ->
                            AlbumListRow(
                                album = album,
                                onClick = { onOpenAlbum(album.id) },
                            )
                        }
                    }

                    if (state.result.artists.isNotEmpty()) {
                        Text(
                            text = "Artists",
                            style = typography.titleSection,
                            color = colors.textPrimary,
                        )
                        state.result.artists.forEach { artist ->
                            ArtistRow(
                                artist = artist,
                                onClick = { onOpenArtist(artist.id) },
                            )
                        }
                    }

                    if (state.result.playlists.isNotEmpty()) {
                        Text(
                            text = "Playlists",
                            style = typography.titleSection,
                            color = colors.textPrimary,
                        )
                        state.result.playlists.forEach { playlist ->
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
}
