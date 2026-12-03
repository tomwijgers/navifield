package com.navifield.ui.search

import app.cash.turbine.test
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.Album
import com.navifield.domain.model.CatalogSearchResult
import com.navifield.domain.model.LibraryFilter
import com.navifield.domain.model.LibraryItems
import com.navifield.domain.model.LibrarySort
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.repository.CatalogQueryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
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
    fun searchQueryDebouncesBy150msAndSupportsGenreToggleAndClearFilters() =
        runTest(testDispatcher) {
            val queryRepo = RecordingQueryRepo()
            val viewModel = SearchViewModel(queryRepo, dispatchers)
            advanceUntilIdle()

            viewModel.uiState.test {
                // Initial state
                val initial = awaitItem()
                assertEquals(listOf("Ambient", "Electronic"), initial.genres)

                // Rapid typing under 150ms sets isSearching = true without firing intermediate searches
                viewModel.onQueryChanged("b")
                assertEquals("b", viewModel.uiState.value.query)
                assertTrue(viewModel.uiState.value.isSearching)
                advanceTimeBy(100)
                testScheduler.runCurrent()

                viewModel.onQueryChanged("boa")
                assertEquals("boa", viewModel.uiState.value.query)
                assertTrue(viewModel.uiState.value.isSearching)
                advanceTimeBy(100)
                testScheduler.runCurrent()

                viewModel.onQueryChanged("boards")
                assertEquals("boards", viewModel.uiState.value.query)
                assertTrue(viewModel.uiState.value.isSearching)
                advanceTimeBy(149)
                testScheduler.runCurrent()
                assertFalseOrEmptyNonBlankQueries(queryRepo.searchCalls)

                // Crossing 150ms triggers single debounced search for "boards" and clears isSearching
                advanceTimeBy(2)
                advanceUntilIdle()
                assertEquals(listOf("boards" to null), queryRepo.searchCalls.filter { it.first.isNotEmpty() || it.second != null })
                assertFalse(viewModel.uiState.value.isSearching)

                // Genre chip selects and toggles off cleanly
                viewModel.onGenreSelected("Electronic")
                advanceUntilIdle()
                assertEquals("Electronic", viewModel.uiState.value.selectedGenre)
                assertTrue(queryRepo.searchCalls.contains("boards" to "Electronic"))

                viewModel.onGenreSelected("Electronic")
                advanceUntilIdle()
                assertNull(viewModel.uiState.value.selectedGenre)

                // Clear filters immediately resets query & genre without firing stale ("boards", null) or ("boards", "Ambient")
                queryRepo.searchCalls.clear()
                viewModel.onClearFilters()
                assertFalse(viewModel.uiState.value.isSearching)
                viewModel.onGenreSelected("Ambient")
                advanceUntilIdle()
                assertTrue(queryRepo.searchCalls.none { it.first == "boards" })
                assertTrue(queryRepo.searchCalls.contains("" to "Ambient"))

                viewModel.onClearFilters()
                advanceUntilIdle()
                assertEquals("", viewModel.uiState.value.query)
                assertNull(viewModel.uiState.value.selectedGenre)
                assertFalse(viewModel.uiState.value.isSearching)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun rapidEditReturningToSameQueryOrConcurrentGenreToggleNeverLocksIsSearchingTrue() =
        runTest(testDispatcher) {
            val queryRepo = RecordingQueryRepo()
            val viewModel = SearchViewModel(queryRepo, dispatchers)
            advanceUntilIdle()

            // Initial query "boaz" (0 results)
            viewModel.onQueryChanged("boaz")
            advanceTimeBy(160)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isSearching)

            // Backspace to "boa" and re-type "boaz" within 50ms (< 150ms debounce) -> must NOT lock in isSearching = true
            viewModel.onQueryChanged("boa")
            advanceTimeBy(30)
            testScheduler.runCurrent()
            viewModel.onQueryChanged("boaz")
            assertTrue(viewModel.uiState.value.isSearching)
            advanceTimeBy(200)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isSearching)

            // Re-emitting identical query keeps isSearching = false
            viewModel.onQueryChanged("boaz")
            assertFalse(viewModel.uiState.value.isSearching)

            // Typing a new query and selecting a genre within 50ms completes with combined filter & isSearching = false
            viewModel.onQueryChanged("a")
            advanceTimeBy(40)
            testScheduler.runCurrent()
            viewModel.onGenreSelected("Electronic")
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isSearching)
            assertEquals("a" to "Electronic", queryRepo.searchCalls.lastOrNull())
        }

    private fun assertFalseOrEmptyNonBlankQueries(calls: List<Pair<String, String?>>) {
        assertTrue(calls.none { it.first.isNotEmpty() || it.second != null })
    }

    private class RecordingQueryRepo : CatalogQueryRepository {
        val searchCalls = mutableListOf<Pair<String, String?>>()

        override fun searchCatalog(query: String, genre: String?): Flow<CatalogSearchResult> {
            searchCalls += query to genre
            return if (query == "boards") {
                flowOf(CatalogSearchResult(albums = listOf(Album("al-1", "ar-1", "Boards of Canada", "Geogaddi", 2002, genre, 1, 100, null, null, false))))
            } else {
                flowOf(CatalogSearchResult())
            }
        }

        override fun observeLibrary(filter: LibraryFilter, sort: LibrarySort, offlineOnly: Boolean): Flow<LibraryItems> =
            flowOf(LibraryItems.Albums(emptyList()))

        override fun observeGenres(): Flow<List<String>> = MutableStateFlow(listOf("Ambient", "Electronic"))

        override fun observeRecentlyAddedAlbums(limit: Int): Flow<List<Album>> = flowOf(emptyList())

        override fun observeServerPlaylists(limit: Int): Flow<List<ServerPlaylist>> = flowOf(emptyList())
    }
}
