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
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.SyncSummary
import com.navifield.domain.repository.CatalogQueryRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.ConnectivityObserver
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
            val syncRepo = FakeSyncRepo()
            val connectivity = FakeConnectivity(online = true)
            val viewModel = HomeViewModel(queryRepo, syncRepo, connectivity, dispatchers)

            val album = Album("al-1", "ar-1", "Artist", "Geogaddi", 2002, "Electronic", 10, 1000, "cov-1", null, false)
            val playlist = ServerPlaylist("pl-1", "Mix", 5, 500, null, null)
            queryRepo.albums.value = listOf(album)
            queryRepo.playlists.value = listOf(playlist)
            advanceUntilIdle()

            assertEquals(listOf(album), viewModel.uiState.value.recentlyAddedAlbums)
            assertEquals(listOf(playlist), viewModel.uiState.value.serverPlaylists)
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
            val syncGate = CompletableDeferred<Unit>()
            val syncRepo = FakeSyncRepo(syncDeferred = syncGate)
            val connectivity = FakeConnectivity(online = true)
            val appScope = CoroutineScope(SupervisorJob() + testDispatcher)
            val store = ViewModelStore()
            val viewModel = HomeViewModel(queryRepo, syncRepo, connectivity, dispatchers, syncScope = appScope)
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
}
