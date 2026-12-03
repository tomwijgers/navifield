package com.navifield.ui.player

import app.cash.turbine.test
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.PersistedQueueSnapshot
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackQueueState
import com.navifield.domain.model.PlaybackSnapshot
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.QueueItem
import com.navifield.domain.model.QueueItemSource
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackController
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
            vm.cycleRepeat()
            vm.togglePlayPause()
            vm.skipNext()
            vm.skipPrevious()
            advanceUntilIdle()

            assertEquals(1, queueRepo.setQueueCalls.size)
            assertEquals(1, queueRepo.setQueueCalls.first().second)
            assertTrue(queueRepo.setQueueCalls.first().third)
            assertEquals(listOf(true), queueRepo.shuffleUpdates)
            assertEquals(1, queueRepo.repeatCycles)
            assertEquals(1, controller.togglePlayPauseCalls)
            assertEquals(1, controller.skipNextCalls)
            assertEquals(1, controller.skipPreviousCalls)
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
        var repeatCycles = 0
        var restoreCalls = 0

        override fun observeQueue(): Flow<PlaybackQueueState> = queueFlow

        override suspend fun setQueue(tracks: List<Track>, startIndex: Int, shuffle: Boolean) {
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
            shuffleUpdates += enabled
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
}
