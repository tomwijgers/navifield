package com.navifield.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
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
class TrackOverflowMenuUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun overflowMenuContentInvokesPlayNextAddToQueueAndHidesUnwiredSlots() {
        val track = sampleTrack("tr-1", "Daydream")
        var playNextTrack: Track? = null
        var queuedTrack: Track? = null
        var dismissCount = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                TrackOverflowMenuContent(
                    track = track,
                    onPlayNext = { playNextTrack = it },
                    onAddToQueue = { queuedTrack = it },
                    onDismiss = { dismissCount++ },
                )
            }
        }

        composeRule.onNodeWithText("Daydream").assertIsDisplayed()
        composeRule.onNodeWithText("Play Next")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("Add to Queue")
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule.onNodeWithText("Download Offline").assertDoesNotExist()
        composeRule.onNodeWithText("Add to Local Playlist").assertDoesNotExist()

        assertEquals(track, playNextTrack)
        assertEquals(track, queuedTrack)
        assertEquals(2, dismissCount)
    }

    @Test
    fun overflowMenuContentRendersOptionalExtensionSlotsWhenProvided() {
        val track = sampleTrack("tr-1", "Daydream")
        var downloadClicked = false
        var playlistClicked = false

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                TrackOverflowMenuContent(
                    track = track,
                    onPlayNext = {},
                    onAddToQueue = {},
                    onDismiss = {},
                    onDownloadOffline = { downloadClicked = true },
                    onAddToLocalPlaylist = { playlistClicked = true },
                )
            }
        }

        composeRule.onNodeWithText("Download Offline")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("Add to Local Playlist")
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(true, downloadClicked)
        assertEquals(true, playlistClicked)
    }

    @Test
    fun trackSearchRowSupportsOverflowButtonActiveHighlightAndOfflineDimming() {
        val activeTrack = sampleTrack("tr-active", "Solar Flare")
        val offlineTrack = sampleTrack("tr-offline", "Offline Mist")
        var overflowClicked = 0
        var offlineClicks = 0
        var accentColor: Color? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                accentColor = NavifieldTheme.colors.accentPrimary
                androidx.compose.foundation.layout.Column {
                    TrackSearchRow(
                        track = activeTrack,
                        isActive = true,
                        onClick = {},
                        onOverflowClick = { overflowClicked++ },
                    )
                    TrackSearchRow(
                        track = offlineTrack,
                        isOffline = true,
                        isLocallyAvailable = false,
                        onClick = { offlineClicks++ },
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Track options")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, overflowClicked)

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag("track_search_title_tr-active", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(accentColor, layouts.single().layoutInput.style.color)

        composeRule.onNodeWithTag("track_search_row_tr-offline")
            .assertIsNotEnabled()
            .performClick()
        val offlineState =
            composeRule.onNodeWithTag("track_search_row_tr-offline")
                .fetchSemanticsNode()
                .config
                .getOrElseNullable(SemanticsProperties.StateDescription) { null }
        assertEquals("Unavailable offline", offlineState)
        assertEquals(0, offlineClicks)
        // Inline badge uses clearAndSetSemantics so TalkBack does not announce "Unavailable offline" twice.
        composeRule.onAllNodesWithText("Unavailable offline", useUnmergedTree = false).assertCountEquals(0)
    }

    @Test
    fun overflowMenuDisablesUnavailableActionsIndividually() {
        val track = sampleTrack("tr-partial", "Faded Light")
        var playNextCalls = 0
        var dismissCount = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                TrackOverflowMenuContent(
                    track = track,
                    onPlayNext = { playNextCalls++ },
                    onAddToQueue = null,
                    onDismiss = { dismissCount++ },
                )
            }
        }

        composeRule.onNodeWithText("Play Next").assertIsEnabled().performClick()
        composeRule.onNodeWithText("Add to Queue").assertIsNotEnabled()
        assertEquals(1, playNextCalls)
        assertEquals(1, dismissCount)
    }

    @Test
    fun modalOverflowMenuAnimatesDismissAfterActionClick() {
        val track = sampleTrack("tr-modal", "Aurora")
        var queuedTrack: Track? = null
        var dismissCount = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                TrackOverflowMenu(
                    track = track,
                    onDismiss = { dismissCount++ },
                    onPlayNext = null,
                    onAddToQueue = { queuedTrack = it },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add to Queue").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        assertEquals(track, queuedTrack)
        assertEquals(1, dismissCount)
    }

    private fun sampleTrack(id: String, title: String) =
        Track(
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
