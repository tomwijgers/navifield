# Implementation Plan: Mini-Player & Full-Screen Now Playing UI

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.4`  
**Dependencies:** `1.2`, `1.6`, `2.1`, `2.2`, `2.3`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.2)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── di/
│   │   └── SharedModule.kt                   # Registers PlayerViewModel
│   └── ui/
│       ├── components/
│       │   └── DurationFormatter.kt          # Adds formatDurationMs(ms: Long)
│       ├── player/
│       │   ├── PlayerUiState.kt
│       │   ├── PlayerViewModel.kt            # Combines PlaybackController + QueueRepository + scrub preview
│       │   ├── MiniPlayerBar.kt              # 8.dp floating bar, 2.dp top progress, 40.dp cover art
│       │   └── NowPlayingSheet.kt            # 12.dp hero art, tnum scrubber, transport controls, quality pill
│       ├── detail/
│       │   ├── DetailSharedComponents.kt     # activeTrackId + index-aware onTrackClick(index, track)
│       │   ├── AlbumDetailScreen.kt          # Wires onPlay, onShuffle, onTrackClick, activeTrackId
│       │   ├── ArtistDetailScreen.kt         # Wires onTrackClick, activeTrackId
│       │   └── PlaylistDetailScreen.kt       # Wires onPlay, onShuffle, onTrackClick, activeTrackId
│       ├── search/
│       │   └── SearchScreen.kt               # Adds onPlayTrack callback on track results
│       ├── navigation/
│       │   └── NavifieldNavHost.kt           # Passes playback callbacks / activeTrackId to Detail & Search
│       └── NavifieldRoot.kt                  # Hosts PlayerViewModel, cold-start restore, MiniPlayerBar & NowPlayingSheet
├── commonTest/kotlin/com/navifield/ui/
│   ├── components/DurationFormatterTest.kt   # Adds formatDurationMs tests
│   └── player/PlayerViewModelTest.kt
└── androidHostTest/kotlin/com/navifield/ui/
    ├── player/
    │   ├── MiniPlayerBarUiTest.kt            # 200% font scale, >= 48.dp bounds, hidden when null
    │   └── NowPlayingSheetUiTest.kt          # tnum timestamps, scrub release commit, transport buttons, slots
    └── detail/
        └── DetailScreensUiTest.kt            # Verifies Play/Shuffle/Track tap & activeTrackId highlight
```

---

## 2. UI & State Management Decisions

* **`PlayerViewModel`:**
  * Combines `PlaybackController.state`, `QueueRepository.observeQueue()`, and local `scrubPreviewPositionMs: Long?` (`BR-2.4-02`). While scrubbing, `positionMs` in `PlayerUiState` reflects `scrubPreviewPositionMs`; on release, calls `playbackController.seekTo(target)` and clears the preview.
  * Exposes `playTracks(tracks, startIndex, shuffle)`, `playNext(track)`, `addToQueue(track)`, `togglePlayPause()`, `toggleShuffle()`, `cycleRepeat()`, `skipNext()`, `skipPrevious()`, `onScrubStart()`, `onScrubChange(positionMs)`, `onScrubFinish(positionMs)`, and `restoreQueueIfNeeded()`.
  * Forwards `PlaybackEvent.OfflineTrackUnavailable` through a `SharedFlow<String>` notice channel for non-blocking UI messaging.
* **`MiniPlayerBar`:**
  * Uses `NavifieldTheme.colors.surfaceInteractive`, `NavifieldTheme.shapes.miniPlayer` (`8.dp`), `MiniPlayerProgressHeight = 2.dp` top edge `LinearProgressIndicator` (`AccentPrimary`), `MiniPlayerArtSize = 40.dp` `CoverArtImage(THUMB)`, title + artist (`TextOverflow.Ellipsis`), `VerificationBadge`, nullable Heart `IconButton` (`>= 48.dp`), and Play/Pause `IconButton` (`>= 48.dp`).
* **`NowPlayingSheet`:**
  * Full-height modal sheet (`ModalBottomSheet` with `surfacePrimary`/`surfaceElevated`, or full-screen animated sheet) rendering `12.dp` (`NavifieldTheme.shapes.heroCoverArt`) `CoverArtImage(HERO)`, title & artist, nullable Heart toggle, `Slider` scrub bar with `LabelMono` (`tnum`) elapsed & remaining times (`formatDurationMs`), Shuffle / Previous / Play-Pause FAB (`CircleShape`, `AccentPrimary`) / Next / Repeat (`Repeat` vs `RepeatOne` icons with explicit `"Repeat off"` / `"Repeat all"` / `"Repeat one"` `contentDescription`), quality pill (`LabelMono`), inline error/buffering banner, and bottom **Queue** + **Download Offline** actions (both nullable, disabled when `null` per `BR-2.4-03`).
* **Hosting in `NavifieldRoot` (Preserving `NavifieldApp` Testability):**
  * `NavifieldRoot` injects `playerViewModel: PlayerViewModel = koinViewModel()`, triggers `LaunchedEffect(isServerConfigured) { if (isServerConfigured) playerViewModel.restoreQueueIfNeeded() }`, passes `miniPlayerSlot = if (playerState.currentTrack != null) { { MiniPlayerBar(...) } } else null` to `NavifieldApp`, and hosts `NowPlayingSheet` when expanded.
  * `NavifieldApp` stays Koin-free so `NavifieldAppShellUiTest` continues passing untouched.
* **Screen Integrations (`Detail` & `Search`):**
  * Update `DetailSharedComponents.detailTrackItems` and `AlbumDetailScreen` / `ArtistDetailScreen` / `PlaylistDetailScreen` (both stateful and stateless signatures, with defaults preserving `DetailScreensUiTest` compatibility) to accept `activeTrackId: String? = null` and `onTrackClick: ((Int, Track) -> Unit)? = null`, passing `isActive = track.id == activeTrackId` to `TrackRow` and disabling Play/Shuffle when `tracks.isEmpty()`.
  * Update `SearchScreen` / `SearchScreenContent` with `onPlayTrack: ((Track) -> Unit)? = null` (wired in `NavifieldRoot` to `playerViewModel.playTracks(listOf(track), 0)` when provided, falling back to `onOpenAlbum` if `null`).

---

## 3. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
./gradlew :androidApp:assembleDebug
```
