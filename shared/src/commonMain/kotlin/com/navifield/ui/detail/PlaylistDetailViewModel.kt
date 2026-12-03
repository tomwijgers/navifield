package com.navifield.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.PlaylistDetail
import com.navifield.domain.repository.CatalogDetailRepository
import com.navifield.domain.repository.ConnectivityObserver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * UI state for the Playlist detail screen.
 */
sealed interface PlaylistDetailUiState {
    data object Loading : PlaylistDetailUiState

    data object NotFound : PlaylistDetailUiState

    data class Content(
        val detail: PlaylistDetail,
        val isOffline: Boolean = false,
    ) : PlaylistDetailUiState
}

/**
 * ViewModel observing live Room updates and connectivity state for a single playlist.
 */
class PlaylistDetailViewModel(
    playlistId: String,
    catalogDetailRepository: CatalogDetailRepository,
    connectivityObserver: ConnectivityObserver,
    dispatchers: AppDispatchers,
) : ViewModel() {
    private val _uiState = MutableStateFlow<PlaylistDetailUiState>(PlaylistDetailUiState.Loading)
    val uiState: StateFlow<PlaylistDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            combine(
                catalogDetailRepository.observePlaylistDetail(playlistId),
                connectivityObserver.observeIsOnline(),
            ) { detail, isOnline ->
                if (detail == null) {
                    PlaylistDetailUiState.NotFound
                } else {
                    PlaylistDetailUiState.Content(
                        detail = detail,
                        isOffline = !isOnline,
                    )
                }
            }.collect { state ->
                _uiState.value = state
            }
        }
    }
}
