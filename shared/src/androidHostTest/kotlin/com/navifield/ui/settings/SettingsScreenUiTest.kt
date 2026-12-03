package com.navifield.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
class SettingsScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsDisplaysServerInfoManualSyncSlotAndThemeOptions() {
        var syncClicks = 0
        var editClicks = 0
        var requestDisconnectClicks = 0
        var selectedTheme: ThemeMode? = null

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                SettingsScreenContent(
                    state =
                        SettingsUiState(
                            serverConfig =
                                ServerConfig(
                                    baseUrl = "https://music.example.com",
                                    username = "alex",
                                    serverVersion = "0.54.3",
                                ),
                            themeMode = ThemeMode.DARK,
                            showDisconnectDialog = false,
                            clearAllSecretsChecked = false,
                        ),
                    onNavigateBack = {},
                    onEditServer = { editClicks++ },
                    onThemeModeSelected = { selectedTheme = it },
                    onRequestDisconnect = { requestDisconnectClicks++ },
                    onDismissDisconnectDialog = {},
                    onClearAllSecretsToggled = {},
                    onConfirmDisconnect = {},
                    onSyncNow = { syncClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("https://music.example.com").assertIsDisplayed()
        composeRule.onNodeWithText("alex", substring = true).assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Back")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Sync Now")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("Edit Server")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("Disconnect")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("Light")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, syncClicks)
        assertEquals(1, editClicks)
        assertEquals(1, requestDisconnectClicks)
        assertEquals(ThemeMode.LIGHT, selectedTheme)
    }

    @Test
    fun settingsDisconnectDialogCheckboxStartsUncheckedAndConfirms() {
        var disconnectConfirmClicks = 0
        var clearAllCheckedClicks = 0

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                SettingsScreenContent(
                    state =
                        SettingsUiState(
                            serverConfig =
                                ServerConfig(
                                    baseUrl = "https://music.example.com",
                                    username = "alex",
                                    serverVersion = "0.54.3",
                                ),
                            themeMode = ThemeMode.DARK,
                            showDisconnectDialog = true,
                            clearAllSecretsChecked = false,
                        ),
                    onNavigateBack = {},
                    onEditServer = {},
                    onThemeModeSelected = {},
                    onRequestDisconnect = {},
                    onDismissDisconnectDialog = {},
                    onClearAllSecretsToggled = { clearAllCheckedClicks++ },
                    onConfirmDisconnect = { disconnectConfirmClicks++ },
                )
            }
        }

        // Disconnect dialog checkbox starts unchecked
        composeRule.onNodeWithTag("disconnect_clear_all_checkbox")
            .assertIsOff()
            .performClick()
        composeRule.onNodeWithText("Disconnect Server").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm Disconnect")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, clearAllCheckedClicks)
        assertEquals(1, disconnectConfirmClicks)
    }

    @Test
    fun settingsThemeChipsWrapAndRemainVisibleAt200PercentFontScale() {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                NavifieldTheme(themeMode = ThemeMode.DARK) {
                    SettingsScreenContent(
                        state =
                            SettingsUiState(
                                serverConfig = ServerConfig(baseUrl = "https://music.example.com", username = "alex"),
                                themeMode = ThemeMode.DARK,
                            ),
                        onNavigateBack = {},
                        onEditServer = {},
                        onThemeModeSelected = {},
                        onRequestDisconnect = {},
                        onDismissDisconnectDialog = {},
                        onClearAllSecretsToggled = {},
                        onConfirmDisconnect = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Dark").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Light").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("System").performScrollTo().assertIsDisplayed()
    }
}
