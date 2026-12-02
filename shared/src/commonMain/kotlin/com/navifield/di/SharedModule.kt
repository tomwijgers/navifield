package com.navifield.di

import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.data.auth.SecureSaltGenerator
import com.navifield.data.dispatchers.DefaultAppDispatchers
import com.navifield.data.network.HttpClientFactory
import com.navifield.data.network.NavidromeAuthApi
import com.navifield.data.preferences.DataStoreAppPreferencesRepository
import com.navifield.data.repository.DefaultAuthRepository
import com.navifield.data.repository.NoOpPostAuthSyncTrigger
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.auth.SubsonicAuthSigner
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.AuthRepository
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.PostAuthSyncTrigger
import com.navifield.ui.onboarding.OnboardingViewModel
import com.navifield.ui.settings.SettingsViewModel
import io.ktor.client.HttpClient
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

val PREFERENCES_DATASTORE_QUALIFIER = named("app_preferences_datastore")
val SECRETS_DATASTORE_QUALIFIER = named("secrets_datastore")

/**
 * Core KMP Koin module providing shared domain and data bindings.
 */
val sharedCoreModule: Module =
    module {
        single<AppDispatchers> { DefaultAppDispatchers() }
        single<SaltGenerator> { SecureSaltGenerator() }
        single<SubsonicAuthSigner> { DefaultSubsonicAuthSigner(saltGenerator = get()) }
        single<HttpClient> { HttpClientFactory.create() }
        single { NavidromeAuthApi(httpClient = get(), authSigner = get()) }
        single<AppPreferencesRepository> {
            DataStoreAppPreferencesRepository(
                dataStore = get(PREFERENCES_DATASTORE_QUALIFIER),
            )
        }
        single<PostAuthSyncTrigger> { NoOpPostAuthSyncTrigger() }
        single<AuthRepository> {
            DefaultAuthRepository(
                authApi = get(),
                secretStore = get(),
                preferencesRepository = get(),
                disconnectCleaners = getAll<DisconnectCleaner>(),
            )
        }
        viewModel { (isEditMode: Boolean) ->
            OnboardingViewModel(
                authRepository = get(),
                postAuthSyncTrigger = get(),
                dispatchers = get(),
                isEditMode = isEditMode,
            )
        }
        viewModel {
            SettingsViewModel(
                authRepository = get(),
                preferencesRepository = get(),
                dispatchers = get(),
            )
        }
    }

/**
 * Platform-specific Koin module binding database, encrypted secrets, and platform services.
 */
expect fun platformModule(): Module
