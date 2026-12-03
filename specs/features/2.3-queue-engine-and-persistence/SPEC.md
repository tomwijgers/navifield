# Feature Specification: Queue Engine & Persistence

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.3`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.2  
**Dependencies:** `1.4`, `2.1`, `2.2`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Build the pure-Kotlin queue state engine (`QueueRepository`) supporting reversible shuffle, repeat modes, queue reordering/mutation, and Room-backed queue/position persistence across cold restarts.
* **In Scope:**
  * `QueueRepository` & domain queue state machine (`QueueItem`, `QueueItemSource`, `PlaybackQueueState`, `PersistedQueueSnapshot`, reusing `RepeatMode` from `2.1`).
  * Queue mutation operations: `setQueue`, `playNext` (inserts immediately after `currentIndex`), `addToQueue`, `appendTracks` (bulk append for `4.2`), `moveItem`, `removeItem`, `skipToIndex`, `setShuffle` (preserving original linear order and anchoring `currentIndex` on the active track), and `cycleRepeat` (`OFF -> ALL -> ONE`).
  * Integration syncing queue mutations cleanly with `PlaybackController` (`2.1`, `2.2`) and observing `PlaybackEvent.TrackIndexChanged` when ExoPlayer advances naturally or via system controls.
  * Room v3 entities & DAOs (`MIGRATION_2_3`, exported `3.json`) persisting queue entries, `currentIndex`, `shuffleEnabled`, `repeatMode`, and debounced `positionMs` across app restarts, plus idempotent cold-start restoration in `Paused` state and `DisconnectCleaner` cleanup.
* **Out of Scope:**
  * Mini-Player, Now Playing, and Queue Bottom Sheet UI (`2.4`, `2.5`), lookahead window caching (`3.4`), and Infinite Play auto-extension (`4.2`).

## 2. User Flows & Functional Requirements

* **FR-2.3-01 (Queue Initialization & Mutations):** Replacing the queue, inserting via **Play Next**, appending via **Add to Queue**, bulk appending, reordering upcoming items (`index > currentIndex`), and removing items update `PlaybackQueueState` deterministically and synchronize ExoPlayer's playlist without interrupting the currently playing audio.
* **FR-2.3-02 (Reversible Shuffle & Repeat Modes):** Toggling Shuffle randomizes upcoming items while keeping the active track at `currentIndex` and restores the original linear order when toggled off; Repeat cycles cleanly across `OFF`, `ALL`, and `ONE` and propagates to `PlaybackController.setRepeatMode(...)`.
* **FR-2.3-03 (Debounced Position & Queue Persistence):** Queue structure, active index, shuffle/repeat settings, and playback position are persisted in Room and restored into `PlaybackController` (`autoPlay = false`) on cold start in `Paused` state.

## 3. Domain Rules & Business Logic

* **BR-2.3-01 (Single Source of Queue Order & Pure-Kotlin IDs):** Shuffle mode maintains both the original linear order and an active shuffled order (keeping `currentIndex` anchored on the currently playing track when toggling Shuffle on/off). `QueueStateMachine` uses an injectable `entryIdGenerator: () -> String` and `kotlin.random.Random` with zero `java.*` imports (`DomainLayerIsolationTest`).
* **BR-2.3-02 (Debounced Position Persistence):** Playback position must persist on pause, track change, and at most every 5 seconds during active playback to avoid excessive Room disk writes.
* **BR-2.3-03 (Active Track Reorder Guard):** Reordering operations must validate `fromIndex > currentIndex` and `toIndex > currentIndex` so the currently playing item cannot be displaced mid-playback via drag actions.
* **BR-2.3-04 (Idempotent Cold-Start Restore & Disconnect Reset):** `restorePersistedQueue()` must be safe against repeated calls (no-op if a live queue is already loaded), and `DisconnectCleaner` must reset both Room queue tables and in-memory queue state on Disconnect/server switch.

## 4. Data Contracts & Interfaces

Uses `RepeatMode` from `2.1`:

```kotlin
package com.navifield.domain.model

enum class QueueItemSource { MANUAL, AUTO_INFINITE }

data class QueueItem(
    val queueEntryId: String,
    val track: Track,
    val source: QueueItemSource
)

data class PlaybackQueueState(
    val items: List<QueueItem>,
    val currentIndex: Int,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode
)

data class PersistedQueueSnapshot(
    val state: PlaybackQueueState,
    val positionMs: Long
)
```

```kotlin
package com.navifield.domain.repository

import com.navifield.domain.model.PersistedQueueSnapshot
import com.navifield.domain.model.PlaybackQueueState
import com.navifield.domain.model.QueueItemSource
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface QueueRepository {
    fun observeQueue(): Flow<PlaybackQueueState>
    suspend fun setQueue(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false)
    suspend fun playNext(track: Track)
    suspend fun addToQueue(track: Track)
    suspend fun appendTracks(tracks: List<Track>, source: QueueItemSource = QueueItemSource.MANUAL)
    suspend fun moveItem(fromIndex: Int, toIndex: Int)
    suspend fun removeItem(queueEntryId: String)
    suspend fun skipToIndex(index: Int)
    suspend fun onExternalIndexChanged(newIndex: Int)
    suspend fun setShuffle(enabled: Boolean)
    suspend fun cycleRepeat(): RepeatMode
    suspend fun savePosition(positionMs: Long)
    suspend fun restorePersistedQueue(): PersistedQueueSnapshot?
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Cold Start After Process Death** | User killed app mid-album and reopens it. | Restores persisted queue, track metadata, `repeatMode`, and saved timestamp into `PlaybackController.syncQueue(..., autoPlay = false)` in `Paused` state without auto-playing unprompted. |
| **Current Track Removed by Sync** | A persisted queue track was deleted on the Navidrome server during sync. | Gracefully drops missing track IDs during queue restoration; advances/clamps index or resets cleanly (`currentIndex = -1`) if queue becomes empty. |
| **Removing Active Track vs Upcoming Track** | User removes an upcoming item (`index > currentIndex`) vs active item. | Upcoming item removes seamlessly (`startPositionMs = null`); removing active item advances cleanly to next track or calls `clearPlayback()` if queue becomes empty. |
| **Repeated Restore Calls** | Recomposition or Activity re-creation triggers `restorePersistedQueue()` while music is playing. | Idempotent guard sees live queue already populated and returns current state without interrupting playback. |

## 6. Acceptance Criteria

1. **AC-2.3-01 (Maps to FR-2.3-01, FR-2.3-02, BR-2.3-01, BR-2.3-03):** Given a 5-track queue in `commonTest`, when invoking `playNext`, `addToQueue`, `moveItem`, and toggling Shuffle on/off, then queue order and `currentIndex` remain consistent and reversible when unshuffling, and `DomainLayerIsolationTest` passes.
2. **AC-2.3-02 (Maps to FR-2.3-03, BR-2.3-02, BR-2.3-04):** Given a saved queue at track 2, position `45_000ms`, when `restorePersistedQueue()` runs on simulated app restart (including when one track was deleted from catalog), then surviving tracks, index, shuffle/repeat settings, and position restore accurately in `Paused` state, and `DisconnectCleaner` clears both Room and in-memory queue state.
