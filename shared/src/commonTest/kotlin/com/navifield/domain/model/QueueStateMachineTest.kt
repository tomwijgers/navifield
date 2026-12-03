package com.navifield.domain.model

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QueueStateMachineTest {
    @Test
    fun setQueuePlayNextAddToQueueAndAppendTracksUpdateOrderDeterministically() {
        val machine = createMachine()
        val tracks = (1..4).map { sampleTrack("tr-$it") }

        machine.setQueue(tracks, startIndex = 1, shuffle = false)
        assertEquals(listOf("tr-1", "tr-2", "tr-3", "tr-4"), machine.currentState().items.map { it.track.id })
        assertEquals(1, machine.currentState().currentIndex)

        machine.playNext(sampleTrack("tr-next"))
        assertEquals(listOf("tr-1", "tr-2", "tr-next", "tr-3", "tr-4"), machine.currentState().items.map { it.track.id })
        assertEquals(1, machine.currentState().currentIndex)

        machine.addToQueue(sampleTrack("tr-end"))
        assertEquals(
            listOf("tr-1", "tr-2", "tr-next", "tr-3", "tr-4", "tr-end"),
            machine.currentState().items.map { it.track.id },
        )

        machine.appendTracks(
            listOf(sampleTrack("tr-auto-1"), sampleTrack("tr-auto-2")),
            source = QueueItemSource.AUTO_INFINITE,
        )
        val state = machine.currentState()
        assertEquals(8, state.items.size)
        assertEquals(QueueItemSource.AUTO_INFINITE, state.items[6].source)
        assertEquals(QueueItemSource.AUTO_INFINITE, state.items[7].source)
    }

    @Test
    fun moveItemAllowsReorderingUpcomingItemsAndRejectsActiveOrEarlierIndices() {
        val machine = createMachine()
        val tracks = (1..5).map { sampleTrack("tr-$it") }
        machine.setQueue(tracks, startIndex = 1, shuffle = false)

        // Attempt to move active item or move into <= currentIndex should be rejected cleanly.
        assertFalse(machine.moveItem(fromIndex = 1, toIndex = 3))
        assertFalse(machine.moveItem(fromIndex = 3, toIndex = 1))
        assertFalse(machine.moveItem(fromIndex = 0, toIndex = 2))
        assertEquals(listOf("tr-1", "tr-2", "tr-3", "tr-4", "tr-5"), machine.currentState().items.map { it.track.id })

        assertTrue(machine.moveItem(fromIndex = 4, toIndex = 2))
        assertEquals(listOf("tr-1", "tr-2", "tr-5", "tr-3", "tr-4"), machine.currentState().items.map { it.track.id })
        assertEquals(1, machine.currentState().currentIndex)
    }

    @Test
    fun removeItemHandlesUpcomingActiveAndLastTrackCleanly() {
        val machine = createMachine()
        val tracks = (1..3).map { sampleTrack("tr-$it") }
        machine.setQueue(tracks, startIndex = 1, shuffle = false)
        val items = machine.currentState().items

        // Remove upcoming item
        val upcomingOutcome = machine.removeItem(items[2].queueEntryId)
        assertTrue(upcomingOutcome is QueueRemoveOutcome.RemovedUpcoming)
        assertEquals(listOf("tr-1", "tr-2"), machine.currentState().items.map { it.track.id })
        assertEquals(1, machine.currentState().currentIndex)

        // Remove active item when items remain -> clamps to last valid index
        val activeOutcome = machine.removeItem(items[1].queueEntryId)
        assertTrue(activeOutcome is QueueRemoveOutcome.RemovedActiveWithRemaining)
        assertEquals(listOf("tr-1"), machine.currentState().items.map { it.track.id })
        assertEquals(0, machine.currentState().currentIndex)

        // Remove last remaining track -> queue becomes empty
        val lastOutcome = machine.removeItem(items[0].queueEntryId)
        assertTrue(lastOutcome is QueueRemoveOutcome.Emptied)
        assertTrue(machine.currentState().items.isEmpty())
        assertEquals(-1, machine.currentState().currentIndex)
    }

    @Test
    fun reversibleShuffleAnchorsActiveTrackAndRestoresExactLinearOrder() {
        val machine = createMachine()
        val tracks = (1..5).map { sampleTrack("tr-$it") }
        machine.setQueue(tracks, startIndex = 2, shuffle = false)

        machine.setShuffle(true)
        val shuffled = machine.currentState()
        assertTrue(shuffled.shuffleEnabled)
        assertEquals(0, shuffled.currentIndex)
        assertEquals("tr-3", shuffled.items.first().track.id)
        assertEquals(tracks.map { it.id }.toSet(), shuffled.items.map { it.track.id }.toSet())
        assertNotEquals(listOf("tr-3", "tr-1", "tr-2", "tr-4", "tr-5"), shuffled.items.map { it.track.id })

        // Disable shuffle: restores original linear order and re-anchors currentIndex on tr-3.
        machine.setShuffle(false)
        val restored = machine.currentState()
        assertFalse(restored.shuffleEnabled)
        assertEquals(listOf("tr-1", "tr-2", "tr-3", "tr-4", "tr-5"), restored.items.map { it.track.id })
        assertEquals(2, restored.currentIndex)
        assertEquals("tr-3", restored.items[restored.currentIndex].track.id)
    }

    @Test
    fun setQueueWithShuffleEnabledAnchorsStartIndexAndRetainsLinearOrder() {
        val machine = createMachine()
        val tracks = (1..5).map { sampleTrack("tr-$it") }

        machine.setQueue(tracks, startIndex = 3, shuffle = true)
        val shuffled = machine.currentState()
        assertTrue(shuffled.shuffleEnabled)
        assertEquals(0, shuffled.currentIndex)
        assertEquals("tr-4", shuffled.items.first().track.id)

        machine.setShuffle(false)
        val unshuffled = machine.currentState()
        assertEquals(listOf("tr-1", "tr-2", "tr-3", "tr-4", "tr-5"), unshuffled.items.map { it.track.id })
        assertEquals(3, unshuffled.currentIndex)
    }

    @Test
    fun cycleRepeatLoopsThroughOffAllAndOne() {
        val machine = createMachine()
        assertEquals(RepeatMode.OFF, machine.currentState().repeatMode)
        assertEquals(RepeatMode.ALL, machine.cycleRepeat())
        assertEquals(RepeatMode.ONE, machine.cycleRepeat())
        assertEquals(RepeatMode.OFF, machine.cycleRepeat())
        assertNull(machine.currentState().items.firstOrNull())
    }

    @Test
    fun appendTracksWhenShuffleEnabledShufflesAddedBatchAfterExistingItems() {
        val tracks = (1..6).map { sampleTrack("tr-$it") }
        val machine = createMachine()
        val unshuffledMachine = createMachine()

        // First populate an empty queue with shuffle enabled via setQueue + appendTracks
        machine.setQueue(listOf(tracks[0]), startIndex = 0, shuffle = true)
        val batch = tracks.drop(1)
        machine.appendTracks(batch)

        val state = machine.currentState()
        assertEquals("tr-1", state.items.first().track.id)
        assertEquals(0, state.currentIndex)
        assertEquals(tracks.map { it.id }, machine.linearItems().map { it.track.id })
        assertEquals(batch.map { it.id }.toSet(), state.items.drop(1).map { it.track.id }.toSet())
        assertNotEquals(batch.map { it.id }, state.items.drop(1).map { it.track.id })

        // Appending multiple tracks to an already-shuffled empty queue also shuffles the added batch
        unshuffledMachine.setQueue(listOf(tracks[0]), startIndex = 0, shuffle = true)
        unshuffledMachine.removeItem(unshuffledMachine.currentState().items.first().queueEntryId)
        unshuffledMachine.appendTracks(batch)
        val fromEmptyShuffled = unshuffledMachine.currentState()
        assertTrue(fromEmptyShuffled.shuffleEnabled)
        assertEquals(0, fromEmptyShuffled.currentIndex)
        assertEquals(batch.map { it.id }.toSet(), fromEmptyShuffled.items.map { it.track.id }.toSet())
        assertEquals(batch.map { it.id }, unshuffledMachine.linearItems().map { it.track.id })
        assertNotEquals(batch.map { it.id }, fromEmptyShuffled.items.map { it.track.id })
    }

    @Test
    fun setQueueRecordsOriginalSourceIndexAcrossShuffleAndPlayNext() {
        val machine = createMachine()
        val tracks = (1..4).map { sampleTrack("tr-$it") }

        machine.setQueue(tracks, startIndex = 2, shuffle = true)
        val shuffled = machine.currentState()
        assertEquals(2, shuffled.items[shuffled.currentIndex].sourceIndex)

        machine.playNext(sampleTrack("tr-injected"))
        machine.skipToIndex(shuffled.currentIndex + 1)
        val injectedState = machine.currentState()
        assertEquals(-1, injectedState.items[injectedState.currentIndex].sourceIndex)

        machine.setShuffle(false)
        val linear = machine.currentState()
        assertEquals(listOf(0, 1, 2, -1, 3), linear.items.map { it.sourceIndex })
    }

    private fun createMachine(): QueueStateMachine {
        var nextId = 0
        return QueueStateMachine(
            random = Random(seed = 42),
            entryIdGenerator = { "entry_${++nextId}" },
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
            durationSec = 200,
            trackNumber = 1,
            discNumber = 1,
            genre = "Ambient",
            year = 2024,
            bitRateKbps = 320,
            suffix = "mp3",
            sizeBytes = 5_000L,
            coverArtId = "cov-1",
            createdAt = null,
            isStarred = false,
        )
}
