# Implementation Plan: Mini-Player, Now Playing & Queue Sheet UI

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.3`  
**Dependencies:** `1.2`, `1.6`, `2.1`, `2.2`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/ui/
│   ├── player/
│   │   ├── PlayerUiState.kt
│   │   ├── PlayerViewModel.kt          # Combines PlaybackController + QueueRepository + scrub preview state
│   │   ├── QueueSheetViewModel.kt      # Queue reordering, swipe removal, skipToIndex
│   │   ├── MiniPlayerBar.kt            # 8.dp floating bar, 2.dp top progress bar, 40.dp cover art
│   │   ├── NowPlayingSheet.kt          # 12.dp hero art, tnum scrubber, transport controls, quality pill
│   │   └── QueueBottomSheet.kt         # Now Playing + Manual Up Next + extension slots (4.1 / 4.2)
│   └── components/
│       └── TrackOverflowMenu.kt        # Play Next, Add to Queue (+ slots for 3.2/4.1)
├── commonTest/kotlin/com/navifield/ui/player/
│   ├── PlayerViewModelTest.kt
│   └── QueueSheetViewModelTest.kt
└── androidUnitTest/kotlin/com/navifield/ui/player/
    ├── MiniPlayerBarUiTest.kt          # 200% font scale + 48.dp touch bounds + progress indicator
    ├── NowPlayingSheetUiTest.kt        # tnum timestamps + scrub release commit + transport buttons
    └── QueueBottomSheetUiTest.kt       # reorder guard + swipe remove + cold-start mini-player
```

---

## 2. UI & State Management Decisions

* **`PlayerViewModel`:**
  * Combines `PlaybackController.state`, `QueueRepository.observeQueue()`, and local `scrubPreviewPositionMs: Long?` (`BR-2.3-02`). While scrubbing, `displayedPositionMs` uses `scrubPreviewPositionMs`; on release, calls `playbackController.seekTo(target)` and clears preview.
  * Exposes `playAlbum(tracks, startIndex, shuffle)`, `playNext(track)`, `addToQueue(track)`, `togglePlayPause()`, `toggleShuffle()`, `cycleRepeat()`, `skipNext()`, `skipPrevious()`.
  * Triggers `queueRepository.restorePersistedQueue()` once on startup so `MiniPlayerBar` appears immediately in `Paused` state when a saved queue exists (`FR-2.3-04`).
* **`MiniPlayerBar`:**
  * Uses `NavifieldTheme.colors.surfaceInteractive`, `NavifieldTheme.shapes.miniPlayer` (`8.dp`), `2.dp` top edge `LinearProgressIndicator` (`AccentPrimary`), `40.dp` `CoverArtImage(THUMB)`, title + artist (`TextOverflow.Ellipsis`), `VerificationBadge`, Heart `IconButton` (`>= 48.dp`), and Play/Pause `IconButton` (`>= 48.dp`).
* **`NowPlayingSheet` & `QueueBottomSheet`:**
  * Hosted in `NavifieldApp` (`miniPlayerSlot` + modal sheet overlay) so tapping `MiniPlayerBar` expands `NowPlayingSheet`, and tapping Queue opens `QueueBottomSheet`.
  * `QueueBottomSheet` renders **Now Playing** pinned at the top, followed by **Manual Up Next** items (`index > currentIndex`) with `>= 48.dp` drag handles (`"Reorder track"`) and swipe-to-remove.
* **Screen Integrations (`1.5`, `1.6`):**
  * Wire `onPlay`, `onShuffle`, `onTrackClick(index)` on `AlbumDetailScreen`, `ArtistDetailScreen`, `PlaylistDetailScreen`, and `SearchScreen`, plus `TrackOverflowMenu` (`Play Next`, `Add to Queue`) on every `TrackRow`.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
