package com.navifield.domain.model

import kotlin.random.Random

sealed interface QueueRemoveOutcome {
    data object NotFound : QueueRemoveOutcome

    data object RemovedUpcoming : QueueRemoveOutcome

    data object RemovedEarlier : QueueRemoveOutcome

    data object RemovedActiveWithRemaining : QueueRemoveOutcome

    data object Emptied : QueueRemoveOutcome
}

/**
 * Pure-Kotlin deterministic playback queue state machine managing linear & reversible shuffle orders,
 * reorder guards, and repeat cycling with zero framework dependencies.
 */
class QueueStateMachine(
    private val random: Random = Random.Default,
    private val entryIdGenerator: () -> String = DefaultEntryIdGenerator(random),
) {
    private val linearOrder = mutableListOf<QueueItem>()
    private val activeOrder = mutableListOf<QueueItem>()
    private var currentIndex: Int = -1
    private var shuffleEnabled: Boolean = false
    private var repeatMode: RepeatMode = RepeatMode.OFF

    fun currentState(): PlaybackQueueState =
        PlaybackQueueState(
            items = activeOrder.toList(),
            currentIndex = currentIndex,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
        )

    fun linearItems(): List<QueueItem> = linearOrder.toList()

    fun setQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
    ): PlaybackQueueState {
        linearOrder.clear()
        activeOrder.clear()
        if (tracks.isEmpty()) {
            currentIndex = -1
            shuffleEnabled = shuffle
            return currentState()
        }

        val created =
            tracks.mapIndexed { index, track ->
                QueueItem(
                    queueEntryId = entryIdGenerator(),
                    track = track,
                    source = QueueItemSource.MANUAL,
                    sourceIndex = index,
                )
            }
        linearOrder.addAll(created)
        val clampedStart = startIndex.coerceIn(0, created.lastIndex)
        shuffleEnabled = shuffle

        if (shuffle) {
            val anchor = created[clampedStart]
            val remaining = created.filterIndexed { index, _ -> index != clampedStart }.shuffled(random)
            activeOrder.add(anchor)
            activeOrder.addAll(remaining)
            currentIndex = 0
        } else {
            activeOrder.addAll(created)
            currentIndex = clampedStart
        }
        return currentState()
    }

    fun restoreSnapshot(
        activeItems: List<QueueItem>,
        linearItems: List<QueueItem>,
        restoredIndex: Int,
        restoredShuffle: Boolean,
        restoredRepeatMode: RepeatMode,
    ): PlaybackQueueState {
        linearOrder.clear()
        activeOrder.clear()
        linearOrder.addAll(linearItems)
        activeOrder.addAll(activeItems)
        shuffleEnabled = restoredShuffle
        repeatMode = restoredRepeatMode
        currentIndex =
            if (activeItems.isEmpty()) {
                -1
            } else {
                restoredIndex.coerceIn(0, activeItems.lastIndex)
            }
        return currentState()
    }

    fun playNext(track: Track): PlaybackQueueState {
        val newItem =
            QueueItem(
                queueEntryId = entryIdGenerator(),
                track = track,
                source = QueueItemSource.MANUAL,
            )
        if (activeOrder.isEmpty()) {
            linearOrder.add(newItem)
            activeOrder.add(newItem)
            currentIndex = 0
            return currentState()
        }

        val insertActiveAt = (currentIndex + 1).coerceIn(0, activeOrder.size)
        val activeEntry = activeOrder.getOrNull(currentIndex)
        activeOrder.add(insertActiveAt, newItem)
        val linearAnchor =
            activeEntry?.let { entry -> linearOrder.indexOfFirst { it.queueEntryId == entry.queueEntryId } }
                ?: -1
        val insertLinearAt = if (linearAnchor >= 0) (linearAnchor + 1).coerceAtMost(linearOrder.size) else linearOrder.size
        linearOrder.add(insertLinearAt, newItem)
        return currentState()
    }

    fun addToQueue(track: Track): PlaybackQueueState =
        appendTracks(listOf(track), QueueItemSource.MANUAL)

    fun appendTracks(
        tracks: List<Track>,
        source: QueueItemSource = QueueItemSource.MANUAL,
    ): PlaybackQueueState {
        if (tracks.isEmpty()) return currentState()
        val created =
            tracks.map { track ->
                QueueItem(
                    queueEntryId = entryIdGenerator(),
                    track = track,
                    source = source,
                )
            }
        val wasEmpty = activeOrder.isEmpty()
        linearOrder.addAll(created)
        val orderToAppend =
            if (shuffleEnabled && created.size > 1) {
                created.shuffled(random)
            } else {
                created
            }
        activeOrder.addAll(orderToAppend)
        if (wasEmpty) {
            currentIndex = 0
        }
        return currentState()
    }

    fun moveItem(
        fromIndex: Int,
        toIndex: Int,
    ): Boolean {
        if (activeOrder.isEmpty() || currentIndex < 0) return false
        if (fromIndex !in activeOrder.indices || toIndex !in activeOrder.indices) return false
        if (fromIndex <= currentIndex || toIndex <= currentIndex) return false
        if (fromIndex == toIndex) return false

        val moved = activeOrder.removeAt(fromIndex)
        activeOrder.add(toIndex, moved)
        if (!shuffleEnabled) {
            val movedLinear = linearOrder.removeAt(fromIndex)
            linearOrder.add(toIndex, movedLinear)
        }
        return true
    }

    fun removeItem(queueEntryId: String): QueueRemoveOutcome {
        val activeIdx = activeOrder.indexOfFirst { it.queueEntryId == queueEntryId }
        if (activeIdx < 0) return QueueRemoveOutcome.NotFound

        activeOrder.removeAt(activeIdx)
        linearOrder.removeAll { it.queueEntryId == queueEntryId }

        if (activeOrder.isEmpty()) {
            currentIndex = -1
            return QueueRemoveOutcome.Emptied
        }

        return when {
            activeIdx < currentIndex -> {
                currentIndex = (currentIndex - 1).coerceAtLeast(0)
                QueueRemoveOutcome.RemovedEarlier
            }
            activeIdx == currentIndex -> {
                currentIndex = currentIndex.coerceIn(0, activeOrder.lastIndex)
                QueueRemoveOutcome.RemovedActiveWithRemaining
            }
            else -> QueueRemoveOutcome.RemovedUpcoming
        }
    }

    fun skipToIndex(index: Int): Boolean {
        if (index !in activeOrder.indices) return false
        currentIndex = index
        return true
    }

    fun setShuffle(enabled: Boolean): PlaybackQueueState {
        if (shuffleEnabled == enabled) return currentState()
        shuffleEnabled = enabled
        if (activeOrder.isEmpty()) return currentState()

        val activeItem = activeOrder.getOrNull(currentIndex)
        activeOrder.clear()
        if (enabled) {
            if (activeItem != null) {
                val others = linearOrder.filter { it.queueEntryId != activeItem.queueEntryId }.shuffled(random)
                activeOrder.add(activeItem)
                activeOrder.addAll(others)
                currentIndex = 0
            } else {
                activeOrder.addAll(linearOrder.shuffled(random))
                currentIndex = 0
            }
        } else {
            activeOrder.addAll(linearOrder)
            val restoredIdx =
                activeItem?.let { item -> linearOrder.indexOfFirst { it.queueEntryId == item.queueEntryId } } ?: -1
            currentIndex = if (restoredIdx >= 0) restoredIdx else 0
        }
        return currentState()
    }

    fun cycleRepeat(): RepeatMode {
        repeatMode =
            when (repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
        return repeatMode
    }

    fun clear() {
        linearOrder.clear()
        activeOrder.clear()
        currentIndex = -1
        shuffleEnabled = false
        repeatMode = RepeatMode.OFF
    }

    private class DefaultEntryIdGenerator(
        private val random: Random,
    ) : () -> String {
        private var counter = 0L

        override fun invoke(): String {
            counter += 1L
            val token = random.nextInt(0, Int.MAX_VALUE).toString(16)
            return "qe_${counter}_$token"
        }
    }
}
