package com.navifield.ui.player

import app.cash.turbine.test
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.PersistedQueueSnapshot
import com.navifield.domain.model.PlaybackContainerContext
import com.navifield.domain.model.PlaybackQueueState
import com.navifield.domain.model.QueueItem
import com.navifield.domain.model.QueueItemSource
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import com.navifield.domain.repository.QueueRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class QueueSheetViewModelTest {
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
    fun derivesNowPlayingAndUpcomingItemsStrictlyAfterCurrentIndex() =
        runTest(testDispatcher) {
            val repo = FakeQueueRepository()
            val t1 = sampleTrack("tr-1")
            val t2 = sampleTrack("tr-2")
            val t3 = sampleTrack("tr-3")
            val t4 = sampleTrack("tr-4")
            val vm = QueueSheetViewModel(repo, dispatchers)

            vm.uiState.test {
                assertEquals(QueueSheetUiState(), awaitItem())

                repo.queueFlow.value =
                    PlaybackQueueState(
                        items =
                            listOf(
                                QueueItem("qe-1", t1, QueueItemSource.MANUAL),
                                QueueItem("qe-2", t2, QueueItemSource.MANUAL),
                                QueueItem("qe-3", t3, QueueItemSource.MANUAL),
                                QueueItem("qe-4", t4, QueueItemSource.MANUAL),
                            ),
                        currentIndex = 1,
                        shuffleEnabled = true,
                        repeatMode = RepeatMode.ALL,
                    )
                val updated = awaitItem()
                assertEquals("qe-2", updated.nowPlaying?.queueEntryId)
                assertEquals(listOf("qe-3", "qe-4"), updated.upcomingItems.map { it.queueEntryId })
                assertEquals(1, updated.currentIndex)
                assertTrue(updated.shuffleEnabled)
                assertEquals(RepeatMode.ALL, updated.repeatMode)
            }
        }

    @Test
    fun moveUpcomingItemTranslatesOffsetsAndClampsAboveNowPlaying() =
        runTest(testDispatcher) {
            val repo = FakeQueueRepository()
            repo.queueFlow.value =
                PlaybackQueueState(
                    items =
                        listOf(
                            QueueItem("qe-0", sampleTrack("tr-0"), QueueItemSource.MANUAL),
                            QueueItem("qe-1", sampleTrack("tr-1"), QueueItemSource.MANUAL),
                            QueueItem("qe-2", sampleTrack("tr-2"), QueueItemSource.MANUAL),
                            QueueItem("qe-3", sampleTrack("tr-3"), QueueItemSource.MANUAL),
                        ),
                    currentIndex = 1,
                    shuffleEnabled = false,
                    repeatMode = RepeatMode.OFF,
                )
            val vm = QueueSheetViewModel(repo, dispatchers)
            advanceUntilIdle()

            // Upcoming offsets 0 (qe-2 @ index 2) -> 1 (qe-3 @ index 3)
            vm.moveUpcomingItem(fromUpcomingOffset = 0, toUpcomingOffset = 1)
            // Negative target should clamp to 0 (never < currentIndex + 1)
            vm.moveUpcomingItem(fromUpcomingOffset = 1, toUpcomingOffset = -3)
            // No-op when equal
            vm.moveUpcomingItem(fromUpcomingOffset = 0, toUpcomingOffset = 0)
            // Out-of-bounds source ignored
            vm.moveUpcomingItem(fromUpcomingOffset = 5, toUpcomingOffset = 0)
            advanceUntilIdle()

            assertEquals(listOf(2 to 3, 3 to 2), repo.moveCalls)
        }

    @Test
    fun removeItemProtectsNowPlayingAndSkipToUpcomingUsesAbsoluteIndex() =
        runTest(testDispatcher) {
            val repo = FakeQueueRepository()
            repo.queueFlow.value =
                PlaybackQueueState(
                    items =
                        listOf(
                            QueueItem("qe-0", sampleTrack("tr-0"), QueueItemSource.MANUAL),
                            QueueItem("qe-1", sampleTrack("tr-1"), QueueItemSource.MANUAL),
                            QueueItem("qe-2", sampleTrack("tr-2"), QueueItemSource.MANUAL),
                        ),
                    currentIndex = 1,
                    shuffleEnabled = false,
                    repeatMode = RepeatMode.OFF,
                )
            val vm = QueueSheetViewModel(repo, dispatchers)
            advanceUntilIdle()

            // Attempting to remove nowPlaying must be rejected (BR-2.5-01)
            vm.removeItem("qe-1")
            vm.removeItem("qe-2")
            vm.skipToUpcomingItem(0)
            vm.skipToUpcomingItem(4)
            advanceUntilIdle()

            assertEquals(listOf("qe-2"), repo.removeCalls)
            assertEquals(listOf(2), repo.skipCalls)
        }

    @Test
    fun singleTrackQueueProducesNullNowPlayingGuardAndEmptyUpcomingList() =
        runTest(testDispatcher) {
            val repo = FakeQueueRepository()
            repo.queueFlow.value =
                PlaybackQueueState(
                    items = listOf(QueueItem("qe-solo", sampleTrack("tr-solo"), QueueItemSource.MANUAL)),
                    currentIndex = 0,
                    shuffleEnabled = false,
                    repeatMode = RepeatMode.OFF,
                )
            val vm = QueueSheetViewModel(repo, dispatchers)
            advanceUntilIdle()

            assertEquals("qe-solo", vm.uiState.value.nowPlaying?.queueEntryId)
            assertTrue(vm.uiState.value.upcomingItems.isEmpty())

            repo.queueFlow.value = PlaybackQueueState.EMPTY
            advanceUntilIdle()
            assertNull(vm.uiState.value.nowPlaying)
            assertTrue(vm.uiState.value.upcomingItems.isEmpty())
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

    private class FakeQueueRepository : QueueRepository {
        val queueFlow = MutableStateFlow(PlaybackQueueState.EMPTY)
        val moveCalls = mutableListOf<Pair<Int, Int>>()
        val removeCalls = mutableListOf<String>()
        val skipCalls = mutableListOf<Int>()

        override fun observeQueue(): Flow<PlaybackQueueState> = queueFlow

        override suspend fun setQueue(
            tracks: List<Track>,
            startIndex: Int,
            shuffle: Boolean,
            containerContext: PlaybackContainerContext?,
        ) = Unit

        override suspend fun playNext(track: Track) = Unit

        override suspend fun addToQueue(track: Track) = Unit

        override suspend fun appendTracks(tracks: List<Track>, source: QueueItemSource) = Unit

        override suspend fun moveItem(fromIndex: Int, toIndex: Int) {
            moveCalls += fromIndex to toIndex
        }

        override suspend fun removeItem(queueEntryId: String) {
            removeCalls += queueEntryId
        }

        override suspend fun skipToIndex(index: Int) {
            skipCalls += index
        }

        override suspend fun onExternalIndexChanged(newIndex: Int) = Unit

        override suspend fun setShuffle(enabled: Boolean) = Unit

        override suspend fun toggleShuffle(): Boolean = false

        override suspend fun cycleRepeat(): RepeatMode = RepeatMode.OFF

        override suspend fun savePosition(positionMs: Long) = Unit

        override suspend fun restorePersistedQueue(): PersistedQueueSnapshot? = null
    }
}
