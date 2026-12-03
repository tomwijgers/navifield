package com.navifield.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.AuthRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.ui.components.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val serverConfig: ServerConfig? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val syncStatus: SyncStatus = SyncStatus.Idle,
    val isSyncing: Boolean = false,
    val syncStatusText: String? = null,
    val isDisconnecting: Boolean = false,
    val showDisconnectDialog: Boolean = false,
    val clearAllSecretsChecked: Boolean = false,
    val error: DomainError? = null,
)

sealed interface SettingsEvent {
    data object Disconnected : SettingsEvent
}

/**
 * ViewModel managing active server info, catalog sync triggers, appearance theme selection, and disconnect.
 */
class SettingsViewModel(
    private val authRepository: AuthRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val catalogSyncRepository: CatalogSyncRepository,
    private val dispatchers: AppDispatchers,
    private val syncScope: CoroutineScope? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events: Flow<SettingsEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            combine(
                authRepository.observeServerConfig(),
                preferencesRepository.observeThemeMode(),
                catalogSyncRepository.observeSyncStatus(),
            ) { serverConfig, themeMode, syncStatus ->
                Triple(serverConfig, themeMode, syncStatus)
            }.collect { (serverConfig, themeMode, syncStatus) ->
                _uiState.update { state ->
                    state.copy(
                        serverConfig = serverConfig,
                        themeMode = themeMode,
                        syncStatus = syncStatus,
                        isSyncing = syncStatus is SyncStatus.Syncing,
                        syncStatusText = formatSyncStatus(syncStatus),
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
}
