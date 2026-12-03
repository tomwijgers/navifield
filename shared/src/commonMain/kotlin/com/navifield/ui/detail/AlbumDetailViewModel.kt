package com.navifield.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.AlbumDetail
import com.navifield.domain.repository.CatalogDetailRepository
import com.navifield.domain.repository.ConnectivityObserver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * UI state for the Album detail screen.
 */
sealed interface AlbumDetailUiState {
    data object Loading : AlbumDetailUiState

    data object NotFound : AlbumDetailUiState

    data class Content(
        val detail: AlbumDetail,
        val isOffline: Boolean = false,
    ) : AlbumDetailUiState
}

/**
 * ViewModel observing live Room updates and connectivity state for a single album.
 */
class AlbumDetailViewModel(
    albumId: String,
    catalogDetailRepository: CatalogDetailRepository,
    connectivityObserver: ConnectivityObserver,
    dispatchers: AppDispatchers,
) : ViewModel() {
    private val _uiState = MutableStateFlow<AlbumDetailUiState>(AlbumDetailUiState.Loading)
    val uiState: StateFlow<AlbumDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            combine(
                catalogDetailRepository.observeAlbumDetail(albumId),
                connectivityObserver.observeIsOnline(),
            ) { detail, isOnline ->
                if (detail == null) {
                    AlbumDetailUiState.NotFound
                } else {
                    AlbumDetailUiState.Content(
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
