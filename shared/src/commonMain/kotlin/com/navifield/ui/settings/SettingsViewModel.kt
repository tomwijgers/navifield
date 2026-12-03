package com.navifield.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.AudioCodec
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.StreamQualityConfig
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.AuthRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.PlaybackSettingsRepository
import com.navifield.domain.repository.ScrobbleRepository
import com.navifield.ui.components.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val serverConfig: ServerConfig? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val wifiStreamQuality: StreamQualityConfig = StreamQualityConfig(StreamQualityConfig.Mode.ORIGINAL_RAW),
    val cellularStreamQuality: StreamQualityConfig =
        StreamQualityConfig(
            mode = StreamQualityConfig.Mode.TRANSCODED,
            codec = AudioCodec.OPUS,
            maxBitrateKbps = 192,
        ),
    val syncStatus: SyncStatus = SyncStatus.Idle,
    val isSyncing: Boolean = false,
    val syncStatusText: String? = null,
    val scrobblingEnabled: Boolean = true,
    val pendingScrobbleCount: Int = 0,
    val isFlushingScrobbles: Boolean = false,
    val scrobbleStatusText: String? = null,
    val isDisconnecting: Boolean = false,
    val showDisconnectDialog: Boolean = false,
    val clearAllSecretsChecked: Boolean = false,
    val error: DomainError? = null,
)

sealed interface SettingsEvent {
    data object Disconnected : SettingsEvent
}

/**
 * ViewModel managing active server info, catalog sync triggers, appearance theme selection,
 * streaming quality presets, and disconnect.
 */
class SettingsViewModel(
    private val authRepository: AuthRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val catalogSyncRepository: CatalogSyncRepository,
    private val dispatchers: AppDispatchers,
    private val playbackSettingsRepository: PlaybackSettingsRepository,
    private val syncScope: CoroutineScope? = null,
    private val scrobbleRepository: ScrobbleRepository? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events: Flow<SettingsEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            val scrobblingEnabledFlow =
                scrobbleRepository?.observeScrobblingEnabled() ?: flowOf(true)
            val pendingScrobblesFlow =
                scrobbleRepository?.observePendingScrobbleCount() ?: flowOf(0)
            val playbackQualityFlow =
                combine(
                    playbackSettingsRepository.observeWifiStreamQuality(),
                    playbackSettingsRepository.observeCellularStreamQuality(),
                ) { wifi, cellular -> wifi to cellular }
            val scrobblingStateFlow =
                combine(scrobblingEnabledFlow, pendingScrobblesFlow) { enabled, pending -> enabled to pending }
            combine(
                authRepository.observeServerConfig(),
                preferencesRepository.observeThemeMode(),
                catalogSyncRepository.observeSyncStatus(),
                playbackQualityFlow,
                scrobblingStateFlow,
            ) { serverConfig, themeMode, syncStatus, qualityPair, scrobblePair ->
                SettingsObservedData(
                    serverConfig = serverConfig,
                    themeMode = themeMode,
                    syncStatus = syncStatus,
                    wifiQuality = qualityPair.first,
                    cellularQuality = qualityPair.second,
                    scrobblingEnabled = scrobblePair.first,
                    pendingScrobbleCount = scrobblePair.second,
                )
            }.collect { observed ->
                _uiState.update { state ->
                    val resetScrobbleStatus =
                        observed.pendingScrobbleCount > state.pendingScrobbleCount ||
                            observed.scrobblingEnabled != state.scrobblingEnabled
                    state.copy(
                        serverConfig = observed.serverConfig,
                        themeMode = observed.themeMode,
                        wifiStreamQuality = observed.wifiQuality,
                        cellularStreamQuality = observed.cellularQuality,
                        scrobblingEnabled = observed.scrobblingEnabled,
                        pendingScrobbleCount = observed.pendingScrobbleCount,
                        scrobbleStatusText = if (resetScrobbleStatus) null else state.scrobbleStatusText,
                        syncStatus = observed.syncStatus,
                        isSyncing = observed.syncStatus is SyncStatus.Syncing,
                        syncStatusText = formatSyncStatus(observed.syncStatus),
                    )
                }
            }
        }
    }

    fun onWifiStreamQualityChanged(config: StreamQualityConfig) {
        onWifiStreamQualityUpdated { config }
    }

    fun onWifiStreamQualityUpdated(transform: (StreamQualityConfig) -> StreamQualityConfig) {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(error = null) }
            try {
                playbackSettingsRepository.updateWifiStreamQuality(transform)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        error = DomainError.ServerError(code = 0, message = "Could not save Wi-Fi streaming quality."),
                    )
                }
            }
        }
    }

    fun onCellularStreamQualityChanged(config: StreamQualityConfig) {
        onCellularStreamQualityUpdated { config }
    }

    fun onCellularStreamQualityUpdated(transform: (StreamQualityConfig) -> StreamQualityConfig) {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(error = null) }
            try {
                playbackSettingsRepository.updateCellularStreamQuality(transform)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        error = DomainError.ServerError(code = 0, message = "Could not save cellular streaming quality."),
                    )
                }
            }
        }
    }

    fun onSyncNow() {
        if (_uiState.value.isSyncing) return
        val scope = syncScope ?: viewModelScope
        scope.launch(dispatchers.io) {
            catalogSyncRepository.syncCatalog(forceFull = false)
        }
    }

    fun onScrobblingEnabledChanged(enabled: Boolean) {
        val repo = scrobbleRepository ?: return
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(error = null) }
            try {
                repo.setScrobblingEnabled(enabled)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        error = DomainError.ServerError(code = 0, message = "Could not save scrobbling setting."),
                    )
                }
            }
        }
    }

    fun onFlushScrobblesNow() {
        val repo = scrobbleRepository ?: return
        while (true) {
            val current = _uiState.value
            if (current.isFlushingScrobbles) return
            val next = current.copy(isFlushingScrobbles = true, error = null, scrobbleStatusText = null)
            if (_uiState.compareAndSet(current, next)) break
        }
        val scope = syncScope ?: viewModelScope
        scope.launch(dispatchers.io) {
            try {
                when (val result = repo.flushPendingScrobbles()) {
                    is AppResult.Success -> {
                        val flushed = result.value
                        val message =
                            if (flushed == 1) {
                                "Flushed 1 scrobble"
                            } else {
                                "Flushed $flushed scrobbles"
                            }
                        _uiState.update { it.copy(scrobbleStatusText = message) }
                    }
                    is AppResult.Failure -> {
                        _uiState.update { it.copy(error = result.error) }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        error = DomainError.ServerError(code = 0, message = "Could not flush pending scrobbles."),
                    )
                }
            } finally {
                _uiState.update { it.copy(isFlushingScrobbles = false) }
            }
        }
    }

    private fun formatSyncStatus(status: SyncStatus): String? =
        when (status) {
            SyncStatus.Idle -> null
            is SyncStatus.Syncing ->
                if (status.totalAlbums != null) {
                    "Syncing catalog (${status.completedAlbums} / ${status.totalAlbums} albums)"
                } else {
                    "Syncing catalog..."
                }
            is SyncStatus.Success ->
                "Synced ${status.summary.albumCount} albums, ${status.summary.trackCount} tracks"
            SyncStatus.Offline ->
                "Offline — showing cached library"
            is SyncStatus.Error ->
                status.error.toUserMessage()
        }

    fun onThemeModeSelected(mode: ThemeMode) {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(error = null) }
            try {
                preferencesRepository.setThemeMode(mode)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        error = DomainError.ServerError(code = 0, message = "Could not save theme preference."),
                    )
                }
            }
        }
    }

    fun onRequestDisconnect() {
        _uiState.update {
            it.copy(
                showDisconnectDialog = true,
                clearAllSecretsChecked = false,
                error = null,
            )
        }
    }

    fun onDismissDisconnectDialog() {
        _uiState.update {
            it.copy(
                showDisconnectDialog = false,
                clearAllSecretsChecked = false,
            )
        }
    }

    fun onClearAllSecretsToggled(checked: Boolean) {
        _uiState.update { it.copy(clearAllSecretsChecked = checked) }
    }

    fun onConfirmDisconnect() {
        val current = _uiState.value
        if (current.isDisconnecting) return
        val clearAll = current.clearAllSecretsChecked
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isDisconnecting = true, showDisconnectDialog = false, error = null) }
            try {
                authRepository.disconnect(clearAllSecrets = clearAll)
                _uiState.update { it.copy(clearAllSecretsChecked = false) }
                _events.send(SettingsEvent.Disconnected)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        error = DomainError.ServerError(code = 0, message = "Could not disconnect server cleanly. Please try again."),
                    )
                }
            } finally {
                _uiState.update { it.copy(isDisconnecting = false) }
            }
        }
    }

    private data class SettingsObservedData(
        val serverConfig: ServerConfig?,
        val themeMode: ThemeMode,
        val syncStatus: SyncStatus,
        val wifiQuality: StreamQualityConfig,
        val cellularQuality: StreamQualityConfig,
        val scrobblingEnabled: Boolean,
        val pendingScrobbleCount: Int,
    )
}
