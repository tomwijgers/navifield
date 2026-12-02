package com.navifield.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val serverConfig: ServerConfig? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val isDisconnecting: Boolean = false,
    val showDisconnectDialog: Boolean = false,
    val clearAllSecretsChecked: Boolean = false,
)

sealed interface SettingsEvent {
    data object Disconnected : SettingsEvent
}

/**
 * ViewModel managing active server info, appearance theme selection, and clean disconnect.
 */
class SettingsViewModel(
    private val authRepository: AuthRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val dispatchers: AppDispatchers,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            combine(
                authRepository.observeServerConfig(),
                preferencesRepository.observeThemeMode(),
            ) { serverConfig, themeMode ->
                serverConfig to themeMode
            }.collect { (serverConfig, themeMode) ->
                _uiState.update { state ->
                    state.copy(
                        serverConfig = serverConfig,
                        themeMode = themeMode,
                    )
                }
            }
        }
    }

    fun onThemeModeSelected(mode: ThemeMode) {
        viewModelScope.launch(dispatchers.io) {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun onRequestDisconnect() {
        _uiState.update {
            it.copy(
                showDisconnectDialog = true,
                clearAllSecretsChecked = false,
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
            _uiState.update { it.copy(isDisconnecting = true, showDisconnectDialog = false) }
            try {
                authRepository.disconnect(clearAllSecrets = clearAll)
                _uiState.update { it.copy(clearAllSecretsChecked = false) }
                _events.emit(SettingsEvent.Disconnected)
            } finally {
                _uiState.update { it.copy(isDisconnecting = false) }
            }
        }
    }
}
