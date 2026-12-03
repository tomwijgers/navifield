package com.navifield.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.CatalogSearchResult
import com.navifield.domain.repository.CatalogQueryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class SearchInput(
    val query: String = "",
    val genre: String? = null,
    val debounceMs: Long = 0L,
    val revision: Long = 0L,
)

data class SearchUiState(
    val query: String = "",
    val selectedGenre: String? = null,
    val genres: List<String> = emptyList(),
    val result: CatalogSearchResult = CatalogSearchResult(),
    val isSearching: Boolean = false,
) {
    val hasActiveFilter: Boolean
        get() = query.isNotBlank() || selectedGenre != null
}

/**
 * ViewModel backing offline catalog Search with a 150ms input debounce and genre chip filtering.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val catalogQueryRepository: CatalogQueryRepository,
    private val dispatchers: AppDispatchers,
) : ViewModel() {
    private val searchInputFlow = MutableStateFlow(SearchInput())

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            catalogQueryRepository.observeGenres().collect { genres ->
                _uiState.update { it.copy(genres = genres) }
            }
        }

        viewModelScope.launch(dispatchers.io) {
            searchInputFlow
                .debounce { it.debounceMs }
                .flatMapLatest { input ->
                    if (input.query.isBlank() && input.genre == null) {
                        flowOf(input to CatalogSearchResult())
                    } else {
                        catalogQueryRepository.searchCatalog(query = input.query, genre = input.genre)
                            .map { searchResult -> input to searchResult }
                    }
                }.collect { (input, searchResult) ->
                    if (input.revision == searchInputFlow.value.revision) {
                        _uiState.update { it.copy(result = searchResult, isSearching = false) }
                    }
                }
        }
    }

    fun onQueryChanged(query: String) {
        if (query == _uiState.value.query) return
        val debounceMs = if (query.isBlank()) 0L else SEARCH_DEBOUNCE_MS
        searchInputFlow.update { current ->
            current.copy(
                query = query,
                debounceMs = debounceMs,
                revision = current.revision + 1L,
            )
        }
        _uiState.update { state ->
            val hasFilter = query.isNotBlank() || state.selectedGenre != null
            state.copy(
                query = query,
                isSearching = hasFilter,
                result = if (hasFilter) state.result else CatalogSearchResult(),
            )
        }
    }

    fun onGenreSelected(genre: String) {
        val nextGenre = if (searchInputFlow.value.genre == genre) null else genre
        searchInputFlow.update { current ->
            current.copy(
                genre = nextGenre,
                debounceMs = 0L,
                revision = current.revision + 1L,
            )
        }
        _uiState.update { state ->
            val hasFilter = state.query.isNotBlank() || nextGenre != null
            state.copy(
                selectedGenre = nextGenre,
                isSearching = hasFilter,
                result = if (hasFilter) state.result else CatalogSearchResult(),
            )
        }
    }

    fun onClearFilters() {
        searchInputFlow.update { current ->
            SearchInput(
                query = "",
                genre = null,
                debounceMs = 0L,
                revision = current.revision + 1L,
            )
        }
        _uiState.update {
            it.copy(
                query = "",
                selectedGenre = null,
                isSearching = false,
                result = CatalogSearchResult(),
            )
        }
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 150L
    }
}
