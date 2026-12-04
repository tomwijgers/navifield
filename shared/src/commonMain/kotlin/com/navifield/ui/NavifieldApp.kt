package com.navifield.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.navifield.domain.model.ThemeMode
import com.navifield.ui.components.EmptyState
import com.navifield.ui.components.NavifieldScaffoldChrome
import com.navifield.ui.navigation.NavifieldNavHost
import com.navifield.ui.navigation.navigateToTopLevel
import com.navifield.ui.navigation.showsNavifieldBottomBar
import com.navifield.ui.theme.NavifieldTheme

/**
 * Root Compose Multiplatform shell applying [NavifieldTheme] and hosting the 3-tab navigation graph.
 */
@Composable
fun NavifieldApp(
    isServerConfigured: Boolean,
    themeMode: ThemeMode = ThemeMode.DARK,
    isOffline: Boolean = false,
    syncProgress: Float? = null,
    isSyncing: Boolean = false,
    miniPlayerSlot: (@Composable () -> Unit)? = null,
    snackbarHost: @Composable () -> Unit = {},
    onboardingContent: @Composable (isEditMode: Boolean, onConnected: () -> Unit, onNavigateBack: (() -> Unit)?) -> Unit =
        { _, _, _ ->
            EmptyState(
                title = "Connect to Navidrome",
                message = "Configure your server connection to get started.",
            )
        },
    homeContent: @Composable (onOpenSettings: () -> Unit, onOpenAlbum: (String) -> Unit, onOpenPlaylist: (String) -> Unit) -> Unit =
        { onOpenSettings, _, _ ->
            EmptyState(
                title = "Home",
                message = "Your music shelves will appear here once synced.",
                actionLabel = "Settings",
                onAction = onOpenSettings,
            )
        },
    searchContent: @Composable (onOpenAlbum: (String) -> Unit, onOpenArtist: (String) -> Unit, onOpenPlaylist: (String) -> Unit) -> Unit =
        { _, _, _ ->
            EmptyState(
                title = "Search",
                message = "Search your synced local catalog.",
            )
        },
    libraryContent: @Composable (onOpenAlbum: (String) -> Unit, onOpenArtist: (String) -> Unit, onOpenPlaylist: (String) -> Unit) -> Unit =
        { _, _, _ ->
            EmptyState(
                title = "Your Library",
                message = "Browse synced albums, artists, and playlists.",
            )
        },
    settingsContent: @Composable (onNavigateBack: () -> Unit, onEditServer: () -> Unit, onDisconnected: () -> Unit) -> Unit =
        { onNavigateBack, _, _ ->
            EmptyState(
                title = "Settings",
                message = "Manage server connection and appearance.",
                actionLabel = "Back",
                onAction = onNavigateBack,
            )
        },
    albumDetailContent: @Composable (albumId: String, onNavigateBack: () -> Unit, onOpenArtist: (String) -> Unit) -> Unit =
        { _, onNavigateBack, _ ->
            EmptyState(
                title = "Album Detail",
                message = "Album tracks will appear here.",
                actionLabel = "Back",
                onAction = onNavigateBack,
            )
        },
    artistDetailContent: @Composable (artistId: String, onNavigateBack: () -> Unit, onOpenAlbum: (String) -> Unit) -> Unit =
        { _, onNavigateBack, _ ->
            EmptyState(
                title = "Artist Detail",
                message = "Artist albums and tracks will appear here.",
                actionLabel = "Back",
                onAction = onNavigateBack,
            )
        },
    playlistDetailContent: @Composable (playlistId: String, onNavigateBack: () -> Unit) -> Unit =
        { _, onNavigateBack ->
            EmptyState(
                title = "Playlist Detail",
                message = "Playlist tracks will appear here.",
                actionLabel = "Back",
                onAction = onNavigateBack,
            )
        },
) {
    NavifieldTheme(themeMode = themeMode) {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = backStackEntry?.destination
        val showBottomBar = currentDestination.showsNavifieldBottomBar()

        NavifieldScaffoldChrome(
            currentDestination = currentDestination,
            showBottomBar = showBottomBar,
            isOffline = isOffline,
            isSyncing = isSyncing,
            syncProgress = syncProgress,
            onSelectTab = { tab -> navController.navigateToTopLevel(tab) },
            miniPlayerSlot = miniPlayerSlot,
            snackbarHost = snackbarHost,
        ) {
            NavifieldNavHost(
                navController = navController,
                isServerConfigured = isServerConfigured,
                onboardingContent = onboardingContent,
                homeContent = homeContent,
                searchContent = searchContent,
                libraryContent = libraryContent,
                settingsContent = settingsContent,
                albumDetailContent = albumDetailContent,
                artistDetailContent = artistDetailContent,
                playlistDetailContent = playlistDetailContent,
            )
        }
    }
}
