package com.navifield.data.repository

import com.navifield.data.local.dao.QueuePersistenceDao
import com.navifield.data.local.entity.PersistedQueueItemEntity
import com.navifield.data.local.entity.PersistedQueueStateEntity
import com.navifield.data.local.entity.TrackEntity
import com.navifield.domain.model.PlaybackContainerContext
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackSnapshot
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.QueueItemSource
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultQueueRepositoryTest {
    @Test
    fun mutationsSyncQueueSeamlesslyAndExternalIndexChangeAvoidsEcho() =
        runTest {
            val controller = FakePlaybackController()
            val dao = FakeQueuePersistenceDao()
            val repo = createRepository(controller, dao)
            runCurrent()
            val tracks = (1..3).map { sampleTrack("tr-$it") }

            repo.setQueue(tracks, startIndex = 0, shuffle = false)
            assertEquals(1, controller.syncCalls.size)
            assertEquals(0L, controller.syncCalls.last().startPositionMs)
            assertEquals(true, controller.syncCalls.last().autoPlay)

            repo.playNext(sampleTrack("tr-next"))
            assertEquals(2, controller.syncCalls.size)
            assertNull(controller.syncCalls.last().startPositionMs)
            assertNull(controller.syncCalls.last().autoPlay)
            assertEquals(listOf("tr-1", "tr-next", "tr-2", "tr-3"), controller.syncCalls.last().tracks.map { it.id })

            repo.addToQueue(sampleTrack("tr-end"))
            assertNull(controller.syncCalls.last().startPositionMs)
            assertEquals(5, controller.syncCalls.last().tracks.size)

            repo.moveItem(fromIndex = 4, toIndex = 1)
            assertEquals(listOf("tr-1", "tr-end", "tr-next", "tr-2", "tr-3"), repo.observeQueue().first().items.map { it.track.id })
            assertEquals(4, controller.syncCalls.size)

            val syncCountBeforeExternal = controller.syncCalls.size
            controller.emitEvent(PlaybackEvent.TrackIndexChanged(newIndex = 2))
            runCurrent()
            assertEquals(syncCountBeforeExternal, controller.syncCalls.size)
            assertEquals(2, repo.observeQueue().first().currentIndex)
            assertEquals(2, dao.state?.currentIndex)
        }

    @Test
    fun positionPersistenceThrottlesContinuousPlayingToFiveSecondsAndFlushesOnPause() =
        runTest {
            val controller = FakePlaybackController()
            val dao = FakeQueuePersistenceDao()
            var nowMs = 10_000L
            val repo = createRepository(controller, dao, nowMsProvider = { nowMs })
            runCurrent()
            val track = sampleTrack("tr-1")

            repo.setQueue(listOf(track), startIndex = 0, shuffle = false)
            dao.positionUpdates.clear()

            nowMs = 15_000L
            controller.emitState(PlaybackSnapshot(track, PlaybackStatus.Playing, 1_000L, 180_000L, "OPUS 192 kbps"))
            runCurrent()
            assertEquals(listOf(1_000L), dao.positionUpdates)

            nowMs = 17_000L
            controller.emitState(PlaybackSnapshot(track, PlaybackStatus.Playing, 3_000L, 180_000L, "OPUS 192 kbps"))
            runCurrent()
            assertEquals(listOf(1_000L), dao.positionUpdates)

            nowMs = 20_000L
            controller.emitState(PlaybackSnapshot(track, PlaybackStatus.Playing, 6_000L, 180_000L, "OPUS 192 kbps"))
            runCurrent()
            assertEquals(listOf(1_000L, 6_000L), dao.positionUpdates)

            nowMs = 21_000L
            controller.emitState(PlaybackSnapshot(track, PlaybackStatus.Paused, 7_000L, 180_000L, "OPUS 192 kbps"))
            runCurrent()
            assertEquals(listOf(1_000L, 6_000L, 7_000L), dao.positionUpdates)
        }

    @Test
    fun restorePersistedQueuePrunesDeletedTracksPreservesOrderAndIsIdempotent() =
        runTest {
            val controller = FakePlaybackController()
            val dao = FakeQueuePersistenceDao()
            dao.catalogTracks["tr-1"] = sampleTrackEntity("tr-1")
            // tr-deleted intentionally omitted from catalog
            dao.catalogTracks["tr-3"] = sampleTrackEntity("tr-3")
            dao.items.addAll(
                listOf(
                    PersistedQueueItemEntity("qe-1", "tr-1", position = 0, linearPosition = 0, source = QueueItemSource.MANUAL.name),
                    PersistedQueueItemEntity("qe-2", "tr-deleted", position = 1, linearPosition = 1, source = QueueItemSource.MANUAL.name),
                    PersistedQueueItemEntity("qe-3", "tr-3", position = 2, linearPosition = 2, source = QueueItemSource.MANUAL.name),
                ),
            )
            dao.state =
                PersistedQueueStateEntity(
                    currentIndex = 2,
                    shuffleEnabled = false,
                    repeatMode = RepeatMode.ALL.name,
                    positionMs = 45_000L,
                    updatedAt = Instant.fromEpochMilliseconds(1_000L),
                )

            val repo = createRepository(controller, dao)
            val firstRestore = repo.restorePersistedQueue()
            assertNotNull(firstRestore)
            assertEquals(listOf("tr-1", "tr-3"), firstRestore.state.items.map { it.track.id })
            assertEquals(1, firstRestore.state.currentIndex)
            assertEquals(45_000L, firstRestore.positionMs)
            assertEquals(RepeatMode.ALL, firstRestore.state.repeatMode)
            assertEquals(1, controller.syncCalls.size)
            assertEquals(45_000L, controller.syncCalls.last().startPositionMs)
            assertEquals(false, controller.syncCalls.last().autoPlay)
            assertEquals(RepeatMode.ALL, controller.lastRepeatMode)

            // Idempotent repeat call must not re-sync PlaybackController
            val secondRestore = repo.restorePersistedQueue()
            assertEquals(firstRestore.state, secondRestore?.state)
            assertEquals(1, controller.syncCalls.size)
        }

    @Test
    fun disconnectCleanerWipesRoomAndInMemoryQueueState() =
        runTest {
            val controller = FakePlaybackController()
            val dao = FakeQueuePersistenceDao()
            val repo = createRepository(controller, dao)

            repo.setQueue(listOf(sampleTrack("tr-1"), sampleTrack("tr-2")), startIndex = 0, shuffle = false)
            assertEquals(2, dao.items.size)

            repo.clearLocalData()
            assertTrue(dao.items.isEmpty())
            assertNull(dao.state)
            assertTrue(repo.observeQueue().first().items.isEmpty())
            assertEquals(-1, repo.observeQueue().first().currentIndex)
        }

    @Test
    fun restoreResetsPositionToZeroWhenActiveTrackWasDeletedFromCatalog() =
        runTest {
            val controller = FakePlaybackController()
            val dao = FakeQueuePersistenceDao()
            dao.catalogTracks["tr-1"] = sampleTrackEntity("tr-1")
            dao.catalogTracks["tr-3"] = sampleTrackEntity("tr-3")
            dao.items.addAll(
                listOf(
                    PersistedQueueItemEntity("qe-1", "tr-1", position = 0, linearPosition = 0, source = QueueItemSource.MANUAL.name),
                    PersistedQueueItemEntity("qe-2", "tr-deleted", position = 1, linearPosition = 1, source = QueueItemSource.MANUAL.name),
                    PersistedQueueItemEntity("qe-3", "tr-3", position = 2, linearPosition = 2, source = QueueItemSource.MANUAL.name),
                ),
            )
            dao.state =
                PersistedQueueStateEntity(
                    currentIndex = 1,
                    shuffleEnabled = false,
                    repeatMode = RepeatMode.OFF.name,
                    positionMs = 45_000L,
                    updatedAt = Instant.fromEpochMilliseconds(1_000L),
                )

            val repo = createRepository(controller, dao)
            val restored = repo.restorePersistedQueue()
            assertNotNull(restored)
            assertEquals(listOf("tr-1", "tr-3"), restored.state.items.map { it.track.id })
            assertEquals(1, restored.state.currentIndex)
            assertEquals(0L, restored.positionMs)
            assertEquals(0L, controller.syncCalls.last().startPositionMs)
        }

    @Test
    fun setQueueEmptyListClearsPersistedQueueTables() =
        runTest {
            val controller = FakePlaybackController()
            val dao = FakeQueuePersistenceDao()
            val repo = createRepository(controller, dao)

            repo.setQueue(listOf(sampleTrack("tr-1")), startIndex = 0, shuffle = false)
            assertNotNull(dao.state)
            assertEquals(1, dao.items.size)

            repo.setQueue(emptyList(), startIndex = 0, shuffle = false)
            assertNull(dao.state)
            assertTrue(dao.items.isEmpty())
            assertEquals(1, controller.clearCalls)
        }

    @Test
    fun pausedPositionJumpPersistsSignificantSeekAndSkipsSmallJitter() =
        runTest {
            val controller = FakePlaybackController()
            val dao = FakeQueuePersistenceDao()
            val track = sampleTrack("tr-1")
            val repo = createRepository(controller, dao)

            repo.setQueue(listOf(track), startIndex = 0, shuffle = false)
            controller.emitState(PlaybackSnapshot(track, PlaybackStatus.Paused, 10_000L, 180_000L, null, null, playWhenReady = false))
            runCurrent()
            val afterPauseCount = dao.positionUpdates.size
            assertEquals(10_000L, dao.positionUpdates.last())

            // Sub-threshold paused update should not trigger extra DB write
            controller.emitState(PlaybackSnapshot(track, PlaybackStatus.Paused, 10_500L, 180_000L, null, null, playWhenReady = false))
            runCurrent()
            assertEquals(afterPauseCount, dao.positionUpdates.size)

            // Significant paused seek (>= 2s) persists immediately
            controller.emitState(PlaybackSnapshot(track, PlaybackStatus.Paused, 42_000L, 180_000L, null, null, playWhenReady = false))
            runCurrent()
            assertEquals(afterPauseCount + 1, dao.positionUpdates.size)
            assertEquals(42_000L, dao.positionUpdates.last())
        }

    @Test
    fun removingActiveTrackDuringBufferingPreservesPlayWhenReadyIntent() =
        runTest {
            val controller = FakePlaybackController()
            val dao = FakeQueuePersistenceDao()
            val t1 = sampleTrack("tr-1")
            val t2 = sampleTrack("tr-2")
            val t3 = sampleTrack("tr-3")
            val repo = createRepository(controller, dao)

            repo.setQueue(listOf(t1, t2, t3), startIndex = 0, shuffle = false)
            controller.emitState(PlaybackSnapshot(t1, PlaybackStatus.Buffering, 0L, 180_000L, null, null, playWhenReady = true))
            val firstEntryId = repo.observeQueue().first().items.first().queueEntryId
            repo.removeItem(firstEntryId)
            assertEquals(true, controller.syncCalls.last().autoPlay)

            controller.emitState(PlaybackSnapshot(t2, PlaybackStatus.Buffering, 0L, 180_000L, null, null, playWhenReady = false))
            val secondEntryId = repo.observeQueue().first().items.first().queueEntryId
            repo.removeItem(secondEntryId)
            assertEquals(false, controller.syncCalls.last().autoPlay)
        }

    @Test
    fun toggleShuffleAtomicallyTogglesAndSyncsWithPlayer() =
        runTest {
            val controller = FakePlaybackController()
            val dao = FakeQueuePersistenceDao()
            val tracks = (1..4).map { sampleTrack("tr-$it") }
            val repo = createRepository(controller, dao)

            repo.setQueue(tracks, startIndex = 1, shuffle = false)
            assertFalse(repo.observeQueue().first().shuffleEnabled)

            val firstToggle = repo.toggleShuffle()
            assertEquals(true, firstToggle)
            assertEquals(true, repo.observeQueue().first().shuffleEnabled)
            assertEquals("tr-2", repo.observeQueue().first().items[repo.observeQueue().first().currentIndex].track.id)

            val secondToggle = repo.toggleShuffle()
            assertEquals(false, secondToggle)
            assertFalse(repo.observeQueue().first().shuffleEnabled)
            assertEquals(1, repo.observeQueue().first().currentIndex)
        }

    @Test
    fun setQueuePersistsContainerContextAndRestoresItOnColdStart() =
        runTest {
            val controller = FakePlaybackController()
            val dao = FakeQueuePersistenceDao()
            val track = sampleTrack("tr-1")
            dao.catalogTracks["tr-1"] = sampleTrackEntity("tr-1")
            val context = PlaybackContainerContext("pl-77", QuickResumeType.SERVER_PLAYLIST)

            val firstRepo = createRepository(controller, dao)
            firstRepo.setQueue(listOf(track), startIndex = 0, shuffle = false, containerContext = context)
            assertEquals("pl-77", dao.state?.containerId)
            assertEquals(QuickResumeType.SERVER_PLAYLIST.name, dao.state?.containerType)

            val coldStartRepo = createRepository(FakePlaybackController(), dao)
            val restored = coldStartRepo.restorePersistedQueue()
            assertNotNull(restored)
            assertEquals(context, restored?.containerContext)
        }

    private fun TestScope.createRepository(
        controller: FakePlaybackController,
        dao: FakeQueuePersistenceDao,
        nowMsProvider: () -> Long = { 10_000L },
    ): DefaultQueueRepository {
        var seq = 0
        return DefaultQueueRepository(
            playbackController = controller,
            queuePersistenceDao = dao,
            observerScope = backgroundScope,
            nowMsProvider = nowMsProvider,
            random = Random(seed = 7),
            entryIdGenerator = { "qe_${++seq}" },
        )
    }

    private fun sampleTrack(id: String) =
        Track(
            id = id,
            albumId = "al-1",
            artistId = "ar-1",
            title = "Track $id",
            artistName = "Artist",
            albumTitle = "Album",
            durationSec = 180,
            trackNumber = 1,
            discNumber = 1,
            genre = "Rock",
            year = 2024,
            bitRateKbps = 320,
            suffix = "mp3",
            sizeBytes = 1000L,
            coverArtId = null,
            createdAt = null,
            isStarred = false,
        )

    private fun sampleTrackEntity(id: String) =
        TrackEntity(
            id = id,
            albumId = "al-1",
            artistId = "ar-1",
            title = "Track $id",
            artistName = "Artist",
            albumTitle = "Album",
            durationSec = 180,
            trackNumber = 1,
            discNumber = 1,
            genre = "Rock",
            year = 2024,
            bitRateKbps = 320,
            suffix = "mp3",
            sizeBytes = 1000L,
            coverArtId = null,
            createdAt = null,
            isStarred = false,
        )

    private class FakePlaybackController : PlaybackController {
        data class SyncCall(
            val tracks: List<Track>,
            val currentIndex: Int,
            val startPositionMs: Long?,
            val autoPlay: Boolean?,
        )

        private val _state =
            MutableStateFlow(
                PlaybackSnapshot(null, PlaybackStatus.Idle, 0L, 0L, null, null),
            )
        override val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

        private val _events = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = 32)
        override val events: SharedFlow<PlaybackEvent> = _events.asSharedFlow()

        val syncCalls = mutableListOf<SyncCall>()
        var lastRepeatMode: RepeatMode? = null
        var clearCalls = 0

        fun emitState(snapshot: PlaybackSnapshot) {
            _state.value = snapshot
        }

        fun emitEvent(event: PlaybackEvent) {
            _events.tryEmit(event)
        }

        override suspend fun playTracks(
            tracks: List<Track>,
            startIndex: Int,
        ) {
            syncQueue(tracks, startIndex, 0L, true)
        }

        override suspend fun syncQueue(
            tracks: List<Track>,
            currentIndex: Int,
            startPositionMs: Long?,
            autoPlay: Boolean?,
        ) {
            syncCalls += SyncCall(tracks, currentIndex, startPositionMs, autoPlay)
        }

        override fun setRepeatMode(repeatMode: RepeatMode) {
            lastRepeatMode = repeatMode
        }

        override fun togglePlayPause() = Unit

        override fun seekTo(positionMs: Long) = Unit

        override fun skipNext() = Unit

        override fun skipPrevious() = Unit

        override fun skipToIndex(index: Int) = Unit

        override suspend fun clearPlayback() {
            clearCalls++
        }
    }

    private class FakeQueuePersistenceDao : QueuePersistenceDao {
        val items = mutableListOf<PersistedQueueItemEntity>()
        var state: PersistedQueueStateEntity? = null
        val catalogTracks = linkedMapOf<String, TrackEntity>()
        val positionUpdates = mutableListOf<Long>()

        override suspend fun selectQueueItemsOrdered(): List<PersistedQueueItemEntity> =
            items.sortedBy { it.position }

        override suspend fun getQueueState(id: Int): PersistedQueueStateEntity? = state

        override suspend fun upsertQueueItems(items: List<PersistedQueueItemEntity>) {
            this.items.addAll(items)
        }

        override suspend fun upsertQueueState(state: PersistedQueueStateEntity) {
            this.state = state
        }

        override suspend fun clearQueueItems() {
            items.clear()
        }

        override suspend fun clearQueueState() {
            state = null
        }

        override suspend fun updatePosition(
            positionMs: Long,
            updatedAt: Instant,
            id: Int,
        ) {
            positionUpdates += positionMs
            state = state?.copy(positionMs = positionMs, updatedAt = updatedAt)
        }

        override suspend fun selectTracksByIds(ids: List<String>): List<TrackEntity> =
            ids.mapNotNull { catalogTracks[it] }
    }
}
