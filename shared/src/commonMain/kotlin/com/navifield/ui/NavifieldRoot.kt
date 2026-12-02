package com.navifield.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.ui.components.LoadingState
import com.navifield.ui.onboarding.OnboardingScreen
import com.navifield.ui.onboarding.OnboardingViewModel
import com.navifield.ui.settings.SettingsScreen
import com.navifield.ui.settings.SettingsViewModel
import com.navifield.ui.theme.NavifieldTheme
import kotlinx.coroutines.flow.combine
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private data class RootAppState(
    val serverConfig: ServerConfig?,
    val themeMode: ThemeMode,
)

/**
 * Koin-wired root entry composable bridging preferences, auth onboarding, and settings into [NavifieldApp].
 */
@Composable
fun NavifieldRoot(
    preferencesRepository: AppPreferencesRepository = koinInject(),
) {
    val initialState by produceState<RootAppState?>(initialValue = null, preferencesRepository) {
        combine(
            preferencesRepository.observeServerConfig(),
            preferencesRepository.observeThemeMode(),
        ) { config, theme ->
            RootAppState(serverConfig = config, themeMode = theme)
        }.collect { value = it }
    }

    val state = initialState
    if (state == null) {
        NavifieldTheme(themeMode = ThemeMode.DARK) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                LoadingState()
            }
        }
        return
    }

    NavifieldApp(
        isServerConfigured = state.serverConfig != null,
        themeMode = state.themeMode,
        onboardingContent = { isEditMode, onConnected, onNavigateBack ->
            val onboardingViewModel: OnboardingViewModel =
                koinViewModel(key = "onboarding_$isEditMode") {
                    parametersOf(isEditMode)
                }
            OnboardingScreen(
                viewModel = onboardingViewModel,
                onConnected = onConnected,
                onNavigateBack = onNavigateBack,
            )
        },
        settingsContent = { onNavigateBack, onEditServer, onDisconnected ->
            val settingsViewModel: SettingsViewModel = koinViewModel()
            SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = onNavigateBack,
                onEditServer = onEditServer,
                onDisconnected = onDisconnected,
            )
        },
    )
}
