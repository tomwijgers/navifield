package com.navifield.di

import coil3.ImageLoader
import com.navifield.data.art.CoverArtCacheManager
import com.navifield.data.art.DefaultCoverArtUrlBuilder
import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.data.auth.SecureSaltGenerator
import com.navifield.data.dispatchers.DefaultAppDispatchers
import com.navifield.data.local.RoomTransactionRunner
import com.navifield.data.local.TransactionRunner
import com.navifield.data.network.HttpClientFactory
import com.navifield.data.network.NavidromeAuthApi
import com.navifield.data.network.NavidromeCatalogApi
import com.navifield.data.network.NavidromeFeedbackApi
import com.navifield.data.playback.DefaultStreamUrlBuilder
import com.navifield.data.playback.RemoteOnlyPlaybackSourceResolver
import com.navifield.data.preferences.DataStoreAppPreferencesRepository
import com.navifield.data.preferences.DataStorePlaybackSettingsRepository
import com.navifield.data.repository.DefaultAuthRepository
import com.navifield.data.repository.DefaultFavoritesRepository
import com.navifield.data.repository.DefaultQueueRepository
import com.navifield.data.repository.DefaultScrobbleRepository
import com.navifield.data.repository.FavoritesPreSyncHook
import com.navifield.data.repository.OfflineQueueFlusher
import com.navifield.data.repository.ReconnectSyncFlusher
import com.navifield.data.repository.RoomCatalogDetailRepository
import com.navifield.data.repository.RoomCatalogQueryRepository
import com.navifield.data.sync.CatalogLocalStore
import com.navifield.data.sync.CatalogPostAuthSyncTrigger
import com.navifield.data.sync.DefaultCatalogSyncRepository
import com.navifield.data.sync.FavoritesMutationEpochProvider
import com.navifield.data.sync.NoOpPostSyncDownloadReconciler
import com.navifield.data.sync.PostSyncDownloadReconciler
import com.navifield.data.sync.PreSyncFavoritesHook
import com.navifield.data.sync.RoomCatalogLocalStore
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.auth.SubsonicAuthSigner
import com.navifield.data.telemetry.PlaybackTelemetryHook
import com.navifield.data.telemetry.PlaybackTelemetryObserver
import com.navifield.data.telemetry.RoomTelemetryRepository
import com.navifield.data.telemetry.ScrobbleTelemetryHook
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.playback.PlaybackSourceResolver
import com.navifield.domain.playback.StreamUrlBuilder
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.AuthRepository
import com.navifield.domain.repository.CatalogDetailRepository
import com.navifield.domain.repository.CatalogQueryRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.CoverArtUrlBuilder
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.FavoritesRepository
import com.navifield.domain.repository.PlaybackSettingsRepository
import com.navifield.domain.repository.PostAuthSyncTrigger
import com.navifield.domain.repository.QueueRepository
import com.navifield.domain.repository.ScrobbleRepository
import com.navifield.domain.repository.TelemetryRepository
import com.navifield.ui.detail.AlbumDetailViewModel
import com.navifield.ui.detail.ArtistDetailViewModel
import com.navifield.ui.detail.PlaylistDetailViewModel
import com.navifield.ui.home.HomeViewModel
import com.navifield.ui.library.LibraryViewModel
import com.navifield.ui.onboarding.OnboardingViewModel
import com.navifield.ui.player.PlayerViewModel
import com.navifield.ui.player.QueueSheetViewModel
import com.navifield.ui.search.SearchViewModel
import com.navifield.ui.settings.SettingsViewModel
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

val PREFERENCES_DATASTORE_QUALIFIER = named("app_preferences_datastore")
val SECRETS_DATASTORE_QUALIFIER = named("secrets_datastore")
val APP_BACKGROUND_SCOPE_QUALIFIER = named("app_background_scope")

/**
 * Core KMP Koin module providing shared domain and data bindings.
 */
val sharedCoreModule: Module =
    module {
        single<AppDispatchers> { DefaultAppDispatchers() }
        single<CoroutineScope>(APP_BACKGROUND_SCOPE_QUALIFIER) {
            CoroutineScope(SupervisorJob() + get<AppDispatchers>().io)
        }
        single<SaltGenerator> { SecureSaltGenerator() }
        single<SubsonicAuthSigner> { DefaultSubsonicAuthSigner(saltGenerator = get()) }
        single<HttpClient> { HttpClientFactory.create() }
        single { NavidromeAuthApi(httpClient = get(), authSigner = get()) }
        single { NavidromeCatalogApi(httpClient = get(), authSigner = get()) }
        single { NavidromeFeedbackApi(httpClient = get(), authSigner = get()) }
        single<AppPreferencesRepository> {
            DataStoreAppPreferencesRepository(
                dataStore = get(PREFERENCES_DATASTORE_QUALIFIER),
            )
        }
        single<PlaybackSettingsRepository> {
            DataStorePlaybackSettingsRepository(
                dataStore = get(PREFERENCES_DATASTORE_QUALIFIER),
            )
        }
        single<StreamUrlBuilder> {
            DefaultStreamUrlBuilder(
                preferencesRepository = get(),
                secretStore = get(),
                authSigner = get(),
            )
        }
        single<PlaybackSourceResolver> {
            RemoteOnlyPlaybackSourceResolver(
                streamUrlBuilder = get(),
                playbackSettingsRepository = get(),
                connectivityObserver = get(),
            )
        }
        single {
            DefaultQueueRepository(
                playbackController = get(),
                queuePersistenceDao = get(),
                observerScope = get(APP_BACKGROUND_SCOPE_QUALIFIER),
            )
        } binds arrayOf(QueueRepository::class, DisconnectCleaner::class)
        single<PreSyncFavoritesHook> {
            FavoritesPreSyncHook(
                favoritesRepository = get(),
                offlineSyncQueueDao = get(),
                mutationEpochProvider = get(),
            )
        }
        single<PostSyncDownloadReconciler> { NoOpPostSyncDownloadReconciler() }
        single<CatalogLocalStore> {
            RoomCatalogLocalStore(
                database = get(),
                catalogDao = get(),
            )
        }
        single {
            DefaultCatalogSyncRepository(
                catalogApi = get(),
                localStore = get(),
                preferencesRepository = get(),
                secretStore = get(),
                connectivityObserver = get(),
                preSyncFavoritesHook = get(),
                postSyncDownloadReconciler = get(),
            )
        } binds arrayOf(CatalogSyncRepository::class, DisconnectCleaner::class)
        single<PostAuthSyncTrigger> {
            CatalogPostAuthSyncTrigger(
                catalogSyncRepository = get(),
                dispatchers = get(),
                backgroundScope = get(APP_BACKGROUND_SCOPE_QUALIFIER),
            )
        }
        single<CoverArtUrlBuilder> {
            DefaultCoverArtUrlBuilder(
                preferencesRepository = get(),
                secretStore = get(),
                authSigner = get(),
            )
        }
        single {
            CoverArtCacheManager(
                imageLoaderProvider = { get<ImageLoader>() },
                dispatchers = get(),
            )
        } bind DisconnectCleaner::class
        single<CatalogQueryRepository> {
            RoomCatalogQueryRepository(
                catalogQueryDao = get(),
            )
        }
        single<CatalogDetailRepository> {
            RoomCatalogDetailRepository(
                catalogDetailDao = get(),
            )
        }
        single<TelemetryRepository> {
            RoomTelemetryRepository(
                telemetryDao = get(),
            )
        }
        single<TransactionRunner> { RoomTransactionRunner(database = get()) }
        single {
            DefaultFavoritesRepository(
                feedbackApi = get(),
                catalogDao = get(),
                catalogQueryDao = get(),
                offlineSyncQueueDao = get(),
                transactionRunner = get(),
                preferencesRepository = get(),
                secretStore = get(),
                connectivityObserver = get(),
            )
        } binds arrayOf(
            FavoritesRepository::class,
            OfflineQueueFlusher::class,
            DisconnectCleaner::class,
            FavoritesMutationEpochProvider::class,
        )
        single {
            DefaultScrobbleRepository(
                feedbackApi = get(),
                offlineSyncQueueDao = get(),
                preferencesDataStore = get(PREFERENCES_DATASTORE_QUALIFIER),
                preferencesRepository = get(),
                secretStore = get(),
                connectivityObserver = get(),
            )
        } binds arrayOf(ScrobbleRepository::class, OfflineQueueFlusher::class, DisconnectCleaner::class)
        single {
            ScrobbleTelemetryHook(
                scrobbleRepository = get(),
                scrobbleScope = get(APP_BACKGROUND_SCOPE_QUALIFIER),
            )
        } bind PlaybackTelemetryHook::class
        single {
            PlaybackTelemetryObserver(
                playbackController = get(),
                telemetryRepository = get(),
                hooks = getAll<PlaybackTelemetryHook>(),
                observerScope = get(APP_BACKGROUND_SCOPE_QUALIFIER),
            )
        } bind DisconnectCleaner::class
        single {
            ReconnectSyncFlusher(
                connectivityObserver = get(),
                flushers = getAll<OfflineQueueFlusher>(),
                observerScope = get(APP_BACKGROUND_SCOPE_QUALIFIER),
            )
        } bind DisconnectCleaner::class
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
                catalogSyncRepository = get(),
                dispatchers = get(),
                syncScope = get(APP_BACKGROUND_SCOPE_QUALIFIER),
                playbackSettingsRepository = get(),
                scrobbleRepository = get(),
            )
        }
        viewModel {
            HomeViewModel(
                catalogQueryRepository = get(),
                telemetryRepository = get(),
                catalogSyncRepository = get(),
                connectivityObserver = get(),
                dispatchers = get(),
                syncScope = get(APP_BACKGROUND_SCOPE_QUALIFIER),
                favoritesRepository = get(),
            )
        }
        viewModel {
            SearchViewModel(
                catalogQueryRepository = get(),
                dispatchers = get(),
            )
        }
        viewModel {
            LibraryViewModel(
                catalogQueryRepository = get(),
                dispatchers = get(),
                catalogSyncRepository = get(),
                syncScope = get(APP_BACKGROUND_SCOPE_QUALIFIER),
            )
        }
        viewModel { (albumId: String) ->
            AlbumDetailViewModel(
                albumId = albumId,
                catalogDetailRepository = get(),
                connectivityObserver = get(),
                dispatchers = get(),
            )
        }
        viewModel { (artistId: String) ->
            ArtistDetailViewModel(
                artistId = artistId,
                catalogDetailRepository = get(),
                connectivityObserver = get(),
                dispatchers = get(),
            )
        }
        viewModel { (playlistId: String) ->
            PlaylistDetailViewModel(
                playlistId = playlistId,
                catalogDetailRepository = get(),
                connectivityObserver = get(),
                dispatchers = get(),
            )
        }
        viewModel {
            PlayerViewModel(
                playbackController = get(),
                queueRepository = get(),
                dispatchers = get(),
                onContainerStarted = get<PlaybackTelemetryObserver>()::setActiveContainer,
                favoritesRepository = get(),
            )
        }
        viewModel {
            QueueSheetViewModel(
                queueRepository = get(),
                dispatchers = get(),
            )
        }
    }

/**
 * Platform-specific Koin module binding database, encrypted secrets, and platform services.
 */
expect fun platformModule(): Module
