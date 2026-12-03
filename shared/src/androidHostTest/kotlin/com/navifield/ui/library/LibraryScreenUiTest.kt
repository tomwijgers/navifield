package com.navifield.ui.library

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.LibraryFilter
import com.navifield.domain.model.LibraryItems
import com.navifield.domain.model.LibrarySort
import com.navifield.domain.model.PlaylistOrigin
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.ThemeMode
import com.navifield.ui.theme.NavifieldTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun libraryDisplaysFilterChipsSortOfflineSwitchAndServerOriginPillOnPlaylists() {
        var selectedFilter: LibraryFilter? = null
        var selectedSort: LibrarySort? = null
        var offlineToggled: Boolean? = null
        var openedPlaylistId: String? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                LibraryScreenContent(
                    state =
                        LibraryUiState(
                            selectedFilter = LibraryFilter.PLAYLISTS,
                            selectedSort = LibrarySort.RECENTS,
                            offlineOnly = false,
                            items =
                                LibraryItems.Playlists(
                                    listOf(
                                        ServerPlaylist("pl-1", "Late Night Drives", 12, 2400, null, null, origin = PlaylistOrigin.SERVER),
                                    ),
                                ),
                            isLoading = false,
                        ),
                    onFilterSelected = { selectedFilter = it },
                    onSortSelected = { selectedSort = it },
                    onOfflineOnlyToggled = { offlineToggled = it },
                    onOpenAlbum = {},
                    onOpenArtist = {},
                    onOpenPlaylist = { openedPlaylistId = it },
                )
            }
        }

        composeRule.onNodeWithText("Albums")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(LibraryFilter.ALBUMS, selectedFilter)

        composeRule.onNodeWithText("Recents")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(LibrarySort.ALPHABETICAL, selectedSort)

        composeRule.onNodeWithTag("library_offline_only_switch")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(offlineToggled == true)

        composeRule.onNodeWithText("Server").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Late Night Drives").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("pl-1", openedPlaylistId)
    }

    @Test
    fun libraryShowsDownloadedEmptyStateWhenEmptyOrOfflineOnly() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                LibraryScreenContent(
                    state =
                        LibraryUiState(
                            selectedFilter = LibraryFilter.DOWNLOADED,
                            selectedSort = LibrarySort.RECENTS,
                            offlineOnly = false,
                            items = LibraryItems.Downloaded(emptyList()),
                            isLoading = false,
                        ),
                    onFilterSelected = {},
                    onSortSelected = {},
                    onOfflineOnlyToggled = {},
                    onOpenAlbum = {},
                    onOpenArtist = {},
                    onOpenPlaylist = {},
                )
            }
        }

        composeRule.onNodeWithText("No offline downloads yet").assertIsDisplayed()
    }

    @Test
    fun libraryEmptyNonOfflineStateShowsSyncNowActionWhenProvided() {
        var syncClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                LibraryScreenContent(
                    state =
                        LibraryUiState(
                            selectedFilter = LibraryFilter.ALBUMS,
                            selectedSort = LibrarySort.RECENTS,
                            offlineOnly = false,
                            items = LibraryItems.Albums(emptyList()),
                            isLoading = false,
                        ),
                    onFilterSelected = {},
                    onSortSelected = {},
                    onOfflineOnlyToggled = {},
                    onOpenAlbum = {},
                    onOpenArtist = {},
                    onOpenPlaylist = {},
                    onSyncNow = { syncClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("Sync Now")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, syncClicks)
    }
}
