package com.navifield.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.Album
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.repository.CatalogQueryRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.ConnectivityObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class HomeUiState(
    val recentlyAddedAlbums: List<Album> = emptyList(),
    val serverPlaylists: List<ServerPlaylist> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.Idle,
    val isOffline: Boolean = false,
    val isSyncing: Boolean = false,
    val isLoading: Boolean = true,
) {
    val isEmpty: Boolean
        get() = !isLoading && recentlyAddedAlbums.isEmpty() && serverPlaylists.isEmpty()
}

/**
 * ViewModel backing the base Home screen shelves and manual sync trigger.
 */
class HomeViewModel(
    private val catalogQueryRepository: CatalogQueryRepository,
    private val catalogSyncRepository: CatalogSyncRepository,
    private val connectivityObserver: ConnectivityObserver,
    private val dispatchers: AppDispatchers,
    private val syncScope: CoroutineScope? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            combine(
                catalogQueryRepository.observeRecentlyAddedAlbums(limit = 20),
                catalogQueryRepository.observeServerPlaylists(limit = 20),
                catalogSyncRepository.observeSyncStatus(),
                connectivityObserver.observeIsOnline(),
            ) { albums, playlists, syncStatus, isOnline ->
                HomeUiState(
                    recentlyAddedAlbums = albums,
                    serverPlaylists = playlists,
                    syncStatus = syncStatus,
                    isOffline = !isOnline,
                    isSyncing = syncStatus is SyncStatus.Syncing,
                    isLoading = false,
                )
            }.collect { updated ->
                _uiState.value = updated
            }
        }
    }

    fun onSyncNow() {
        if (_uiState.value.isSyncing) return
        val scope = syncScope ?: viewModelScope
        scope.launch(dispatchers.io) {
            catalogSyncRepository.syncCatalog(forceFull = false)
        }
    }
}
