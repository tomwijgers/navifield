# Tasks: Mini-Player & Full-Screen Now Playing UI

**Feature ID:** `2.4`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.2)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-2.4-01: Add `formatDurationMs` and implement `PlayerUiState` + `PlayerViewModel`**
  * **Commit unit:** Single commit on branch `feat/2.4-mini-player-and-now-playing-ui` (chained from `2.3`).
  * **Tests First:**
    * Update `shared/src/commonTest/kotlin/com/navifield/ui/components/DurationFormatterTest.kt` to test `formatDurationMs` (`0ms`, sub-minute, hours, negative clamping).
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/player/PlayerViewModelTest.kt` (`Turbine` + fakes) testing:
      * `PlayerUiState` updates from `PlaybackController` & `QueueRepository`.
      * Drag scrub preview updates `positionMs` without calling `seekTo()`, then commits single `seekTo()` on release (`BR-2.4-02`).
      * Cold-start `restoreQueueIfNeeded()` restores once in `Paused` state (`FR-2.4-04`).
  * **Implementation:**
    * Add `formatDurationMs(ms: Long)` to `DurationFormatter.kt`.
    * Create `PlayerUiState.kt` and `PlayerViewModel.kt` in `commonMain/ui/player/`, and register in `SharedModule.kt`.
  * **Acceptance Criteria Covered:** `FR-2.4-01`, `FR-2.4-02`, `FR-2.4-04`, `BR-2.4-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-2.4-02: Build `MiniPlayerBar` and `NowPlayingSheet` with `tnum` typography & accessibility tests**
  * **Commit unit:** Single commit after `T-2.4-01`.
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/player/MiniPlayerBarUiTest.kt` verifying `40.dp` art, `2.dp` top progress, `>= 48.dp` buttons, disabled Heart slot (`BR-2.4-03`), and clean ellipsizing at `fontScale = 2.0f`.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/player/NowPlayingSheetUiTest.kt` verifying `LabelMono` `tnum` timestamps, Play/Pause FAB, Shuffle, Repeat (`OFF`/`ALL`/`ONE` labels), Skip, quality pill, scrub release commit, and disabled Queue/Download slots (`BR-2.4-03`).
  * **Implementation:**
    * Create `MiniPlayerBar.kt` and `NowPlayingSheet.kt` in `commonMain/ui/player/`.
  * **Acceptance Criteria Covered:** `FR-2.4-01`, `FR-2.4-02`, `BR-2.4-01`, `BR-2.4-02`, `BR-2.4-03`, `AC-2.4-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-2.4-03: Wire `MiniPlayerBar`, `NowPlayingSheet`, cold-start restore, and Play/Shuffle/indexed Track-tap across screens**
  * **Commit unit:** Single commit after `T-2.4-02`.
  * **Tests First:**
    * Update `DetailScreensUiTest.kt` (and `KoinGraphTest.kt`) to verify Play, Shuffle, index-aware `onTrackClick(index, track)` (including duplicate track IDs in playlists, `BR-2.4-04`), empty-track Play/Shuffle disabling, and `activeTrackId` `AccentPrimary` highlighting.
    * Update `NavifieldAppShellUiTest.kt` / add Robolectric integration assertion verifying `miniPlayerSlot = null` hides Mini-Player space cleanly and populated slot shows above bottom bar.
  * **Implementation:**
    * Wire `PlayerViewModel`, `restoreQueueIfNeeded()`, `MiniPlayerBar`, and `NowPlayingSheet` inside `NavifieldRoot.kt` + `NavifieldNavHost.kt` (keeping `NavifieldApp` stateless).
    * Update `DetailSharedComponents.kt`, `AlbumDetailScreen.kt`, `ArtistDetailScreen.kt`, `PlaylistDetailScreen.kt`, and `SearchScreen.kt` with Play/Shuffle/Track-tap & `activeTrackId` support.
  * **Acceptance Criteria Covered:** `FR-2.4-01`, `FR-2.4-03`, `FR-2.4-04`, `BR-2.4-04`, `AC-2.4-01`, `AC-2.4-02`.
  * **Verification Gate:**
    ```bash
    ./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
    ./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
    ./gradlew :androidApp:assembleDebug
    ```

---

## Feature Completion Checklist
- [ ] All tasks `T-2.4-01` through `T-2.4-03` completed with one commit per task.
- [ ] Confirmed zero raw color/spacing literals and `>= 48.dp` touch bounds across `MiniPlayerBar` and `NowPlayingSheet`.
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest`, `./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest`, `./gradlew :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
