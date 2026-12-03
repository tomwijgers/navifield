package com.navifield.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.ArtistDetail
import com.navifield.domain.repository.CatalogDetailRepository
import com.navifield.domain.repository.ConnectivityObserver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * UI state for the Artist detail screen.
 */
sealed interface ArtistDetailUiState {
    data object Loading : ArtistDetailUiState

    data object NotFound : ArtistDetailUiState

    data class Content(
        val detail: ArtistDetail,
        val isOffline: Boolean = false,
    ) : ArtistDetailUiState
}

/**
 * ViewModel observing live Room updates and connectivity state for a single artist.
 */
class ArtistDetailViewModel(
    artistId: String,
    catalogDetailRepository: CatalogDetailRepository,
    connectivityObserver: ConnectivityObserver,
    dispatchers: AppDispatchers,
) : ViewModel() {
    private val _uiState = MutableStateFlow<ArtistDetailUiState>(ArtistDetailUiState.Loading)
    val uiState: StateFlow<ArtistDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            combine(
                catalogDetailRepository.observeArtistDetail(artistId),
                connectivityObserver.observeIsOnline(),
            ) { detail, isOnline ->
                if (detail == null) {
                    ArtistDetailUiState.NotFound
                } else {
                    ArtistDetailUiState.Content(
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
