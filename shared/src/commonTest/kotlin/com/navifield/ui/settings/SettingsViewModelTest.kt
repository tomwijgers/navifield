package com.navifield.ui.settings

import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.AudioCodec
import com.navifield.domain.model.ConnectionTestResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.StreamQualityConfig
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.SyncSummary
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.AuthRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.PlaybackSettingsRepository
import com.navifield.domain.repository.ScrobbleRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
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
    fun themeSelectionUpdatesPreferencesAndDisconnectDialogPropagatesClearAllSecrets() =
        runTest(testDispatcher) {
            val prefsRepo = FakePrefsRepo(ServerConfig(baseUrl = "https://music.example.com", username = "alex"))
            val authRepo = FakeAuthRepo(prefsRepo)
            val syncRepo = FakeCatalogSyncRepo()
            val viewModel =
                SettingsViewModel(
                    authRepository = authRepo,
                    preferencesRepository = prefsRepo,
                    catalogSyncRepository = syncRepo,
                    dispatchers = dispatchers,
                    playbackSettingsRepository = FakePlaybackSettingsRepo(),
                )
            advanceUntilIdle()

            assertEquals(ThemeMode.DARK, viewModel.uiState.value.themeMode)
            assertEquals("https://music.example.com", viewModel.uiState.value.serverConfig?.baseUrl)

            viewModel.onThemeModeSelected(ThemeMode.LIGHT)
            advanceUntilIdle()
            assertEquals(ThemeMode.LIGHT, viewModel.uiState.value.themeMode)

            viewModel.onRequestDisconnect()
            assertTrue(viewModel.uiState.value.showDisconnectDialog)
            assertFalse(viewModel.uiState.value.clearAllSecretsChecked)

            viewModel.onClearAllSecretsToggled(true)
            assertTrue(viewModel.uiState.value.clearAllSecretsChecked)

            viewModel.events.test {
                viewModel.onConfirmDisconnect()
                advanceUntilIdle()
                assertEquals(SettingsEvent.Disconnected, awaitItem())
            }

            assertEquals(true, authRepo.lastDisconnectClearAllSecrets)
            assertFalse(viewModel.uiState.value.showDisconnectDialog)
        }

    @Test
    fun duplicateDisconnectConfirmationCallsWhileInFlightAreIgnored() =
        runTest(testDispatcher) {
            val disconnectGate = CompletableDeferred<Unit>()
            val prefsRepo = FakePrefsRepo(ServerConfig(baseUrl = "https://music.example.com", username = "alex"))
            val authRepo = FakeAuthRepo(prefsRepo, disconnectDeferred = disconnectGate)
            val syncRepo = FakeCatalogSyncRepo()
            val viewModel =
                SettingsViewModel(
                    authRepository = authRepo,
                    preferencesRepository = prefsRepo,
                    catalogSyncRepository = syncRepo,
                    dispatchers = dispatchers,
                    playbackSettingsRepository = FakePlaybackSettingsRepo(),
                )
            advanceUntilIdle()

            viewModel.onRequestDisconnect()
            viewModel.onConfirmDisconnect()
            testScheduler.runCurrent()
            assertTrue(viewModel.uiState.value.isDisconnecting)
            viewModel.onConfirmDisconnect()
            testScheduler.runCurrent()

            disconnectGate.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, authRepo.disconnectCalls)
            assertFalse(viewModel.uiState.value.isDisconnecting)
        }

    @Test
    fun syncNowTriggersCatalogSyncAndUpdatesSyncStatusText() =
        runTest(testDispatcher) {
            val prefsRepo = FakePrefsRepo(ServerConfig(baseUrl = "https://music.example.com", username = "alex"))
            val authRepo = FakeAuthRepo(prefsRepo)
            val syncRepo = FakeCatalogSyncRepo()
            val viewModel =
                SettingsViewModel(
                    authRepository = authRepo,
                    preferencesRepository = prefsRepo,
                    catalogSyncRepository = syncRepo,
                    dispatchers = dispatchers,
                    playbackSettingsRepository = FakePlaybackSettingsRepo(),
                )
            advanceUntilIdle()

            syncRepo.statusFlow.value = SyncStatus.Syncing(completedAlbums = 3, totalAlbums = 10)
            testScheduler.runCurrent()
            assertTrue(viewModel.uiState.value.isSyncing)
            assertTrue(viewModel.uiState.value.syncStatusText?.contains("3") == true)

            // Duplicate sync while active should be ignored cleanly.
            viewModel.onSyncNow()
            advanceUntilIdle()
            assertEquals(0, syncRepo.syncCalls)

        val summary =
            SyncSummary(
                artistCount = 4,
                albumCount = 10,
                trackCount = 95,
                playlistCount = 2,
                genreCount = 3,
                wasIncremental = false,
                syncedAt = Instant.parse("2026-02-01T12:00:00Z"),
            )
            syncRepo.statusFlow.value = SyncStatus.Success(summary)
            testScheduler.runCurrent()
            assertFalse(viewModel.uiState.value.isSyncing)
            assertNotNull(viewModel.uiState.value.syncStatusText)

            viewModel.onSyncNow()
            advanceUntilIdle()
            assertEquals(1, syncRepo.syncCalls)
        }

    @Test
    fun streamQualityPresetsObserveAndUpdatePlaybackSettingsRepository() =
        runTest(testDispatcher) {
            val prefsRepo = FakePrefsRepo(ServerConfig(baseUrl = "https://music.example.com", username = "alex"))
            val authRepo = FakeAuthRepo(prefsRepo)
            val syncRepo = FakeCatalogSyncRepo()
            val playbackSettingsRepo = FakePlaybackSettingsRepo()
            val viewModel =
                SettingsViewModel(
                    authRepository = authRepo,
                    preferencesRepository = prefsRepo,
                    catalogSyncRepository = syncRepo,
                    dispatchers = dispatchers,
                    playbackSettingsRepository = playbackSettingsRepo,
                )
            advanceUntilIdle()

            assertEquals(StreamQualityConfig(StreamQualityConfig.Mode.ORIGINAL_RAW), viewModel.uiState.value.wifiStreamQuality)
            assertEquals(
                StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.OPUS, 192),
                viewModel.uiState.value.cellularStreamQuality,
            )

            val newWifi = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.AAC, 256)
            val newCellular = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.MP3, 320)
            viewModel.onWifiStreamQualityChanged(newWifi)
            viewModel.onCellularStreamQualityChanged(newCellular)
            advanceUntilIdle()

            assertEquals(newWifi, viewModel.uiState.value.wifiStreamQuality)
            assertEquals(newCellular, viewModel.uiState.value.cellularStreamQuality)

            // Concurrent rapid functional updates apply against latest state without dropping either change.
            viewModel.onCellularStreamQualityUpdated { it.copy(codec = AudioCodec.AAC) }
            viewModel.onCellularStreamQualityUpdated { it.copy(maxBitrateKbps = 128) }
            advanceUntilIdle()
            assertEquals(
                StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.AAC, 128),
                viewModel.uiState.value.cellularStreamQuality,
            )
        }

    @Test
    fun syncNowUsingExternalSyncScopeSurvivesViewModelClear() =
        runTest(testDispatcher) {
            val prefsRepo = FakePrefsRepo(ServerConfig(baseUrl = "https://music.example.com", username = "alex"))
            val authRepo = FakeAuthRepo(prefsRepo)
            val syncGate = CompletableDeferred<Unit>()
            val syncRepo = FakeCatalogSyncRepo(syncDeferred = syncGate)
            val appScope = CoroutineScope(SupervisorJob() + testDispatcher)
            val store = ViewModelStore()
            val viewModel =
                SettingsViewModel(
                    authRepository = authRepo,
                    preferencesRepository = prefsRepo,
                    catalogSyncRepository = syncRepo,
                    dispatchers = dispatchers,
                    syncScope = appScope,
                    playbackSettingsRepository = FakePlaybackSettingsRepo(),
                )
            store.put("settings", viewModel)
            advanceUntilIdle()

            viewModel.onSyncNow()
            testScheduler.runCurrent()
            store.clear() // Simulates user navigating Back out of Settings mid-sync
            testScheduler.runCurrent()

            syncGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, syncRepo.syncCalls)
            assertIsSummarySuccess(syncRepo.statusFlow.value)
        }

    @Test
    fun themeOrDisconnectFailureSurfacesTypedErrorInUiState() =
        runTest(testDispatcher) {
            val failingPrefsRepo =
                object : AppPreferencesRepository {
                    val serverConfig = MutableStateFlow<ServerConfig?>(ServerConfig("https://music.example.com", "alex"))
                    val themeMode = MutableStateFlow(ThemeMode.DARK)

                    override fun observeServerConfig(): Flow<ServerConfig?> = serverConfig
                    override suspend fun saveServerConfig(config: ServerConfig) = Unit
                    override suspend fun clearServerConfig() = Unit
                    override fun observeThemeMode(): Flow<ThemeMode> = themeMode
                    override suspend fun setThemeMode(mode: ThemeMode) {
                        throw IllegalStateException("Disk write failed")
                    }
                }
            val failingAuthRepo =
                object : AuthRepository {
                    override suspend fun testConnection(baseUrl: String, username: String, password: String): AppResult<ConnectionTestResult> =
                        AppResult.Failure(DomainError.NetworkUnavailable)
                    override suspend fun saveConnection(config: ServerConfig, password: String) = Unit
                    override suspend fun disconnect(clearAllSecrets: Boolean) {
                        throw IllegalStateException("Disconnect failed")
                    }
                    override fun observeServerConfig(): Flow<ServerConfig?> = failingPrefsRepo.serverConfig
                }
            val viewModel =
                SettingsViewModel(
                    authRepository = failingAuthRepo,
                    preferencesRepository = failingPrefsRepo,
                    catalogSyncRepository = FakeCatalogSyncRepo(),
                    dispatchers = dispatchers,
                    playbackSettingsRepository = FakePlaybackSettingsRepo(),
                )
            advanceUntilIdle()

            viewModel.onThemeModeSelected(ThemeMode.LIGHT)
            advanceUntilIdle()
            assertNotNull(viewModel.uiState.value.error)

            viewModel.onRequestDisconnect()
            assertEquals(null, viewModel.uiState.value.error)

            viewModel.onConfirmDisconnect()
            advanceUntilIdle()
            assertNotNull(viewModel.uiState.value.error)
            assertFalse(viewModel.uiState.value.isDisconnecting)
        }

    @Test
    fun scrobblingSettingsObserveToggleAndManualFlushWithInFlightGuard() =
        runTest(testDispatcher) {
            val prefsRepo = FakePrefsRepo(ServerConfig(baseUrl = "https://music.example.com", username = "alex"))
            val authRepo = FakeAuthRepo(prefsRepo)
            val syncRepo = FakeCatalogSyncRepo()
            val flushGate = CompletableDeferred<AppResult<Int>>()
            val scrobbleRepo = FakeScrobbleRepo(flushDeferred = flushGate)
            scrobbleRepo.pendingCount.value = 3
            val viewModel =
                SettingsViewModel(
                    authRepository = authRepo,
                    preferencesRepository = prefsRepo,
                    catalogSyncRepository = syncRepo,
                    dispatchers = dispatchers,
                    playbackSettingsRepository = FakePlaybackSettingsRepo(),
                    scrobbleRepository = scrobbleRepo,
                )
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.scrobblingEnabled)
            assertEquals(3, viewModel.uiState.value.pendingScrobbleCount)

            viewModel.onScrobblingEnabledChanged(false)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.scrobblingEnabled)

            viewModel.onScrobblingEnabledChanged(true)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.scrobblingEnabled)

            viewModel.onFlushScrobblesNow()
            viewModel.onFlushScrobblesNow()
            testScheduler.runCurrent()
            assertTrue(viewModel.uiState.value.isFlushingScrobbles)
            viewModel.onFlushScrobblesNow()
            testScheduler.runCurrent()

            flushGate.complete(AppResult.Success(3))
            advanceUntilIdle()

            assertEquals(1, scrobbleRepo.flushCalls)
            assertFalse(viewModel.uiState.value.isFlushingScrobbles)
            assertEquals(0, viewModel.uiState.value.pendingScrobbleCount)
            assertTrue(viewModel.uiState.value.scrobbleStatusText?.contains("3") == true)

            // Pending count growing or toggling scrobbling resets scrobbleStatusText automatically
            scrobbleRepo.pendingCount.value = 1
            testScheduler.runCurrent()
            assertEquals(null, viewModel.uiState.value.scrobbleStatusText)
        }

    @Test
    fun scrobblingToggleChangeClearsExistingScrobbleStatusText() =
        runTest(testDispatcher) {
            val prefsRepo = FakePrefsRepo(ServerConfig(baseUrl = "https://music.example.com", username = "alex"))
            val authRepo = FakeAuthRepo(prefsRepo)
            val syncRepo = FakeCatalogSyncRepo()
            val scrobbleRepo = FakeScrobbleRepo(flushDeferred = CompletableDeferred(AppResult.Success(1)))
            val viewModel =
                SettingsViewModel(
                    authRepository = authRepo,
                    preferencesRepository = prefsRepo,
                    catalogSyncRepository = syncRepo,
                    dispatchers = dispatchers,
                    playbackSettingsRepository = FakePlaybackSettingsRepo(),
                    scrobbleRepository = scrobbleRepo,
                )
            advanceUntilIdle()

            viewModel.onFlushScrobblesNow()
            advanceUntilIdle()
            assertNotNull(viewModel.uiState.value.scrobbleStatusText)

            viewModel.onScrobblingEnabledChanged(false)
            advanceUntilIdle()
            assertEquals(null, viewModel.uiState.value.scrobbleStatusText)
        }

    @Test
    fun scrobblingFlushFailureAndToggleErrorSurfaceInUiState() =
        runTest(testDispatcher) {
            val prefsRepo = FakePrefsRepo(ServerConfig(baseUrl = "https://music.example.com", username = "alex"))
            val authRepo = FakeAuthRepo(prefsRepo)
            val syncRepo = FakeCatalogSyncRepo()
            val scrobbleRepo =
                FakeScrobbleRepo(
                    failSetEnabled = true,
                    flushDeferred = CompletableDeferred(AppResult.Failure(DomainError.NetworkUnavailable)),
                )
            scrobbleRepo.pendingCount.value = 2
            val viewModel =
                SettingsViewModel(
                    authRepository = authRepo,
                    preferencesRepository = prefsRepo,
                    catalogSyncRepository = syncRepo,
                    dispatchers = dispatchers,
                    playbackSettingsRepository = FakePlaybackSettingsRepo(),
                    scrobbleRepository = scrobbleRepo,
                )
            advanceUntilIdle()

            viewModel.onScrobblingEnabledChanged(false)
            advanceUntilIdle()
            assertNotNull(viewModel.uiState.value.error)

            viewModel.onFlushScrobblesNow()
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isFlushingScrobbles)
            assertEquals(DomainError.NetworkUnavailable, viewModel.uiState.value.error)
        }

    private fun assertIsSummarySuccess(status: SyncStatus) {
        assertTrue(status is SyncStatus.Success)
    }

    private class FakeCatalogSyncRepo(
        private val syncDeferred: CompletableDeferred<Unit>? = null,
    ) : CatalogSyncRepository {
        val statusFlow = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
        var syncCalls = 0

        override fun observeSyncStatus(): Flow<SyncStatus> = statusFlow

        override suspend fun syncCatalog(forceFull: Boolean): AppResult<SyncSummary> {
            syncCalls++
            statusFlow.value = SyncStatus.Syncing(completedAlbums = 0, totalAlbums = 1)
            syncDeferred?.await()
            val summary = SyncSummary(1, 1, 1, 0, 1, wasIncremental = false, syncedAt = Instant.parse("2026-02-01T12:00:00Z"))
            statusFlow.value = SyncStatus.Success(summary)
            return AppResult.Success(summary)
        }
    }

    private class FakePrefsRepo(
        initialConfig: ServerConfig?,
    ) : AppPreferencesRepository {
        val serverConfig = MutableStateFlow(initialConfig)
        val themeMode = MutableStateFlow(ThemeMode.DARK)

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

    private class FakeAuthRepo(
        private val prefs: FakePrefsRepo,
        private val disconnectDeferred: CompletableDeferred<Unit>? = null,
    ) : AuthRepository {
        var lastDisconnectClearAllSecrets: Boolean? = null
        var disconnectCalls = 0

        override suspend fun testConnection(
            baseUrl: String,
            username: String,
            password: String,
        ): AppResult<ConnectionTestResult> = AppResult.Failure(DomainError.NetworkUnavailable)

        override suspend fun saveConnection(
            config: ServerConfig,
            password: String,
        ) {
            prefs.saveServerConfig(config)
        }

        override suspend fun disconnect(clearAllSecrets: Boolean) {
            disconnectCalls++
            disconnectDeferred?.await()
            lastDisconnectClearAllSecrets = clearAllSecrets
            prefs.clearServerConfig()
        }

        override fun observeServerConfig(): Flow<ServerConfig?> = prefs.observeServerConfig()
    }

    private class FakePlaybackSettingsRepo : PlaybackSettingsRepository {
        val wifi = MutableStateFlow(StreamQualityConfig(StreamQualityConfig.Mode.ORIGINAL_RAW))
        val cellular = MutableStateFlow(StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.OPUS, 192))

        override fun observeWifiStreamQuality(): Flow<StreamQualityConfig> = wifi

        override suspend fun setWifiStreamQuality(config: StreamQualityConfig) {
            wifi.value = config
        }

        override suspend fun updateWifiStreamQuality(transform: (StreamQualityConfig) -> StreamQualityConfig) {
            wifi.value = transform(wifi.value)
        }

        override fun observeCellularStreamQuality(): Flow<StreamQualityConfig> = cellular

        override suspend fun setCellularStreamQuality(config: StreamQualityConfig) {
            cellular.value = config
        }

        override suspend fun updateCellularStreamQuality(transform: (StreamQualityConfig) -> StreamQualityConfig) {
            cellular.value = transform(cellular.value)
        }
    }

    private class FakeScrobbleRepo(
        private val failSetEnabled: Boolean = false,
        private val flushDeferred: CompletableDeferred<AppResult<Int>> = CompletableDeferred(AppResult.Success(0)),
    ) : ScrobbleRepository {
        val enabledFlow = MutableStateFlow(true)
        val pendingCount = MutableStateFlow(0)
        var flushCalls = 0

        override fun observePendingScrobbleCount(): Flow<Int> = pendingCount

        override fun observeScrobblingEnabled(): Flow<Boolean> = enabledFlow

        override suspend fun setScrobblingEnabled(enabled: Boolean) {
            if (failSetEnabled) {
                throw IllegalStateException("DataStore failed")
            }
            enabledFlow.value = enabled
        }

        override suspend fun submitNowPlaying(trackId: String) = Unit

        override suspend fun submitCompletedScrobble(
            trackId: String,
            timestamp: Instant,
        ) = Unit

        override suspend fun flushPendingScrobbles(): AppResult<Int> {
            flushCalls++
            val result = flushDeferred.await()
            if (result is AppResult.Success) {
                pendingCount.value = 0
            }
            return result
        }
    }
}
