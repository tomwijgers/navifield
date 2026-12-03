package com.navifield.ui.library

import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.Album
import com.navifield.domain.model.CatalogSearchResult
import com.navifield.domain.model.LibraryFilter
import com.navifield.domain.model.LibraryItems
import com.navifield.domain.model.LibrarySort
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.SyncSummary
import com.navifield.domain.repository.CatalogQueryRepository
import com.navifield.domain.repository.CatalogSyncRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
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
    fun librarySwitchesFiltersSortAndOfflineOnlyReactively() =
        runTest(testDispatcher) {
            val repo = FakeLibraryRepo()
            val viewModel = LibraryViewModel(repo, dispatchers)
            advanceUntilIdle()

            assertEquals(LibraryFilter.PLAYLISTS, viewModel.uiState.value.selectedFilter)
            assertEquals(LibrarySort.RECENTS, viewModel.uiState.value.selectedSort)
            assertFalse(viewModel.uiState.value.offlineOnly)
            assertIs<LibraryItems.Playlists>(viewModel.uiState.value.items)

            viewModel.onFilterSelected(LibraryFilter.ALBUMS)
            advanceUntilIdle()
            assertEquals(LibraryFilter.ALBUMS, viewModel.uiState.value.selectedFilter)
            assertIs<LibraryItems.Albums>(viewModel.uiState.value.items)

            viewModel.onSortSelected(LibrarySort.ALPHABETICAL)
            advanceUntilIdle()
            assertEquals(LibrarySort.ALPHABETICAL, viewModel.uiState.value.selectedSort)

            viewModel.onOfflineOnlyToggled(true)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.offlineOnly)
            assertTrue((viewModel.uiState.value.items as LibraryItems.Albums).items.isEmpty())

            viewModel.onFilterSelected(LibraryFilter.FAVORITES)
            viewModel.onOfflineOnlyToggled(false)
            advanceUntilIdle()
            assertIs<LibraryItems.Favorites>(viewModel.uiState.value.items)

            viewModel.onFilterSelected(LibraryFilter.DOWNLOADED)
            advanceUntilIdle()
            assertIs<LibraryItems.Downloaded>(viewModel.uiState.value.items)
        }

    @Test
    fun libraryObservesIsSyncingAndGuardsDuplicateSyncNowCalls() =
        runTest(testDispatcher) {
            val repo = FakeLibraryRepo()
            val statusFlow = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
            var syncCalls = 0
            val syncRepo =
                object : CatalogSyncRepository {
                    override fun observeSyncStatus(): Flow<SyncStatus> = statusFlow

                    override suspend fun syncCatalog(forceFull: Boolean): AppResult<SyncSummary> {
                        syncCalls++
                        return AppResult.Success(
                            SyncSummary(0, 0, 0, 0, 0, wasIncremental = false, syncedAt = Instant.parse("2026-02-01T12:00:00Z")),
                        )
                    }
                }
            val viewModel = LibraryViewModel(repo, dispatchers, catalogSyncRepository = syncRepo)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isSyncing)

            statusFlow.value = SyncStatus.Syncing(completedAlbums = 1, totalAlbums = 5)
            testScheduler.runCurrent()
            assertTrue(viewModel.uiState.value.isSyncing)

            viewModel.onSyncNow()
            advanceUntilIdle()
            assertEquals(0, syncCalls)

            statusFlow.value = SyncStatus.Idle
            testScheduler.runCurrent()
            assertFalse(viewModel.uiState.value.isSyncing)

            viewModel.onSyncNow()
            advanceUntilIdle()
            assertEquals(1, syncCalls)
        }

    private class FakeLibraryRepo : CatalogQueryRepository {
        override fun searchCatalog(query: String, genre: String?): Flow<CatalogSearchResult> = flowOf(CatalogSearchResult())

        override fun observeLibrary(filter: LibraryFilter, sort: LibrarySort, offlineOnly: Boolean): Flow<LibraryItems> =
            flowOf(
                when (filter) {
                    LibraryFilter.PLAYLISTS ->
                        LibraryItems.Playlists(
                            if (offlineOnly) emptyList() else listOf(ServerPlaylist("pl-1", "Mix", 1, 100, null, null)),
                        )
                    LibraryFilter.ALBUMS ->
                        LibraryItems.Albums(
                            if (offlineOnly) emptyList() else listOf(Album("al-1", "ar-1", "Artist", "Album", 2024, null, 1, 100, null, null, false)),
                        )
                    LibraryFilter.ARTISTS -> LibraryItems.Artists(emptyList())
                    LibraryFilter.DOWNLOADED -> LibraryItems.Downloaded(emptyList())
                    LibraryFilter.FAVORITES -> LibraryItems.Favorites(emptyList(), emptyList())
                },
            )

        override fun observeGenres(): Flow<List<String>> = flowOf(emptyList())

        override fun observeRecentlyAddedAlbums(limit: Int): Flow<List<Album>> = flowOf(emptyList())

        override fun observeServerPlaylists(limit: Int): Flow<List<ServerPlaylist>> = flowOf(emptyList())
    }
}
