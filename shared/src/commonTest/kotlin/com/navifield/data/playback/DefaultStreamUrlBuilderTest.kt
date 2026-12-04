package com.navifield.data.playback

import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.AudioCodec
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.StreamQualityConfig
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.model.Track
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.SecretStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DefaultStreamUrlBuilderTest {
    @Test
    fun buildsRawStreamUrlWithFreshSaltedAuthAndOmitsBitrate() =
        runTest {
            var counter = 0
            val signer = DefaultSubsonicAuthSigner(SaltGenerator { "salt${++counter}" })
            val builder =
                DefaultStreamUrlBuilder(
                    preferencesRepository = FakePrefs(ServerConfig("https://music.example.com/", "alex")),
                    secretStore = FakeSecrets("secret-pw"),
                    authSigner = signer,
                )

            val rawConfig =
                StreamQualityConfig(
                    mode = StreamQualityConfig.Mode.ORIGINAL_RAW,
                    codec = AudioCodec.OPUS,
                    maxBitrateKbps = 192,
                )
            val result1 = builder.buildStreamUrl("tr-1", rawConfig)
            val result2 = builder.buildStreamUrl("tr-1", rawConfig)

            assertTrue(result1 is AppResult.Success)
            assertTrue(result2 is AppResult.Success)
            assertNotEquals(result1.value, result2.value)
            assertTrue(result1.value.startsWith("https://music.example.com/rest/stream?"))
            assertTrue(result1.value.contains("id=tr-1"))
            assertTrue(result1.value.contains("format=raw"))
            assertFalse(result1.value.contains("maxBitRate="))
            assertFalse(result1.value.contains("estimateContentLength="))
            assertTrue(result1.value.contains("u=alex"))
            assertTrue(result1.value.contains("s=salt1"))
            assertTrue(result1.value.contains("t="))
            assertTrue(result1.value.contains("v=1.16.1"))
            assertTrue(result1.value.contains("c=Navifield"))
            assertTrue(result1.value.contains("f=json"))
            assertTrue(result2.value.contains("s=salt2"))
        }

    @Test
    fun buildsTranscodedStreamUrlWithCodecBitrateAndEstimateContentLength() =
        runTest {
            val signer = DefaultSubsonicAuthSigner(SaltGenerator { "saltFixed" })
            val builder =
                DefaultStreamUrlBuilder(
                    preferencesRepository = FakePrefs(ServerConfig("http://192.168.1.50:4533", "alex")),
                    secretStore = FakeSecrets("secret-pw"),
                    authSigner = signer,
                )

            val transcoded =
                StreamQualityConfig(
                    mode = StreamQualityConfig.Mode.TRANSCODED,
                    codec = AudioCodec.OPUS,
                    maxBitrateKbps = 192,
                )
            val result = builder.buildStreamUrl("tr-99", transcoded)

            assertTrue(result is AppResult.Success)
            assertTrue(result.value.startsWith("http://192.168.1.50:4533/rest/stream?"))
            assertTrue(result.value.contains("id=tr-99"))
            assertTrue(result.value.contains("format=opus"))
            assertTrue(result.value.contains("maxBitRate=192"))
            assertTrue(result.value.contains("estimateContentLength=true"))
            assertTrue(result.value.contains("s=saltFixed"))
        }

    @Test
    fun returnsUnauthorizedWhenServerConfigOrPasswordIsMissing() =
        runTest {
            val signer = DefaultSubsonicAuthSigner(SaltGenerator { "salt1111" })
            val quality = StreamQualityConfig(mode = StreamQualityConfig.Mode.ORIGINAL_RAW)

            val missingConfig =
                DefaultStreamUrlBuilder(
                    preferencesRepository = FakePrefs(null),
                    secretStore = FakeSecrets("pw"),
                    authSigner = signer,
                )
            val missingPassword =
                DefaultStreamUrlBuilder(
                    preferencesRepository = FakePrefs(ServerConfig("https://music.example.com", "alex")),
                    secretStore = FakeSecrets(null),
                    authSigner = signer,
                )
            val blankPassword =
                DefaultStreamUrlBuilder(
                    preferencesRepository = FakePrefs(ServerConfig("https://music.example.com", "alex")),
                    secretStore = FakeSecrets(""),
                    authSigner = signer,
                )

            assertEquals(AppResult.Failure(DomainError.Unauthorized), missingConfig.buildStreamUrl("tr-1", quality))
            assertEquals(AppResult.Failure(DomainError.Unauthorized), missingPassword.buildStreamUrl("tr-1", quality))
            assertEquals(AppResult.Failure(DomainError.Unauthorized), blankPassword.buildStreamUrl("tr-1", quality))
        }

    @Test
    fun rejectsBlankTrackIdAndInvalidBaseUrlWithTypedInvalidUrlError() =
        runTest {
            val signer = DefaultSubsonicAuthSigner(SaltGenerator { "salt1111" })
            val quality = StreamQualityConfig(mode = StreamQualityConfig.Mode.TRANSCODED, maxBitrateKbps = 0)

            val blankTrackBuilder =
                DefaultStreamUrlBuilder(
                    preferencesRepository = FakePrefs(ServerConfig("https://music.example.com", "alex")),
                    secretStore = FakeSecrets("pw"),
                    authSigner = signer,
                )
            val blankUrlBuilder =
                DefaultStreamUrlBuilder(
                    preferencesRepository = FakePrefs(ServerConfig("   ", "alex")),
                    secretStore = FakeSecrets("pw"),
                    authSigner = signer,
                )

            assertTrue(blankTrackBuilder.buildStreamUrl(" ", quality) is AppResult.Failure)
            assertEquals(AppResult.Failure(DomainError.InvalidUrl("   ")), blankUrlBuilder.buildStreamUrl("tr-1", quality))
            assertEquals("OPUS 192 kbps", blankTrackBuilder.formatQualityLabel(quality))
        }

    @Test
    fun formatsQualityLabelsForRawAndTranscodedConfigs() {
        val builder =
            DefaultStreamUrlBuilder(
                preferencesRepository = FakePrefs(null),
                secretStore = FakeSecrets(null),
                authSigner = DefaultSubsonicAuthSigner(SaltGenerator { "s" }),
            )
        val raw = StreamQualityConfig(mode = StreamQualityConfig.Mode.ORIGINAL_RAW)
        val opus192 = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.OPUS, 192)
        val aac256 = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.AAC, 256)

        val flacTrack = sampleTrack(suffix = "flac", bitRateKbps = 980)
        val mp3NoBitrate = sampleTrack(suffix = "mp3", bitRateKbps = null)
        val unknownTrack = sampleTrack(suffix = null, bitRateKbps = null)

        assertEquals("FLAC 980 kbps", builder.formatQualityLabel(raw, flacTrack))
        assertEquals("MP3", builder.formatQualityLabel(raw, mp3NoBitrate))
        assertEquals("Original", builder.formatQualityLabel(raw, unknownTrack))
        assertEquals("Original", builder.formatQualityLabel(raw, null))
        assertEquals("OPUS 192 kbps", builder.formatQualityLabel(opus192, flacTrack))
        assertEquals("AAC 256 kbps", builder.formatQualityLabel(aac256, flacTrack))
    }

    private fun sampleTrack(
        suffix: String?,
        bitRateKbps: Int?,
    ) = Track(
        id = "tr-1",
        albumId = "al-1",
        artistId = "ar-1",
        title = "Track",
        artistName = "Artist",
        albumTitle = "Album",
        durationSec = 210,
        trackNumber = 1,
        discNumber = 1,
        genre = "Ambient",
        year = 2024,
        bitRateKbps = bitRateKbps,
        suffix = suffix,
        sizeBytes = 12_345L,
        coverArtId = "cov-1",
        createdAt = null,
        isStarred = false,
    )

    private class FakePrefs(config: ServerConfig?) : AppPreferencesRepository {
        private val configFlow = MutableStateFlow(config)
        private val themeFlow = MutableStateFlow(ThemeMode.DARK)

        override fun observeServerConfig(): Flow<ServerConfig?> = configFlow

        override suspend fun saveServerConfig(config: ServerConfig) {
            configFlow.value = config
        }

        override suspend fun clearServerConfig() {
            configFlow.value = null
        }

        override fun observeThemeMode(): Flow<ThemeMode> = themeFlow

        override suspend fun setThemeMode(mode: ThemeMode) {
            themeFlow.value = mode
        }
    }

    private class FakeSecrets(private val password: String?) : SecretStore {
        override suspend fun getNavidromePassword(): String? = password

        override suspend fun saveNavidromePassword(password: String) = Unit

        override suspend fun clearNavidromePassword() = Unit

        override suspend fun getGeminiApiKey(): String? = null

        override suspend fun saveGeminiApiKey(apiKey: String) = Unit

        override suspend fun clearGeminiApiKey() = Unit

        override suspend fun clearAll() = Unit
    }
}
