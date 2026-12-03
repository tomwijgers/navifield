package com.navifield.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.model.Track
import com.navifield.ui.navigation.VerificationBadgeState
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
class TrackRowUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack(starred: Boolean = false) =
        Track(
            id = "tr-1",
            albumId = "al-1",
            artistId = "ar-1",
            title = "Music Is Math",
            artistName = "Boards of Canada",
            albumTitle = "Geogaddi",
            durationSec = 225,
            trackNumber = 1,
            discNumber = 1,
            genre = "Electronic",
            year = 2002,
            bitRateKbps = 945,
            suffix = "flac",
            sizeBytes = 1024L,
            coverArtId = "cov-1",
            createdAt = null,
            isStarred = starred,
        )

    @Test
    fun heartAndOverflowMeet48dpBoundsAndRespectDisabledMilestone1Slots() {
        var heartClicks = 0
        var overflowClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                Column {
                    TrackRow(
                        track = sampleTrack(starred = false),
                        trackNumberLabel = "1",
                        isActive = false,
                        isOffline = false,
                        isLocallyAvailable = false,
                        verificationState = VerificationBadgeState.NONE,
                        onClick = null,
                        onToggleFavorite = null,
                        onOverflowClick = null,
                    )
                    TrackRow(
                        track = sampleTrack(starred = true),
                        trackNumberLabel = "2",
                        isActive = true,
                        isOffline = false,
                        isLocallyAvailable = true,
                        verificationState = VerificationBadgeState.OFFLINE_VERIFIED,
                        onClick = {},
                        onToggleFavorite = { heartClicks++ },
                        onOverflowClick = { overflowClicks++ },
                    )
                }
            }
        }

        // Unwired M1 row has >= 48.dp disabled action buttons
        composeRule.onNodeWithContentDescription("Add to favorites")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertIsNotEnabled()

        // Wired second row invokes callbacks cleanly
        composeRule.onNodeWithContentDescription("Remove from favorites")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertIsEnabled()
            .performClick()

        composeRule.onNodeWithContentDescription("Downloaded and verified", substring = true, useUnmergedTree = true)
            .assertIsDisplayed()

        val overflowButtons = composeRule.onAllNodesWithContentDescription("Track options")
        overflowButtons[0]
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertIsNotEnabled()
        overflowButtons[1]
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertIsEnabled()
            .performClick()

        assertEquals(1, heartClicks)
        assertEquals(1, overflowClicks)
    }

    @Test
    fun offlineUncachedTrackExposesUnavailableStateDescriptionVisibleCueAndDisablesClick() {
        var rowClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                TrackRow(
                    track = sampleTrack(),
                    trackNumberLabel = "1",
                    isOffline = true,
                    isLocallyAvailable = false,
                    onClick = { rowClicks++ },
                )
            }
        }

        val offlineNode = composeRule.onNodeWithTag("track_row_tr-1")
        offlineNode
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Unavailable offline"))
            .assertIsNotEnabled()
            .performClick()
        // Merged row text must NOT duplicate "Unavailable offline" (already exposed as StateDescription)
        val mergedTexts =
            offlineNode.fetchSemanticsNode().config
                .getOrElse(SemanticsProperties.Text) { emptyList() }
                .map { it.text }
        assertTrue(mergedTexts.none { it.contains("Unavailable offline", ignoreCase = true) })
        composeRule.onNodeWithTag("track_offline_cue_tr-1", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(0, rowClicks)
    }

    @Test
    fun clickableTrackRowMergesTitleAndArtistIntoRowSemanticsForTalkBack() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                TrackRow(
                    track = sampleTrack(),
                    trackNumberLabel = "1",
                    isOffline = false,
                    onClick = {},
                )
            }
        }

        val rowTexts =
            composeRule.onNodeWithTag("track_row_tr-1")
                .fetchSemanticsNode()
                .config
                .getOrElse(SemanticsProperties.Text) { emptyList() }
                .map { it.text }
        assertTrue("Expected clickable TrackRow semantics to merge title, got $rowTexts", rowTexts.any { it == "Music Is Math" })
        assertTrue("Expected clickable TrackRow semantics to merge artist, got $rowTexts", rowTexts.any { it == "Boards of Canada" })
    }

    @Test
    fun trackRowScalesAt200PercentFontSizeWithoutOverlappingDurationOrActions() {
        val longTitleTrack =
            sampleTrack().copy(
                title = "An Extraordinary Long Ambient Track Title That Must Ellipsize At Large Font Scale",
            )
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                NavifieldTheme(themeMode = ThemeMode.DARK) {
                    TrackRow(
                        track = longTitleTrack,
                        trackNumberLabel = "1",
                        onToggleFavorite = {},
                        onOverflowClick = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("3:45", useUnmergedTree = true).assertIsDisplayed()
        val titleBounds = composeRule.onNodeWithTag("track_title_tr-1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val durationBounds = composeRule.onNodeWithText("3:45", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(
            "Expected title right (${titleBounds.right}) <= duration left (${durationBounds.left})",
            titleBounds.right <= durationBounds.left + 1.dp,
        )
    }
}
