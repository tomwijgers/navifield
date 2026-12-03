# Feature Specification: Mini-Player & Full-Screen Now Playing UI

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.4`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.2  
**Dependencies:** `1.2`, `1.6`, `2.1`, `2.2`, `2.3`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Build the Spotify-inspired persistent floating Mini-Player, Full-Screen Now Playing sheet, `PlayerViewModel`, and primary Play / Shuffle / Track-Tap playback wiring across Detail and Search screens.
* **In Scope:**
  * `formatDurationMs(ms: Long)` helper in `commonMain/ui/components/DurationFormatter.kt`.
  * `PlayerUiState` & `PlayerViewModel` combining `PlaybackController` (`2.1`, `2.2`), `QueueRepository` (`2.3`), smooth scrub preview state, idempotent cold-start queue restoration, and offline-unavailable event notices.
  * **Floating Mini-Player (`MiniPlayerBar`):** Anchored above the 3-tab bottom bar in `NavifieldRoot` -> `NavifieldApp(miniPlayerSlot = ...)` (`8.dp` rounded `NavifieldTheme.shapes.miniPlayer`, `SurfaceInteractive`, `2.dp` top edge progress indicator, `40.dp` `CoverArtImage(THUMB)`, track title + artist, `VerificationBadge` slot, nullable Heart button slot, Play/Pause button `>= 48.dp`). Hidden (`miniPlayerSlot = null`) when queue is empty.
  * **Full-Screen Now Playing View (`NowPlayingSheet`):** Expandable modal sheet with `12.dp`-rounded (`NavifieldTheme.shapes.heroCoverArt`) hero artwork, track title/artist, nullable Heart button slot (`2.8`), seekable scrubber with `LabelMono` (`tnum`) elapsed & remaining timestamps, transport controls (Shuffle, Previous, Play/Pause FAB in `AccentPrimary` `CircleShape`, Next, Repeat `OFF`/`ALL`/`ONE`), active stream quality pill (`LabelMono`), inline buffering/error status, and bottom action buttons for **Queue** (nullable/disabled until `2.5`) and **Download Offline** (nullable/disabled until `3.2`).
  * Wiring **Play**, **Shuffle**, index-aware **Track-Tap** (`onTrackClick(index, track)`), and `isActive` (`AccentPrimary`) track highlighting on **Album**, **Artist**, and **Playlist Detail** screens (`1.6`) plus track-tap playback on **Search** (`1.5`).
* **Out of Scope:**
  * Interactive Queue bottom sheet & `TrackOverflowMenu` (`2.5`), listening telemetry & Home shelves (`2.6`), scrobbling (`2.7`), Favorites Heart wiring (`2.8`), and offline download actions (`3.2`).

## 2. User Flows & Functional Requirements

* **FR-2.4-01 (Persistent Floating Mini-Player):** Whenever a track is loaded in the queue, the floating Mini-Player remains visible across **Home**, **Search**, **Your Library**, and **Detail** screens, updating progress and play/pause state in real time; tapping the Mini-Player body expands the Full-Screen Now Playing sheet.
* **FR-2.4-02 (Full-Screen Now Playing Controls):** Users can scrub to any timestamp, toggle **Shuffle**, cycle **Repeat** (`Off -> All -> One`), skip Next/Previous, toggle Play/Pause, and view the active stream quality pill.
* **FR-2.4-03 (Screen Play, Shuffle & Track-Tap Wiring):** Users can tap Play or Shuffle on Album/Playlist Detail headers, or tap any track row in Album/Artist/Playlist Detail or Search to start playing from that exact track index while highlighting the active track in `AccentPrimary`.
* **FR-2.4-04 (Cold-Start Mini-Player Restoration):** When `isServerConfigured` becomes `true` on app launch and `QueueRepository.restorePersistedQueue()` finds a saved queue, the Mini-Player appears immediately in `Paused` state ready for one-tap resume.

## 3. Domain Rules & Business Logic

* **BR-2.4-01 (Tabular Timestamps, Tokens & Accessibility):** All Now Playing timestamps must use `NavifieldTheme.typography.labelMono` (`tnum`); all colors, shapes, and spacing must come from `NavifieldTheme` (using named layout constants for `40.dp` mini-player cover art and `2.dp` top progress bar); all transport and action buttons must enforce `>= 48.dp x 48.dp` touch bounds, descriptive `contentDescription` labels (`"Play"`, `"Pause"`, `"Repeat off"`, `"Repeat all"`, `"Repeat one"`, etc.), and clean truncation at 200% font scale.
* **BR-2.4-02 (Smooth Scrub Preview):** While dragging the Now Playing seekbar, the UI previews the target timestamp smoothly without calling `seekTo()` on every drag frame, committing a single `PlaybackController.seekTo()` on drag release.
* **BR-2.4-03 (Unwired Slot Semantics & Stateless Shell Preservation):** Consistent with `BR-1.6-03`, unwired callbacks (`Heart` before `2.8`, `Queue` before `2.5`, `Download Offline` before `3.2`) are nullable and render disabled cleanly until wired. `NavifieldApp` remains Koin-free and stateless; `PlayerViewModel` and player sheets are hosted in `NavifieldRoot`.
* **BR-2.4-04 (Index-Aware Playlist Playback):** Tapping a track row in Playlist Detail (which may contain duplicate track IDs) must start queue playback at the exact tapped list index rather than searching by `trackId`.

## 4. Data Contracts & Interfaces

Consumes `PlaybackController` (`2.1`, `2.2`) and `QueueRepository` (`2.3`):

```kotlin
package com.navifield.ui.player

import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import com.navifield.ui.navigation.VerificationBadgeState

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
| **Scrubbing While Buffering** | User drags seekbar rapidly during stream buffering. | UI updates preview timestamp immediately on drag and commits single `seekTo()` on drag release (`BR-2.4-02`). |
| **Empty Queue** | Fresh app install or Disconnect clears queue. | `miniPlayerSlot` passed to `NavifieldApp` is `null` so zero empty mini-player padding renders above the bottom bar. |
| **200% Font Scale on Mini-Player** | Accessibility font scale set to 200%. | Track title and artist ellipsize cleanly without clipping Play/Pause or Heart buttons. |
| **Duplicate Track ID in Playlist** | Playlist contains Track T at index 1 and index 7; user taps index 7. | Playback starts at queue index `7`, not `1` (`BR-2.4-04`). |

## 6. Acceptance Criteria

1. **AC-2.4-01 (Maps to FR-2.4-01, FR-2.4-02, BR-2.4-01, BR-2.4-02, BR-2.4-03):** Given an active track, when navigating across Home, Search, Library, and Detail views, then the floating Mini-Player stays synchronized, renders cleanly at 200% font scale with `>= 48.dp` controls, and expanding Now Playing displays `tnum` timestamps, smooth scrub-on-release, and working Shuffle, Repeat, Play/Pause, and Skip controls.
2. **AC-2.4-02 (Maps to FR-2.4-03, FR-2.4-04, BR-2.4-04):** Given tracks in Detail/Search screens or a persisted Room queue on cold start, when tapping Play/Shuffle/track row or launching the app, then playback/restoration synchronizes cleanly and active tracks highlight in `AccentPrimary`.
