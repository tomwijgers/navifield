package com.navifield.data.repository

import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.data.network.HttpClientFactory
import com.navifield.data.network.NavidromeAuthApi
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.SecretStore
import com.navifield.testing.loadFixture
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class DefaultAuthRepositoryTest {
    @Test
    fun saveConnectionAndDisconnectPreservingOrClearingAllSecrets() =
        runTest {
            val secretStore = FakeSecretStore()
            val preferences = FakeAppPreferencesRepository()
            var cleanerInvocations = 0
            val cleaner = DisconnectCleaner { cleanerInvocations++ }
            val engine =
                MockEngine {
                    respond(
                        content = loadFixture("ping_success.json"),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val api =
                NavidromeAuthApi(
                    httpClient = HttpClientFactory.create(engine = engine),
                    authSigner = DefaultSubsonicAuthSigner(SaltGenerator { "fixedsalt" }),
                )
            val repository =
                DefaultAuthRepository(
                    authApi = api,
                    secretStore = secretStore,
                    preferencesRepository = preferences,
                    disconnectCleaners = listOf(cleaner),
                )

            val pingResult = repository.testConnection("https://music.example.com", "alex", "navi-pass")
            val success = assertIs<AppResult.Success<*>>(pingResult).value as com.navifield.domain.model.ConnectionTestResult

            secretStore.saveGeminiApiKey("gemini-key-keep")
            repository.saveConnection(config = success.config, password = "navi-pass")

            assertEquals(success.config, repository.observeServerConfig().first())
            assertEquals("navi-pass", secretStore.getNavidromePassword())

            // Disconnect without clearing Gemini key
            repository.disconnect(clearAllSecrets = false)
            assertNull(repository.observeServerConfig().first())
            assertNull(secretStore.getNavidromePassword())
            assertEquals("gemini-key-keep", secretStore.getGeminiApiKey())
            assertEquals(1, cleanerInvocations)

            // Re-save and disconnect with clearAllSecrets = true
            repository.saveConnection(config = success.config, password = "navi-pass-2")
            repository.disconnect(clearAllSecrets = true)
            assertNull(repository.observeServerConfig().first())
            assertNull(secretStore.getNavidromePassword())
            assertNull(secretStore.getGeminiApiKey())
            assertEquals(2, cleanerInvocations)
        }

    private class FakeSecretStore : SecretStore {
        private var navidromePassword: String? = null
        private var geminiApiKey: String? = null

        override suspend fun getNavidromePassword(): String? = navidromePassword

        override suspend fun saveNavidromePassword(password: String) {
            navidromePassword = password
        }

        override suspend fun clearNavidromePassword() {
            navidromePassword = null
        }

        override suspend fun getGeminiApiKey(): String? = geminiApiKey

        override suspend fun saveGeminiApiKey(apiKey: String) {
            geminiApiKey = apiKey
        }

        override suspend fun clearGeminiApiKey() {
            geminiApiKey = null
        }

        override suspend fun clearAll() {
            navidromePassword = null
            geminiApiKey = null
        }
    }

    private class FakeAppPreferencesRepository : AppPreferencesRepository {
        private val serverConfig = MutableStateFlow<ServerConfig?>(null)
        private val themeMode = MutableStateFlow(ThemeMode.DARK)

        override fun observeServerConfig(): Flow<ServerConfig?> = serverConfig

        override suspend fun saveServerConfig(config: ServerConfig) {
            serverConfig.value = config
        }

        override suspend fun clearServerConfig() {
            serverConfig.value = null
        }

        override fun observeThemeMode(): Flow<ThemeMode> = themeMode

        override suspend fun setThemeMode(mode: ThemeMode) {
            themeMode.value = mode
        }
    }
}
