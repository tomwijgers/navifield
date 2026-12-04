package com.navifield.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.navifield.domain.model.AudioCodec
import com.navifield.domain.model.StreamQualityConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackSettingsMappingTest {
    @Test
    fun defaultsToOriginalRawOnWifiAndOpus192OnCellular() =
        runTest {
            val dataStore = InMemoryPreferencesDataStore()
            val repo = DataStorePlaybackSettingsRepository(dataStore)

            assertEquals(
                StreamQualityConfig(mode = StreamQualityConfig.Mode.ORIGINAL_RAW),
                repo.observeWifiStreamQuality().first(),
            )
            assertEquals(
                StreamQualityConfig(
                    mode = StreamQualityConfig.Mode.TRANSCODED,
                    codec = AudioCodec.OPUS,
                    maxBitrateKbps = 192,
                ),
                repo.observeCellularStreamQuality().first(),
            )
        }

    @Test
    fun persistsAndReadsUpdatedWifiAndCellularPresets() =
        runTest {
            val dataStore = InMemoryPreferencesDataStore()
            val repo = DataStorePlaybackSettingsRepository(dataStore)

            val wifiUpdated = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.AAC, 256)
            val cellularUpdated = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.MP3, 320)

            repo.setWifiStreamQuality(wifiUpdated)
            repo.setCellularStreamQuality(cellularUpdated)

            assertEquals(wifiUpdated, repo.observeWifiStreamQuality().first())
            assertEquals(cellularUpdated, repo.observeCellularStreamQuality().first())

            // Sequential functional transforms compose atomically against latest persisted state.
            repo.updateCellularStreamQuality { it.copy(codec = AudioCodec.AAC) }
            repo.updateCellularStreamQuality { it.copy(maxBitrateKbps = 128) }
            assertEquals(
                StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.AAC, 128),
                repo.observeCellularStreamQuality().first(),
            )
        }

    @Test
    fun fallsBackCleanlyOnUnknownStoredEnumsAndInvalidBitrate() =
        runTest {
            val dataStore = InMemoryPreferencesDataStore()
            dataStore.updateData { prefs ->
                prefs.toMutablePreferences().apply {
                    this[stringPreferencesKey("wifi_stream_mode")] = "UNKNOWN_MODE"
                    this[stringPreferencesKey("wifi_stream_codec")] = "FLAC_INVALID"
                    this[intPreferencesKey("wifi_stream_bitrate_kbps")] = -10
                    this[stringPreferencesKey("cellular_stream_mode")] = "TRANSCODED"
                    this[stringPreferencesKey("cellular_stream_codec")] = "RAW"
                    this[intPreferencesKey("cellular_stream_bitrate_kbps")] = 999
                }
            }
            val repo = DataStorePlaybackSettingsRepository(dataStore)

            assertEquals(
                StreamQualityConfig(
                    mode = StreamQualityConfig.Mode.ORIGINAL_RAW,
                    codec = AudioCodec.OPUS,
                    maxBitrateKbps = 192,
                ),
                repo.observeWifiStreamQuality().first(),
            )
            assertEquals(
                StreamQualityConfig(
                    mode = StreamQualityConfig.Mode.TRANSCODED,
                    codec = AudioCodec.OPUS,
                    maxBitrateKbps = 192,
                ),
                repo.observeCellularStreamQuality().first(),
            )
        }

    @Test
    fun recoversToDefaultsOnDataStoreIoException() =
        runTest {
            val failingStore =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = flow { throw IOException("Disk read failure") }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                        throw IOException("Disk write failure")
                }
            val repo = DataStorePlaybackSettingsRepository(failingStore)

            assertEquals(
                StreamQualityConfig(mode = StreamQualityConfig.Mode.ORIGINAL_RAW),
                repo.observeWifiStreamQuality().first(),
            )
            assertEquals(
                StreamQualityConfig(
                    mode = StreamQualityConfig.Mode.TRANSCODED,
                    codec = AudioCodec.OPUS,
                    maxBitrateKbps = 192,
                ),
                repo.observeCellularStreamQuality().first(),
            )
        }

    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())

        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            state.updateAndGet { current -> transform(current) }
    }
}
