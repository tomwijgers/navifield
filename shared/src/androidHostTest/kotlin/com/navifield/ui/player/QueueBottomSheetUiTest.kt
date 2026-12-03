package com.navifield.ui.player

import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.QueueItem
import com.navifield.domain.model.QueueItemSource
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.model.Track
import com.navifield.ui.theme.NavifieldTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QueueBottomSheetUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun singleTrackQueuePinsNowPlayingWithoutReorderOrSwipeAndShowsEmptyUpNext() {
        val solo = QueueItem("qe-now", sampleTrack("tr-now", "Opening Note"), QueueItemSource.MANUAL)

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                QueueBottomSheetContent(
                    state = QueueSheetUiState(nowPlaying = solo, upcomingItems = emptyList(), currentIndex = 0),
                    onMoveUpcomingItem = { _, _ -> },
                    onRemoveItem = {},
                    onSkipToUpcomingItem = {},
                )
            }
        }

        composeRule.onNodeWithText("Now Playing").assertIsDisplayed()
        composeRule.onNodeWithText("Opening Note").assertIsDisplayed()
        composeRule.onNodeWithText("Up Next is empty").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Reorder track").assertCountEquals(0)
        composeRule.onNodeWithText("Save as playlist").assertDoesNotExist()
        composeRule.onNodeWithText("Infinite Play").assertDoesNotExist()
        composeRule.onNodeWithText("Auto-Queued").assertDoesNotExist()
    }

    @Test
    fun upcomingRowsSupportAccessibleHandlesCustomActionsSkipAndSwipeToRemove() {
        val now = QueueItem("qe-0", sampleTrack("tr-0", "Current Song"), QueueItemSource.MANUAL)
        val up0 = QueueItem("qe-1", sampleTrack("tr-1", "First Up"), QueueItemSource.MANUAL)
        val up1 = QueueItem("qe-2", sampleTrack("tr-2", "Second Up"), QueueItemSource.MANUAL)
        val moves = mutableListOf<Pair<Int, Int>>()
        val removed = mutableListOf<String>()
        val skipped = mutableListOf<Int>()

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                QueueBottomSheetContent(
                    state =
                        QueueSheetUiState(
                            nowPlaying = now,
                            upcomingItems = listOf(up0, up1),
                            currentIndex = 0,
                        ),
                    onMoveUpcomingItem = { from, to -> moves += from to to },
                    onRemoveItem = { removed += it },
                    onSkipToUpcomingItem = { skipped += it },
                )
            }
        }

        composeRule.onNodeWithText("Manual Up Next").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Reorder track", useUnmergedTree = true).apply {
            assertCountEquals(2)
            get(0).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            get(1).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        composeRule.onNodeWithTag("queue_drag_handle_qe-1", useUnmergedTree = true)
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        // Now Playing row must not expose reorder customActions
        val nowActions =
            composeRule.onNodeWithTag("queue_now_playing_row")
                .fetchSemanticsNode()
                .config
                .getOrElse(SemanticsActions.CustomActions) { emptyList() }
        assertTrue(nowActions.isEmpty())

        // First upcoming item exposes Move down (not Move up) and invokes move (0 -> 1)
        val firstActions =
            composeRule.onNodeWithTag("queue_upcoming_row_qe-1")
                .fetchSemanticsNode()
                .config
                .getOrElse(SemanticsActions.CustomActions) { emptyList() }
        assertFalse(firstActions.any { it.label == "Move up" })
        val moveDown = firstActions.first { it.label == "Move down" }
        composeRule.runOnIdle { assertTrue(moveDown.action()) }

        // Second upcoming item exposes Move up (not Move down) and invokes move (1 -> 0)
        val secondActions =
            composeRule.onNodeWithTag("queue_upcoming_row_qe-2")
                .fetchSemanticsNode()
                .config
                .getOrElse(SemanticsActions.CustomActions) { emptyList() }
        assertFalse(secondActions.any { it.label == "Move down" })
        val moveUp = secondActions.first { it.label == "Move up" }
        composeRule.runOnIdle { assertTrue(moveUp.action()) }
        composeRule.waitForIdle()
        assertEquals(listOf(0 to 1, 1 to 0), moves)

        // Tap skips to upcoming offset
        composeRule.onNodeWithText("First Up").performClick()
        assertEquals(listOf(0), skipped)

        // Real pointer vertical drag on drag handle reorders upcoming item without triggering removal
        composeRule.onNodeWithTag("queue_drag_handle_qe-1", useUnmergedTree = true).performTouchInput {
            down(center)
            moveBy(Offset(0f, 180f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(listOf(0 to 1, 1 to 0, 0 to 1), moves)

        // End-to-start swipe triggers removal of qe-2
        composeRule.onNodeWithTag("queue_upcoming_row_qe-2").performTouchInput {
            swipeLeft()
        }
        composeRule.waitForIdle()
        assertEquals(listOf("qe-2"), removed)
    }

    @Test
    fun extensionSlotsRenderWhenProvidedAndMeetTouchBounds() {
        val now = QueueItem("qe-0", sampleTrack("tr-0", "Current Song"), QueueItemSource.MANUAL)
        val autoItem = QueueItem("qe-auto", sampleTrack("tr-a", "Infinite Echo"), QueueItemSource.AUTO_INFINITE)
        var savedClicks = 0
        var toggledInfinite: Boolean? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                QueueBottomSheetContent(
                    state = QueueSheetUiState(nowPlaying = now, upcomingItems = emptyList(), currentIndex = 0),
                    onMoveUpcomingItem = { _, _ -> },
                    onRemoveItem = {},
                    onSkipToUpcomingItem = {},
                    onSaveQueueAsPlaylist = { savedClicks++ },
                    infinitePlayEnabled = false,
                    onToggleInfinitePlay = { toggledInfinite = it },
                    autoQueuedItems = listOf(autoItem),
                )
            }
        }

        composeRule.onNodeWithText("Save as playlist")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, savedClicks)

        composeRule.onNodeWithTag("queue_infinite_play_row")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(true, toggledInfinite)

        composeRule.onNodeWithText("Auto-Queued").assertIsDisplayed()
        composeRule.onNodeWithText("Infinite Echo").assertIsDisplayed()
    }

    @Test
    fun backgroundDeleteIconsAreHiddenFromSemanticsAtRestAndModalCloseAnimatesAndHostsSnackbar() {
        val now = QueueItem("qe-0", sampleTrack("tr-0", "Current Song"), QueueItemSource.MANUAL)
        val up0 = QueueItem("qe-1", sampleTrack("tr-1", "First Up"), QueueItemSource.MANUAL)
        var dismissCount = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                QueueBottomSheet(
                    state = QueueSheetUiState(nowPlaying = now, upcomingItems = listOf(up0), currentIndex = 0),
                    onDismiss = { dismissCount++ },
                    onMoveUpcomingItem = { _, _ -> },
                    onRemoveItem = {},
                    onSkipToUpcomingItem = {},
                    snackbarHost = { Text("Track unavailable offline") },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("Remove from queue", useUnmergedTree = true)
            .assertCountEquals(0)
        composeRule.onNodeWithText("Track unavailable offline").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Close queue")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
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
