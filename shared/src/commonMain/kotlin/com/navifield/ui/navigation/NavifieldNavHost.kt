package com.navifield.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute

/**
 * Hosts all Navifield screens inside a type-safe `navigation-compose` [NavHost].
 */
@Composable
fun NavifieldNavHost(
    navController: NavHostController,
    isServerConfigured: Boolean,
    onboardingContent: @Composable (isEditMode: Boolean, onConnected: () -> Unit, onNavigateBack: (() -> Unit)?) -> Unit,
    homeContent: @Composable (onOpenSettings: () -> Unit, onOpenAlbum: (String) -> Unit, onOpenPlaylist: (String) -> Unit) -> Unit,
    searchContent: @Composable (onOpenAlbum: (String) -> Unit, onOpenArtist: (String) -> Unit, onOpenPlaylist: (String) -> Unit) -> Unit,
    libraryContent: @Composable (onOpenAlbum: (String) -> Unit, onOpenArtist: (String) -> Unit, onOpenPlaylist: (String) -> Unit) -> Unit,
    settingsContent: @Composable (onNavigateBack: () -> Unit, onEditServer: () -> Unit, onDisconnected: () -> Unit) -> Unit,
    albumDetailContent: @Composable (albumId: String, onNavigateBack: () -> Unit, onOpenArtist: (String) -> Unit) -> Unit,
    artistDetailContent: @Composable (artistId: String, onNavigateBack: () -> Unit, onOpenAlbum: (String) -> Unit) -> Unit,
    playlistDetailContent: @Composable (playlistId: String, onNavigateBack: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val startDestination = remember { startDestinationFor(isServerConfigured) }
    var previousConfigured by remember { mutableStateOf(isServerConfigured) }

    LaunchedEffect(isServerConfigured) {
        val currentEntry = navController.currentBackStackEntry
        val currentDestination = currentEntry?.destination
        val isInitialOnboarding =
            currentDestination?.hasRoute<AppRoute.Onboarding>() == true &&
                runCatching { !currentEntry.toRoute<AppRoute.Onboarding>().isEditMode }.getOrDefault(false)
        if (previousConfigured && !isServerConfigured) {
            if (!isInitialOnboarding) {
                navController.navigate(AppRoute.Onboarding(isEditMode = false)) {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
        } else if (!previousConfigured && isServerConfigured) {
            if (currentDestination?.hasRoute<AppRoute.Home>() != true) {
                navController.navigate(AppRoute.Home) {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        previousConfigured = isServerConfigured
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
    ) {
        composable<AppRoute.Onboarding> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.Onboarding>()
            onboardingContent(
                route.isEditMode,
                {
                    navController.navigate(AppRoute.Home) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                if (route.isEditMode) {
                    { navController.popBackStack() }
                } else {
                    null
                },
            )
        }

        composable<AppRoute.Home> {
            homeContent(
                { navController.navigate(AppRoute.Settings) },
                { albumId -> navController.navigate(AppRoute.AlbumDetail(albumId)) },
                { playlistId -> navController.navigate(AppRoute.PlaylistDetail(playlistId)) },
            )
        }

        composable<AppRoute.Search> {
            searchContent(
                { albumId -> navController.navigate(AppRoute.AlbumDetail(albumId)) },
                { artistId -> navController.navigate(AppRoute.ArtistDetail(artistId)) },
                { playlistId -> navController.navigate(AppRoute.PlaylistDetail(playlistId)) },
            )
        }

        composable<AppRoute.Library> {
            libraryContent(
                { albumId -> navController.navigate(AppRoute.AlbumDetail(albumId)) },
                { artistId -> navController.navigate(AppRoute.ArtistDetail(artistId)) },
                { playlistId -> navController.navigate(AppRoute.PlaylistDetail(playlistId)) },
            )
        }

        composable<AppRoute.Settings> {
            settingsContent(
                { navController.popBackStack() },
                { navController.navigate(AppRoute.Onboarding(isEditMode = true)) },
                {
                    navController.navigate(AppRoute.Onboarding(isEditMode = false)) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<AppRoute.AlbumDetail> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.AlbumDetail>()
            albumDetailContent(
                route.albumId,
                { navController.popBackStack() },
                { artistId -> navController.navigate(AppRoute.ArtistDetail(artistId)) },
            )
        }

        composable<AppRoute.ArtistDetail> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.ArtistDetail>()
            artistDetailContent(
                route.artistId,
                { navController.popBackStack() },
                { albumId -> navController.navigate(AppRoute.AlbumDetail(albumId)) },
            )
        }

        composable<AppRoute.PlaylistDetail> { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.PlaylistDetail>()
            playlistDetailContent(
                route.playlistId,
                { navController.popBackStack() },
            )
        }
    }
}

/**
 * Navigates between the 3 top-level tabs while preserving tab state and avoiding duplicate stack entries.
 */
fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo<AppRoute.Home> {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
