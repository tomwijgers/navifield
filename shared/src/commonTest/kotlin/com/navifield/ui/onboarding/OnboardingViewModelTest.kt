package com.navifield.ui.onboarding

import app.cash.turbine.test
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.ConnectionTestResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.repository.AuthRepository
import com.navifield.domain.repository.PostAuthSyncTrigger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val dispatchers =
        object : AppDispatchers {
            override val io: CoroutineDispatcher = testDispatcher
            override val default: CoroutineDispatcher = testDispatcher
            override val main: CoroutineDispatcher = testDispatcher
        }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun invalidUrlWithoutSchemeShowsInlineValidationHintWithoutCallingApi() =
        runTest(testDispatcher) {
            val authRepo = FakeAuthRepository()
            val viewModel = OnboardingViewModel(authRepo, PostAuthSyncTrigger {}, dispatchers)

            viewModel.onServerUrlChanged("192.168.1.10:4533")
            viewModel.onUsernameChanged("alex")
            viewModel.onPasswordChanged("secret")
            viewModel.onTestConnection()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(0, authRepo.testConnectionCalls)
            assertNotNull(state.urlValidationError)
            assertTrue(state.urlValidationError!!.contains("http://") || state.urlValidationError!!.contains("https://"))
        }

    @Test
    fun testConnectionAndSaveAndSyncPersistConfigTriggerSyncAndEmitConnected() =
        runTest(testDispatcher) {
            val expectedConfig =
                ServerConfig(
                    baseUrl = "https://music.example.com",
                    username = "alex",
                    serverVersion = "0.54.3",
                    serverType = "navidrome",
                    openSubsonic = true,
                )
            val authRepo =
                FakeAuthRepository(
                    pingResult = AppResult.Success(ConnectionTestResult(expectedConfig, latencyMs = 42L)),
                )
            var syncTriggered = 0
            val viewModel =
                OnboardingViewModel(
                    authRepository = authRepo,
                    postAuthSyncTrigger = PostAuthSyncTrigger { syncTriggered++ },
                    dispatchers = dispatchers,
                )

            viewModel.onServerUrlChanged("https://music.example.com/")
            viewModel.onUsernameChanged("alex")
            viewModel.onPasswordChanged("secret")
            viewModel.onTestConnection()
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.error)
            assertEquals(42L, viewModel.uiState.value.testResult?.latencyMs)
            assertEquals("0.54.3", viewModel.uiState.value.testResult?.config?.serverVersion)

            viewModel.events.test {
                viewModel.onSaveAndSync()
                advanceUntilIdle()
                assertEquals(OnboardingEvent.Connected, awaitItem())
            }

            assertEquals(expectedConfig, authRepo.savedConfig)
            assertEquals("secret", authRepo.savedPassword)
            assertEquals(1, syncTriggered)
        }

    @Test
    fun editModePrefillsExistingServerUrlAndUsername() =
        runTest(testDispatcher) {
            val existing = ServerConfig(baseUrl = "http://music.lan:4533", username = "tom")
            val authRepo = FakeAuthRepository(initialConfig = existing)
            val viewModel =
                OnboardingViewModel(
                    authRepository = authRepo,
                    postAuthSyncTrigger = PostAuthSyncTrigger {},
                    dispatchers = dispatchers,
                    isEditMode = true,
                )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.isEditMode)
            assertEquals("http://music.lan:4533", state.serverUrl)
            assertEquals("tom", state.username)
        }

    @Test
    fun saveAndSyncResetsSavingFlagAndSurfacesStorageErrorWhenPersistenceThrows() =
        runTest(testDispatcher) {
            val expectedConfig = ServerConfig(baseUrl = "https://music.example.com", username = "alex")
            val authRepo =
                FakeAuthRepository(
                    pingResult = AppResult.Success(ConnectionTestResult(expectedConfig, latencyMs = 15L)),
                    throwOnSave = IllegalStateException("Keystore unavailable"),
                )
            val viewModel = OnboardingViewModel(authRepo, PostAuthSyncTrigger {}, dispatchers)

            viewModel.onServerUrlChanged("https://music.example.com")
            viewModel.onUsernameChanged("alex")
            viewModel.onPasswordChanged("secret")
            viewModel.onSaveAndSync()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isSaving)
            val error = assertIs<DomainError.ServerError>(viewModel.uiState.value.error)
            assertFalse(error.message.contains("Keystore unavailable"))
            assertTrue(error.message.contains("Could not save server credentials"))
        }

    @Test
    fun duplicateTestConnectionAndSaveClicksAreIgnoredWhileInFlight() =
        runTest(testDispatcher) {
            val expectedConfig = ServerConfig(baseUrl = "https://music.example.com", username = "alex")
            val pingGate = CompletableDeferred<AppResult<ConnectionTestResult>>()
            val authRepo = FakeAuthRepository(pingDeferred = pingGate)
            val viewModel = OnboardingViewModel(authRepo, PostAuthSyncTrigger {}, dispatchers)

            viewModel.onServerUrlChanged("https://music.example.com")
            viewModel.onUsernameChanged("alex")
            viewModel.onPasswordChanged("secret")

            viewModel.onTestConnection()
            testScheduler.runCurrent()
            assertTrue(viewModel.uiState.value.isTestingConnection)
            viewModel.onTestConnection()
            viewModel.onSaveAndSync()
            testScheduler.runCurrent()

            pingGate.complete(AppResult.Success(ConnectionTestResult(expectedConfig, latencyMs = 15L)))
            advanceUntilIdle()

            assertEquals(1, authRepo.testConnectionCalls)
            assertNull(authRepo.savedConfig)
            assertFalse(viewModel.uiState.value.isTestingConnection)
        }

    private class FakeAuthRepository(
        initialConfig: ServerConfig? = null,
        private val pingResult: AppResult<ConnectionTestResult> = AppResult.Failure(DomainError.NetworkUnavailable),
        private val pingDeferred: CompletableDeferred<AppResult<ConnectionTestResult>>? = null,
        private val throwOnSave: Throwable? = null,
    ) : AuthRepository {
        private val configFlow = MutableStateFlow(initialConfig)
        var testConnectionCalls = 0
        var savedConfig: ServerConfig? = null
        var savedPassword: String? = null

        override suspend fun testConnection(
            baseUrl: String,
            username: String,
            password: String,
        ): AppResult<ConnectionTestResult> {
            testConnectionCalls++
            return pingDeferred?.await() ?: pingResult
        }

        override suspend fun saveConnection(
            config: ServerConfig,
            password: String,
        ) {
            throwOnSave?.let { throw it }
            savedConfig = config
            savedPassword = password
            configFlow.value = config
        }

        override suspend fun disconnect(clearAllSecrets: Boolean) {
            configFlow.value = null
        }

        override fun observeServerConfig(): Flow<ServerConfig?> = configFlow
    }
}
