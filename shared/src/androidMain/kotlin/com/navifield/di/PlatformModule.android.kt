package com.navifield.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import coil3.ImageLoader
import com.navifield.data.local.NavifieldDatabase
import com.navifield.data.local.createNavifieldDatabase
import com.navifield.data.local.dao.CatalogDao
import com.navifield.data.local.dao.CatalogDetailDao
import com.navifield.data.local.dao.CatalogQueryDao
import com.navifield.data.local.dao.OfflineSyncQueueDao
import com.navifield.data.local.dao.QueuePersistenceDao
import com.navifield.data.local.dao.SchemaMetaDao
import com.navifield.data.local.dao.TelemetryDao
import com.navifield.data.network.AndroidConnectivityObserver
import com.navifield.data.preferences.createPreferencesDataStore
import com.navifield.data.repository.AndroidDisconnectCleaner
import com.navifield.data.security.AeadCipher
import com.navifield.data.security.AndroidKeystoreAead
import com.navifield.data.security.DataStoreSecretStore
import com.navifield.domain.playback.PlaybackController
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.SecretStore
import com.navifield.playback.AndroidMedia3PlaybackController
import com.navifield.playback.CoilMedia3BitmapLoader
import com.navifield.playback.ResolvedTrackMetadataRegistry
import com.navifield.playback.ResolvingPlaybackDataSource
import com.navifield.playback.TrackLookupRegistry
import com.navifield.ui.art.CoilImageLoaderFactory
import com.navifield.ui.art.CoverArtFetcher
import com.navifield.ui.art.CoverArtKeyer
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

private const val APP_PREFERENCES_FILE = "navifield_preferences.preferences_pb"
private const val SECRETS_PREFERENCES_FILE = "navifield_secrets.preferences_pb"

/**
 * Android Koin module providing [NavifieldDatabase], [SecretStore], DataStore, and disconnect cleaners.
 */
actual fun platformModule(): Module =
    module {
        single<NavifieldDatabase> {
            createNavifieldDatabase(
                context = androidContext(),
                appDispatchers = get(),
            )
        }
        single<SchemaMetaDao> { get<NavifieldDatabase>().schemaMetaDao() }
        single<CatalogDao> { get<NavifieldDatabase>().catalogDao() }
        single<CatalogQueryDao> { get<NavifieldDatabase>().catalogQueryDao() }
        single<CatalogDetailDao> { get<NavifieldDatabase>().catalogDetailDao() }
        single<QueuePersistenceDao> { get<NavifieldDatabase>().queuePersistenceDao() }
        single<TelemetryDao> { get<NavifieldDatabase>().telemetryDao() }
        single<OfflineSyncQueueDao> { get<NavifieldDatabase>().offlineSyncQueueDao() }
        single<DataStore<Preferences>>(PREFERENCES_DATASTORE_QUALIFIER) {
            createPreferencesDataStore(context = androidContext(), fileName = APP_PREFERENCES_FILE)
        }
        single<DataStore<Preferences>>(SECRETS_DATASTORE_QUALIFIER) {
            createPreferencesDataStore(context = androidContext(), fileName = SECRETS_PREFERENCES_FILE)
        }
        single<AeadCipher> { AndroidKeystoreAead() }
        single<SecretStore> {
            DataStoreSecretStore(
                dataStore = get(SECRETS_DATASTORE_QUALIFIER),
                aeadCipher = get(),
                dispatchers = get(),
            )
        }
        single<ConnectivityObserver> {
            AndroidConnectivityObserver(
                context = androidContext(),
                scope = get(APP_BACKGROUND_SCOPE_QUALIFIER),
            )
        }
        single { CoverArtKeyer(coverArtUrlBuilder = get()) }
        single {
            CoverArtFetcher.Factory(
                coverArtUrlBuilder = get(),
                connectivityObserver = get(),
                httpClient = get(),
            )
        }
        single<ImageLoader> {
            CoilImageLoaderFactory.create(
                context = androidContext(),
                coverArtKeyer = get(),
                coverArtFetcherFactory = get(),
            )
        }
        single {
            AndroidDisconnectCleaner(
                context = androidContext(),
                database = get(),
                dispatchers = get(),
            )
        } bind DisconnectCleaner::class
        single { TrackLookupRegistry() }
        single { ResolvedTrackMetadataRegistry() }
        single { OkHttpClient() }
        single {
            ResolvingPlaybackDataSource.Factory(
                context = androidContext(),
                okHttpCallFactory = get<OkHttpClient>(),
                trackRegistry = get(),
                resolvedMetadataRegistry = get(),
                playbackSourceResolver = get(),
                connectivityObserver = get(),
            )
        }
        single {
            CoilMedia3BitmapLoader(
                context = androidContext(),
                imageLoader = get(),
                dispatchers = get(),
            )
        }
        single {
            AndroidMedia3PlaybackController(
                context = androidContext(),
                trackLookupRegistry = get(),
                resolvedMetadataRegistry = get(),
                dispatchers = get(),
            )
        } binds arrayOf(PlaybackController::class, DisconnectCleaner::class)
    }
