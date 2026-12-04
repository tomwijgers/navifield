package com.navifield.ui.player

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.model.Track
import com.navifield.ui.navigation.VerificationBadgeState
import com.navifield.ui.theme.NavifieldTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MiniPlayerBarUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersTrackInfoProgressArtBadgeDisabledHeartAndAccessiblePlayPause() {
        var expandClicks = 0
        var playPauseClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                MiniPlayerBar(
                    state =
                        PlayerUiState(
                            currentTrack = sampleTrack("Very Long Track Title For Mini Player Verification"),
                            status = PlaybackStatus.Playing,
                            positionMs = 60_000L,
                            durationMs = 180_000L,
                            verificationBadgeState = VerificationBadgeState.OFFLINE_VERIFIED,
                        ),
                    onExpand = { expandClicks++ },
                    onTogglePlayPause = { playPauseClicks++ },
                    onToggleFavorite = null,
                )
            }
        }

        composeRule.onNodeWithTag("mini_player_progress", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("mini_player_art", useUnmergedTree = true)
            .assertWidthIsAtLeast(40.dp)
            .assertHeightIsAtLeast(40.dp)
        composeRule.onNodeWithContentDescription("Downloaded and verified").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Add to favorites")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Pause")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag("mini_player_bar").performClick()

        assertEquals(1, playPauseClicks)
        assertEquals(1, expandClicks)
    }

    @Test
    fun miniPlayerEllipsizesCleanlyAt200PercentFontScaleWithoutClippingControls() {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                NavifieldTheme(themeMode = ThemeMode.DARK) {
                    MiniPlayerBar(
                        state =
                            PlayerUiState(
                                currentTrack =
                                    sampleTrack(
                                        "Extremely Long Symphonic Title That Must Ellipsize Cleanly At Two Hundred Percent Font Scale",
                                    ),
                                status = PlaybackStatus.Paused,
                                positionMs = 15_000L,
                                durationMs = 200_000L,
                            ),
                        onExpand = {},
                        onTogglePlayPause = {},
                        onToggleFavorite = null,
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Play")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Extremely Long Symphonic", substring = true).assertIsDisplayed()
    }

    private fun sampleTrack(title: String) =
        Track(
            id = "tr-1",
            albumId = "al-1",
            artistId = "ar-1",
            title = title,
            artistName = "Artist Name",
            albumTitle = "Album Title",
            durationSec = 180,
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
