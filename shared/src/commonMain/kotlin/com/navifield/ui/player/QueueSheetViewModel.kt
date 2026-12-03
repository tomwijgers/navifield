package com.navifield.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.QueueItem
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.repository.QueueRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Immutable presentation state for [QueueBottomSheet], separating the protected active track
 * from manually queued upcoming items (`index > currentIndex`).
 */
data class QueueSheetUiState(
    val nowPlaying: QueueItem? = null,
    val upcomingItems: List<QueueItem> = emptyList(),
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
)

/**
 * Coordinates interactive queue inspection, upcoming reordering, removal, and skip-to actions.
 */
class QueueSheetViewModel(
    private val queueRepository: QueueRepository,
    private val dispatchers: AppDispatchers,
) : ViewModel() {
    private val _uiState = MutableStateFlow(QueueSheetUiState())
    val uiState: StateFlow<QueueSheetUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(dispatchers.io) {
            queueRepository.observeQueue().collect { state ->
                val nowPlaying = state.items.getOrNull(state.currentIndex)
                val upcoming =
                    if (state.currentIndex in 0 until state.items.lastIndex) {
                        state.items.subList(state.currentIndex + 1, state.items.size)
                    } else {
                        emptyList()
                    }
                _uiState.value =
                    QueueSheetUiState(
                        nowPlaying = nowPlaying,
                        upcomingItems = upcoming,
                        currentIndex = state.currentIndex,
                        shuffleEnabled = state.shuffleEnabled,
                        repeatMode = state.repeatMode,
                    )
            }
        }
    }

    /**
     * Reorders an item within [QueueSheetUiState.upcomingItems], clamping targets to `0..lastIndex`
     * so `nowPlaying` (`currentIndex`) is never displaced.
     */
    fun moveUpcomingItem(
        fromUpcomingOffset: Int,
        toUpcomingOffset: Int,
    ) {
        val current = _uiState.value
        if (current.currentIndex < 0 || current.upcomingItems.isEmpty()) return
        if (fromUpcomingOffset !in current.upcomingItems.indices) return
        val clampedTarget = toUpcomingOffset.coerceIn(0, current.upcomingItems.lastIndex)
        if (fromUpcomingOffset == clampedTarget) return
        val absFrom = current.currentIndex + 1 + fromUpcomingOffset
        val absTo = current.currentIndex + 1 + clampedTarget
        viewModelScope.launch(dispatchers.io) {
            queueRepository.moveItem(absFrom, absTo)
        }
    }

    /**
     * Removes an upcoming item by [queueEntryId], refusing to remove the active `nowPlaying` entry.
     */
    fun removeItem(queueEntryId: String) {
        val current = _uiState.value
        if (current.nowPlaying?.queueEntryId == queueEntryId) return
        viewModelScope.launch(dispatchers.io) {
            queueRepository.removeItem(queueEntryId)
        }
    }

    fun skipToUpcomingItem(upcomingOffset: Int) {
        val current = _uiState.value
        if (current.currentIndex < 0 || upcomingOffset !in current.upcomingItems.indices) return
        val targetIndex = current.currentIndex + 1 + upcomingOffset
        viewModelScope.launch(dispatchers.io) {
            queueRepository.skipToIndex(targetIndex)
        }
    }
}
