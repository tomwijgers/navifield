package com.navifield.ui.search

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.Album
import com.navifield.domain.model.Artist
import com.navifield.domain.model.CatalogSearchResult
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.model.Track
import com.navifield.ui.theme.NavifieldTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun searchDisplaysGenreChipsInputAndMatchedCatalogSections() {
        var typedQuery = ""
        var selectedGenre: String? = null
        var openedAlbumId: String? = null
        var openedArtistId: String? = null
        var openedPlaylistId: String? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                SearchScreenContent(
                    state =
                        SearchUiState(
                            query = "Geo",
                            selectedGenre = "Electronic",
                            genres = listOf("Ambient", "Electronic"),
                            result =
                                CatalogSearchResult(
                                    tracks =
                                        listOf(
                                            Track("tr-1", "al-1", "ar-1", "Music Is Math", "Boards of Canada", "Geogaddi", 321, 2, 1, "Electronic", 2002, 945, "flac", 1024L, null, null, false),
                                        ),
                                    albums =
                                        listOf(
                                            Album("al-1", "ar-1", "Boards of Canada", "Geogaddi", 2002, "Electronic", 23, 3960, null, null, false),
                                        ),
                                    artists =
                                        listOf(
                                            Artist("ar-1", "Boards of Canada", 2, null, false),
                                        ),
                                    playlists =
                                        listOf(
                                            ServerPlaylist("pl-1", "Late Night Drives", 10, 1800, null, null),
                                        ),
                                ),
                        ),
                    onQueryChanged = { typedQuery = it },
                    onGenreSelected = { selectedGenre = it },
                    onClearFilters = {},
                    onOpenAlbum = { openedAlbumId = it },
                    onOpenArtist = { openedArtistId = it },
                    onOpenPlaylist = { openedPlaylistId = it },
                )
            }
        }

        composeRule.onNodeWithTag("search_query_field").performTextReplacement("Geoz")
        assertEquals("Geoz", typedQuery)

        composeRule.onNodeWithText("Electronic")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals("Electronic", selectedGenre)

        composeRule.onNodeWithTag("search_results_list").performScrollToNode(hasText("Music Is Math"))
        composeRule.onNodeWithText("Music Is Math").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("search_results_list").performScrollToNode(hasText("Geogaddi"))
        composeRule.onNodeWithText("Geogaddi").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("search_results_list").performScrollToNode(hasText("2 albums"))
        composeRule.onNodeWithText("2 albums").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("search_results_list").performScrollToNode(hasText("Late Night Drives"))
        composeRule.onNodeWithText("Late Night Drives").assertIsDisplayed().performClick()

        assertEquals("al-1", openedAlbumId)
        assertEquals("ar-1", openedArtistId)
        assertEquals("pl-1", openedPlaylistId)
    }

    @Test
    fun searchDisplaysEmptyStateWithClearFiltersOnZeroMatches() {
        var clearClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                SearchScreenContent(
                    state =
                        SearchUiState(
                            query = "nonexistent",
                            selectedGenre = null,
                            genres = listOf("Electronic"),
                            result = CatalogSearchResult(),
                        ),
                    onQueryChanged = {},
                    onGenreSelected = {},
                    onClearFilters = { clearClicks++ },
                    onOpenAlbum = {},
                    onOpenArtist = {},
                    onOpenPlaylist = {},
                )
            }
        }

        composeRule.onNodeWithText("No results").assertIsDisplayed()
        composeRule.onNodeWithText("Clear Filters")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, clearClicks)
    }

    @Test
    fun searchDoesNotFlashNoResultsWhileDebouncingOrNavigateOnBlankAlbumId() {
        var openedAlbumId: String? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                SearchScreenContent(
                    state =
                        SearchUiState(
                            query = "b",
                            isSearching = true,
                            result = CatalogSearchResult(),
                        ),
                    onQueryChanged = {},
                    onGenreSelected = {},
                    onClearFilters = {},
                    onOpenAlbum = { openedAlbumId = it },
                    onOpenArtist = {},
                    onOpenPlaylist = {},
                )
            }
        }

        composeRule.onNodeWithText("No results").assertDoesNotExist()
        assertEquals(null, openedAlbumId)
    }

    @Test
    fun blankAlbumIdTrackRowIsNotClickableAndDoesNotNavigate() {
        var openedAlbumId: String? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                SearchScreenContent(
                    state =
                        SearchUiState(
                            query = "Orphan",
                            result =
                                CatalogSearchResult(
                                    tracks =
                                        listOf(
                                            Track("tr-orphan", "", "ar-1", "Orphan Track", "Artist", "Single", 180, 1, 1, null, null, 320, "mp3", 10L, null, null, false),
                                        ),
                                ),
                        ),
                    onQueryChanged = {},
                    onGenreSelected = {},
                    onClearFilters = {},
                    onOpenAlbum = { openedAlbumId = it },
                    onOpenArtist = {},
                    onOpenPlaylist = {},
                )
            }
        }

        composeRule.onNodeWithTag("search_results_list").performScrollToNode(hasText("Orphan Track"))
        composeRule.onNodeWithText("Orphan Track")
            .assertIsDisplayed()
            .assertHasNoClickAction()
            .performClick()
        assertEquals(null, openedAlbumId)
    }

    @Test
    fun trackTapInvokesOnPlayTrackInsteadOfNavigatingToAlbumWhenProvided() {
        var playedTrackId: String? = null
        var openedAlbumId: String? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                SearchScreenContent(
                    state =
                        SearchUiState(
                            query = "Math",
                            result =
                                CatalogSearchResult(
                                    tracks =
                                        listOf(
                                            Track("tr-1", "al-1", "ar-1", "Music Is Math", "Boards of Canada", "Geogaddi", 321, 2, 1, "Electronic", 2002, 945, "flac", 1024L, null, null, false),
                                        ),
                                ),
                        ),
                    onQueryChanged = {},
                    onGenreSelected = {},
                    onClearFilters = {},
                    onOpenAlbum = { openedAlbumId = it },
                    onOpenArtist = {},
                    onOpenPlaylist = {},
                    onPlayTrack = { playedTrackId = it.id },
                )
            }
        }

        composeRule.onNodeWithTag("search_results_list").performScrollToNode(hasText("Music Is Math"))
        composeRule.onNodeWithText("Music Is Math").performClick()
        assertEquals("tr-1", playedTrackId)
        assertEquals(null, openedAlbumId)
    }

    @Test
    fun trackOverflowMenuInSearchTriggersPlayNextAndAddToQueue() {
        var playNextId: String? = null
        var addToQueueId: String? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                SearchScreenContent(
                    state =
                        SearchUiState(
                            query = "Math",
                            result =
                                CatalogSearchResult(
                                    tracks =
                                        listOf(
                                            Track("tr-1", "al-1", "ar-1", "Music Is Math", "Boards of Canada", "Geogaddi", 321, 2, 1, "Electronic", 2002, 945, "flac", 1024L, null, null, false),
                                        ),
                                ),
                        ),
                    onQueryChanged = {},
                    onGenreSelected = {},
                    onClearFilters = {},
                    onOpenAlbum = {},
                    onOpenArtist = {},
                    onOpenPlaylist = {},
                    onPlayNext = { playNextId = it.id },
                    onAddToQueue = { addToQueueId = it.id },
                )
            }
        }

        composeRule.onNodeWithTag("search_results_list").performScrollToNode(hasText("Music Is Math"))
        composeRule.onNodeWithTag("track_search_overflow_tr-1", useUnmergedTree = true)
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Play Next").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("tr-1", playNextId)

        composeRule.onNodeWithTag("track_search_overflow_tr-1", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add to Queue").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("tr-1", addToQueueId)
    }
}
