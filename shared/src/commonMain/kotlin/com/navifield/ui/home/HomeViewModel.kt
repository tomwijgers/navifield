package com.navifield.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.Album
import com.navifield.domain.model.QuickResumeItem
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.Track
import com.navifield.domain.repository.CatalogQueryRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.TelemetryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class HomeUiState(
    val quickResumeItems: List<QuickResumeItem> = emptyList(),
    val recentlyAddedAlbums: List<Album> = emptyList(),
    val mostPlayedTracks: List<Track> = emptyList(),
    val recentlyPlayedTracks: List<Track> = emptyList(),
    val serverPlaylists: List<ServerPlaylist> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.Idle,
    val isOffline: Boolean = false,
    val isSyncing: Boolean = false,
    val isLoading: Boolean = true,
) {
    val isEmpty: Boolean
        get() =
            !isLoading &&
                quickResumeItems.isEmpty() &&
                recentlyAddedAlbums.isEmpty() &&
                mostPlayedTracks.isEmpty() &&
                recentlyPlayedTracks.isEmpty() &&
                serverPlaylists.isEmpty()
}

private data class HomeTelemetryShelves(
    val quickResume: List<QuickResumeItem>,
    val mostPlayed: List<Track>,
    val recentlyPlayed: List<Track>,
)

/**
 * ViewModel backing the Home screen Quick-Resume grid, telemetry discovery carousels,
 * base catalog shelves, and manual sync trigger.
 */
class HomeViewModel(
    private val catalogQueryRepository: CatalogQueryRepository,
    private val telemetryRepository: TelemetryRepository,
    private val catalogSyncRepository: CatalogSyncRepository,
    private val connectivityObserver: ConnectivityObserver,
    private val dispatchers: AppDispatchers,
    private val syncScope: CoroutineScope? = null,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            val telemetryFlow =
                combine(
                    telemetryRepository.observeQuickResume(limit = 6),
                    telemetryRepository.observeMostPlayed(limit = 20),
                    telemetryRepository.observeRecentlyPlayed(limit = 20),
                ) { quickResume, mostPlayed, recentlyPlayed ->
                    HomeTelemetryShelves(
                        quickResume = quickResume,
                        mostPlayed = mostPlayed,
                        recentlyPlayed = recentlyPlayed,
                    )
                }

            combine(
                telemetryFlow,
                catalogQueryRepository.observeRecentlyAddedAlbums(limit = 20),
                catalogQueryRepository.observeServerPlaylists(limit = 20),
                catalogSyncRepository.observeSyncStatus(),
                connectivityObserver.observeIsOnline(),
            ) { telemetry, albums, playlists, syncStatus, isOnline ->
                HomeUiState(
                    quickResumeItems = telemetry.quickResume,
                    recentlyAddedAlbums = albums,
                    mostPlayedTracks = telemetry.mostPlayed,
                    recentlyPlayedTracks = telemetry.recentlyPlayed,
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
