package com.navifield.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.AudioCodec
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.StreamQualityConfig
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
class PlaybackQualitySettingsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun playbackQualitySectionRendersWifiAndCellularSelectorsWithAccessibleBounds() {
        var updatedWifi: StreamQualityConfig? = null
        var updatedCellular: StreamQualityConfig? = null

        composeRule.setContent {
            var wifiQuality by remember {
                mutableStateOf(StreamQualityConfig(StreamQualityConfig.Mode.ORIGINAL_RAW))
            }
            var cellularQuality by remember {
                mutableStateOf(
                    StreamQualityConfig(
                        mode = StreamQualityConfig.Mode.TRANSCODED,
                        codec = AudioCodec.OPUS,
                        maxBitrateKbps = 192,
                    ),
                )
            }
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                SettingsScreenContent(
                    state =
                        SettingsUiState(
                            serverConfig = ServerConfig("https://music.example.com", "alex"),
                            themeMode = ThemeMode.DARK,
                            wifiStreamQuality = wifiQuality,
                            cellularStreamQuality = cellularQuality,
                        ),
                    onNavigateBack = {},
                    onEditServer = {},
                    onThemeModeSelected = {},
                    onRequestDisconnect = {},
                    onDismissDisconnectDialog = {},
                    onClearAllSecretsToggled = {},
                    onConfirmDisconnect = {},
                    playbackQualitySlot = {
                        PlaybackQualitySettingsSection(
                            wifiQuality = wifiQuality,
                            cellularQuality = cellularQuality,
                            onWifiQualityUpdate = { transform ->
                                wifiQuality = transform(wifiQuality)
                                updatedWifi = wifiQuality
                            },
                            onCellularQualityUpdate = { transform ->
                                cellularQuality = transform(cellularQuality)
                                updatedCellular = cellularQuality
                            },
                        )
                    },
                )
            }
        }

        composeRule.onNodeWithText("Playback & Quality").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Wi-Fi Streaming").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cellular Streaming").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Wi-Fi Streaming: Transcoded")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule.onNodeWithContentDescription("Cellular Streaming: AAC")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule.onNodeWithContentDescription("Cellular Streaming: 256 kbps")
            .performScrollTo()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(StreamQualityConfig.Mode.TRANSCODED, updatedWifi?.mode)
        assertEquals(AudioCodec.AAC, updatedCellular?.codec)
        assertEquals(256, updatedCellular?.maxBitrateKbps)
    }

    @Test
    fun playbackQualityChipsWrapCleanlyAt200PercentFontScale() {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                NavifieldTheme(themeMode = ThemeMode.DARK) {
                    SettingsScreenContent(
                        state =
                            SettingsUiState(
                                serverConfig = ServerConfig("https://music.example.com", "alex"),
                                themeMode = ThemeMode.DARK,
                            ),
                        onNavigateBack = {},
                        onEditServer = {},
                        onThemeModeSelected = {},
                        onRequestDisconnect = {},
                        onDismissDisconnectDialog = {},
                        onClearAllSecretsToggled = {},
                        onConfirmDisconnect = {},
                        playbackQualitySlot = {
                            PlaybackQualitySettingsSection(
                                wifiQuality =
                                    StreamQualityConfig(
                                        mode = StreamQualityConfig.Mode.TRANSCODED,
                                        codec = AudioCodec.OPUS,
                                        maxBitrateKbps = 192,
                                    ),
                                cellularQuality =
                                    StreamQualityConfig(
                                        mode = StreamQualityConfig.Mode.TRANSCODED,
                                        codec = AudioCodec.MP3,
                                        maxBitrateKbps = 320,
                                    ),
                                onWifiQualityUpdate = {},
                                onCellularQualityUpdate = {},
                            )
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("wifi_mode_ORIGINAL_RAW").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("wifi_codec_OPUS").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("wifi_bitrate_320").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cellular_codec_MP3").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cellular_bitrate_128").performScrollTo().assertIsDisplayed()
    }
}
