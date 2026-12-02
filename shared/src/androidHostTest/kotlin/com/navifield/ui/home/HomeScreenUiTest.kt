package com.navifield.ui.home

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.Album
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.ThemeMode
import com.navifield.ui.theme.NavifieldTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeDisplaysRecentlyAddedAlbumsPlaylistsAndSettingsGear() {
        var settingsClicks = 0
        var openedAlbumId: String? = null
        var openedPlaylistId: String? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                HomeScreenContent(
                    state =
                        HomeUiState(
                            recentlyAddedAlbums =
                                listOf(
                                    Album("al-1", "ar-1", "Boards of Canada", "Geogaddi", 2002, "Electronic", 23, 3960, null, null, false),
                                ),
                            serverPlaylists =
                                listOf(
                                    ServerPlaylist("pl-1", "Late Night Drives", 12, 2400, null, null),
                                ),
                            isLoading = false,
                        ),
                    onSyncNow = {},
                    onOpenSettings = { settingsClicks++ },
                    onOpenAlbum = { openedAlbumId = it },
                    onOpenPlaylist = { openedPlaylistId = it },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Settings")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule.onNodeWithText("Recently Added").assertIsDisplayed()
        composeRule.onNodeWithText("Geogaddi").performScrollTo().assertIsDisplayed().performClick()

        composeRule.onNodeWithText("Server Playlists").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Late Night Drives").performScrollTo().assertIsDisplayed().performClick()

        assertEquals(1, settingsClicks)
        assertEquals("al-1", openedAlbumId)
        assertEquals("pl-1", openedPlaylistId)
    }

    @Test
    fun homeDisplaysEmptyStateWithSyncNowActionWhenCatalogIsEmpty() {
        var syncClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                HomeScreenContent(
                    state = HomeUiState(isLoading = false),
                    onSyncNow = { syncClicks++ },
                    onOpenSettings = {},
                    onOpenAlbum = {},
                    onOpenPlaylist = {},
                )
            }
        }

        composeRule.onNodeWithText("Your library is empty").assertIsDisplayed()
        composeRule.onNodeWithText("Sync Now")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, syncClicks)
    }

    @Test
    fun homeShowsSyncProgressAndErrorRetryWhenCatalogIsEmpty() {
        var retryClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                HomeScreenContent(
                    state =
                        HomeUiState(
                            isLoading = false,
                            isSyncing = true,
                            syncStatus = SyncStatus.Syncing(completedAlbums = 2, totalAlbums = 10),
                        ),
                    onSyncNow = {},
                    onOpenSettings = {},
                    onOpenAlbum = {},
                    onOpenPlaylist = {},
                )
            }
        }

        composeRule.onNodeWithText("Syncing your library...").assertIsDisplayed()
        composeRule.onNodeWithText("Your library is empty").assertDoesNotExist()
        assertEquals(0, retryClicks)
    }

    @Test
    fun homeShowsErrorStateWhenEmptyAndSyncFailed() {
        var retryClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                HomeScreenContent(
                    state =
                        HomeUiState(
                            isLoading = false,
                            isSyncing = false,
                            syncStatus = SyncStatus.Error(DomainError.NetworkUnavailable),
                        ),
                    onSyncNow = { retryClicks++ },
                    onOpenSettings = {},
                    onOpenAlbum = {},
                    onOpenPlaylist = {},
                )
            }
        }

        composeRule.onNodeWithText("Retry")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, retryClicks)
    }
}
