package com.navifield.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.auth.ServerUrlValidator
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.ConnectionTestResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.repository.AuthRepository
import com.navifield.domain.repository.PostAuthSyncTrigger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class OnboardingUiState(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isEditMode: Boolean = false,
    val isTestingConnection: Boolean = false,
    val isSaving: Boolean = false,
    val urlValidationError: String? = null,
    val testResult: ConnectionTestResult? = null,
    val error: DomainError? = null,
)

sealed interface OnboardingEvent {
    data object Connected : OnboardingEvent
}

/**
 * ViewModel backing server setup and credential validation during onboarding or server editing.
 */
class OnboardingViewModel(
    private val authRepository: AuthRepository,
    private val postAuthSyncTrigger: PostAuthSyncTrigger,
    private val dispatchers: AppDispatchers,
    private val isEditMode: Boolean = false,
) : ViewModel() {
    private val _uiState = MutableStateFlow(OnboardingUiState(isEditMode = isEditMode))
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    private val _events = Channel<OnboardingEvent>(Channel.BUFFERED)
    val events: Flow<OnboardingEvent> = _events.receiveAsFlow()

    init {
        if (isEditMode) {
            viewModelScope.launch(dispatchers.io) {
                val existing = authRepository.observeServerConfig().firstOrNull()
                if (existing != null) {
                    _uiState.update { state ->
                        if (state.serverUrl.isBlank() && state.username.isBlank()) {
                            state.copy(serverUrl = existing.baseUrl, username = existing.username)
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    fun onServerUrlChanged(value: String) {
        _uiState.update {
            it.copy(
                serverUrl = value,
                urlValidationError = null,
                testResult = null,
                error = null,
            )
        }
    }

    fun onUsernameChanged(value: String) {
        _uiState.update { it.copy(username = value, testResult = null, error = null) }
    }

    fun onPasswordChanged(value: String) {
        _uiState.update { it.copy(password = value, testResult = null, error = null) }
    }

    fun onTogglePasswordVisibility() {
        _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun onTestConnection() {
        val current = _uiState.value
        if (current.isTestingConnection || current.isSaving) return
        val normalizedUrl = validateInputs(current) ?: return

        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isTestingConnection = true, error = null, testResult = null) }
            when (val result = authRepository.testConnection(normalizedUrl, current.username.trim(), current.password)) {
                is AppResult.Success ->
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            serverUrl = result.value.config.baseUrl,
                            testResult = result.value,
                            error = null,
                        )
                    }
                is AppResult.Failure ->
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            testResult = null,
                            error = result.error,
                        )
                    }
            }
        }
    }

    fun onSaveAndSync() {
        val current = _uiState.value
        if (current.isTestingConnection || current.isSaving) return
        val normalizedUrl = validateInputs(current) ?: return

        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isSaving = true, error = null) }
            when (val result = authRepository.testConnection(normalizedUrl, current.username.trim(), current.password)) {
                is AppResult.Success -> {
                    try {
                        withContext(NonCancellable) {
                            authRepository.saveConnection(config = result.value.config, password = current.password)
                            postAuthSyncTrigger.triggerInitialSync()
                        }
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                serverUrl = result.value.config.baseUrl,
                                testResult = result.value,
                                error = null,
                            )
                        }
                        _events.send(OnboardingEvent.Connected)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                error =
                                    DomainError.ServerError(
                                        code = 0,
                                        message = "Could not save server credentials securely. Please try again.",
                                    ),
                            )
                        }
                    }
                }
                is AppResult.Failure ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = result.error,
                        )
                    }
            }
        }
    }

    private fun validateInputs(state: OnboardingUiState): String? {
        when (val urlCheck = ServerUrlValidator.validateAndNormalize(state.serverUrl)) {
            is AppResult.Failure -> {
                _uiState.update {
                    it.copy(
                        urlValidationError = "Include http:// or https:// (for example https://music.example.com or http://192.168.1.10:4533).",
                    )
                }
                return null
            }
            is AppResult.Success -> {
                if (state.username.isBlank() || state.password.isEmpty()) {
                    _uiState.update { it.copy(error = DomainError.Unauthorized) }
                    return null
                }
                return urlCheck.value
            }
        }
    }
}
