package com.navifield.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScrobblingSettingsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun scrobblingSectionTogglesSwitchDisplaysMonoPendingCountAndTriggersFlushNow() {
        var latestEnabled = true
        var flushClicks = 0

        composeRule.setContent {
            var enabled by remember { mutableStateOf(true) }
            var pendingCount by remember { mutableIntStateOf(4) }
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                SettingsScreenContent(
                    state =
                        SettingsUiState(
                            serverConfig = ServerConfig("https://music.example.com", "alex"),
                            themeMode = ThemeMode.DARK,
                            scrobblingEnabled = enabled,
                            pendingScrobbleCount = pendingCount,
                        ),
                    onNavigateBack = {},
                    onEditServer = {},
                    onThemeModeSelected = {},
                    onRequestDisconnect = {},
                    onDismissDisconnectDialog = {},
                    onClearAllSecretsToggled = {},
                    onConfirmDisconnect = {},
                    scrobblingSlot = {
                        ScrobblingSettingsSection(
                            scrobblingEnabled = enabled,
                            pendingScrobbleCount = pendingCount,
                            isFlushing = false,
                            statusText = null,
                            onScrobblingEnabledChange = {
                                enabled = it
                                latestEnabled = it
                            },
                            onFlushNow = {
                                flushClicks++
                                pendingCount = 0
                            },
                        )
                    },
                )
            }
        }

        composeRule.onNodeWithText("Scrobbling").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("pending_scrobble_count").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("4").assertIsDisplayed()

        composeRule.onNodeWithTag("flush_scrobbles_button")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertIsEnabled()
            .performClick()

        assertEquals(1, flushClicks)
        composeRule.onNodeWithText("0").assertIsDisplayed()
        composeRule.onNodeWithTag("flush_scrobbles_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("scrobbling_enabled_switch")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithContentDescription("Submit plays to Navidrome").assertIsDisplayed()

        assertFalse(latestEnabled)
        composeRule.onNodeWithTag("scrobbling_enabled_switch").performClick()
        assertTrue(latestEnabled)
    }

    @Test
    fun scrobblingSectionRendersCleanlyAt200PercentFontScaleAndChecksTypography() {
        var fontFeatureSettingsSeen: String? = null

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                NavifieldTheme(themeMode = ThemeMode.DARK) {
                    fontFeatureSettingsSeen = NavifieldTheme.typography.labelMono.fontFeatureSettings
                    SettingsScreenContent(
                        state =
                            SettingsUiState(
                                serverConfig = ServerConfig("https://music.example.com", "alex"),
                                themeMode = ThemeMode.DARK,
                                scrobblingEnabled = true,
                                pendingScrobbleCount = 12,
                            ),
                        onNavigateBack = {},
                        onEditServer = {},
                        onThemeModeSelected = {},
                        onRequestDisconnect = {},
                        onDismissDisconnectDialog = {},
                        onClearAllSecretsToggled = {},
                        onConfirmDisconnect = {},
                        scrobblingSlot = {
                            ScrobblingSettingsSection(
                                scrobblingEnabled = true,
                                pendingScrobbleCount = 12,
                                isFlushing = false,
                                statusText = "Flushed 2 scrobbles",
                                onScrobblingEnabledChange = {},
                                onFlushNow = {},
                            )
                        },
                    )
                }
            }
        }

        assertEquals("tnum", fontFeatureSettingsSeen)
        composeRule.onNodeWithText("Scrobbling").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("pending_scrobble_count").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("12").assertIsDisplayed()
        composeRule.onNodeWithText("Flushed 2 scrobbles").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("flush_scrobbles_button").performScrollTo().assertIsDisplayed()
    }
}
