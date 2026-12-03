package com.navifield.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.navifield.domain.model.AudioCodec
import com.navifield.domain.model.StreamQualityConfig
import com.navifield.domain.repository.PlaybackSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val ALLOWED_TRANSCODE_CODECS = setOf(AudioCodec.OPUS, AudioCodec.MP3, AudioCodec.AAC)
private val ALLOWED_BITRATES_KBPS = setOf(128, 192, 256, 320)

/**
 * Jetpack DataStore implementation of [PlaybackSettingsRepository] for Wi-Fi & Cellular stream quality presets.
 */
class DataStorePlaybackSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : PlaybackSettingsRepository {
    override fun observeWifiStreamQuality(): Flow<StreamQualityConfig> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
                readConfig(
                    prefs = prefs,
                    modeKey = KEY_WIFI_MODE,
                    codecKey = KEY_WIFI_CODEC,
                    bitrateKey = KEY_WIFI_BITRATE_KBPS,
                    defaultConfig = DEFAULT_WIFI_QUALITY,
                )
            }
            .distinctUntilChanged()

    override suspend fun setWifiStreamQuality(config: StreamQualityConfig) {
        updateWifiStreamQuality { config }
    }

    override suspend fun updateWifiStreamQuality(transform: (StreamQualityConfig) -> StreamQualityConfig) {
        dataStore.edit { prefs ->
            val current =
                readConfig(
                    prefs = prefs,
                    modeKey = KEY_WIFI_MODE,
                    codecKey = KEY_WIFI_CODEC,
                    bitrateKey = KEY_WIFI_BITRATE_KBPS,
                    defaultConfig = DEFAULT_WIFI_QUALITY,
                )
            val normalized = normalizeConfig(transform(current))
            prefs[KEY_WIFI_MODE] = normalized.mode.name
            prefs[KEY_WIFI_CODEC] = normalized.codec.name
            prefs[KEY_WIFI_BITRATE_KBPS] = normalized.maxBitrateKbps
        }
    }

    override fun observeCellularStreamQuality(): Flow<StreamQualityConfig> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
                readConfig(
                    prefs = prefs,
                    modeKey = KEY_CELLULAR_MODE,
                    codecKey = KEY_CELLULAR_CODEC,
                    bitrateKey = KEY_CELLULAR_BITRATE_KBPS,
                    defaultConfig = DEFAULT_CELLULAR_QUALITY,
                )
            }
            .distinctUntilChanged()

    override suspend fun setCellularStreamQuality(config: StreamQualityConfig) {
        updateCellularStreamQuality { config }
    }

    override suspend fun updateCellularStreamQuality(transform: (StreamQualityConfig) -> StreamQualityConfig) {
        dataStore.edit { prefs ->
            val current =
                readConfig(
                    prefs = prefs,
                    modeKey = KEY_CELLULAR_MODE,
                    codecKey = KEY_CELLULAR_CODEC,
                    bitrateKey = KEY_CELLULAR_BITRATE_KBPS,
                    defaultConfig = DEFAULT_CELLULAR_QUALITY,
                )
            val normalized = normalizeConfig(transform(current))
            prefs[KEY_CELLULAR_MODE] = normalized.mode.name
            prefs[KEY_CELLULAR_CODEC] = normalized.codec.name
            prefs[KEY_CELLULAR_BITRATE_KBPS] = normalized.maxBitrateKbps
        }
    }

    private fun readConfig(
        prefs: Preferences,
        modeKey: Preferences.Key<String>,
        codecKey: Preferences.Key<String>,
        bitrateKey: Preferences.Key<Int>,
        defaultConfig: StreamQualityConfig,
    ): StreamQualityConfig {
        val rawMode = prefs[modeKey]
        val rawCodec = prefs[codecKey]
        val rawBitrate = prefs[bitrateKey]

        val mode = StreamQualityConfig.Mode.entries.firstOrNull { it.name == rawMode } ?: defaultConfig.mode
        val codec =
            AudioCodec.entries
                .firstOrNull { it.name == rawCodec && it in ALLOWED_TRANSCODE_CODECS }
                ?: defaultConfig.codec
        val bitrate = rawBitrate?.takeIf { it in ALLOWED_BITRATES_KBPS } ?: defaultConfig.maxBitrateKbps
        return StreamQualityConfig(mode = mode, codec = codec, maxBitrateKbps = bitrate)
    }

    private fun normalizeConfig(config: StreamQualityConfig): StreamQualityConfig =
        StreamQualityConfig(
            mode = config.mode,
            codec = if (config.codec in ALLOWED_TRANSCODE_CODECS) config.codec else AudioCodec.OPUS,
            maxBitrateKbps = if (config.maxBitrateKbps in ALLOWED_BITRATES_KBPS) config.maxBitrateKbps else 192,
        )

    companion object {
        val DEFAULT_WIFI_QUALITY =
            StreamQualityConfig(
                mode = StreamQualityConfig.Mode.ORIGINAL_RAW,
                codec = AudioCodec.OPUS,
                maxBitrateKbps = 192,
            )

        val DEFAULT_CELLULAR_QUALITY =
            StreamQualityConfig(
                mode = StreamQualityConfig.Mode.TRANSCODED,
                codec = AudioCodec.OPUS,
                maxBitrateKbps = 192,
            )

        private val KEY_WIFI_MODE = stringPreferencesKey("wifi_stream_mode")
        private val KEY_WIFI_CODEC = stringPreferencesKey("wifi_stream_codec")
        private val KEY_WIFI_BITRATE_KBPS = intPreferencesKey("wifi_stream_bitrate_kbps")
        private val KEY_CELLULAR_MODE = stringPreferencesKey("cellular_stream_mode")
        private val KEY_CELLULAR_CODEC = stringPreferencesKey("cellular_stream_codec")
        private val KEY_CELLULAR_BITRATE_KBPS = intPreferencesKey("cellular_stream_bitrate_kbps")
    }
}
