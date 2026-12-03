package com.navifield.domain.model

enum class QueueItemSource {
    MANUAL,
    AUTO_INFINITE,
}

data class QueueItem(
    val queueEntryId: String,
    val track: Track,
    val source: QueueItemSource,
    val sourceIndex: Int = -1,
)

data class PlaybackQueueState(
    val items: List<QueueItem>,
    val currentIndex: Int,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode,
) {
    companion object {
        val EMPTY =
            PlaybackQueueState(
                items = emptyList(),
                currentIndex = -1,
                shuffleEnabled = false,
                repeatMode = RepeatMode.OFF,
            )
    }
}

data class PersistedQueueSnapshot(
    val state: PlaybackQueueState,
    val positionMs: Long,
    val containerContext: PlaybackContainerContext? = null,
)
