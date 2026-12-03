package com.navifield.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NavifieldAppShellUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun unconfiguredLaunchStartsAtOnboardingWithoutBottomBar() {
        composeRule.setContent {
            NavifieldApp(
                isServerConfigured = false,
                themeMode = ThemeMode.DARK,
                miniPlayerSlot = { Text("MiniPlayerContent") },
                onboardingContent = { isEditMode, _, _ ->
                    Text("OnboardingScreen edit=$isEditMode")
                },
            )
        }

        composeRule.onNodeWithText("OnboardingScreen edit=false").assertIsDisplayed()
        composeRule.onNodeWithText("Home").assertDoesNotExist()
        composeRule.onNodeWithText("Search").assertDoesNotExist()
        composeRule.onNodeWithText("Your Library").assertDoesNotExist()
        composeRule.onNodeWithText("MiniPlayerContent").assertDoesNotExist()
    }

    @Test
    fun configuredShellSwitchesTabsShowsChromeAndSupportsEditServerBackFlow() {
        var configured by mutableStateOf(true)

        composeRule.setContent {
            NavifieldApp(
                isServerConfigured = configured,
                themeMode = ThemeMode.DARK,
                isOffline = true,
                isSyncing = true,
                syncProgress = 0.4f,
                miniPlayerSlot = { Text("MiniPlayerContent") },
                onboardingContent = { isEditMode, _, onNavigateBack ->
                    Column {
                        Text("OnboardingScreen edit=$isEditMode")
                        if (onNavigateBack != null) {
                            Button(onClick = onNavigateBack) {
                                Text("Cancel Edit")
                            }
                        }
                    }
                },
                homeContent = { onOpenSettings, _, _ ->
                    Column {
                        Text("HomeBody")
                        Button(onClick = onOpenSettings) {
                            Text("Open Settings")
                        }
                    }
                },
                searchContent = { _, _, _ -> Text("SearchBody") },
                libraryContent = { _, _, _ -> Text("LibraryBody") },
                settingsContent = { onNavigateBack, onEditServer, onDisconnected ->
                    Column {
                        Text("SettingsBody")
                        Button(onClick = onEditServer) { Text("Edit Server") }
                        Button(onClick = onDisconnected) { Text("Simulate Disconnect") }
                        Button(onClick = onNavigateBack) { Text("Back From Settings") }
                    }
                },
            )
        }

        // Home is initial destination with OfflineBanner, SyncProgressBar, MiniPlayer, and 48.dp+ bottom nav tabs
        composeRule.onNodeWithText("HomeBody").assertIsDisplayed()
        composeRule.onNodeWithText("Offline mode — showing synced local library").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Syncing library").assertIsDisplayed()
        composeRule.onNodeWithText("MiniPlayerContent").assertIsDisplayed()

        composeRule.onNodeWithText("Home")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Search")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("SearchBody").assertIsDisplayed()

        composeRule.onNodeWithText("Your Library")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("LibraryBody").assertIsDisplayed()

        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithText("Open Settings").performClick()
        composeRule.onNodeWithText("SettingsBody").assertIsDisplayed()
        composeRule.onNodeWithText("Home").assertDoesNotExist()
        composeRule.onNodeWithText("MiniPlayerContent").assertDoesNotExist()

        // Edit Server -> Onboarding(isEditMode = true) -> Cancel returns to Settings
        composeRule.onNodeWithText("Edit Server").performClick()
        composeRule.onNodeWithText("OnboardingScreen edit=true").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel Edit").performClick()
        composeRule.onNodeWithText("SettingsBody").assertIsDisplayed()

        // Disconnect while on Onboarding(isEditMode = true) MUST also clear back stack to Onboarding(isEditMode = false)
        composeRule.onNodeWithText("Edit Server").performClick()
        composeRule.onNodeWithText("OnboardingScreen edit=true").assertIsDisplayed()
        configured = false
        composeRule.onNodeWithText("OnboardingScreen edit=false").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel Edit").assertDoesNotExist()
    }

    @Test
    fun onboardingConnectTransitionsToHomeAndSupportsTabSwitching() {
        var configured by mutableStateOf(false)

        composeRule.setContent {
            NavifieldApp(
                isServerConfigured = configured,
                themeMode = ThemeMode.DARK,
                onboardingContent = { _, onConnected, _ ->
                    Button(
                        onClick = {
                            configured = true
                            onConnected()
                        },
                    ) {
                        Text("Complete Setup")
                    }
                },
                homeContent = { _, _, _ -> Text("HomeAfterConnect") },
                searchContent = { _, _, _ -> Text("SearchAfterConnect") },
            )
        }

        composeRule.onNodeWithText("Complete Setup").performClick()
        composeRule.onNodeWithText("HomeAfterConnect").assertIsDisplayed()
        composeRule.onNodeWithText("Search").performClick()
        composeRule.onNodeWithText("SearchAfterConnect").assertIsDisplayed()
    }

    @Test
    fun configuredShellWithNullMiniPlayerHidesMiniPlayerAndPreservesBottomBar() {
        composeRule.setContent {
            NavifieldApp(
                isServerConfigured = true,
                themeMode = ThemeMode.DARK,
                miniPlayerSlot = null,
                homeContent = { _, _, _ -> Text("HomeBody") },
            )
        }

        composeRule.onNodeWithText("HomeBody").assertIsDisplayed()
        composeRule.onNodeWithText("MiniPlayerContent").assertDoesNotExist()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Search").assertIsDisplayed()
        composeRule.onNodeWithText("Your Library").assertIsDisplayed()
    }
}
