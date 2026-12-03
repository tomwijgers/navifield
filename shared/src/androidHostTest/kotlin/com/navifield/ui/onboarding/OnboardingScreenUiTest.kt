package com.navifield.ui.onboarding

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.ConnectionTestResult
import com.navifield.domain.model.ServerConfig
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
class OnboardingScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun onboardingButtonsAndPasswordToggleMeetTouchBoundsAndRenderLatencyFeedback() {
        var testClicks = 0
        var saveClicks = 0
        var toggleClicks = 0
        var backClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                OnboardingScreenContent(
                    state =
                        OnboardingUiState(
                            serverUrl = "https://music.example.com",
                            username = "alex",
                            password = "secret",
                            isEditMode = true,
                            testResult =
                                ConnectionTestResult(
                                    config =
                                        ServerConfig(
                                            baseUrl = "https://music.example.com",
                                            username = "alex",
                                            serverVersion = "0.54.3",
                                            serverType = "navidrome",
                                            openSubsonic = true,
                                        ),
                                    latencyMs = 28L,
                                ),
                        ),
                    onServerUrlChanged = {},
                    onUsernameChanged = {},
                    onPasswordChanged = {},
                    onTogglePasswordVisibility = { toggleClicks++ },
                    onTestConnection = { testClicks++ },
                    onSaveAndSync = { saveClicks++ },
                    onNavigateBack = { backClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("28 ms", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("0.54.3", substring = true).assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Show password")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithContentDescription("Back")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("Test Connection")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("Save & Sync")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, toggleClicks)
        assertEquals(1, backClicks)
        assertEquals(1, testClicks)
        assertEquals(1, saveClicks)
    }
}
