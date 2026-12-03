package com.navifield.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.DomainError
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
class StateViewsAccessibilityTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun errorStateRetryButtonMeetsTouchBoundsAndScalesAt200PercentFontScale() {
        var retried = 0
        val error = DomainError.NetworkUnavailable

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2.0f)) {
                NavifieldTheme(themeMode = ThemeMode.DARK) {
                    ErrorState(
                        error = error,
                        onRetry = { retried++ },
                    )
                }
            }
        }

        composeRule.onNodeWithText(error.toUserMessage()).assertIsDisplayed()
        composeRule.onNodeWithText("Retry")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, retried)
    }

    @Test
    fun emptyStateActionButtonMeetsTouchBoundsAt200PercentFontScale() {
        var actionClicks = 0

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2.0f)) {
                NavifieldTheme(themeMode = ThemeMode.LIGHT) {
                    EmptyState(
                        title = "Your library is empty",
                        message = "Sync your Navidrome server to browse offline.",
                        actionLabel = "Sync Now",
                        onAction = { actionClicks++ },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Your library is empty").assertIsDisplayed()
        composeRule.onNodeWithText("Sync Now")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, actionClicks)
    }

    @Test
    fun offlineBannerAndSyncProgressBarRenderWhenActive() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                Column {
                    OfflineBanner(isOffline = true)
                    SyncProgressBar(isSyncing = true, progress = 0.5f)
                }
            }
        }

        composeRule.onNodeWithText("Offline mode — showing synced local library").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Syncing library").assertIsDisplayed()
    }

    @Test
    fun loadingStateDoesNotDuplicateMessageIntoContentDescription() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                Column {
                    LoadingState(message = "Syncing library...")
                    LoadingState()
                }
            }
        }

        composeRule.onNodeWithText("Syncing library...")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        composeRule.onNodeWithContentDescription("Loading").assertIsDisplayed()
    }
}
