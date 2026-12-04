package com.navifield.ui.home

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.Album
import com.navifield.domain.model.QuickResumeItem
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.model.Track
import com.navifield.ui.theme.NavifieldTheme
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeDiscoveryShelvesUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun quickResumeGridAndDiscoveryCarouselsRenderAndDispatchClicks() {
        val quickResume =
            (1..6).map { i ->
                QuickResumeItem(
                    id = if (i % 2 == 0) "pl-$i" else "al-$i",
                    type = if (i % 2 == 0) QuickResumeType.SERVER_PLAYLIST else QuickResumeType.ALBUM,
                    title = "Quick $i",
                    coverArtId = "cov-$i",
                    lastPlayedAt = Instant.fromEpochMilliseconds(1_000L * (10 - i)),
                )
            }
        val mostPlayed = listOf(sampleTrack("tr-most", "Most Track"))
        val recentlyPlayed = listOf(sampleTrack("tr-recent", "Recent Track"))

        var openedAlbumId: String? = null
        var openedPlaylistId: String? = null
        var playedTrackId: String? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                HomeScreenContent(
                    state =
                        HomeUiState(
                            quickResumeItems = quickResume,
                            mostPlayedTracks = mostPlayed,
                            recentlyPlayedTracks = recentlyPlayed,
                            isLoading = false,
                        ),
                    onSyncNow = {},
                    onOpenSettings = {},
                    onOpenAlbum = { openedAlbumId = it },
                    onOpenPlaylist = { openedPlaylistId = it },
                    onPlayTrack = { playedTrackId = it.id },
                )
            }
        }

        composeRule.onNodeWithText("Quick 1")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("Quick 6")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals("al-1", openedAlbumId)
        assertEquals("pl-6", openedPlaylistId)

        composeRule.onNodeWithText("Most Played").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Most Track")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        assertEquals("tr-most", playedTrackId)

        composeRule.onNodeWithTag("home_scroll_column").performTouchInput { swipeUp() }
        composeRule.onNodeWithText("Recently Played").assertIsDisplayed()
        composeRule.onNodeWithTag("track_card_tr-recent")
            .assertIsDisplayed()
            .performClick()
        assertEquals("tr-recent", playedTrackId)
    }

    @Test
    fun emptyTelemetryHidesDiscoveryShelvesWhileBaseCatalogRemainsVisible() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                HomeScreenContent(
                    state =
                        HomeUiState(
                            recentlyAddedAlbums =
                                listOf(
                                    Album("al-1", "ar-1", "Artist", "Moon Safari", 1998, "Electronic", 10, 2400, null, null, false),
                                ),
                            serverPlaylists =
                                listOf(
                                    ServerPlaylist("pl-1", "Chill Set", 8, 1800, null, null),
                                ),
                            isLoading = false,
                        ),
                    onSyncNow = {},
                    onOpenSettings = {},
                    onOpenAlbum = {},
                    onOpenPlaylist = {},
                )
            }
        }

        composeRule.onNodeWithText("Recently Added").assertIsDisplayed()
        composeRule.onNodeWithText("Server Playlists").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Most Played").assertDoesNotExist()
        composeRule.onNodeWithText("Recently Played").assertDoesNotExist()
    }

    @Test
    fun offlineTrackCardIsDisabledAndExposedAsUnavailableOffline() {
        var played = false

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                HomeScreenContent(
                    state =
                        HomeUiState(
                            mostPlayedTracks = listOf(sampleTrack("tr-off", "Locked Offline")),
                            isOffline = true,
                            isLoading = false,
                        ),
                    onSyncNow = {},
                    onOpenSettings = {},
                    onOpenAlbum = {},
                    onOpenPlaylist = {},
                    onPlayTrack = { played = true },
                )
            }
        }

        composeRule.onNodeWithTag("track_card_tr-off")
            .assertIsNotEnabled()
            .performClick()
        val offlineState =
            composeRule.onNodeWithTag("track_card_tr-off")
                .fetchSemanticsNode()
                .config
                .getOrElse(SemanticsProperties.StateDescription) { "" }
        assertEquals("Unavailable offline", offlineState)
        assertEquals(false, played)
    }

    @Test
    fun homeTrackCardsHighlightActiveTrackAndExposeOverflowActionsWhileCardTapPlaysSingleTrack() {
        val active = sampleTrack("tr-active", "Active Pulse")
        var playedTrack: Track? = null
        var playNextTrack: Track? = null
        var addToQueueTrack: Track? = null
        var expectedAccent = Color.Unspecified

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                expectedAccent = NavifieldTheme.colors.accentPrimary
                HomeScreenContent(
                    state =
                        HomeUiState(
                            mostPlayedTracks = listOf(active),
                            isLoading = false,
                        ),
                    onSyncNow = {},
                    onOpenSettings = {},
                    onOpenAlbum = {},
                    onOpenPlaylist = {},
                    activeTrackId = "tr-active",
                    onPlayTrack = { playedTrack = it },
                    onPlayNext = { playNextTrack = it },
                    onAddToQueue = { addToQueueTrack = it },
                )
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag("track_card_title_tr-active", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(expectedAccent, layouts.single().layoutInput.style.color)

        composeRule.onNodeWithTag("track_card_tr-active").performClick()
        assertEquals(active, playedTrack)

        composeRule.onNodeWithTag("track_card_overflow_tr-active")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Play Next").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        assertEquals(active, playNextTrack)
    }

    private fun sampleTrack(
        id: String,
        title: String,
    ) = Track(
        id = id,
        albumId = "al-1",
        artistId = "ar-1",
        title = title,
        artistName = "Echo Band",
        albumTitle = "Nightfall",
        durationSec = 200,
        trackNumber = 1,
        discNumber = 1,
        genre = "Ambient",
        year = 2024,
        bitRateKbps = 320,
        suffix = "mp3",
        sizeBytes = 1000L,
        coverArtId = "cov-1",
        createdAt = null,
        isStarred = false,
    )
}
