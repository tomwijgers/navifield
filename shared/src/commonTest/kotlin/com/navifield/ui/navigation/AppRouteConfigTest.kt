package com.navifield.ui.navigation

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppRouteConfigTest {
    @Test
    fun startDestinationRoutesUnconfiguredLaunchToOnboardingAndConfiguredToHome() {
        assertEquals(AppRoute.Onboarding(isEditMode = false), startDestinationFor(isServerConfigured = false))
        assertEquals(AppRoute.Home, startDestinationFor(isServerConfigured = true))
    }

    @Test
    fun serializableRoutesRoundTripThroughJson() {
        val editOnboarding = AppRoute.Onboarding(isEditMode = true)
        val encodedOnboarding = Json.encodeToString(editOnboarding)
        assertEquals(editOnboarding, Json.decodeFromString<AppRoute.Onboarding>(encodedOnboarding))

        val albumDetail = AppRoute.AlbumDetail(albumId = "album-42")
        val encodedAlbum = Json.encodeToString(albumDetail)
        assertEquals(albumDetail, Json.decodeFromString<AppRoute.AlbumDetail>(encodedAlbum))
    }

    @Test
    fun bottomBarVisibilityMatchesTopLevelAndDetailRoutesOnly() {
        assertTrue(AppRoute.Home.showsBottomBar)
        assertTrue(AppRoute.Search.showsBottomBar)
        assertTrue(AppRoute.Library.showsBottomBar)
        assertTrue(AppRoute.AlbumDetail("a1").showsBottomBar)
        assertTrue(AppRoute.ArtistDetail("ar1").showsBottomBar)
        assertTrue(AppRoute.PlaylistDetail("p1").showsBottomBar)

        assertFalse(AppRoute.Onboarding(isEditMode = false).showsBottomBar)
        assertFalse(AppRoute.Onboarding(isEditMode = true).showsBottomBar)
        assertFalse(AppRoute.Settings.showsBottomBar)
    }

    @Test
    fun topLevelTabsPreserveSpotifyInspiredOrder() {
        assertEquals(
            listOf(TopLevelDestination.HOME, TopLevelDestination.SEARCH, TopLevelDestination.LIBRARY),
            TopLevelDestination.entries,
        )
    }
}
