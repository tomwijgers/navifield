package com.navifield.data.telemetry

import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackSnapshot
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.Track
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TelemetrySessionTrackerTest {
    private val t0 = Instant.fromEpochMilliseconds(1_700_000_000_000L)

    @Test
    fun playThresholdTriggersOnceAt5SecondsAcrossPauseAndResume() {
        val tracker = TelemetrySessionTracker()
        val track = sampleTrack("tr-1", durationSec = 200)

        assertTrue(tracker.onSnapshot(playing(track, 4_999L, 200_000L), t0).isEmpty())

        val at5s = tracker.onSnapshot(playing(track, 5_000L, 200_000L), t0)
        assertEquals(listOf(TelemetryAction.PlayStarted(track, t0)), at5s)

        // Pause & resume should not double-count PlayStarted
        assertTrue(tracker.onSnapshot(PlaybackSnapshot(track, PlaybackStatus.Paused, 5_000L, 200_000L, null), t0).isEmpty())
        assertTrue(tracker.onSnapshot(playing(track, 12_000L, 200_000L), t0).isEmpty())
    }

    @Test
    fun completionTriggersOnceAt80PercentEvenAfterRewindAndSecondCross() {
        val tracker = TelemetrySessionTracker()
        val track = sampleTrack("tr-1", durationSec = 100)

        assertEquals(1, tracker.onSnapshot(playing(track, 5_000L, 100_000L), t0).size)
        assertTrue(tracker.onSnapshot(playing(track, 79_999L, 100_000L), t0).isEmpty())

        val completed = tracker.onSnapshot(playing(track, 80_000L, 100_000L), t0)
        assertEquals(listOf(TelemetryAction.TrackCompleted(track, t0)), completed)

        // Rewind below 80% then cross again: must remain 1 completion per session (BR-2.6-02)
        assertTrue(tracker.onSnapshot(playing(track, 70_000L, 100_000L), t0).isEmpty())
        assertTrue(tracker.onSnapshot(playing(track, 85_000L, 100_000L), t0).isEmpty())
        assertTrue(tracker.onEvent(PlaybackEvent.TrackCompleted("tr-1", t0)).isEmpty())
    }

    @Test
    fun longTrackCompletesAt240SecondsThresholdAndRepeatSessionResetsOnTrackStarted() {
        val tracker = TelemetrySessionTracker()
        val longTrack = sampleTrack("tr-long", durationSec = 600)

        tracker.onSnapshot(playing(longTrack, 5_000L, 600_000L), t0)
        assertTrue(tracker.onSnapshot(playing(longTrack, 239_999L, 600_000L), t0).isEmpty())
        assertEquals(
            listOf(TelemetryAction.TrackCompleted(longTrack, t0)),
            tracker.onSnapshot(playing(longTrack, 240_000L, 600_000L), t0),
        )

        // Repeat playback on same track starts fresh session via TrackStarted
        tracker.onEvent(PlaybackEvent.TrackStarted("tr-long", t0))
        assertEquals(
            listOf(TelemetryAction.PlayStarted(longTrack, t0)),
            tracker.onSnapshot(playing(longTrack, 5_000L, 600_000L), t0),
        )
    }

    @Test
    fun threeSecondAndTenSecondSkipsFollow20SecondRuleWithoutFalseCompletions() {
        val tracker = TelemetrySessionTracker()
        val t1 = sampleTrack("tr-1", durationSec = 180)
        val t2 = sampleTrack("tr-2", durationSec = 180)

        // Skip at 3s: EarlySkip only, PlayStarted never fired
        assertTrue(tracker.onSnapshot(playing(t1, 3_000L, 180_000L), t0).isEmpty())
        assertEquals(
            listOf(TelemetryAction.EarlySkip("tr-1", 3_000L)),
            tracker.onEvent(PlaybackEvent.EarlySkip("tr-1", 3_000L)),
        )

        // New track t2 passes 5s then skipped at 10s: both PlayStarted (at 5s) and EarlySkip (at 10s)
        assertEquals(
            listOf(TelemetryAction.PlayStarted(t2, t0)),
            tracker.onSnapshot(playing(t2, 6_000L, 180_000L), t0),
        )
        assertEquals(
            listOf(TelemetryAction.EarlySkip("tr-2", 10_000L)),
            tracker.onEvent(PlaybackEvent.EarlySkip("tr-2", 10_000L)),
        )

        // >= 20s does not count as early skip
        assertTrue(tracker.onEvent(PlaybackEvent.EarlySkip("tr-2", 20_000L)).isEmpty())
    }

    @Test
    fun previousTrackCompletionEventStillResolvesIfNextTrackSnapshotArrivesFirst() {
        val tracker = TelemetrySessionTracker()
        val t1 = sampleTrack("tr-1", durationSec = 180)
        val t2 = sampleTrack("tr-2", durationSec = 180)

        tracker.onSnapshot(playing(t1, 10_000L, 180_000L), t0)
        // Snapshot transitions to t2 before TrackCompleted(t1) event arrives
        tracker.onSnapshot(playing(t2, 500L, 180_000L), t0)
        val completed = tracker.onEvent(PlaybackEvent.TrackCompleted("tr-1", t0))
        assertEquals(listOf(TelemetryAction.TrackCompleted(t1, t0)), completed)
        // Duplicate TrackCompleted for previous track ignored
        assertTrue(tracker.onEvent(PlaybackEvent.TrackCompleted("tr-1", t0)).isEmpty())
    }

    private fun playing(
        track: Track,
        positionMs: Long,
        durationMs: Long,
    ) = PlaybackSnapshot(track, PlaybackStatus.Playing, positionMs, durationMs, null)

    private fun sampleTrack(
        id: String,
        durationSec: Int,
    ) = Track(
        id = id,
        albumId = "al-1",
        artistId = "ar-1",
        title = "Track $id",
        artistName = "Artist",
        albumTitle = "Album",
        durationSec = durationSec,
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
}
