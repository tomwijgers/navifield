package com.navifield.ui.home

import androidx.lifecycle.ViewModelStore
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.Album
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.CatalogSearchResult
import com.navifield.domain.model.LibraryFilter
import com.navifield.domain.model.LibraryItems
import com.navifield.domain.model.LibrarySort
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.model.QuickResumeItem
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.SyncSummary
import com.navifield.domain.model.Track
import com.navifield.domain.model.TrackTelemetry
import com.navifield.domain.repository.CatalogQueryRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.FavoritesRepository
import com.navifield.domain.repository.TelemetryRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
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
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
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
    fun homeObservesRecentlyAddedAlbumsPlaylistsSyncStatusAndGuardsSyncNow() =
        runTest(testDispatcher) {
            val queryRepo = FakeQueryRepo()
            val telemetryRepo = FakeTelemetryRepo()
            val syncRepo = FakeSyncRepo()
            val connectivity = FakeConnectivity(online = true)
            val viewModel = HomeViewModel(queryRepo, telemetryRepo, syncRepo, connectivity, dispatchers)

            val album = Album("al-1", "ar-1", "Artist", "Geogaddi", 2002, "Electronic", 10, 1000, "cov-1", null, false)
            val playlist = ServerPlaylist("pl-1", "Mix", 5, 500, null, null)
            val quickItem = QuickResumeItem("al-1", QuickResumeType.ALBUM, "Geogaddi", "cov-1", Instant.fromEpochMilliseconds(10_000L))
            val track = Track("tr-1", "al-1", "ar-1", "Dawn", "Artist", "Geogaddi", 200, 1, 1, "Electronic", 2002, 320, "mp3", 10L, "cov-1", null, false)
            queryRepo.albums.value = listOf(album)
            queryRepo.playlists.value = listOf(playlist)
            telemetryRepo.quickResume.value = listOf(quickItem)
            telemetryRepo.mostPlayed.value = listOf(track)
            telemetryRepo.recentlyPlayed.value = listOf(track)
            advanceUntilIdle()

            assertEquals(listOf(album), viewModel.uiState.value.recentlyAddedAlbums)
            assertEquals(listOf(playlist), viewModel.uiState.value.serverPlaylists)
            assertEquals(listOf(quickItem), viewModel.uiState.value.quickResumeItems)
            assertEquals(listOf(track), viewModel.uiState.value.mostPlayedTracks)
            assertEquals(listOf(track), viewModel.uiState.value.recentlyPlayedTracks)
            assertFalse(viewModel.uiState.value.isOffline)
            assertFalse(viewModel.uiState.value.isSyncing)

            // Syncing ignores duplicate onSyncNow
            syncRepo.status.value = SyncStatus.Syncing(completedAlbums = 2, totalAlbums = 5)
            testScheduler.runCurrent()
            assertTrue(viewModel.uiState.value.isSyncing)
            viewModel.onSyncNow()
            advanceUntilIdle()
            assertEquals(0, syncRepo.syncCalls)

            // Idle/Success allows onSyncNow
            syncRepo.status.value = SyncStatus.Idle
            connectivity.online.value = false
            testScheduler.runCurrent()
            assertTrue(viewModel.uiState.value.isOffline)
            assertFalse(viewModel.uiState.value.isSyncing)

            viewModel.onSyncNow()
            advanceUntilIdle()
            assertEquals(1, syncRepo.syncCalls)
        }

    @Test
    fun syncNowUsingExternalSyncScopeSurvivesViewModelClearAndOfflineBannerDependsOnlyOnConnectivity() =
        runTest(testDispatcher) {
            val queryRepo = FakeQueryRepo()
            val telemetryRepo = FakeTelemetryRepo()
            val syncGate = CompletableDeferred<Unit>()
            val syncRepo = FakeSyncRepo(syncDeferred = syncGate)
            val connectivity = FakeConnectivity(online = true)
            val appScope = CoroutineScope(SupervisorJob() + testDispatcher)
            val store = ViewModelStore()
            val viewModel = HomeViewModel(queryRepo, telemetryRepo, syncRepo, connectivity, dispatchers, syncScope = appScope)
            store.put("home", viewModel)
            advanceUntilIdle()

            // SyncStatus.Offline while online does not lock Home into offline state
            syncRepo.status.value = SyncStatus.Offline
            testScheduler.runCurrent()
            assertFalse(viewModel.uiState.value.isOffline)

            viewModel.onSyncNow()
            testScheduler.runCurrent()
            store.clear()
            testScheduler.runCurrent()

            syncGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, syncRepo.syncCalls)
            assertTrue(syncRepo.status.value is SyncStatus.Success)
        }

    @Test
    fun homeObservesFavoriteAlbumsAndTracksAndMarksNonEmpty() =
        runTest(testDispatcher) {
            val queryRepo = FakeQueryRepo()
            val telemetryRepo = FakeTelemetryRepo()
            val syncRepo = FakeSyncRepo()
            val connectivity = FakeConnectivity(online = true)
            val favoritesRepo = FakeFavoritesRepo()
            val viewModel =
                HomeViewModel(
                    catalogQueryRepository = queryRepo,
                    telemetryRepository = telemetryRepo,
                    catalogSyncRepository = syncRepo,
                    connectivityObserver = connectivity,
                    dispatchers = dispatchers,
                    favoritesRepository = favoritesRepo,
                )
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isEmpty)

            val favAlbum = Album("al-fav", "ar-1", "Artist", "Fav Album", 2020, null, 8, 1200, null, null, true)
            val favTrack = Track("tr-fav", "al-fav", "ar-1", "Fav Track", "Artist", "Fav Album", 180, 1, 1, null, 2020, null, null, 10L, null, null, true)
            favoritesRepo.albums.value = listOf(favAlbum)
            favoritesRepo.tracks.value = listOf(favTrack)
            testScheduler.runCurrent()

            assertFalse(viewModel.uiState.value.isEmpty)
            assertEquals(listOf(favAlbum), viewModel.uiState.value.favoriteAlbums)
            assertEquals(listOf(favTrack), viewModel.uiState.value.favoriteTracks)
        }

    private class FakeQueryRepo : CatalogQueryRepository {
        val albums = MutableStateFlow<List<Album>>(emptyList())
        val playlists = MutableStateFlow<List<ServerPlaylist>>(emptyList())

        override fun searchCatalog(query: String, genre: String?): Flow<CatalogSearchResult> = flowOf(CatalogSearchResult())

        override fun observeLibrary(filter: LibraryFilter, sort: LibrarySort, offlineOnly: Boolean): Flow<LibraryItems> =
            flowOf(LibraryItems.Albums(emptyList()))

        override fun observeGenres(): Flow<List<String>> = flowOf(emptyList())

        override fun observeRecentlyAddedAlbums(limit: Int): Flow<List<Album>> = albums

        override fun observeServerPlaylists(limit: Int): Flow<List<ServerPlaylist>> = playlists
    }

    private class FakeSyncRepo(
        private val syncDeferred: CompletableDeferred<Unit>? = null,
    ) : CatalogSyncRepository {
        val status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
        var syncCalls = 0

        override fun observeSyncStatus(): Flow<SyncStatus> = status

        override suspend fun syncCatalog(forceFull: Boolean): AppResult<SyncSummary> {
            syncCalls++
            status.value = SyncStatus.Syncing(completedAlbums = 0, totalAlbums = 1)
            syncDeferred?.await()
            val summary = SyncSummary(0, 0, 0, 0, 0, false, Instant.parse("2026-02-01T00:00:00Z"))
            status.value = SyncStatus.Success(summary)
            return AppResult.Success(summary)
        }
    }

    private class FakeConnectivity(online: Boolean) : ConnectivityObserver {
        val online = MutableStateFlow(online)

        override fun observeIsOnline(): Flow<Boolean> = online

        override suspend fun isCurrentlyOnline(): Boolean = online.value

        override fun observeTransport(): Flow<NetworkTransport> = flowOf(NetworkTransport.WIFI)

        override suspend fun currentTransport(): NetworkTransport = NetworkTransport.WIFI
    }

    private class FakeTelemetryRepo : TelemetryRepository {
        val quickResume = MutableStateFlow<List<QuickResumeItem>>(emptyList())
        val mostPlayed = MutableStateFlow<List<Track>>(emptyList())
        val recentlyPlayed = MutableStateFlow<List<Track>>(emptyList())

        override suspend fun recordPlayStarted(trackId: String, timestamp: Instant) = Unit

        override suspend fun recordTrackCompleted(trackId: String, timestamp: Instant) = Unit

        override suspend fun recordEarlySkip(trackId: String, elapsedMs: Long) = Unit

        override suspend fun recordContainerPlayed(containerId: String, type: QuickResumeType, timestamp: Instant) = Unit

        override suspend fun getAllTelemetry(): List<TrackTelemetry> = emptyList()

        override fun observeMostPlayed(limit: Int): Flow<List<Track>> = mostPlayed

        override fun observeRecentlyPlayed(limit: Int): Flow<List<Track>> = recentlyPlayed

        override fun observeQuickResume(limit: Int): Flow<List<QuickResumeItem>> = quickResume

        override suspend fun clearAll() = Unit
    }

    private class FakeFavoritesRepo : FavoritesRepository {
        val tracks = MutableStateFlow<List<Track>>(emptyList())
        val albums = MutableStateFlow<List<Album>>(emptyList())

        override fun observeFavoriteTracks(limit: Int): Flow<List<Track>> = tracks

        override fun observeFavoriteAlbums(limit: Int): Flow<List<Album>> = albums

        override fun observeFavoriteTrackIds(): Flow<Set<String>> = flowOf(emptySet())

        override suspend fun toggleTrackFavorite(trackId: String): AppResult<Boolean> = AppResult.Success(true)

        override suspend fun toggleAlbumFavorite(albumId: String): AppResult<Boolean> = AppResult.Success(true)

        override suspend fun flushPendingFavorites(): AppResult<Int> = AppResult.Success(0)
    }
}
