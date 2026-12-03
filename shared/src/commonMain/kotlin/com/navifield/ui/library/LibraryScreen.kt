package com.navifield.ui.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.navifield.domain.model.LibraryFilter
import com.navifield.domain.model.LibraryItems
import com.navifield.domain.model.LibrarySort
import com.navifield.ui.components.AlbumListRow
import com.navifield.ui.components.ArtistRow
import com.navifield.ui.components.EmptyState
import com.navifield.ui.components.LoadingState
import com.navifield.ui.components.PlaylistListRow
import com.navifield.ui.components.TrackSearchRow
import com.navifield.ui.theme.NavifieldTheme

/**
 * Stateful Your Library route wired to [LibraryViewModel].
 */
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onSyncNow: (() -> Unit)? = viewModel::onSyncNow,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()

    LibraryScreenContent(
        state = state,
        onFilterSelected = viewModel::onFilterSelected,
        onSortSelected = viewModel::onSortSelected,
        onOfflineOnlyToggled = viewModel::onOfflineOnlyToggled,
        onOpenAlbum = onOpenAlbum,
        onOpenArtist = onOpenArtist,
        onOpenPlaylist = onOpenPlaylist,
        onSyncNow = onSyncNow,
        modifier = modifier,
    )
}

/**
 * Stateless Your Library layout displaying filter pills, sort toggle, offline switch, and Room-backed items.
 */
@Composable
fun LibraryScreenContent(
    state: LibraryUiState,
    onFilterSelected: (LibraryFilter) -> Unit,
    onSortSelected: (LibrarySort) -> Unit,
    onOfflineOnlyToggled: (Boolean) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onSyncNow: (() -> Unit)? = null,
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
                    .padding(spacing.spaceLG),
            verticalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        ) {
            Text(
                text = "Your Library",
                style = typography.displayHeader,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
            ) {
                LibraryFilter.entries.forEach { filter ->
                    val label =
                        when (filter) {
                            LibraryFilter.PLAYLISTS -> "Playlists"
                            LibraryFilter.ALBUMS -> "Albums"
                            LibraryFilter.ARTISTS -> "Artists"
                            LibraryFilter.DOWNLOADED -> "Downloaded"
                            LibraryFilter.FAVORITES -> "Favorites"
                        }
                    FilterChip(
                        selected = state.selectedFilter == filter,
                        onClick = { onFilterSelected(filter) },
                        label = { Text(label) },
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val nextSort =
                    if (state.selectedSort == LibrarySort.RECENTS) {
                        LibrarySort.ALPHABETICAL
                    } else {
                        LibrarySort.RECENTS
                    }
                val sortLabel =
                    if (state.selectedSort == LibrarySort.RECENTS) {
                        "Recents"
                    } else {
                        "Alphabetical"
                    }
                TextButton(
                    onClick = { onSortSelected(nextSort) },
                    modifier =
                        Modifier.sizeIn(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget,
                        ),
                ) {
                    Text(
                        text = sortLabel,
                        style = typography.bodySubtitle,
                        color = colors.textPrimary,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
                ) {
                    Text(
                        text = "Offline Only",
                        style = typography.bodySubtitle,
                        color = colors.textSecondary,
                    )
                    Switch(
                        checked = state.offlineOnly,
                        onCheckedChange = onOfflineOnlyToggled,
                        modifier =
                            Modifier
                                .testTag("library_offline_only_switch")
                                .sizeIn(
                                    minWidth = spacing.minTouchTarget,
                                    minHeight = spacing.minTouchTarget,
                                ),
                    )
                }
            }

            if (state.isLoading) {
                LoadingState()
            } else {
                LibraryItemsContent(
                    items = state.items,
                    offlineOnly = state.offlineOnly,
                    isSyncing = state.isSyncing,
                    onOpenAlbum = onOpenAlbum,
                    onOpenArtist = onOpenArtist,
                    onOpenPlaylist = onOpenPlaylist,
                    onSyncNow = onSyncNow,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun LibraryItemsContent(
    items: LibraryItems,
    offlineOnly: Boolean,
    isSyncing: Boolean,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onSyncNow: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val typography = NavifieldTheme.typography
    val spacing = NavifieldTheme.spacing

    val isEmptyOffline =
        items is LibraryItems.Downloaded && items.tracks.isEmpty() ||
            (
                offlineOnly &&
                    when (items) {
                        is LibraryItems.Playlists -> items.items.isEmpty()
                        is LibraryItems.Albums -> items.items.isEmpty()
                        is LibraryItems.Artists -> items.items.isEmpty()
                        is LibraryItems.Downloaded -> items.tracks.isEmpty()
                        is LibraryItems.Favorites -> items.albums.isEmpty() && items.tracks.isEmpty()
                    }
                )

    if (isEmptyOffline) {
        EmptyState(
            title = "No offline downloads yet",
            message = "Verified offline albums and tracks will appear here once downloaded.",
            modifier = modifier,
        )
        return
    }

    val isEmptyCollection =
        when (items) {
            is LibraryItems.Playlists -> items.items.isEmpty()
            is LibraryItems.Albums -> items.items.isEmpty()
            is LibraryItems.Artists -> items.items.isEmpty()
            is LibraryItems.Downloaded -> items.tracks.isEmpty()
            is LibraryItems.Favorites -> items.albums.isEmpty() && items.tracks.isEmpty()
        }

    if (isEmptyCollection) {
        if (isSyncing) {
            LoadingState(message = "Syncing your library...", modifier = modifier)
        } else {
            EmptyState(
                title = "Nothing in this view yet",
                message = "Sync your Navidrome catalog to populate your playlists, albums, artists, and favorites.",
                actionLabel = if (onSyncNow != null) "Sync Now" else null,
                onAction = onSyncNow,
                modifier = modifier,
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
    ) {
        when (items) {
            is LibraryItems.Playlists ->
                items(items.items, key = { it.id }) { playlist ->
                    PlaylistListRow(
                        playlist = playlist,
                        onClick = { onOpenPlaylist(playlist.id) },
                    )
                }
            is LibraryItems.Albums ->
                items(items.items, key = { it.id }) { album ->
                    AlbumListRow(
                        album = album,
                        onClick = { onOpenAlbum(album.id) },
                    )
                }
            is LibraryItems.Artists ->
                items(items.items, key = { it.id }) { artist ->
                    ArtistRow(
                        artist = artist,
                        onClick = { onOpenArtist(artist.id) },
                    )
                }
            is LibraryItems.Downloaded ->
                items(items.tracks, key = { it.id }) { track ->
                    TrackSearchRow(
                        track = track,
                        onClick = if (track.albumId.isNotBlank()) ({ onOpenAlbum(track.albumId) }) else null,
                    )
                }
            is LibraryItems.Favorites -> {
                if (items.albums.isNotEmpty()) {
                    item(key = "fav_albums_header") {
                        Text(
                            text = "Favorite Albums",
                            style = typography.titleSection,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(vertical = spacing.spaceSM),
                        )
                    }
                    items(items.albums, key = { "fav_al_${it.id}" }) { album ->
                        AlbumListRow(
                            album = album,
                            onClick = { onOpenAlbum(album.id) },
                        )
                    }
                }
                if (items.tracks.isNotEmpty()) {
                    item(key = "fav_tracks_header") {
                        Text(
                            text = "Favorite Tracks",
                            style = typography.titleSection,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(vertical = spacing.spaceSM),
                        )
                    }
                    items(items.tracks, key = { "fav_tr_${it.id}" }) { track ->
                        TrackSearchRow(
                            track = track,
                            onClick = if (track.albumId.isNotBlank()) ({ onOpenAlbum(track.albumId) }) else null,
                        )
                    }
                }
            }
        }
    }
}
