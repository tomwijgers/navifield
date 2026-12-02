# Feature Specification: Mini-Player, Now Playing & Queue Sheet UI

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.3`  
**Est. PR Size:** M/L  
**Priority:** P0  
**Status:** Ready v1.1  
**Dependencies:** `1.2`, `1.6`, `2.1`, `2.2`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Build the Spotify-inspired floating Mini-Player, Full-Screen Now Playing sheet, interactive Queue bottom sheet, and Play / Play Next / Add to Queue UI actions across Library, Search, and Detail screens.
* **In Scope:**
  * **Floating Mini-Player:** Anchored above the 3-tab bottom bar (`8.dp` rounded, `SurfaceInteractive`, `2.dp` top edge progress indicator, `40.dp` cover art, track title + artist, verification badge slot, Heart button slot, Play/Pause button). Hidden when queue is empty.
  * **Full-Screen Now Playing View:** Expandable modal sheet with `12.dp`-rounded hero artwork, track title/artist, Heart button slot, seekable scrubber with `LabelMono` (`tnum`) elapsed/remaining timestamps, transport controls (Shuffle, Previous, Play/Pause FAB in `AccentPrimary`, Next, Repeat `OFF`/`ALL`/`ONE`), active stream quality pill (`FLAC 980 kbps` or `OPUS 192 kbps`), and bottom actions for **Queue** and **Download Offline** (wired in `3.2`).
  * **Queue Bottom Sheet:** Displays **Now Playing** and **Manual Up Next** with drag-handle reordering (`index > currentIndex`) and swipe-to-remove (plus extension slots for **Save Queue as Local Playlist** `4.1`, **Infinite Play** toggle `4.2`, and **Auto-Queued** section `4.2`).
  * Wiring **Play**, **Shuffle**, **Play Next**, and **Add to Queue** on Album/Artist/Playlist Detail screens (`1.6`), Search, and Track `⋮` overflow menus.
* **Out of Scope:**
  * Listening telemetry/scrobbling/Favorites API wiring (`2.4`, `2.5`), offline download button actions (`3.2`), and local playlists/Infinite Play (`4.1`, `4.2`).

## 2. User Flows & Functional Requirements

* **FR-2.3-01 (Persistent Floating Mini-Player):** Whenever a track is loaded in the queue, the floating Mini-Player remains visible across **Home**, **Search**, **Your Library**, and **Detail** screens, updating progress and play/pause state in real time; tapping the Mini-Player body expands the Full-Screen Now Playing view.
* **FR-2.3-02 (Full-Screen Now Playing Controls):** Users can scrub to any timestamp, toggle **Shuffle**, cycle **Repeat** (`Off -> All -> One`), skip Next/Previous, toggle Play/Pause, view the active stream quality pill, and open the Queue sheet.
* **FR-2.3-03 (Queue Sheet & Overflow Menu Actions):** Users can tap Play/Shuffle on Detail headers, tap any track row to start playing from that index, choose **Play Next** / **Add to Queue** from `⋮` menus, and drag-reorder or swipe-remove upcoming tracks inside the Queue sheet.
* **FR-2.3-04 (Cold-Start Mini-Player Restoration):** When `QueueRepository.restorePersistedQueue()` returns a snapshot on app launch, the Mini-Player appears immediately in `Paused` state ready for one-tap resume.

## 3. Domain Rules & Business Logic

* **BR-2.3-01 (Tabular Timestamps & Accessibility):** All Now Playing timestamps must use `LabelMono` (`tnum`), and all transport buttons, drag handles (`"Reorder track"`), and track overflow triggers must enforce `>= 48.dp x 48.dp` touch bounds and `contentDescription` labels.
* **BR-2.3-02 (Smooth Scrub Preview):** While dragging the Now Playing seekbar, the UI previews the target timestamp smoothly without spamming `seekTo()` on every drag frame, committing `PlaybackController.seekTo()` on drag release.
* **BR-2.3-03 (Unwired Slot Semantics):** Consistent with `BR-1.6-03`, Milestone 2 unwired callbacks (`Heart` before `2.5`, `Download Offline` before `3.2`) are nullable and render disabled cleanly until wired, while Queue extension slots (`Save Queue`, `Infinite Play`, `Auto-Queued`) are optional parameters.

## 4. Data Contracts & Interfaces

Consumes `PlaybackController` (`2.1`) and `QueueRepository` (`2.2`):

```kotlin
package com.navifield.ui.player

data class PlayerUiState(
    val currentTrack: Track?,
    val status: PlaybackStatus,
    val positionMs: Long,
    val durationMs: Long,
    val qualityLabel: String?,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode,
    val verificationBadgeState: VerificationBadgeState = VerificationBadgeState.NONE,
    val isFavorite: Boolean = false
)
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Scrubbing While Buffering** | User drags seekbar rapidly during stream buffering. | UI updates preview timestamp immediately on drag and commits single `seekTo()` on drag release. |
| **Reordering Active Track Boundary** | User drags an upcoming track in Queue sheet. | Dragging is constrained to upcoming items (`index > currentIndex`) so `Now Playing` never shifts unexpectedly mid-drag. |
| **200% Font Scale on Mini-Player** | Accessibility font scale set to 200%. | Track title and artist ellipsize cleanly without clipping Play/Pause or Heart buttons. |

## 6. Acceptance Criteria

1. **AC-2.3-01 (Maps to FR-2.3-01, FR-2.3-02, BR-2.3-01, BR-2.3-02):** Given an active track, when navigating across Home, Search, Library, and Detail views, then the floating Mini-Player stays synchronized, and expanding Now Playing displays `tnum` timestamps and working scrub, Shuffle, Repeat, Play/Pause, and Skip controls.
2. **AC-2.3-02 (Maps to FR-2.3-03, FR-2.3-04):** Given tracks in Detail/Search lists and a Queue sheet, when invoking Play Next, Add to Queue, drag-reorder, swipe-remove, or cold-start restore, then the UI and `QueueRepository` stay synchronized.
