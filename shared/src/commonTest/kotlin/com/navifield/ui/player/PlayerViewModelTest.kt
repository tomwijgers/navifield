package com.navifield.ui.player

import app.cash.turbine.test
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.Album
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.PersistedQueueSnapshot
import com.navifield.domain.model.PlaybackContainerContext
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackQueueState
import com.navifield.domain.model.PlaybackSnapshot
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.QueueItem
import com.navifield.domain.model.QueueItemSource
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackController
import com.navifield.domain.repository.FavoritesRepository
import com.navifield.domain.repository.QueueRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val dispatchers =
        object : AppDispatchers {
            override val io: CoroutineDispatcher = testDispatcher
            override val default: CoroutineDispatcher = testDispatcher
            override val main: CoroutineDispatcher = testDispatcher
        }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun combinesPlaybackSnapshotAndQueueStateAndHandlesScrubbingSmoothly() =
        runTest(testDispatcher) {
            val controller = FakePlaybackController()
            val queueRepo = FakeQueueRepository()
            val track = sampleTrack("tr-1")
            val vm = PlayerViewModel(controller, queueRepo, dispatchers)

            controller.emitState(PlaybackSnapshot(track, PlaybackStatus.Playing, 12_000L, 180_000L, "OPUS 192 kbps"))
            queueRepo.queueFlow.value =
                PlaybackQueueState(
                    items = listOf(QueueItem("qe-1", track, QueueItemSource.MANUAL)),
                    currentIndex = 0,
                    shuffleEnabled = true,
                    repeatMode = RepeatMode.ALL,
                )
            advanceUntilIdle()

            assertEquals("tr-1", vm.uiState.value.currentTrack?.id)
            assertEquals(12_000L, vm.uiState.value.positionMs)
            assertEquals("OPUS 192 kbps", vm.uiState.value.qualityLabel)
            assertTrue(vm.uiState.value.shuffleEnabled)
            assertEquals(RepeatMode.ALL, vm.uiState.value.repeatMode)

            vm.onScrubStart()
            vm.onScrubChange(65_000L)
            runCurrent()
            assertEquals(65_000L, vm.uiState.value.positionMs)
            assertTrue(controller.seekCalls.isEmpty())

            vm.onScrubFinish(90_000L)
            runCurrent()
            assertEquals(listOf(90_000L), controller.seekCalls)
            assertEquals(listOf(90_000L), queueRepo.savedPositions)
            // PendingSeek suppresses rubber-band snap-back while controller lags at 12_000L.
            assertEquals(90_000L, vm.uiState.value.positionMs)

            controller.emitState(PlaybackSnapshot(track, PlaybackStatus.Playing, 90_500L, 180_000L, "OPUS 192 kbps"))
            runCurrent()
            assertEquals(90_500L, vm.uiState.value.positionMs)
        }

    @Test
    fun trackChangeClearsActiveScrubPreviewImmediately() =
        runTest(testDispatcher) {
            val controller = FakePlaybackController()
            val queueRepo = FakeQueueRepository()
            val track1 = sampleTrack("tr-1")
            val track2 = sampleTrack("tr-2")
            val vm = PlayerViewModel(controller, queueRepo, dispatchers)

            controller.emitState(PlaybackSnapshot(track1, PlaybackStatus.Playing, 10_000L, 180_000L, null))
            runCurrent()
            vm.onScrubStart()
            vm.onScrubChange(75_000L)
            runCurrent()
            assertEquals(75_000L, vm.uiState.value.positionMs)

            controller.emitState(PlaybackSnapshot(track2, PlaybackStatus.Playing, 2_000L, 180_000L, null))
            runCurrent()
            assertEquals("tr-2", vm.uiState.value.currentTrack?.id)
            assertEquals(2_000L, vm.uiState.value.positionMs)
        }

    @Test
    fun coldStartRestoreQueueIfNeededRestoresOnceAndEmitsOfflineNotice() =
        runTest(testDispatcher) {
            val controller = FakePlaybackController()
            val queueRepo = FakeQueueRepository()
            val vm = PlayerViewModel(controller, queueRepo, dispatchers)

            vm.restoreQueueIfNeeded()
            vm.restoreQueueIfNeeded()
            advanceUntilIdle()
            assertEquals(1, queueRepo.restoreCalls)

            vm.notices.test {
                controller.emitEvent(PlaybackEvent.OfflineTrackUnavailable("tr-9"))
                advanceUntilIdle()
                val msg = awaitItem()
                assertTrue(msg.contains("offline", ignoreCase = true))
            }
        }

    @Test
    fun playTracksToggleShuffleAndCycleRepeatDelegateToQueueRepository() =
        runTest(testDispatcher) {
            val controller = FakePlaybackController()
            val queueRepo = FakeQueueRepository()
            val vm = PlayerViewModel(controller, queueRepo, dispatchers)
            val tracks = listOf(sampleTrack("tr-1"), sampleTrack("tr-2"))

            vm.playTracks(tracks, startIndex = 1, shuffle = true)
            vm.toggleShuffle()
            vm.toggleShuffle()
            vm.cycleRepeat()
            vm.togglePlayPause()
            vm.skipNext()
            vm.skipPrevious()
            advanceUntilIdle()

            assertEquals(1, queueRepo.setQueueCalls.size)
            assertEquals(1, queueRepo.setQueueCalls.first().second)
            assertTrue(queueRepo.setQueueCalls.first().third)
            assertEquals(2, queueRepo.toggleShuffleCalls)
            assertEquals(listOf(false, true), queueRepo.shuffleUpdates)
            assertEquals(1, queueRepo.repeatCycles)
            assertEquals(1, controller.togglePlayPauseCalls)
            assertEquals(1, controller.skipNextCalls)
            assertEquals(1, controller.skipPreviousCalls)
        }

    @Test
    fun activeHighlightIsolatesDuplicateSourceIndexAndDoesNotEmitOnPositionTicks() =
        runTest(testDispatcher) {
            val controller = FakePlaybackController()
            val queueRepo = FakeQueueRepository()
            val dupTrack = sampleTrack("tr-1")
            val otherTrack = sampleTrack("tr-2")
            val vm = PlayerViewModel(controller, queueRepo, dispatchers)

            vm.playTracks(listOf(dupTrack, otherTrack, dupTrack), startIndex = 2, shuffle = false, sourceKey = "playlist:pl-dup")
            queueRepo.queueFlow.value =
                PlaybackQueueState(
                    items =
                        listOf(
                            QueueItem("qe-0", dupTrack, QueueItemSource.MANUAL, sourceIndex = 0),
                            QueueItem("qe-1", otherTrack, QueueItemSource.MANUAL, sourceIndex = 1),
                            QueueItem("qe-2", dupTrack, QueueItemSource.MANUAL, sourceIndex = 2),
                        ),
                    currentIndex = 2,
                    shuffleEnabled = false,
                    repeatMode = RepeatMode.OFF,
                )
            controller.emitState(PlaybackSnapshot(dupTrack, PlaybackStatus.Playing, 1_000L, 180_000L, null))
            runCurrent()

            assertTrue(vm.hasActiveTrack.value)
            assertEquals(2, vm.activeHighlight.value.activeTrackIndexFor("playlist:pl-dup"))
            assertEquals("tr-1", vm.activeHighlight.value.activeTrackIdFor("playlist:pl-dup"))
            assertEquals(-1, vm.activeHighlight.value.activeTrackIndexFor("playlist:pl-other"))
            assertEquals(null, vm.activeHighlight.value.activeTrackIdFor("playlist:pl-other"))

            // Position tick advances uiState.positionMs without changing activeHighlight or hasActiveTrack
            vm.activeHighlight.test {
                val initial = awaitItem()
                assertEquals(2, initial.sourceIndex)
                controller.emitState(PlaybackSnapshot(dupTrack, PlaybackStatus.Playing, 1_250L, 180_000L, null))
                controller.emitState(PlaybackSnapshot(dupTrack, PlaybackStatus.Playing, 1_500L, 180_000L, null))
                runCurrent()
                assertEquals(1_500L, vm.uiState.value.positionMs)
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun observesFavoriteTrackIdsReactivelyAndDispatchesTrackAndAlbumFavoriteToggles() =
        runTest(testDispatcher) {
            val controller = FakePlaybackController()
            val queueRepo = FakeQueueRepository()
            val favoritesRepo = FakeFavoritesRepository()
            val track = sampleTrack("tr-1")
            val vm = PlayerViewModel(controller, queueRepo, dispatchers, favoritesRepository = favoritesRepo)

            controller.emitState(PlaybackSnapshot(track, PlaybackStatus.Playing, 0L, 180_000L, null))
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isFavorite)

            vm.toggleCurrentTrackFavorite()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.isFavorite)
            assertEquals(listOf("tr-1"), favoritesRepo.toggledTrackIds)

            vm.toggleTrackFavorite("tr-9")
            vm.toggleAlbumFavorite("al-9")
            advanceUntilIdle()
            assertEquals(listOf("tr-1", "tr-9"), favoritesRepo.toggledTrackIds)
            assertEquals(listOf("al-9"), favoritesRepo.toggledAlbumIds)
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
            genre = "Ambient",
            year = 2024,
            bitRateKbps = 320,
            suffix = "mp3",
            sizeBytes = 1000L,
            coverArtId = "cov-1",
            createdAt = null,
            isStarred = false,
        )

    private class FakePlaybackController : PlaybackController {
        private val _state = MutableStateFlow(PlaybackSnapshot(null, PlaybackStatus.Idle, 0L, 0L, null, null))
        override val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

        private val _events = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = 16)
        override val events: SharedFlow<PlaybackEvent> = _events.asSharedFlow()

        val seekCalls = mutableListOf<Long>()
        var togglePlayPauseCalls = 0
        var skipNextCalls = 0
        var skipPreviousCalls = 0

        fun emitState(snapshot: PlaybackSnapshot) {
            _state.value = snapshot
        }

        fun emitEvent(event: PlaybackEvent) {
            _events.tryEmit(event)
        }

        override suspend fun playTracks(tracks: List<Track>, startIndex: Int) = Unit

        override suspend fun syncQueue(tracks: List<Track>, currentIndex: Int, startPositionMs: Long?, autoPlay: Boolean?) = Unit

        override fun setRepeatMode(repeatMode: RepeatMode) = Unit

        override fun togglePlayPause() {
            togglePlayPauseCalls++
        }

        override fun seekTo(positionMs: Long) {
            seekCalls += positionMs
        }

        override fun skipNext() {
            skipNextCalls++
        }

        override fun skipPrevious() {
            skipPreviousCalls++
        }

        override fun skipToIndex(index: Int) = Unit

        override suspend fun clearPlayback() = Unit
    }

    private class FakeQueueRepository : QueueRepository {
        val queueFlow = MutableStateFlow(PlaybackQueueState.EMPTY)
        val setQueueCalls = mutableListOf<Triple<List<Track>, Int, Boolean>>()
        val shuffleUpdates = mutableListOf<Boolean>()
        val savedPositions = mutableListOf<Long>()
        var toggleShuffleCalls = 0
        private var currentShuffle = false
        var repeatCycles = 0
        var restoreCalls = 0

        override fun observeQueue(): Flow<PlaybackQueueState> = queueFlow

        override suspend fun setQueue(
            tracks: List<Track>,
            startIndex: Int,
            shuffle: Boolean,
            containerContext: PlaybackContainerContext?,
        ) {
            currentShuffle = shuffle
            setQueueCalls += Triple(tracks, startIndex, shuffle)
        }

        override suspend fun playNext(track: Track) = Unit

        override suspend fun addToQueue(track: Track) = Unit

        override suspend fun appendTracks(tracks: List<Track>, source: QueueItemSource) = Unit

        override suspend fun moveItem(fromIndex: Int, toIndex: Int) = Unit

        override suspend fun removeItem(queueEntryId: String) = Unit

        override suspend fun skipToIndex(index: Int) = Unit

        override suspend fun onExternalIndexChanged(newIndex: Int) = Unit

        override suspend fun setShuffle(enabled: Boolean) {
            currentShuffle = enabled
            shuffleUpdates += enabled
        }

        override suspend fun toggleShuffle(): Boolean {
            toggleShuffleCalls++
            currentShuffle = !currentShuffle
            shuffleUpdates += currentShuffle
            return currentShuffle
        }

        override suspend fun cycleRepeat(): RepeatMode {
            repeatCycles++
            return RepeatMode.ALL
        }

        override suspend fun savePosition(positionMs: Long) {
            savedPositions += positionMs
        }

        override suspend fun restorePersistedQueue(): PersistedQueueSnapshot? {
            restoreCalls++
            return null
        }
    }

    private class FakeFavoritesRepository : FavoritesRepository {
        val favoriteTrackIds = MutableStateFlow<Set<String>>(emptySet())
        val toggledTrackIds = mutableListOf<String>()
        val toggledAlbumIds = mutableListOf<String>()

        override fun observeFavoriteTracks(limit: Int): Flow<List<Track>> = flowOf(emptyList())

        override fun observeFavoriteAlbums(limit: Int): Flow<List<Album>> = flowOf(emptyList())

        override fun observeFavoriteTrackIds(): Flow<Set<String>> = favoriteTrackIds

        override suspend fun toggleTrackFavorite(trackId: String): AppResult<Boolean> {
            toggledTrackIds += trackId
            val next = trackId !in favoriteTrackIds.value
            favoriteTrackIds.value =
                if (next) favoriteTrackIds.value + trackId else favoriteTrackIds.value - trackId
            return AppResult.Success(next)
        }

        override suspend fun toggleAlbumFavorite(albumId: String): AppResult<Boolean> {
            toggledAlbumIds += albumId
            return AppResult.Success(true)
        }

        override suspend fun flushPendingFavorites(): AppResult<Int> = AppResult.Success(0)
    }
}
