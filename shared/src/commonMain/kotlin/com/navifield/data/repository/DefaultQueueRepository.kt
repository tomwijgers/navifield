package com.navifield.data.repository

import com.navifield.data.local.dao.QueuePersistenceDao
import com.navifield.data.local.entity.PersistedQueueItemEntity
import com.navifield.data.local.entity.PersistedQueueStateEntity
import com.navifield.data.local.mapper.toDomain
import com.navifield.domain.model.PersistedQueueSnapshot
import com.navifield.domain.model.PlaybackContainerContext
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackQueueState
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.QueueItem
import com.navifield.domain.model.QueueItemSource
import com.navifield.domain.model.QueueRemoveOutcome
import com.navifield.domain.model.QueueStateMachine
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackController
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.QueueRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.math.abs
import kotlin.random.Random

private const val POSITION_SAVE_THROTTLE_MS = 5_000L
private const val PAUSED_SEEK_PERSIST_THRESHOLD_MS = 2_000L

/**
 * Room-backed [QueueRepository] synchronizing [QueueStateMachine] mutations with [PlaybackController],
 * debouncing position writes, restoring persisted queues on cold start, and resetting cleanly on disconnect.
 */
class DefaultQueueRepository(
    private val playbackController: PlaybackController,
    private val queuePersistenceDao: QueuePersistenceDao,
    observerScope: CoroutineScope,
    private val nowMsProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    random: Random = Random.Default,
    entryIdGenerator: (() -> String)? = null,
) : QueueRepository, DisconnectCleaner {
    private val queueMutex = Mutex()
    private val stateMachine =
        if (entryIdGenerator != null) {
            QueueStateMachine(random = random, entryIdGenerator = entryIdGenerator)
        } else {
            QueueStateMachine(random = random)
        }
    private val _queueState = MutableStateFlow(PlaybackQueueState.EMPTY)

    private var hasRestoredOrInitialized = false
    private var lastPersistedPositionMs: Long = 0L
    private var lastPositionWriteAtMs: Long = Long.MIN_VALUE
    private var previousStatus: PlaybackStatus = PlaybackStatus.Idle
    private var previousObservedTrackId: String? = null
    private var activeContainerContext: PlaybackContainerContext? = null

    override val priority: Int
        get() = DisconnectCleaner.PRIORITY_CANCEL_WORK

    init {
        observerScope.launch {
            playbackController.events.collect { event ->
                when (event) {
                    is PlaybackEvent.TrackIndexChanged -> onExternalIndexChanged(event.newIndex)
                    else -> Unit
                }
            }
        }
        observerScope.launch {
            playbackController.state.collect { snapshot ->
                handlePlaybackSnapshot(snapshot.status, snapshot.currentTrack?.id, snapshot.positionMs)
            }
        }
    }

    override fun observeQueue(): Flow<PlaybackQueueState> = _queueState.asStateFlow()

    override suspend fun setQueue(
        tracks: List<Track>,
        startIndex: Int,
        shuffle: Boolean,
        containerContext: PlaybackContainerContext?,
    ) {
        queueMutex.withLock {
            hasRestoredOrInitialized = true
            val state = stateMachine.setQueue(tracks, startIndex, shuffle)
            _queueState.value = state
            activeContainerContext = if (state.items.isEmpty()) null else containerContext
            lastPersistedPositionMs = 0L
            lastPositionWriteAtMs = nowMsProvider()
            if (state.items.isEmpty()) {
                queuePersistenceDao.clearAll()
                playbackController.clearPlayback()
            } else {
                persistQueueAndStateLocked(state, positionMs = 0L)
                playbackController.syncQueue(
                    tracks = state.items.map { it.track },
                    currentIndex = state.currentIndex,
                    startPositionMs = 0L,
                    autoPlay = true,
                )
            }
        }
    }

    override suspend fun playNext(track: Track) {
        queueMutex.withLock {
            hasRestoredOrInitialized = true
            val wasEmpty = stateMachine.currentState().items.isEmpty()
            val state = stateMachine.playNext(track)
            _queueState.value = state
            persistQueueAndStateLocked(state, positionMs = lastPersistedPositionMs)
            playbackController.syncQueue(
                tracks = state.items.map { it.track },
                currentIndex = state.currentIndex,
                startPositionMs = if (wasEmpty) 0L else null,
                autoPlay = if (wasEmpty) true else null,
            )
        }
    }

    override suspend fun addToQueue(track: Track) {
        appendTracks(listOf(track), QueueItemSource.MANUAL)
    }

    override suspend fun appendTracks(
        tracks: List<Track>,
        source: QueueItemSource,
    ) {
        if (tracks.isEmpty()) return
        queueMutex.withLock {
            hasRestoredOrInitialized = true
            val wasEmpty = stateMachine.currentState().items.isEmpty()
            val state = stateMachine.appendTracks(tracks, source)
            _queueState.value = state
            persistQueueAndStateLocked(state, positionMs = lastPersistedPositionMs)
            playbackController.syncQueue(
                tracks = state.items.map { it.track },
                currentIndex = state.currentIndex,
                startPositionMs = if (wasEmpty) 0L else null,
                autoPlay = if (wasEmpty) true else null,
            )
        }
    }

    override suspend fun moveItem(
        fromIndex: Int,
        toIndex: Int,
    ) {
        queueMutex.withLock {
            if (!stateMachine.moveItem(fromIndex, toIndex)) return@withLock
            val state = stateMachine.currentState()
            _queueState.value = state
            persistQueueAndStateLocked(state, positionMs = lastPersistedPositionMs)
            playbackController.syncQueue(
                tracks = state.items.map { it.track },
                currentIndex = state.currentIndex,
                startPositionMs = null,
                autoPlay = null,
            )
        }
    }

    override suspend fun removeItem(queueEntryId: String) {
        queueMutex.withLock {
            val snapshot = playbackController.state.value
            val wasPlaying =
                snapshot.status is PlaybackStatus.Playing ||
                    (snapshot.status is PlaybackStatus.Buffering && snapshot.playWhenReady)
            val outcome = stateMachine.removeItem(queueEntryId)
            if (outcome is QueueRemoveOutcome.NotFound) return@withLock

            val state = stateMachine.currentState()
            _queueState.value = state
            when (outcome) {
                QueueRemoveOutcome.Emptied -> {
                    activeContainerContext = null
                    lastPersistedPositionMs = 0L
                    queuePersistenceDao.clearAll()
                    playbackController.clearPlayback()
                }
                QueueRemoveOutcome.RemovedActiveWithRemaining -> {
                    lastPersistedPositionMs = 0L
                    persistQueueAndStateLocked(state, positionMs = 0L)
                    playbackController.syncQueue(
                        tracks = state.items.map { it.track },
                        currentIndex = state.currentIndex,
                        startPositionMs = 0L,
                        autoPlay = wasPlaying,
                    )
                }
                QueueRemoveOutcome.RemovedUpcoming, QueueRemoveOutcome.RemovedEarlier -> {
                    persistQueueAndStateLocked(state, positionMs = lastPersistedPositionMs)
                    playbackController.syncQueue(
                        tracks = state.items.map { it.track },
                        currentIndex = state.currentIndex,
                        startPositionMs = null,
                        autoPlay = null,
                    )
                }
                QueueRemoveOutcome.NotFound -> Unit
            }
        }
    }

    override suspend fun skipToIndex(index: Int) {
        queueMutex.withLock {
            if (!stateMachine.skipToIndex(index)) return@withLock
            val state = stateMachine.currentState()
            _queueState.value = state
            lastPersistedPositionMs = 0L
            lastPositionWriteAtMs = nowMsProvider()
            persistQueueAndStateLocked(state, positionMs = 0L)
            playbackController.skipToIndex(index)
        }
    }

    override suspend fun onExternalIndexChanged(newIndex: Int) {
        queueMutex.withLock {
            val current = stateMachine.currentState()
            if (newIndex == current.currentIndex) return@withLock
            if (!stateMachine.skipToIndex(newIndex)) return@withLock
            val updated = stateMachine.currentState()
            _queueState.value = updated
            lastPersistedPositionMs = 0L
            lastPositionWriteAtMs = nowMsProvider()
            persistQueueAndStateLocked(updated, positionMs = 0L)
        }
    }

    override suspend fun setShuffle(enabled: Boolean) {
        queueMutex.withLock {
            applyShuffleLocked(enabled)
        }
    }

    override suspend fun toggleShuffle(): Boolean =
        queueMutex.withLock {
            val nextEnabled = !stateMachine.currentState().shuffleEnabled
            applyShuffleLocked(nextEnabled)
            nextEnabled
        }

    private suspend fun applyShuffleLocked(enabled: Boolean) {
        val state = stateMachine.setShuffle(enabled)
        _queueState.value = state
        if (state.items.isNotEmpty()) {
            persistQueueAndStateLocked(state, positionMs = lastPersistedPositionMs)
            playbackController.syncQueue(
                tracks = state.items.map { it.track },
                currentIndex = state.currentIndex,
                startPositionMs = null,
                autoPlay = null,
            )
        }
    }

    override suspend fun cycleRepeat(): RepeatMode =
        queueMutex.withLock {
            val mode = stateMachine.cycleRepeat()
            val state = stateMachine.currentState()
            _queueState.value = state
            if (state.items.isNotEmpty()) {
                persistQueueAndStateLocked(state, positionMs = lastPersistedPositionMs)
            }
            playbackController.setRepeatMode(mode)
            mode
        }

    override suspend fun savePosition(positionMs: Long) {
        queueMutex.withLock {
            savePositionLocked(positionMs)
        }
    }

    private suspend fun savePositionLocked(positionMs: Long) {
        if (stateMachine.currentState().items.isEmpty()) return
        val clamped = positionMs.coerceAtLeast(0L)
        lastPersistedPositionMs = clamped
        lastPositionWriteAtMs = nowMsProvider()
        queuePersistenceDao.updatePosition(
            positionMs = clamped,
            updatedAt = Instant.fromEpochMilliseconds(lastPositionWriteAtMs),
        )
    }

    override suspend fun restorePersistedQueue(): PersistedQueueSnapshot? {
        val restored =
            queueMutex.withLock {
                if (hasRestoredOrInitialized) {
                    val existing = stateMachine.currentState()
                    return@withLock if (existing.items.isEmpty()) {
                        null
                    } else {
                        PersistedQueueSnapshot(existing, lastPersistedPositionMs, activeContainerContext)
                    }
                }
                hasRestoredOrInitialized = true

                val savedItems = queuePersistenceDao.selectQueueItemsOrdered()
                val savedState = queuePersistenceDao.getQueueState()
                if (savedItems.isEmpty() || savedState == null) {
                    return@withLock null
                }

                val tracksById =
                    queuePersistenceDao.selectTracksByIdsChunked(savedItems.map { it.trackId })
                        .associate { it.id to it.toDomain() }

                val survivingActive =
                    savedItems.mapNotNull { entity ->
                        val track = tracksById[entity.trackId] ?: return@mapNotNull null
                        val source = QueueItemSource.entries.firstOrNull { it.name == entity.source } ?: QueueItemSource.MANUAL
                        entity to QueueItem(entity.queueEntryId, track, source)
                    }

                if (survivingActive.isEmpty()) {
                    queuePersistenceDao.clearAll()
                    return@withLock null
                }

                val survivingActiveItems = survivingActive.map { it.second }
                val survivingLinearItems =
                    survivingActive.sortedBy { it.first.linearPosition }.map { it.second }
                val targetEntryId = savedItems.getOrNull(savedState.currentIndex)?.queueEntryId
                val matchedIndex =
                    targetEntryId?.let { id ->
                        survivingActiveItems.indexOfFirst { it.queueEntryId == id }.takeIf { it >= 0 }
                    }
                val mappedIndex = matchedIndex ?: savedState.currentIndex.coerceIn(0, survivingActiveItems.lastIndex)

                val repeatMode =
                    RepeatMode.entries.firstOrNull { it.name == savedState.repeatMode } ?: RepeatMode.OFF
                val restoredPos =
                    if (matchedIndex != null) {
                        savedState.positionMs.coerceAtLeast(0L)
                    } else {
                        0L
                    }

                val restoredContainer =
                    savedState.containerId
                        ?.takeIf { it.isNotBlank() }
                        ?.let { id ->
                            val type = QuickResumeType.entries.firstOrNull { it.name == savedState.containerType }
                            type?.let { PlaybackContainerContext(id, it) }
                        }
                activeContainerContext = restoredContainer

                val state =
                    stateMachine.restoreSnapshot(
                        activeItems = survivingActiveItems,
                        linearItems = survivingLinearItems,
                        restoredIndex = mappedIndex,
                        restoredShuffle = savedState.shuffleEnabled,
                        restoredRepeatMode = repeatMode,
                    )
                _queueState.value = state
                lastPersistedPositionMs = restoredPos
                lastPositionWriteAtMs = nowMsProvider()

                if (survivingActiveItems.size != savedItems.size) {
                    persistQueueAndStateLocked(state, restoredPos)
                }

                playbackController.setRepeatMode(repeatMode)
                playbackController.syncQueue(
                    tracks = state.items.map { it.track },
                    currentIndex = state.currentIndex,
                    startPositionMs = restoredPos,
                    autoPlay = false,
                )
                PersistedQueueSnapshot(
                    state = state,
                    positionMs = restoredPos,
                    containerContext = restoredContainer,
                )
            }
        return restored
    }

    override suspend fun clearLocalData() {
        queueMutex.withLock {
            hasRestoredOrInitialized = false
            activeContainerContext = null
            lastPersistedPositionMs = 0L
            lastPositionWriteAtMs = Long.MIN_VALUE
            previousStatus = PlaybackStatus.Idle
            previousObservedTrackId = null
            stateMachine.clear()
            _queueState.value = PlaybackQueueState.EMPTY
            queuePersistenceDao.clearAll()
        }
    }

    private suspend fun handlePlaybackSnapshot(
        status: PlaybackStatus,
        trackId: String?,
        positionMs: Long,
    ) {
        queueMutex.withLock {
            if (stateMachine.currentState().items.isEmpty()) return@withLock
            val nowMs = nowMsProvider()
            val prevStatus = previousStatus
            val prevTrack = previousObservedTrackId
            previousStatus = status
            previousObservedTrackId = trackId

            val shouldPersist =
                when {
                    trackId == null -> false
                    prevTrack != null && trackId != prevTrack -> true
                    status is PlaybackStatus.Paused &&
                        (
                            prevStatus !is PlaybackStatus.Paused ||
                                abs(positionMs - lastPersistedPositionMs) >= PAUSED_SEEK_PERSIST_THRESHOLD_MS
                        ) -> true
                    status is PlaybackStatus.Playing &&
                        (lastPositionWriteAtMs == Long.MIN_VALUE || nowMs - lastPositionWriteAtMs >= POSITION_SAVE_THROTTLE_MS) -> true
                    else -> false
                }

            if (shouldPersist) {
                savePositionLocked(positionMs)
            }
        }
    }

    private suspend fun persistQueueAndStateLocked(
        state: PlaybackQueueState,
        positionMs: Long,
    ) {
        val linearPositions =
            stateMachine.linearItems()
                .mapIndexed { idx, item -> item.queueEntryId to idx }
                .toMap()

        val itemEntities =
            state.items.mapIndexed { index, item ->
                PersistedQueueItemEntity(
                    queueEntryId = item.queueEntryId,
                    trackId = item.track.id,
                    position = index,
                    linearPosition = linearPositions[item.queueEntryId] ?: index,
                    source = item.source.name,
                )
            }
        val stateEntity =
            PersistedQueueStateEntity(
                id = PersistedQueueStateEntity.SINGLETON_ID,
                currentIndex = state.currentIndex,
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode.name,
                positionMs = positionMs.coerceAtLeast(0L),
                updatedAt = Instant.fromEpochMilliseconds(nowMsProvider()),
                containerId = activeContainerContext?.id,
                containerType = activeContainerContext?.type?.name,
            )
        queuePersistenceDao.replaceQueueAndState(itemEntities, stateEntity)
    }
}
