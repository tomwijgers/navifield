package com.navifield.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.ThemeMode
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
class VerificationBadgeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun noneStateRendersNothing() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                VerificationBadge(state = VerificationBadgeState.NONE)
            }
        }

        composeRule.onNodeWithContentDescription("Downloaded and verified").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Temporarily cached for lookahead").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Downloading and verifying").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Verification failed").assertDoesNotExist()
    }

    @Test
    fun allActiveStatesRenderDistinctAccessibleDescriptionsInDarkAndLightModes() {
        val statesToDescriptions =
            listOf(
                VerificationBadgeState.OFFLINE_VERIFIED to "Downloaded and verified",
                VerificationBadgeState.LOOKAHEAD_CACHED to "Temporarily cached for lookahead",
                VerificationBadgeState.DOWNLOADING to "Downloading and verifying",
                VerificationBadgeState.VERIFICATION_FAILED to "Verification failed",
            )

        composeRule.setContent {
            Column {
                NavifieldTheme(themeMode = ThemeMode.DARK) {
                    statesToDescriptions.forEach { (state, _) ->
                        VerificationBadge(state = state)
                    }
                }
                NavifieldTheme(themeMode = ThemeMode.LIGHT) {
                    statesToDescriptions.forEach { (state, _) ->
                        VerificationBadge(state = state)
                    }
                }
            }
        }

        statesToDescriptions.forEach { (_, description) ->
            val nodes = composeRule.onAllNodesWithContentDescription(description)
            nodes.assertCountEquals(2)
            nodes[0].assertIsDisplayed()
            nodes[1].assertIsDisplayed()
        }
    }

    @Test
    fun interactiveBadgeEnforcesMinimum48DpTouchTarget() {
        var clicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                VerificationBadge(
                    state = VerificationBadgeState.VERIFICATION_FAILED,
                    onClick = { clicks++ },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Verification failed")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, clicks)
    }
}
