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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    private val rawQueryFlow = MutableStateFlow("")
    private val selectedGenreFlow = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            catalogQueryRepository.observeGenres().collect { genres ->
                _uiState.update { it.copy(genres = genres) }
            }
        }

        viewModelScope.launch(dispatchers.io) {
            val debouncedQueryFlow =
                rawQueryFlow
                    .debounce { if (it.isBlank()) 0L else SEARCH_DEBOUNCE_MS }
                    .distinctUntilChanged()

            combine(debouncedQueryFlow, selectedGenreFlow) { debouncedQuery, genre ->
                debouncedQuery to genre
            }.flatMapLatest { (debouncedQuery, genre) ->
                catalogQueryRepository.searchCatalog(query = debouncedQuery, genre = genre)
                    .map { searchResult -> Triple(debouncedQuery, genre, searchResult) }
            }.collect { (queryForResult, genreForResult, searchResult) ->
                if (queryForResult == rawQueryFlow.value && genreForResult == selectedGenreFlow.value) {
                    _uiState.update { it.copy(result = searchResult, isSearching = false) }
                }
            }
        }
    }

    fun onQueryChanged(query: String) {
        rawQueryFlow.value = query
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
        val nextGenre = if (selectedGenreFlow.value == genre) null else genre
        selectedGenreFlow.value = nextGenre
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
        rawQueryFlow.value = ""
        selectedGenreFlow.value = null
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
