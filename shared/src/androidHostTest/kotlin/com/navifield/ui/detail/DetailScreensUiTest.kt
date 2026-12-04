package com.navifield.ui.detail

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.Album
import com.navifield.domain.model.AlbumDetail
import com.navifield.domain.model.Artist
import com.navifield.domain.model.ArtistDetail
import com.navifield.domain.model.PlaylistDetail
import com.navifield.domain.model.PlaylistOrigin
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
class DetailScreensUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleAlbum() =
        Album("al-1", "ar-1", "Boards of Canada", "Geogaddi", 2002, "Electronic", 2, 420, "cov-1", null, false)

    private fun sampleTracks() =
        listOf(
            Track("tr-1", "al-1", "ar-1", "Music Is Math", "Boards of Canada", "Geogaddi", 321, 1, 1, "Electronic", 2002, 945, "flac", 10L, "cov-1", null, false),
            Track("tr-2", "al-1", "ar-1", "Magic Window", "Boards of Canada", "Geogaddi", 99, 1, 2, "Electronic", 2002, 945, "flac", 10L, "cov-2", null, false),
        )

    @Test
    fun albumDetailRendersMultiDiscHeadersArtistLinkAndDisabledMilestone1Slots() {
        var artistIdClicked: String? = null
        var backClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                AlbumDetailScreenContent(
                    state =
                        AlbumDetailUiState.Content(
                            detail = AlbumDetail(sampleAlbum(), sampleTracks(), 420),
                            isOffline = false,
                        ),
                    onNavigateBack = { backClicks++ },
                    onOpenArtist = { artistIdClicked = it },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Back")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, backClicks)

        composeRule.onNodeWithText("Geogaddi").assertIsDisplayed()
        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Boards of Canada"))
        composeRule.onNodeWithText("Boards of Canada")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals("ar-1", artistIdClicked)

        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Play"))
        composeRule.onNodeWithText("Play").assertHeightIsAtLeast(48.dp).assertIsNotEnabled()
        composeRule.onNodeWithText("Shuffle").assertHeightIsAtLeast(48.dp).assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Download offline")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertIsNotEnabled()

        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Disc 1"))
        composeRule.onNodeWithText("Disc 1").assertIsDisplayed()
        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Disc 2"))
        composeRule.onNodeWithText("Disc 2").assertIsDisplayed()
    }

    @Test
    fun artistDetailRendersAlbumsAndTracksAndNavigatesToAlbum() {
        var openedAlbumId: String? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                ArtistDetailScreenContent(
                    state =
                        ArtistDetailUiState.Content(
                            detail =
                                ArtistDetail(
                                    artist = Artist("ar-1", "Boards of Canada", 1, "cov-ar", true),
                                    albums = listOf(sampleAlbum()),
                                    tracks = sampleTracks(),
                                ),
                            isOffline = false,
                        ),
                    onNavigateBack = {},
                    onOpenAlbum = { openedAlbumId = it },
                )
            }
        }

        composeRule.onAllNodesWithText("Boards of Canada").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag("artist_detail_list").performScrollToNode(hasText("Geogaddi"))
        composeRule.onNodeWithText("Geogaddi").assertIsDisplayed().performClick()
        assertEquals("al-1", openedAlbumId)

        composeRule.onNodeWithTag("artist_detail_list").performScrollToNode(hasText("Music Is Math"))
        composeRule.onNodeWithText("Music Is Math").assertIsDisplayed()
    }

    @Test
    fun playlistDetailRendersServerOriginPillCollageTracksAndNotFoundBackState() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                PlaylistDetailScreenContent(
                    state =
                        PlaylistDetailUiState.Content(
                            detail =
                                PlaylistDetail(
                                    id = "pl-1",
                                    name = "Server Mix",
                                    coverArtId = null,
                                    collageCoverArtIds = listOf("c1", "c2", "c3", "c4"),
                                    origin = PlaylistOrigin.SERVER,
                                    tracks = sampleTracks(),
                                    totalDurationSec = 420,
                                ),
                            isOffline = false,
                        ),
                    onNavigateBack = {},
                )
            }
        }

        composeRule.onNodeWithText("Server Mix").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Server Mix playlist artwork").assertIsDisplayed()
        composeRule.onNodeWithTag("playlist_detail_list").performScrollToNode(hasText("Server"))
        composeRule.onNodeWithText("Server").assertIsDisplayed()
        composeRule.onNodeWithTag("playlist_detail_list").performScrollToNode(hasText("Music Is Math"))
        composeRule.onNodeWithText("Music Is Math").assertIsDisplayed()
    }

    @Test
    fun detailScreenNotFoundShowsConciseEmptyStateWithGoBackButton() {
        var backClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                PlaylistDetailScreenContent(
                    state = PlaylistDetailUiState.NotFound,
                    onNavigateBack = { backClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("Item no longer in library").assertIsDisplayed()
        composeRule.onNodeWithText("Go Back")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, backClicks)
    }

    @Test
    fun albumDetailWithOnlyDiscTwoShowsDisc2HeaderPerMaxDiscNumberRule() {
        val discTwoOnlyTracks =
            listOf(
                Track("tr-d2", "al-1", "ar-1", "Bonus Disc Track", "Boards of Canada", "Geogaddi", 210, 1, 2, "Electronic", 2002, 945, "flac", 10L, "cov-2", null, false),
            )

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                AlbumDetailScreenContent(
                    state =
                        AlbumDetailUiState.Content(
                            detail = AlbumDetail(sampleAlbum(), discTwoOnlyTracks, 210),
                            isOffline = false,
                        ),
                    onNavigateBack = {},
                    onOpenArtist = {},
                )
            }
        }

        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Disc 2"))
        composeRule.onNodeWithText("Disc 2").assertIsDisplayed()
    }

    @Test
    fun albumDetailSupportsPlayShuffleGlobalDiscIndicesAndActiveTrackHighlight() {
        var playClicks = 0
        var shuffleClicks = 0
        val clickedIndices = mutableListOf<Pair<Int, String>>()
        var accentColor: Color? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                accentColor = NavifieldTheme.colors.accentPrimary
                AlbumDetailScreenContent(
                    state =
                        AlbumDetailUiState.Content(
                            detail = AlbumDetail(sampleAlbum(), sampleTracks(), 420),
                            isOffline = false,
                        ),
                    activeTrackId = "tr-1",
                    onNavigateBack = {},
                    onOpenArtist = {},
                    onPlay = { playClicks++ },
                    onShuffle = { shuffleClicks++ },
                    onTrackClick = { index, track -> clickedIndices += index to track.id },
                )
            }
        }

        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Play"))
        composeRule.onNodeWithText("Play").assertIsEnabled().performClick()
        composeRule.onNodeWithText("Shuffle").assertIsEnabled().performClick()
        assertEquals(1, playClicks)
        assertEquals(1, shuffleClicks)

        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Music Is Math"))
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag("track_title_tr-1", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getTextLayoutResult ->
                getTextLayoutResult(layouts)
            }
        assertEquals(accentColor, layouts.single().layoutInput.style.color)

        composeRule.onNodeWithTag("track_row_tr-1").performClick()
        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Magic Window"))
        composeRule.onNodeWithTag("track_row_tr-2").performClick()
        assertEquals(listOf(0 to "tr-1", 1 to "tr-2"), clickedIndices)
    }

    @Test
    fun emptyTrackListsDisablePlayAndShuffleEvenWithCallbacks() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                AlbumDetailScreenContent(
                    state =
                        AlbumDetailUiState.Content(
                            detail = AlbumDetail(sampleAlbum(), emptyList(), 0),
                            isOffline = false,
                        ),
                    onNavigateBack = {},
                    onOpenArtist = {},
                    onPlay = {},
                    onShuffle = {},
                )
            }
        }

        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Play"))
        composeRule.onNodeWithText("Play").assertIsNotEnabled()
        composeRule.onNodeWithText("Shuffle").assertIsNotEnabled()
    }

    @Test
    fun playlistDetailPassesExactIndicesForDuplicateTrackIdsAndArtistPassesTrackIndex() {
        val duplicateTrack = sampleTracks().first()
        val playlistClicks = mutableListOf<Int>()
        val artistClicks = mutableListOf<Int>()

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                PlaylistDetailScreenContent(
                    state =
                        PlaylistDetailUiState.Content(
                            detail =
                                PlaylistDetail(
                                    id = "pl-dup",
                                    name = "Duplicates",
                                    coverArtId = null,
                                    collageCoverArtIds = emptyList(),
                                    origin = PlaylistOrigin.SERVER,
                                    tracks = listOf(duplicateTrack, duplicateTrack),
                                    totalDurationSec = 642,
                                ),
                            isOffline = false,
                        ),
                    activeTrackId = "tr-1",
                    onNavigateBack = {},
                    onPlay = {},
                    onShuffle = {},
                    onTrackClick = { index, _ -> playlistClicks += index },
                )
            }
        }

        composeRule.onNodeWithTag("playlist_detail_list").performScrollToIndex(2)
        composeRule.onAllNodesWithTag("track_row_tr-1")[0].performClick()
        composeRule.onNodeWithTag("playlist_detail_list").performScrollToIndex(3)
        composeRule.onAllNodesWithTag("track_row_tr-1").let { nodes ->
            nodes[nodes.fetchSemanticsNodes().lastIndex].performClick()
        }
        assertEquals(listOf(0, 1), playlistClicks)
    }

    @Test
    fun playlistDetailHighlightsOnlyActiveIndexWhenDuplicateTracksExist() {
        val duplicateTrack = sampleTracks().first()
        var firstRowTitleColor = Color.Unspecified
        var secondRowTitleColor = Color.Unspecified
        var expectedAccent = Color.Unspecified
        var expectedPrimary = Color.Unspecified

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                expectedAccent = NavifieldTheme.colors.accentPrimary
                expectedPrimary = NavifieldTheme.colors.textPrimary
                PlaylistDetailScreenContent(
                    state =
                        PlaylistDetailUiState.Content(
                            detail =
                                PlaylistDetail(
                                    id = "pl-dup",
                                    name = "Duplicates",
                                    coverArtId = null,
                                    collageCoverArtIds = emptyList(),
                                    origin = PlaylistOrigin.SERVER,
                                    tracks = listOf(duplicateTrack, duplicateTrack),
                                    totalDurationSec = 642,
                                ),
                            isOffline = false,
                        ),
                    activeTrackId = "tr-1",
                    activeTrackIndex = 1,
                    onNavigateBack = {},
                    onPlay = {},
                    onShuffle = {},
                    onTrackClick = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag("playlist_detail_list").performScrollToIndex(2)
        val firstLayout = mutableListOf<TextLayoutResult>()
        composeRule.onAllNodesWithTag("track_title_tr-1", useUnmergedTree = true)[0]
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                getLayout(firstLayout)
            }
        firstRowTitleColor = firstLayout.first().layoutInput.style.color

        composeRule.onNodeWithTag("playlist_detail_list").performScrollToIndex(3)
        val secondLayout = mutableListOf<TextLayoutResult>()
        composeRule.onAllNodesWithTag("track_title_tr-1", useUnmergedTree = true).let { nodes ->
            nodes[nodes.fetchSemanticsNodes().lastIndex]
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                    getLayout(secondLayout)
                }
        }
        secondRowTitleColor = secondLayout.first().layoutInput.style.color

        assertEquals(expectedPrimary, firstRowTitleColor)
        assertEquals(expectedAccent, secondRowTitleColor)
    }

    @Test
    fun artistDetailPassesTrackIndexOnClick() {
        val artistClicks = mutableListOf<Int>()

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                ArtistDetailScreenContent(
                    state =
                        ArtistDetailUiState.Content(
                            detail =
                                ArtistDetail(
                                    artist = Artist("ar-1", "Boards of Canada", 1, "cov-ar", true),
                                    albums = emptyList(),
                                    tracks = sampleTracks(),
                                ),
                            isOffline = false,
                        ),
                    activeTrackId = "tr-2",
                    onNavigateBack = {},
                    onOpenAlbum = {},
                    onTrackClick = { index, _ -> artistClicks += index },
                )
            }
        }

        composeRule.onNodeWithTag("artist_detail_list").performScrollToNode(hasText("Magic Window"))
        composeRule.onNodeWithTag("track_row_tr-2").performClick()
        assertEquals(listOf(1), artistClicks)
    }

    @Test
    fun albumDetailOverflowMenuTriggersPlayNextAndAddToQueue() {
        var playNextId: String? = null
        var addToQueueId: String? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                AlbumDetailScreenContent(
                    state =
                        AlbumDetailUiState.Content(
                            detail = AlbumDetail(sampleAlbum(), sampleTracks(), 420),
                            isOffline = false,
                        ),
                    onNavigateBack = {},
                    onOpenArtist = {},
                    onPlayNext = { playNextId = it.id },
                    onAddToQueue = { addToQueueId = it.id },
                )
            }
        }

        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Music Is Math"))
        composeRule.onAllNodesWithTag("track_overflow_btn_tr-1", useUnmergedTree = true).onFirst()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Play Next").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("tr-1", playNextId)

        composeRule.onAllNodesWithTag("track_overflow_btn_tr-1", useUnmergedTree = true).onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add to Queue").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("tr-1", addToQueueId)
    }
}
