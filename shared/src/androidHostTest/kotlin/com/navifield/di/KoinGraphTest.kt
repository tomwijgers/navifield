package com.navifield.di

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import com.navifield.data.local.NavifieldDatabase
import com.navifield.data.local.dao.OfflineSyncQueueDao
import com.navifield.data.local.dao.SchemaMetaDao
import com.navifield.data.network.NavidromeFeedbackApi
import com.navifield.data.repository.FavoritesPreSyncHook
import com.navifield.data.repository.OfflineQueueFlusher
import com.navifield.data.repository.ReconnectSyncFlusher
import com.navifield.data.sync.PreSyncFavoritesHook
import com.navifield.data.telemetry.PlaybackTelemetryObserver
import com.navifield.data.telemetry.ScrobbleTelemetryHook
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.playback.PlaybackController
import com.navifield.domain.playback.PlaybackSourceResolver
import com.navifield.domain.playback.StreamUrlBuilder
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.AuthRepository
import com.navifield.domain.repository.CatalogDetailRepository
import com.navifield.domain.repository.CatalogQueryRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.CoverArtUrlBuilder
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.FavoritesRepository
import com.navifield.domain.repository.PlaybackSettingsRepository
import com.navifield.domain.repository.PostAuthSyncTrigger
import com.navifield.domain.repository.QueueRepository
import com.navifield.domain.repository.ScrobbleRepository
import com.navifield.domain.repository.SecretStore
import com.navifield.domain.repository.TelemetryRepository
import com.navifield.ui.detail.AlbumDetailViewModel
import com.navifield.ui.detail.ArtistDetailViewModel
import com.navifield.ui.detail.PlaylistDetailViewModel
import com.navifield.ui.home.HomeViewModel
import com.navifield.ui.player.PlayerViewModel
import com.navifield.ui.player.QueueSheetViewModel
import com.navifield.ui.settings.SettingsViewModel
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KoinGraphTest {
    private var resolvedDatabase: NavifieldDatabase? = null

    @Before
    fun setUp() {
        if (GlobalContext.getOrNull() != null) {
            stopKoin()
        }
    }

    @After
    fun tearDown() {
        resolvedDatabase?.close()
        resolvedDatabase = null
        stopKoin()
    }

    @Test
    fun sharedCoreModuleAndPlatformModuleResolveCoreBindings() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val koinApp =
            startKoin {
                androidContext(context)
                modules(sharedCoreModule, platformModule())
            }
        val koin = koinApp.koin

        val dispatchers = koin.get<AppDispatchers>()
        val database = koin.get<NavifieldDatabase>().also { resolvedDatabase = it }
        val dao = koin.get<SchemaMetaDao>()
        val secretStore = koin.get<SecretStore>()
        val preferences = koin.get<AppPreferencesRepository>()
        val syncTrigger = koin.get<PostAuthSyncTrigger>()
        val connectivityObserver = koin.get<ConnectivityObserver>()
        val catalogSyncRepository = koin.get<CatalogSyncRepository>()
        val catalogQueryRepository = koin.get<CatalogQueryRepository>()
        val catalogDetailRepository = koin.get<CatalogDetailRepository>()
        val coverArtUrlBuilder = koin.get<CoverArtUrlBuilder>()
        val playbackSettingsRepository = koin.get<PlaybackSettingsRepository>()
        val streamUrlBuilder = koin.get<StreamUrlBuilder>()
        val playbackSourceResolver = koin.get<PlaybackSourceResolver>()
        val playbackController = koin.get<PlaybackController>()
        val queueRepository = koin.get<QueueRepository>()
        val telemetryRepository = koin.get<TelemetryRepository>()
        val telemetryObserver = koin.get<PlaybackTelemetryObserver>()
        val offlineSyncQueueDao = koin.get<OfflineSyncQueueDao>()
        val feedbackApi = koin.get<NavidromeFeedbackApi>()
        val scrobbleRepository = koin.get<ScrobbleRepository>()
        val favoritesRepository = koin.get<FavoritesRepository>()
        val preSyncFavoritesHook = koin.get<PreSyncFavoritesHook>()
        val scrobbleTelemetryHook = koin.get<ScrobbleTelemetryHook>()
        val reconnectSyncFlusher = koin.get<ReconnectSyncFlusher>()
        val queueFlushers = koin.getAll<OfflineQueueFlusher>()
        val imageLoader = koin.get<ImageLoader>()
        val authRepository = koin.get<AuthRepository>()
        val cleaners = koin.getAll<DisconnectCleaner>()
        val homeVm = koin.get<HomeViewModel>()
        val albumVm = koin.get<AlbumDetailViewModel> { parametersOf("al-1") }
        val artistVm = koin.get<ArtistDetailViewModel> { parametersOf("ar-1") }
        val playlistVm = koin.get<PlaylistDetailViewModel> { parametersOf("pl-1") }
        val playerVm = koin.get<PlayerViewModel>()
        val queueSheetVm = koin.get<QueueSheetViewModel>()
        val settingsVm = koin.get<SettingsViewModel>()

        assertNotNull(dispatchers.io)
        assertNotNull(dispatchers.default)
        assertNotNull(dispatchers.main)
        assertNotNull(database)
        assertNotNull(dao)
        assertNotNull(secretStore)
        assertNotNull(preferences)
        assertNotNull(syncTrigger)
        assertNotNull(connectivityObserver)
        assertNotNull(catalogSyncRepository)
        assertNotNull(catalogQueryRepository)
        assertNotNull(catalogDetailRepository)
        assertNotNull(coverArtUrlBuilder)
        assertNotNull(playbackSettingsRepository)
        assertNotNull(streamUrlBuilder)
        assertNotNull(playbackSourceResolver)
        assertNotNull(playbackController)
        assertNotNull(queueRepository)
        assertNotNull(telemetryRepository)
        assertNotNull(telemetryObserver)
        assertNotNull(offlineSyncQueueDao)
        assertNotNull(feedbackApi)
        assertNotNull(scrobbleRepository)
        assertNotNull(favoritesRepository)
        assertTrue(preSyncFavoritesHook is FavoritesPreSyncHook)
        assertNotNull(scrobbleTelemetryHook)
        assertNotNull(reconnectSyncFlusher)
        assertTrue(queueFlushers.size >= 2)
        assertNotNull(homeVm)
        assertNotNull(imageLoader)
        assertNotNull(authRepository)
        assertTrue(cleaners.size >= 4)
        val cancelWorkCleaners = cleaners.filter { it.priority < DisconnectCleaner.PRIORITY_STORAGE }
        val storageCleaners = cleaners.filter { it.priority >= DisconnectCleaner.PRIORITY_STORAGE }
        assertTrue("Expected cancel-work cleaners including CatalogSyncRepository & PlaybackController", cancelWorkCleaners.size >= 2)
        assertTrue("Expected storage cleaners", storageCleaners.isNotEmpty())
        assertTrue(
            "Expected all cancel-work cleaners to run before storage cleaners",
            cancelWorkCleaners.all { cancel -> storageCleaners.all { storage -> cancel.priority < storage.priority } },
        )
        assertNotNull(albumVm)
        assertNotNull(artistVm)
        assertNotNull(playlistVm)
        assertNotNull(playerVm)
        assertNotNull(queueSheetVm)
        assertNotNull(settingsVm)
        imageLoader.shutdown()
    }
}
