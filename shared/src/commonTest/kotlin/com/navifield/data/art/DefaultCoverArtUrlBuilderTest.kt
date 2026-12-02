package com.navifield.data.art

import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.SecretStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DefaultCoverArtUrlBuilderTest {
    @Test
    fun cacheKeyIsInvariantAcrossRandomAuthSaltsAndSizeBuckets() =
        runTest {
            var counter = 0
            val rotatingSigner =
                DefaultSubsonicAuthSigner(
                    SaltGenerator {
                        counter++
                        "salt$counter"
                    },
                )
            val prefs = FakePrefs(ServerConfig(baseUrl = "https://music.example.com", username = "alex"))
            val secrets = FakeSecrets("secret-pw")
            val builder = DefaultCoverArtUrlBuilder(prefs, secrets, rotatingSigner)

            val url1 = builder.buildUrl("al-42", CoverArtSizeBucket.CARD)
            val url2 = builder.buildUrl("al-42", CoverArtSizeBucket.CARD)

            assertNotNull(url1)
            assertNotNull(url2)
            assertNotEquals(url1, url2)
            assertTrue(url1.startsWith("https://music.example.com/rest/getCoverArt?"))
            assertTrue(url1.contains("id=al-42"))
            assertTrue(url1.contains("size=512"))
            assertTrue(url2.contains("s=salt2"))

            assertEquals("cover_al-42_256", builder.cacheKey("al-42", CoverArtSizeBucket.THUMB))
            assertEquals("cover_al-42_512", builder.cacheKey("al-42", CoverArtSizeBucket.CARD))
            assertEquals("cover_al-42_1024", builder.cacheKey("al-42", CoverArtSizeBucket.HERO))
        }

    @Test
    fun buildUrlReturnsNullWhenServerConfigOrPasswordIsMissing() =
        runTest {
            val signer = DefaultSubsonicAuthSigner(SaltGenerator { "salt1111" })
            val noConfigBuilder =
                DefaultCoverArtUrlBuilder(
                    preferencesRepository = FakePrefs(null),
                    secretStore = FakeSecrets("secret-pw"),
                    authSigner = signer,
                )
            val noPasswordBuilder =
                DefaultCoverArtUrlBuilder(
                    preferencesRepository = FakePrefs(ServerConfig("https://music.example.com", "alex")),
                    secretStore = FakeSecrets(null),
                    authSigner = signer,
                )

            assertNull(noConfigBuilder.buildUrl("al-1", CoverArtSizeBucket.THUMB))
            assertNull(noPasswordBuilder.buildUrl("al-1", CoverArtSizeBucket.THUMB))
            assertEquals("cover_al-1_256", noConfigBuilder.cacheKey("al-1", CoverArtSizeBucket.THUMB))
        }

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
