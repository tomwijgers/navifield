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
    fun playThresholdTriggersOnceAt5SecondsOfActualListeningExcludingScrubsAndPauses() {
        val tracker = TelemetrySessionTracker()
        val track = sampleTrack("tr-1", durationSec = 200)

        // Start playing at t=0: even if player position jumps past 5s immediately via scrub, 0s elapsed -> no play
        assertTrue(tracker.onSnapshot(playing(track, 65_000L, 200_000L), t0).isEmpty())

        // 4.9s of actual listening -> still below 5s
        assertTrue(tracker.onSnapshot(playing(track, 69_999L, 200_000L), atMs(4_999L)).isEmpty())

        // Pause gap of 60s must NOT count toward listening time
        assertTrue(tracker.onSnapshot(PlaybackSnapshot(track, PlaybackStatus.Paused, 69_999L, 200_000L, null), atMs(10_000L)).isEmpty())
        assertTrue(tracker.onSnapshot(playing(track, 70_000L, 200_000L), atMs(70_000L)).isEmpty())

        // 1ms more of actual playing completes 5_000ms cumulative listening -> PlayStarted triggers at 70_001ms
        val tPlay = atMs(70_001L)
        val at5s = tracker.onSnapshot(playing(track, 70_001L, 200_000L), tPlay)
        assertEquals(listOf(TelemetryAction.PlayStarted(track, tPlay)), at5s)

        // Subsequent pause/resume & listening must not double-count PlayStarted
        assertTrue(tracker.onSnapshot(PlaybackSnapshot(track, PlaybackStatus.Paused, 70_001L, 200_000L, null), atMs(71_000L)).isEmpty())
        assertTrue(tracker.onSnapshot(playing(track, 75_000L, 200_000L), atMs(80_000L)).isEmpty())
    }

    @Test
    fun completionTriggersOnceAt80PercentElapsedListeningEvenAfterScrubAndRewind() {
        val tracker = TelemetrySessionTracker()
        val track = sampleTrack("tr-1", durationSec = 100)

        // Start playing at t=0; jump straight to 90s position should NOT trigger completion yet (0ms listened)
        assertTrue(tracker.onSnapshot(playing(track, 90_000L, 100_000L), t0).isEmpty())

        // Listen for 5s -> PlayStarted only
        val tPlay = atMs(5_000L)
        assertEquals(listOf(TelemetryAction.PlayStarted(track, tPlay)), tracker.onSnapshot(playing(track, 5_000L, 100_000L), tPlay))

        // Listen to 79_999ms total elapsed -> not yet completed
        assertTrue(tracker.onSnapshot(playing(track, 79_999L, 100_000L), atMs(79_999L)).isEmpty())

        // Cross 80_000ms (80% of 100s) elapsed -> TrackCompleted once
        val tDone = atMs(80_000L)
        val completed = tracker.onSnapshot(playing(track, 80_000L, 100_000L), tDone)
        assertEquals(listOf(TelemetryAction.TrackCompleted(track, tDone)), completed)

        // Rewind below 80% then listen past again: must remain 1 completion per session (BR-2.6-02)
        assertTrue(tracker.onSnapshot(playing(track, 70_000L, 100_000L), atMs(85_000L)).isEmpty())
        assertTrue(tracker.onSnapshot(playing(track, 85_000L, 100_000L), atMs(170_000L)).isEmpty())
        assertTrue(tracker.onEvent(PlaybackEvent.TrackCompleted("tr-1", tDone)).isEmpty())
    }

    @Test
    fun longTrackCompletesAt240SecondsElapsedAndRepeatSessionResetsOnTrackStarted() {
        val tracker = TelemetrySessionTracker()
        val longTrack = sampleTrack("tr-long", durationSec = 600)

        tracker.onSnapshot(playing(longTrack, 0L, 600_000L), t0)
        tracker.onSnapshot(playing(longTrack, 5_000L, 600_000L), atMs(5_000L))
        assertTrue(tracker.onSnapshot(playing(longTrack, 239_999L, 600_000L), atMs(239_999L)).isEmpty())
        val tDone = atMs(240_000L)
        assertEquals(
            listOf(TelemetryAction.TrackCompleted(longTrack, tDone)),
            tracker.onSnapshot(playing(longTrack, 240_000L, 600_000L), tDone),
        )

        // Repeat playback on same track starts fresh session via TrackStarted
        tracker.onEvent(PlaybackEvent.TrackStarted("tr-long", atMs(240_001L)))
        assertTrue(tracker.onSnapshot(playing(longTrack, 0L, 600_000L), atMs(240_002L)).isEmpty())
        val tReplay = atMs(245_002L)
        assertEquals(
            listOf(TelemetryAction.PlayStarted(longTrack, tReplay)),
            tracker.onSnapshot(playing(longTrack, 5_000L, 600_000L), tReplay),
        )
    }

    @Test
    fun threeSecondAndTenSecondSkipsFollow20SecondRuleWithoutFalseCompletions() {
        val tracker = TelemetrySessionTracker()
        val t1 = sampleTrack("tr-1", durationSec = 180)
        val t2 = sampleTrack("tr-2", durationSec = 180)

        // Skip at 3s: EarlySkip only, PlayStarted never fired
        assertTrue(tracker.onSnapshot(playing(t1, 0L, 180_000L), t0).isEmpty())
        assertTrue(tracker.onSnapshot(playing(t1, 3_000L, 180_000L), atMs(3_000L)).isEmpty())
        assertEquals(
            listOf(TelemetryAction.EarlySkip("tr-1", 3_000L)),
            tracker.onEvent(PlaybackEvent.EarlySkip("tr-1", 3_000L)),
        )

        // New track t2 passes 5s elapsed then skipped at 10s: both PlayStarted (at 5s) and EarlySkip (at 10s)
        assertTrue(tracker.onSnapshot(playing(t2, 0L, 180_000L), atMs(3_100L)).isEmpty())
        val tPlay2 = atMs(9_100L)
        assertEquals(
            listOf(TelemetryAction.PlayStarted(t2, tPlay2)),
            tracker.onSnapshot(playing(t2, 6_000L, 180_000L), tPlay2),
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

        tracker.onSnapshot(playing(t1, 0L, 180_000L), t0)
        tracker.onSnapshot(playing(t1, 10_000L, 180_000L), atMs(10_000L))
        // Snapshot transitions to t2 before TrackCompleted(t1) event arrives
        tracker.onSnapshot(playing(t2, 500L, 180_000L), atMs(180_500L))
        val completed = tracker.onEvent(PlaybackEvent.TrackCompleted("tr-1", t0))
        assertEquals(listOf(TelemetryAction.TrackCompleted(t1, t0)), completed)
        // Duplicate TrackCompleted for previous track ignored
        assertTrue(tracker.onEvent(PlaybackEvent.TrackCompleted("tr-1", t0)).isEmpty())
    }

    private fun atMs(offsetMs: Long): Instant = Instant.fromEpochMilliseconds(t0.toEpochMilliseconds() + offsetMs)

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
