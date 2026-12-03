package com.navifield.ui.player

import androidx.compose.ui.semantics.SemanticsActions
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
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.RepeatMode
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
class NowPlayingSheetUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersHeroArtTabularTimestampsTransportControlsQualityPillAndDisabledSlots() {
        var shuffleClicks = 0
        var prevClicks = 0
        var playPauseClicks = 0
        var nextClicks = 0
        var repeatClicks = 0
        var scrubPreview: Long? = null
        var scrubFinished = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                NowPlayingSheetContent(
                    state =
                        PlayerUiState(
                            currentTrack = sampleTrack(),
                            status = PlaybackStatus.Playing,
                            positionMs = 65_000L,
                            durationMs = 200_000L,
                            qualityLabel = "OPUS 192 kbps",
                            shuffleEnabled = true,
                            repeatMode = RepeatMode.ONE,
                        ),
                    onDismiss = {},
                    onTogglePlayPause = { playPauseClicks++ },
                    onSkipPrevious = { prevClicks++ },
                    onSkipNext = { nextClicks++ },
                    onToggleShuffle = { shuffleClicks++ },
                    onCycleRepeat = { repeatClicks++ },
                    onScrubStart = {},
                    onScrubChange = { scrubPreview = it },
                    onScrubFinish = { scrubFinished++ },
                    onToggleFavorite = null,
                    onOpenQueue = null,
                    onDownloadOffline = null,
                )
            }
        }

        composeRule.onNodeWithText("Nocturne").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Echo Band", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1:05").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("-2:15").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("OPUS 192 kbps").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Toggle shuffle")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithContentDescription("Previous track")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithContentDescription("Pause")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithContentDescription("Next track")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithContentDescription("Repeat one")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()

        composeRule.onNodeWithContentDescription("Add to favorites")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Queue")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Download offline")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).assertIsNotEnabled()

        composeRule.onNodeWithTag("now_playing_scrubber")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
                setProgress(120_000f)
            }

        assertEquals(1, shuffleClicks)
        assertEquals(1, prevClicks)
        assertEquals(1, playPauseClicks)
        assertEquals(1, nextClicks)
        assertEquals(1, repeatClicks)
        assertEquals(120_000L, scrubPreview)
        assertEquals(1, scrubFinished)
    }

    @Test
    fun zeroDurationDisablesScrubberSlider() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                NowPlayingSheetContent(
                    state =
                        PlayerUiState(
                            currentTrack = sampleTrack(),
                            status = PlaybackStatus.Paused,
                            positionMs = 0L,
                            durationMs = 0L,
                            shuffleEnabled = false,
                            repeatMode = RepeatMode.OFF,
                        ),
                    onDismiss = {},
                    onTogglePlayPause = {},
                    onSkipPrevious = {},
                    onSkipNext = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onScrubStart = {},
                    onScrubChange = {},
                    onScrubFinish = {},
                )
            }
        }

        composeRule.onNodeWithTag("now_playing_scrubber").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun modalCollapseButtonAnimatesSheetAndInvokesOnDismiss() {
        var dismissCount = 0
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                NowPlayingSheet(
                    state =
                        PlayerUiState(
                            currentTrack = sampleTrack(),
                            status = PlaybackStatus.Playing,
                            positionMs = 10_000L,
                            durationMs = 200_000L,
                        ),
                    onDismiss = { dismissCount++ },
                    onTogglePlayPause = {},
                    onSkipPrevious = {},
                    onSkipNext = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onScrubStart = {},
                    onScrubChange = {},
                    onScrubFinish = {},
                    snackbarHost = { androidx.compose.material3.Text("Track is unavailable offline") },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Track is unavailable offline").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Collapse now playing")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
    }

    private fun sampleTrack() =
        Track(
            id = "tr-1",
            albumId = "al-1",
            artistId = "ar-1",
            title = "Nocturne",
            artistName = "Echo Band",
            albumTitle = "Nightfall",
            durationSec = 200,
            trackNumber = 1,
            discNumber = 1,
            genre = "Ambient",
            year = 2024,
            bitRateKbps = 980,
            suffix = "flac",
            sizeBytes = 1000L,
            coverArtId = "cov-1",
            createdAt = null,
            isStarred = false,
        )
}
