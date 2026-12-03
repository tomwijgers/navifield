package com.navifield.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.LibraryFilter
import com.navifield.domain.model.LibraryItems
import com.navifield.domain.model.LibrarySort
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.repository.CatalogQueryRepository
import com.navifield.domain.repository.CatalogSyncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val selectedFilter: LibraryFilter = LibraryFilter.PLAYLISTS,
    val selectedSort: LibrarySort = LibrarySort.RECENTS,
    val offlineOnly: Boolean = false,
    val items: LibraryItems = LibraryItems.Playlists(emptyList()),
    val isLoading: Boolean = true,
    val isSyncing: Boolean = false,
)

/**
 * ViewModel managing Your Library filter chips, sort order, and offline-only filtering.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val catalogQueryRepository: CatalogQueryRepository,
    private val dispatchers: AppDispatchers,
    private val catalogSyncRepository: CatalogSyncRepository? = null,
    private val syncScope: CoroutineScope? = null,
) : ViewModel() {
    private val filterFlow = MutableStateFlow(LibraryFilter.PLAYLISTS)
    private val sortFlow = MutableStateFlow(LibrarySort.RECENTS)
    private val offlineOnlyFlow = MutableStateFlow(false)

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            combine(filterFlow, sortFlow, offlineOnlyFlow) { filter, sort, offlineOnly ->
                Triple(filter, sort, offlineOnly)
            }.flatMapLatest { (filter, sort, offlineOnly) ->
                catalogQueryRepository.observeLibrary(filter = filter, sort = sort, offlineOnly = offlineOnly)
            }.collect { items ->
                _uiState.update { state ->
                    state.copy(
                        items = items,
                        isLoading = false,
                    )
                }
            }
        }
        if (catalogSyncRepository != null) {
            viewModelScope.launch(dispatchers.io) {
                catalogSyncRepository.observeSyncStatus().collect { status ->
                    _uiState.update { it.copy(isSyncing = status is SyncStatus.Syncing) }
                }
            }
        }
    }

    fun onFilterSelected(filter: LibraryFilter) {
        filterFlow.value = filter
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun onSortSelected(sort: LibrarySort) {
        sortFlow.value = sort
        _uiState.update { it.copy(selectedSort = sort) }
    }

    fun onOfflineOnlyToggled(enabled: Boolean) {
        offlineOnlyFlow.value = enabled
        _uiState.update { it.copy(offlineOnly = enabled) }
    }

    fun onSyncNow() {
        if (_uiState.value.isSyncing) return
        val repo = catalogSyncRepository ?: return
        val scope = syncScope ?: viewModelScope
        scope.launch(dispatchers.io) {
            repo.syncCatalog(forceFull = false)
        }
    }
}
