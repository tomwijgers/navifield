package com.navifield.playback

import android.content.Context
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.StorageTier
import com.navifield.domain.model.Track
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import javax.net.ssl.SSLHandshakeException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidMedia3PlaybackControllerTest {
    private val testDispatcher = StandardTestDispatcher()
    private val dispatchers =
        object : AppDispatchers {
            override val io: CoroutineDispatcher = testDispatcher
            override val default: CoroutineDispatcher = testDispatcher
            override val main: CoroutineDispatcher = testDispatcher
        }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun skipPreviousRestartsCurrentTrackAboveThreeSecondsAndSkipsBelow() =
        runTest(testDispatcher) {
            val fakePlayer = FakeMedia3Player()
            val controller = createController(fakePlayer)
            val tracks = listOf(sampleTrack("tr-1"), sampleTrack("tr-2"))

            try {
                controller.playTracks(tracks, startIndex = 1)
                flushPlayer()
                assertEquals(1, fakePlayer.currentMediaItemIndex)

                fakePlayer.positionMs = 5_500L
                controller.skipPrevious()
                flushPlayer()
                assertEquals(1, fakePlayer.currentMediaItemIndex)
                assertEquals(0L, fakePlayer.positionMs)

                fakePlayer.positionMs = 2_000L
                controller.skipPrevious()
                flushPlayer()
                assertEquals(0, fakePlayer.currentMediaItemIndex)
            } finally {
                controller.clearPlayback()
                flushPlayer()
            }
        }

    @Test
    fun seamlessSyncQueueMutatesSurroundingItemsWithoutInterruptingActiveTrack() =
        runTest(testDispatcher) {
            val fakePlayer = FakeMedia3Player()
            val controller = createController(fakePlayer)
            val t1 = sampleTrack("tr-1")
            val t2 = sampleTrack("tr-2")
            val t3 = sampleTrack("tr-3")
            val t4 = sampleTrack("tr-4")

            try {
                controller.playTracks(listOf(t1, t2, t3), startIndex = 1)
                flushPlayer()
                fakePlayer.positionMs = 42_000L
                fakePlayer.setMediaItemsCalls = 0
                fakePlayer.removeMediaItemsCalls = 0
                val nextTrackUidBeforeEdit = fakePlayer.entries[2].uid

                // Appending t4 leaves existing next track t3 untouched in place without remove/re-add.
                controller.syncQueue(
                    tracks = listOf(t1, t2, t3, t4),
                    currentIndex = 1,
                    startPositionMs = null,
                    autoPlay = null,
                )
                flushPlayer()

                assertEquals(0, fakePlayer.setMediaItemsCalls)
                assertEquals(0, fakePlayer.removeMediaItemsCalls)
                assertEquals(listOf("tr-1", "tr-2", "tr-3", "tr-4"), fakePlayer.entries.map { it.item.mediaId })
                assertEquals(nextTrackUidBeforeEdit, fakePlayer.entries[2].uid)
                assertEquals(1, fakePlayer.currentMediaItemIndex)
                assertEquals(42_000L, fakePlayer.positionMs)

                // Reordering upcoming [t3, t4] -> [t4, t3] uses move rather than recreating entries.
                val t4Uid = fakePlayer.entries[3].uid
                controller.syncQueue(
                    tracks = listOf(t1, t2, t4, t3),
                    currentIndex = 1,
                    startPositionMs = null,
                    autoPlay = null,
                )
                flushPlayer()
                assertEquals(listOf("tr-1", "tr-2", "tr-4", "tr-3"), fakePlayer.entries.map { it.item.mediaId })
                assertEquals(t4Uid, fakePlayer.entries[2].uid)
                assertEquals(nextTrackUidBeforeEdit, fakePlayer.entries[3].uid)
            } finally {
                controller.clearPlayback()
                flushPlayer()
            }
        }

    @Test
    fun repeatOneEmitsTrackCompletedAndTrackStartedAndSkipToIndexSuppressesTrackIndexChanged() =
        runTest(testDispatcher) {
            val fakePlayer = FakeMedia3Player()
            val trackRegistry = TrackLookupRegistry()
            val resolvedRegistry = ResolvedTrackMetadataRegistry()
            val controller = createController(fakePlayer, resolvedRegistry, trackRegistry)
            val t1 = sampleTrack("tr-1")
            val t2 = sampleTrack("tr-2")

            try {
                controller.events.test {
                    controller.playTracks(listOf(t1, t2), startIndex = 0)
                    flushPlayer()
                    assertTrue(awaitItem() is PlaybackEvent.TrackStarted)
                    assertTrue(controller.state.value.playWhenReady)

                    fakePlayer.positionMs = 180_000L
                    fakePlayer.simulateRepeatSameTrack()
                    flushPlayer()

                    val completed = awaitItem()
                    assertTrue(completed is PlaybackEvent.TrackCompleted)
                    assertEquals("tr-1", (completed as PlaybackEvent.TrackCompleted).trackId)
                    val restarted = awaitItem()
                    assertTrue(restarted is PlaybackEvent.TrackStarted)
                    assertEquals("tr-1", (restarted as PlaybackEvent.TrackStarted).trackId)

                    fakePlayer.positionMs = 50_000L
                    controller.skipToIndex(1)
                    flushPlayer()
                    val nextStarted = awaitItem()
                    assertTrue(nextStarted is PlaybackEvent.TrackStarted)
                    assertEquals("tr-2", (nextStarted as PlaybackEvent.TrackStarted).trackId)
                    expectNoEvents()
                    cancelAndIgnoreRemainingEvents()
                }

                // Pruning registries removes tracks dropped from syncQueue
                controller.syncQueue(listOf(t2), currentIndex = 0, startPositionMs = 0L, autoPlay = false)
                flushPlayer()
                assertEquals(null, trackRegistry.get("tr-1"))
                assertEquals(t2, trackRegistry.get("tr-2"))
                assertEquals(false, controller.state.value.playWhenReady)
            } finally {
                controller.clearPlayback()
                flushPlayer()
            }
        }

    @Test
    fun emitsPlaybackEventsForStartEarlySkipAutoAdvanceCompletionAndOfflineError() =
        runTest(testDispatcher) {
            val fakePlayer = FakeMedia3Player()
            val resolvedRegistry =
                ResolvedTrackMetadataRegistry().apply {
                    put("tr-1", ResolvedTrackInfo("OPUS 192 kbps", null))
                    put("tr-2", ResolvedTrackInfo("FLAC 980 kbps", StorageTier.PERMANENT))
                }
            val controller = createController(fakePlayer, resolvedRegistry)
            val tracks = listOf(sampleTrack("tr-1"), sampleTrack("tr-2"))

            try {
                controller.events.test {
                    controller.playTracks(tracks, startIndex = 0)
                    flushPlayer()
                    val started = awaitItem()
                    assertTrue(started is PlaybackEvent.TrackStarted)
                    assertEquals("tr-1", (started as PlaybackEvent.TrackStarted).trackId)

                    fakePlayer.positionMs = 10_000L
                    controller.skipNext()
                    flushPlayer()

                    val earlySkip = awaitItem()
                    assertEquals(PlaybackEvent.EarlySkip("tr-1", 10_000L), earlySkip)
                    val secondStart = awaitItem()
                    assertTrue(secondStart is PlaybackEvent.TrackStarted)
                    assertEquals("tr-2", (secondStart as PlaybackEvent.TrackStarted).trackId)

                    fakePlayer.positionMs = 180_000L
                    fakePlayer.simulateAutoAdvance(toIndex = 0)
                    flushPlayer()

                    val completed = awaitItem()
                    assertTrue(completed is PlaybackEvent.TrackCompleted)
                    assertEquals("tr-2", (completed as PlaybackEvent.TrackCompleted).trackId)
                    val indexChanged = awaitItem()
                    assertEquals(PlaybackEvent.TrackIndexChanged(0), indexChanged)
                    val thirdStart = awaitItem()
                    assertTrue(thirdStart is PlaybackEvent.TrackStarted)

                    fakePlayer.simulateError(
                        PlaybackException(
                            "offline",
                            OfflineTrackUnavailableException("tr-1"),
                            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                        ),
                    )
                    flushPlayer()
                    val unavailable = awaitItem()
                    assertEquals(PlaybackEvent.OfflineTrackUnavailable("tr-1"), unavailable)
                    cancelAndIgnoreRemainingEvents()
                }
            } finally {
                controller.clearPlayback()
                flushPlayer()
            }
        }

    @Test
    fun mapsPlaybackExceptionsToTypedDomainErrors() =
        runTest(testDispatcher) {
            val fakePlayer = FakeMedia3Player()
            val controller = createController(fakePlayer)
            try {
                controller.playTracks(listOf(sampleTrack("tr-1")), startIndex = 0)
                flushPlayer()

                fakePlayer.simulateError(
                    PlaybackException(
                        "unauth",
                        HttpDataSource.InvalidResponseCodeException(
                            401,
                            "Unauthorized",
                            null,
                            emptyMap(),
                            DataSpec(android.net.Uri.parse("https://music.example.com/rest/stream")),
                            ByteArray(0),
                        ),
                        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                    ),
                )
                flushPlayer()
                assertEquals(PlaybackStatus.Error(DomainError.Unauthorized), controller.state.value.status)

                fakePlayer.simulateError(
                    PlaybackException(
                        "tls",
                        SSLHandshakeException("Cert untrusted"),
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    ),
                )
                flushPlayer()
                assertTrue(controller.state.value.status is PlaybackStatus.Error)
                assertTrue((controller.state.value.status as PlaybackStatus.Error).error is DomainError.TlsError)

                fakePlayer.simulateError(
                    PlaybackException(
                        "io",
                        IOException("Socket closed"),
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    ),
                )
                flushPlayer()
                assertEquals(PlaybackStatus.Error(DomainError.NetworkUnavailable), controller.state.value.status)

                fakePlayer.simulateError(
                    PlaybackException(
                        "source_error",
                        PlaybackSourceResolutionException(DomainError.Unauthorized),
                        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    ),
                )
                flushPlayer()
                assertEquals(PlaybackStatus.Error(DomainError.Unauthorized), controller.state.value.status)
            } finally {
                controller.clearPlayback()
                flushPlayer()
            }
        }

    @Test
    fun disconnectCleanerClearsPlayerQueueRegistriesAndResetsStateToIdle() =
        runTest(testDispatcher) {
            val fakePlayer = FakeMedia3Player()
            val trackRegistry = TrackLookupRegistry()
            val resolvedRegistry = ResolvedTrackMetadataRegistry()
            val controller = createController(fakePlayer, resolvedRegistry, trackRegistry)

            controller.playTracks(listOf(sampleTrack("tr-1")), startIndex = 0)
            flushPlayer()
            assertEquals(1, fakePlayer.entries.size)

            controller.clearLocalData()
            flushPlayer()

            assertEquals(0, fakePlayer.entries.size)
            assertEquals(null, trackRegistry.get("tr-1"))
            assertEquals(null, controller.state.value.currentTrack)
            assertEquals(PlaybackStatus.Idle, controller.state.value.status)
        }

    @Test
    fun repeatModeMapsBetweenDomainAndMedia3() =
        runTest(testDispatcher) {
            val fakePlayer = FakeMedia3Player()
            val controller = createController(fakePlayer)
            controller.playTracks(listOf(sampleTrack("tr-1")), startIndex = 0)
            flushPlayer()

            controller.setRepeatMode(RepeatMode.ONE)
            flushPlayer()
            assertEquals(Player.REPEAT_MODE_ONE, fakePlayer.repeatMode)

            controller.setRepeatMode(RepeatMode.ALL)
            flushPlayer()
            assertEquals(Player.REPEAT_MODE_ALL, fakePlayer.repeatMode)

            controller.setRepeatMode(RepeatMode.OFF)
            flushPlayer()
            assertEquals(Player.REPEAT_MODE_OFF, fakePlayer.repeatMode)

            controller.clearPlayback()
            flushPlayer()
        }

    @Test
    fun skipNextAtEndOfQueueDoesNotEmitSpuriousEarlySkipAndTogglePlayRestartsEndedTrack() =
        runTest(testDispatcher) {
            val fakePlayer = FakeMedia3Player()
            val controller = createController(fakePlayer)

            controller.events.test {
                controller.playTracks(listOf(sampleTrack("tr-1")), startIndex = 0)
                flushPlayer()
                assertTrue(awaitItem() is PlaybackEvent.TrackStarted)

                fakePlayer.positionMs = 5_000L
                controller.skipNext()
                flushPlayer()
                expectNoEvents()

                fakePlayer.simulateEnded()
                flushPlayer()
                val ended = awaitItem()
                assertTrue(ended is PlaybackEvent.TrackCompleted)
                assertEquals(PlaybackStatus.Paused, controller.state.value.status)

                controller.togglePlayPause()
                flushPlayer()
                assertEquals(0L, fakePlayer.positionMs)
                assertEquals(PlaybackStatus.Playing, controller.state.value.status)
                cancelAndIgnoreRemainingEvents()
            }

            controller.clearPlayback()
            flushPlayer()
        }

    private fun TestScope.flushPlayer() {
        testScheduler.runCurrent()
        shadowOf(Looper.getMainLooper()).idle()
        testScheduler.runCurrent()
        shadowOf(Looper.getMainLooper()).idle()
        testScheduler.runCurrent()
    }

    private fun createController(
        fakePlayer: FakeMedia3Player,
        resolvedRegistry: ResolvedTrackMetadataRegistry = ResolvedTrackMetadataRegistry(),
        trackRegistry: TrackLookupRegistry = TrackLookupRegistry(),
    ): AndroidMedia3PlaybackController =
        AndroidMedia3PlaybackController(
            context = ApplicationProvider.getApplicationContext<Context>(),
            trackLookupRegistry = trackRegistry,
            resolvedMetadataRegistry = resolvedRegistry,
            dispatchers = dispatchers,
            nowProvider = { Instant.parse("2026-12-03T00:00:00Z") },
            playerConnector = { fakePlayer },
        )

    private fun sampleTrack(id: String) =
        Track(
            id = id,
            albumId = "al-1",
            artistId = "ar-1",
            title = "Title $id",
            artistName = "Artist",
            albumTitle = "Album",
            durationSec = 200,
            trackNumber = 1,
            discNumber = 1,
            genre = "Ambient",
            year = 2024,
            bitRateKbps = 980,
            suffix = "flac",
            sizeBytes = 10_000L,
            coverArtId = "cov-1",
            createdAt = null,
            isStarred = false,
        )

    private data class Entry(
        val uid: String,
        val item: MediaItem,
    )

    private class FakeMedia3Player : SimpleBasePlayer(Looper.getMainLooper()) {
        private class PositionBox(
            var ms: Long,
        )

        val entries = mutableListOf<Entry>()
        private var nextUid = 0
        var currentIndex = 0
        private var currentStatePositionBox: PositionBox? = null
        var positionMs: Long = 0L
            set(value) {
                field = value
                currentStatePositionBox?.ms = value
            }
        var durationMs = 200_000L
        var playWhenReadyFlag = false
        var playbackStateInt = STATE_IDLE
        var repeatModeInt = REPEAT_MODE_OFF
        var currentError: PlaybackException? = null
        var pendingAutoDiscontinuityPositionUs: Long? = null
        var pendingRepeatDiscontinuityPositionUs: Long? = null
        var setMediaItemsCalls = 0
        var removeMediaItemsCalls = 0
        var prepared = false

        override fun getState(): State {
            val mediaItemsData =
                entries.map { entry ->
                    MediaItemData.Builder(entry.uid)
                        .setMediaItem(entry.item)
                        .setDurationUs(durationMs * 1_000L)
                        .build()
                }
            val statePosBox = PositionBox(positionMs).also { currentStatePositionBox = it }
            val builder =
                State.Builder()
                    .setAvailableCommands(
                        Player.Commands.Builder().addAllCommands().build(),
                    )
                    .setPlayWhenReady(playWhenReadyFlag, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                    .setPlaybackState(playbackStateInt)
                    .setRepeatMode(repeatModeInt)
                    .setPlayerError(currentError)
                    .setPlaylist(mediaItemsData)
                    .setCurrentMediaItemIndex(if (entries.isEmpty()) 0 else currentIndex)
                    .setContentPositionMs { statePosBox.ms }
            pendingAutoDiscontinuityPositionUs?.let { posUs ->
                builder.setPositionDiscontinuity(DISCONTINUITY_REASON_AUTO_TRANSITION, posUs)
                pendingAutoDiscontinuityPositionUs = null
            }
            pendingRepeatDiscontinuityPositionUs?.let { posUs ->
                builder.setPositionDiscontinuity(DISCONTINUITY_REASON_AUTO_TRANSITION, posUs)
                pendingRepeatDiscontinuityPositionUs = null
            }
            return builder.build()
        }

        override fun handleSetMediaItems(
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<*> {
            setMediaItemsCalls++
            currentError = null
            entries.clear()
            mediaItems.forEach { entries += Entry("uid_${nextUid++}", it) }
            currentIndex = startIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
            positionMs = if (startPositionMs < 0) 0L else startPositionMs
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handlePrepare(): ListenableFuture<*> {
            prepared = true
            currentError = null
            playbackStateInt = STATE_READY
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            playWhenReadyFlag = playWhenReady
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
            repeatModeInt = repeatMode
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(
            mediaItemIndex: Int,
            positionMs: Long,
            seekCommand: Int,
        ): ListenableFuture<*> {
            currentIndex = mediaItemIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
            this.positionMs = positionMs.coerceAtLeast(0L)
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleAddMediaItems(
            index: Int,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<*> {
            val target = index.coerceIn(0, entries.size)
            val added = mediaItems.map { Entry("uid_${nextUid++}", it) }
            entries.addAll(target, added)
            if (target <= currentIndex && entries.isNotEmpty()) {
                currentIndex += added.size
            }
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleRemoveMediaItems(
            fromIndex: Int,
            toIndex: Int,
        ): ListenableFuture<*> {
            removeMediaItemsCalls++
            val clampedTo = toIndex.coerceAtMost(entries.size)
            val removedBeforeCurrent = (fromIndex until clampedTo).count { it < currentIndex }
            for (i in clampedTo - 1 downTo fromIndex) {
                if (i in entries.indices) entries.removeAt(i)
            }
            currentIndex = (currentIndex - removedBeforeCurrent).coerceIn(0, (entries.size - 1).coerceAtLeast(0))
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleMoveMediaItems(
            fromIndex: Int,
            toIndex: Int,
            newIndex: Int,
        ): ListenableFuture<*> {
            if (fromIndex in entries.indices && toIndex == fromIndex + 1) {
                val moved = entries.removeAt(fromIndex)
                entries.add(newIndex.coerceIn(0, entries.size), moved)
            }
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            playWhenReadyFlag = false
            playbackStateInt = STATE_IDLE
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleRelease(): ListenableFuture<*> = Futures.immediateVoidFuture()

        fun simulateAutoAdvance(toIndex: Int) {
            currentIndex = toIndex
            positionMs = 0L
            pendingAutoDiscontinuityPositionUs = 0L
            invalidateState()
            shadowOf(Looper.getMainLooper()).idle()
        }

        fun simulateRepeatSameTrack() {
            currentStatePositionBox = null
            repeatModeInt = REPEAT_MODE_ONE
            positionMs = 0L
            pendingRepeatDiscontinuityPositionUs = 0L
            invalidateState()
            shadowOf(Looper.getMainLooper()).idle()
        }

        fun simulateEnded() {
            playbackStateInt = STATE_ENDED
            invalidateState()
            shadowOf(Looper.getMainLooper()).idle()
        }

        fun simulateError(error: PlaybackException) {
            currentError = error
            playbackStateInt = STATE_IDLE
            playWhenReadyFlag = false
            invalidateState()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
