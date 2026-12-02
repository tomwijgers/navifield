package com.navifield.ui.navigation

import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import kotlinx.serialization.Serializable

/**
 * Type-safe navigation destinations for Navifield.
 */
@Serializable
sealed interface AppRoute {
    @Serializable
    data class Onboarding(val isEditMode: Boolean = false) : AppRoute

    @Serializable
    data object Home : AppRoute

    @Serializable
    data object Search : AppRoute

    @Serializable
    data object Library : AppRoute

    @Serializable
    data object Settings : AppRoute

    @Serializable
    data class AlbumDetail(val albumId: String) : AppRoute

    @Serializable
    data class ArtistDetail(val artistId: String) : AppRoute

    @Serializable
    data class PlaylistDetail(val playlistId: String) : AppRoute
}

/**
 * Top-level bottom navigation destinations in canonical order.
 */
enum class TopLevelDestination(
    val route: AppRoute,
    val label: String,
) {
    HOME(AppRoute.Home, "Home"),
    SEARCH(AppRoute.Search, "Search"),
    LIBRARY(AppRoute.Library, "Your Library"),
}

/**
 * Returns whether the given [AppRoute] should display the bottom bar and mini-player slot.
 */
val AppRoute.showsBottomBar: Boolean
    get() =
        when (this) {
            AppRoute.Home,
            AppRoute.Search,
            AppRoute.Library,
            is AppRoute.AlbumDetail,
            is AppRoute.ArtistDetail,
            is AppRoute.PlaylistDetail,
            -> true

            is AppRoute.Onboarding,
            AppRoute.Settings,
            -> false
        }

/**
 * Resolves the root start destination based on whether a Navidrome server is configured.
 */
fun startDestinationFor(isServerConfigured: Boolean): AppRoute =
    if (isServerConfigured) {
        AppRoute.Home
    } else {
        AppRoute.Onboarding(isEditMode = false)
    }

/**
 * Returns true only when the active [NavDestination] is a top-level or detail route.
 */
fun NavDestination?.showsNavifieldBottomBar(): Boolean {
    if (this == null) return false
    return hasRoute<AppRoute.Home>() ||
        hasRoute<AppRoute.Search>() ||
        hasRoute<AppRoute.Library>() ||
        hasRoute<AppRoute.AlbumDetail>() ||
        hasRoute<AppRoute.ArtistDetail>() ||
        hasRoute<AppRoute.PlaylistDetail>()
}

/**
 * Returns whether [destination] matches the given [TopLevelDestination].
 */
fun TopLevelDestination.matches(destination: NavDestination?): Boolean {
    if (destination == null) return false
    return when (this) {
        TopLevelDestination.HOME -> destination.hasRoute<AppRoute.Home>()
        TopLevelDestination.SEARCH -> destination.hasRoute<AppRoute.Search>()
        TopLevelDestination.LIBRARY -> destination.hasRoute<AppRoute.Library>()
    }
}
