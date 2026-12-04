package com.navifield.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.Track
import com.navifield.ui.components.AlbumCard
import com.navifield.ui.components.EmptyState
import com.navifield.ui.components.ErrorState
import com.navifield.ui.components.LoadingState
import com.navifield.ui.components.PlaylistCard
import com.navifield.ui.components.QuickResumeTile
import com.navifield.ui.components.TrackCard
import com.navifield.ui.components.TrackOverflowMenu
import com.navifield.ui.theme.NavifieldTheme

/**
 * Stateful Home route displaying Quick-Resume grid, discovery carousels, and synced base shelves.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSettings: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    activeTrackId: String? = null,
    onPlayTrack: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    favoritesSlot: (@Composable () -> Unit)? = null,
    aiMixesSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    HomeScreenContent(
        state = state,
        onSyncNow = viewModel::onSyncNow,
        onOpenSettings = onOpenSettings,
        onOpenAlbum = onOpenAlbum,
        onOpenPlaylist = onOpenPlaylist,
        activeTrackId = activeTrackId,
        onPlayTrack = onPlayTrack,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        favoritesSlot = favoritesSlot,
        aiMixesSlot = aiMixesSlot,
        modifier = modifier,
    )
}

/**
 * Stateless Home UI layout obeying [NavifieldTheme] tokens and 48.dp+ interactive targets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreenContent(
    state: HomeUiState,
    onSyncNow: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    activeTrackId: String? = null,
    onPlayTrack: ((Track) -> Unit)? = null,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    favoritesSlot: (@Composable () -> Unit)? = null,
    aiMixesSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    var overflowTrack by remember { mutableStateOf<Track?>(null) }
    val overflowClickFor: (Track) -> (() -> Unit)? = { track ->
        if (onPlayNext != null || onAddToQueue != null) {
            { overflowTrack = track }
        } else {
            null
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surfacePrimary,
        contentColor = colors.textPrimary,
    ) {
        PullToRefreshBox(
            isRefreshing = state.isSyncing && !state.isEmpty,
            onRefresh = onSyncNow,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .testTag("home_scroll_column")
                        .verticalScroll(rememberScrollState())
                        .padding(spacing.spaceLG),
                verticalArrangement = Arrangement.spacedBy(spacing.spaceLG),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Listen Now",
                        style = typography.displayHeader,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.spaceXS),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onSyncNow,
                            enabled = !state.isSyncing,
                            modifier =
                                Modifier.sizeIn(
                                    minWidth = spacing.minTouchTarget,
                                    minHeight = spacing.minTouchTarget,
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Sync catalog",
                                tint = colors.textPrimary,
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier =
                                Modifier.sizeIn(
                                    minWidth = spacing.minTouchTarget,
                                    minHeight = spacing.minTouchTarget,
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Settings",
                                tint = colors.textPrimary,
                            )
                        }
                    }
                }

                when {
                    state.isLoading -> LoadingState()
                    state.isEmpty && state.isSyncing ->
                        LoadingState(message = "Syncing your library...")
                    state.isEmpty && state.syncStatus is SyncStatus.Error ->
                        ErrorState(
                            error = state.syncStatus.error,
                            onRetry = onSyncNow,
                        )
                    state.isEmpty ->
                        EmptyState(
                            title = "Your library is empty",
                            message = "Sync your Navidrome server to browse albums, artists, and playlists offline.",
                            actionLabel = "Sync Now",
                            onAction = onSyncNow,
                        )
                    else -> {
                        if (state.quickResumeItems.isNotEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(spacing.spaceSM),
                            ) {
                                state.quickResumeItems.take(6).chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
                                    ) {
                                        pair.forEach { item ->
                                            QuickResumeTile(
                                                item = item,
                                                onClick = {
                                                    when (item.type) {
                                                        QuickResumeType.ALBUM -> onOpenAlbum(item.id)
                                                        QuickResumeType.SERVER_PLAYLIST,
                                                        QuickResumeType.LOCAL_PLAYLIST,
                                                        -> onOpenPlaylist(item.id)
                                                    }
                                                },
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
                                        }
                                    }
                                }
                            }
                        }

                        if (state.recentlyAddedAlbums.isNotEmpty()) {
                            Text(
                                text = "Recently Added",
                                style = typography.titleSection,
                                color = colors.textPrimary,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(state.recentlyAddedAlbums, key = { it.id }) { album ->
                                    AlbumCard(
                                        album = album,
                                        onClick = { onOpenAlbum(album.id) },
                                    )
                                }
                            }
                        }

                        if (state.mostPlayedTracks.isNotEmpty()) {
                            Text(
                                text = "Most Played",
                                style = typography.titleSection,
                                color = colors.textPrimary,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(state.mostPlayedTracks, key = { "most_${it.id}" }) { track ->
                                    TrackCard(
                                        track = track,
                                        isActive = track.id == activeTrackId,
                                        isOffline = state.isOffline,
                                        isLocallyAvailable = false,
                                        onClick = onPlayTrack?.let { play -> { play(track) } },
                                        onOverflowClick = overflowClickFor(track),
                                    )
                                }
                            }
                        }

                        if (state.recentlyPlayedTracks.isNotEmpty()) {
                            Text(
                                text = "Recently Played",
                                style = typography.titleSection,
                                color = colors.textPrimary,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(state.recentlyPlayedTracks, key = { "recent_${it.id}" }) { track ->
                                    TrackCard(
                                        track = track,
                                        isActive = track.id == activeTrackId,
                                        isOffline = state.isOffline,
                                        isLocallyAvailable = false,
                                        onClick = onPlayTrack?.let { play -> { play(track) } },
                                        onOverflowClick = overflowClickFor(track),
                                    )
                                }
                            }
                        }

                        if (favoritesSlot != null) {
                            favoritesSlot.invoke()
                        } else if (state.favoriteAlbums.isNotEmpty() || state.favoriteTracks.isNotEmpty()) {
                            Text(
                                text = "Favorites",
                                style = typography.titleSection,
                                color = colors.textPrimary,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(state.favoriteAlbums, key = { "fav_album_${it.id}" }) { album ->
                                    AlbumCard(
                                        album = album,
                                        onClick = { onOpenAlbum(album.id) },
                                    )
                                }
                                items(state.favoriteTracks, key = { "fav_track_${it.id}" }) { track ->
                                    TrackCard(
                                        track = track,
                                        isActive = track.id == activeTrackId,
                                        isOffline = state.isOffline,
                                        isLocallyAvailable = false,
                                        onClick = onPlayTrack?.let { play -> { play(track) } },
                                        onOverflowClick = overflowClickFor(track),
                                    )
                                }
                            }
                        }

                        if (state.serverPlaylists.isNotEmpty()) {
                            Text(
                                text = "Server Playlists",
                                style = typography.titleSection,
                                color = colors.textPrimary,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(state.serverPlaylists, key = { it.id }) { playlist ->
                                    PlaylistCard(
                                        playlist = playlist,
                                        onClick = { onOpenPlaylist(playlist.id) },
                                    )
                                }
                            }
                        }

                        aiMixesSlot?.invoke()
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
