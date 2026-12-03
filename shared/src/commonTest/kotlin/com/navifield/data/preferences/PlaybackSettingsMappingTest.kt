package com.navifield.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.navifield.domain.model.AudioCodec
import com.navifield.domain.model.StreamQualityConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackSettingsMappingTest {
    @Test
    fun defaultsToOriginalRawOnWifiAndOpus192OnCellular() =
        runTest {
            val file = File.createTempFile("playback_prefs_${UUID.randomUUID()}", ".preferences_pb").apply {
                delete()
            }
            val dataStore = PreferenceDataStoreFactory.createWithPath(produceFile = { file.absolutePath.toPath() })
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
            file.delete()
        }

    @Test
    fun persistsAndReadsUpdatedWifiAndCellularPresets() =
        runTest {
            val file = File.createTempFile("playback_prefs_${UUID.randomUUID()}", ".preferences_pb").apply {
                delete()
            }
            val dataStore = PreferenceDataStoreFactory.createWithPath(produceFile = { file.absolutePath.toPath() })
            val repo = DataStorePlaybackSettingsRepository(dataStore)

            val wifiUpdated = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.AAC, 256)
            val cellularUpdated = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.MP3, 320)

            repo.setWifiStreamQuality(wifiUpdated)
            repo.setCellularStreamQuality(cellularUpdated)

            assertEquals(wifiUpdated, repo.observeWifiStreamQuality().first())
            assertEquals(cellularUpdated, repo.observeCellularStreamQuality().first())
            file.delete()
        }

    @Test
    fun fallsBackCleanlyOnUnknownStoredEnumsAndInvalidBitrate() =
        runTest {
            val file = File.createTempFile("playback_prefs_${UUID.randomUUID()}", ".preferences_pb").apply {
                delete()
            }
            val dataStore = PreferenceDataStoreFactory.createWithPath(produceFile = { file.absolutePath.toPath() })
            dataStore.edit { prefs ->
                prefs[stringPreferencesKey("wifi_stream_mode")] = "UNKNOWN_MODE"
                prefs[stringPreferencesKey("wifi_stream_codec")] = "FLAC_INVALID"
                prefs[intPreferencesKey("wifi_stream_bitrate_kbps")] = -10
                prefs[stringPreferencesKey("cellular_stream_mode")] = "TRANSCODED"
                prefs[stringPreferencesKey("cellular_stream_codec")] = "RAW"
                prefs[intPreferencesKey("cellular_stream_bitrate_kbps")] = 999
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
            file.delete()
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
}
