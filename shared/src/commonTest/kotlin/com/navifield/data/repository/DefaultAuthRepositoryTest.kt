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

    @Test
    fun disconnectRunsAllCleanersBeforeClearingConfigAndServerSwitchTriggersCleaners() =
        runTest {
            val secretStore = FakeSecretStore()
            val events = mutableListOf<String>()
            val preferences =
                object : AppPreferencesRepository {
                    private val serverConfig = MutableStateFlow<ServerConfig?>(null)
                    private val themeMode = MutableStateFlow(ThemeMode.DARK)

                    override fun observeServerConfig(): Flow<ServerConfig?> = serverConfig

                    override suspend fun saveServerConfig(config: ServerConfig) {
                        events += "saveConfig:${config.baseUrl}:${config.username}"
                        serverConfig.value = config
                    }

                    override suspend fun clearServerConfig() {
                        events += "clearConfig"
                        serverConfig.value = null
                    }

                    override fun observeThemeMode(): Flow<ThemeMode> = themeMode

                    override suspend fun setThemeMode(mode: ThemeMode) {
                        themeMode.value = mode
                    }
                }
            val cleaner1 =
                DisconnectCleaner {
                    events += "cleaner1"
                    throw IllegalStateException("cleaner1 transient failure")
                }
            val cleaner2 =
                DisconnectCleaner {
                    events += "cleaner2"
                }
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
                    disconnectCleaners = listOf(cleaner1, cleaner2),
                )

            val config1 = ServerConfig(baseUrl = "https://a.example.com", username = "alex")
            repository.saveConnection(config1, "pw1")
            // First save should not run disconnect cleaners
            assertEquals(listOf("saveConfig:https://a.example.com:alex"), events)

            // Switching server URL runs cleaners before saving new config
            events.clear()
            val config2 = ServerConfig(baseUrl = "https://b.example.com", username = "alex")
            repository.saveConnection(config2, "pw2")
            assertEquals(
                listOf("cleaner1", "cleaner2", "saveConfig:https://b.example.com:alex"),
                events,
            )

            // Disconnect runs all cleaners (even if cleaner1 throws) BEFORE clearServerConfig
            events.clear()
            repository.disconnect(clearAllSecrets = false)
            assertEquals(listOf("cleaner1", "cleaner2", "clearConfig"), events)
            assertNull(repository.observeServerConfig().first())
        }

    @Test
    fun cleanersRunSortedByPriorityWithCancelBeforeSecretClearAndStorageNotWipedOnPasswordSaveFailure() =
        runTest {
            val events = mutableListOf<String>()
            var failPasswordSave = false
            var failSecretClear = false
            val secretStore =
                object : SecretStore {
                    private var pw: String? = "pw1"
                    private var gemini: String? = "gm1"

                    override suspend fun getNavidromePassword(): String? = pw

                    override suspend fun saveNavidromePassword(password: String) {
                        events += "savePassword"
                        if (failPasswordSave) throw IllegalStateException("Keystore unavailable")
                        pw = password
                    }

                    override suspend fun clearNavidromePassword() {
                        events += "clearPassword"
                        if (failSecretClear) throw IllegalStateException("Keystore clear failed")
                        pw = null
                    }

                    override suspend fun getGeminiApiKey(): String? = gemini

                    override suspend fun saveGeminiApiKey(apiKey: String) {
                        gemini = apiKey
                    }

                    override suspend fun clearGeminiApiKey() {
                        gemini = null
                    }

                    override suspend fun clearAll() {
                        events += "clearAllSecrets"
                        if (failSecretClear) throw IllegalStateException("Keystore clear failed")
                        pw = null
                        gemini = null
                    }
                }
            val preferences = FakeAppPreferencesRepository()
            val storageCleaner =
                object : DisconnectCleaner {
                    override val priority: Int = DisconnectCleaner.PRIORITY_STORAGE

                    override suspend fun clearLocalData() {
                        events += "storageCleaner"
                    }
                }
            val cancelCleaner =
                object : DisconnectCleaner {
                    override val priority: Int = DisconnectCleaner.PRIORITY_CANCEL_WORK

                    override suspend fun clearLocalData() {
                        events += "cancelCleaner"
                    }
                }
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
            // Intentionally pass storageCleaner BEFORE cancelCleaner to verify deterministic sorting.
            val repository =
                DefaultAuthRepository(
                    authApi = api,
                    secretStore = secretStore,
                    preferencesRepository = preferences,
                    disconnectCleaners = listOf(storageCleaner, cancelCleaner),
                )

            val configA = ServerConfig(baseUrl = "https://a.example.com", username = "alex")
            val configB = ServerConfig(baseUrl = "https://b.example.com", username = "alex")
            repository.saveConnection(configA, "pw1")
            events.clear()

            // Server switch when password save fails: cancelCleaner runs, storageCleaner MUST NOT run!
            failPasswordSave = true
            var threw = false
            try {
                repository.saveConnection(configB, "pw2")
            } catch (_: IllegalStateException) {
                threw = true
            }
            assertEquals(true, threw)
            assertEquals(listOf("cancelCleaner", "savePassword"), events)
            assertEquals(configA, repository.observeServerConfig().first())

            // Server switch when password save succeeds: cancel -> savePassword -> storage -> config saved
            failPasswordSave = false
            events.clear()
            repository.saveConnection(configB, "pw2")
            assertEquals(listOf("cancelCleaner", "savePassword", "storageCleaner"), events)
            assertEquals(configB, repository.observeServerConfig().first())

            // Disconnect runs cancel -> clearPassword -> storage -> clearConfig, even if clearPassword throws!
            failSecretClear = true
            events.clear()
            repository.disconnect(clearAllSecrets = false)
            assertEquals(listOf("cancelCleaner", "clearPassword", "storageCleaner"), events)
            assertNull(repository.observeServerConfig().first())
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
