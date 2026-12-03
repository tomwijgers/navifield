# Feature Specification: Interactive Queue Sheet & Track Overflow Menu UI

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.5`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.2  
**Dependencies:** `1.2`, `1.6`, `2.3`, `2.4`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Build the interactive Queue bottom sheet (with drag-handle reordering, TalkBack custom actions, and swipe-to-remove) and reusable `TrackOverflowMenu` (`Play Next`, `Add to Queue`) across Album/Artist/Playlist Detail and Search screens.
* **In Scope:**
  * `QueueSheetViewModel` & `QueueSheetUiState` exposing **Now Playing** + **Manual Up Next** (`index > currentIndex`), `moveUpcomingItem(fromUpcomingOffset, toUpcomingOffset)`, `removeItem(queueEntryId)`, and `skipToUpcomingItem(upcomingOffset)`.
  * **Queue Bottom Sheet (`QueueBottomSheet`):** Displays **Now Playing** pinned at the top and **Manual Up Next** with drag-handle reordering (`>= 48.dp`, `"Reorder track"` `contentDescription`, plus Compose accessibility `customActions` `"Move up"` / `"Move down"`), swipe-to-remove (`SwipeToDismissBox` on upcoming items only), and extension slots for **Save Queue as Local Playlist** (`4.1`), **Infinite Play** toggle (`4.2`), and **Auto-Queued** section (`4.2`).
  * Wiring the **Queue** button inside `NowPlayingSheet` (`2.4`) in `NavifieldRoot`.
  * **`TrackOverflowMenu`:** Reusable track `⋮` menu providing **Play Next** and **Add to Queue** (plus optional nullable slots for **Download Offline** `3.2` and **Add to Local Playlist** `4.1`).
  * Upgrading `TrackSearchRow` (`MediaCards.kt`) with optional `isActive`, `isOffline`, `isLocallyAvailable`, and `onOverflowClick` (`>= 48.dp` `⋮` button) and wiring `TrackOverflowMenu` across `AlbumDetailScreen`, `ArtistDetailScreen`, `PlaylistDetailScreen`, and `SearchScreen`.
* **Out of Scope:**
  * `MiniPlayerBar` & `NowPlayingSheet` (`2.4`), telemetry & Home shelves (`2.6`), scrobbling (`2.7`), Favorites Heart wiring (`2.8`), offline download actions (`3.2`), and local/infinite playlists (`4.1`, `4.2`).

## 2. User Flows & Functional Requirements

* **FR-2.5-01 (Interactive Queue Bottom Sheet):** Tapping the **Queue** button in `NowPlayingSheet` opens `QueueBottomSheet`, displaying **Now Playing** and **Manual Up Next**; users can tap an upcoming track to skip to it, drag its handle (or invoke TalkBack `"Move up"`/`"Move down"`) to reorder upcoming tracks, or swipe an upcoming track to remove it.
* **FR-2.5-02 (Track Overflow Actions Across Screens):** Tapping `⋮` on any track row in Album Detail, Artist Detail, Playlist Detail, or Search opens `TrackOverflowMenu`, where **Play Next** inserts the track immediately after `currentIndex` and **Add to Queue** appends it to the queue.

## 3. Domain Rules & Business Logic

* **BR-2.5-01 (Active Track Protection):** `Now Playing` cannot be dragged or swiped away inside `QueueBottomSheet`; reordering and swipe removal apply strictly to upcoming items (`index > currentIndex`).
* **BR-2.5-02 (Accessibility & Touch Targets):** Queue drag handles (`"Reorder track"`), TalkBack reorder `customActions`, swipe-to-remove rows, `TrackOverflowMenu` items, and `TrackSearchRow` `⋮` triggers must maintain `>= 48.dp` touch bounds and `contentDescription` labels without third-party drag-library lock-in.
* **BR-2.5-03 (Extension Slot Preservation):** `QueueBottomSheet` and `TrackOverflowMenu` expose nullable/optional slots for `Save Queue` (`4.1`), `Infinite Play` (`4.2`), `Auto-Queued` (`4.2`), `Download Offline` (`3.2`), and `Add to Local Playlist` (`4.1`) that hide or disable cleanly until wired.

## 4. Data Contracts & Interfaces

Consumes `QueueRepository` (`2.3`) and `PlayerViewModel` (`2.4`):

```kotlin
package com.navifield.ui.player

import com.navifield.domain.model.QueueItem
import com.navifield.domain.model.RepeatMode

data class QueueSheetUiState(
    val nowPlaying: QueueItem? = null,
    val upcomingItems: List<QueueItem> = emptyList(),
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF
)
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Dragging Track Above Index 0 of Up Next** | User drags first upcoming item upward toward `Now Playing`. | Drag target index clamps strictly to `0` (`currentIndex + 1` in queue) so `Now Playing` never shifts (`BR-2.5-01`). |
| **Queue Has 1 Track Only (`Now Playing`, Empty Up Next)** | User opens Queue sheet when playing a single track. | Displays `Now Playing` and a concise `"Up Next is empty"` notice without swipe/drag controls on `Now Playing`. |
| **Track `⋮` Pressed When Offline on Uncached Track** | User opens `⋮` on a dimmed track while offline. | `Play Next` / `Add to Queue` remain inspectable or gracefully handle offline unavailability on playback without crashing. |

## 6. Acceptance Criteria

1. **AC-2.5-01 (Maps to FR-2.5-01, BR-2.5-01, BR-2.5-02, BR-2.5-03):** Given a multi-track queue, when interacting with `QueueBottomSheet`, then `Now Playing` cannot be displaced, upcoming tracks reorder cleanly via drag handle or accessibility `"Move up"`/`"Move down"`, and swipe-to-remove deletes upcoming tracks without interrupting playback.
2. **AC-2.5-02 (Maps to FR-2.5-02, BR-2.5-02):** Given `TrackOverflowMenu` across Detail and Search screens, when tapping `⋮` -> **Play Next** or **Add to Queue**, then `QueueRepository` updates deterministically and `TrackSearchRow` `⋮` buttons meet `>= 48.dp` touch bounds.
