# Tasks: Mini-Player, Now Playing & Queue Sheet UI

**Feature ID:** `2.3`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-2.3-01: Implement `PlayerViewModel` and `QueueSheetViewModel` with scrub-preview and cold-start restore tests**
  * **Commit unit:** Single commit on branch `feat/2.3-mini-player-now-playing-and-queue-ui` (chained from `2.2`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/player/PlayerViewModelTest.kt` (`Turbine` + fakes) testing:
      * `PlayerUiState` updates from `PlaybackController` & `QueueRepository`.
      * Drag scrub preview updates displayed position without calling `seekTo()`, then commits single `seekTo()` on release (`BR-2.3-02`).
      * Cold-start `restorePersistedQueue()` populates `MiniPlayerBar` state in `Paused`.
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/player/QueueSheetViewModelTest.kt` testing `moveUpcomingItem`, `removeItem`, `skipToIndex`.
  * **Implementation:**
    * Create `PlayerUiState.kt`, `PlayerViewModel.kt`, `QueueSheetViewModel.kt` in `commonMain/ui/player/` and register in Koin.
  * **Acceptance Criteria Covered:** `FR-2.3-01`, `FR-2.3-02`, `FR-2.3-04`, `BR-2.3-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.3-02: Build `MiniPlayerBar` and `NowPlayingSheet` with accessibility & `tnum` typography tests**
  * **Commit unit:** Single commit after `T-2.3-01`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/player/MiniPlayerBarUiTest.kt` verifying `MiniPlayerBar` hides when `currentTrack == null`, displays `40.dp` art, `2.dp` top progress, `>= 48.dp` buttons, and renders cleanly at `fontScale = 2.0f`.
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/player/NowPlayingSheetUiTest.kt` verifying `LabelMono` `tnum` timestamps, Play/Pause FAB, Shuffle, Repeat, Skip, quality pill, and disabled Milestone 2 Heart/Download slots (`BR-2.3-03`).
  * **Implementation:**
    * Create `MiniPlayerBar.kt` and `NowPlayingSheet.kt` in `commonMain/ui/player/`.
  * **Acceptance Criteria Covered:** `FR-2.3-01`, `FR-2.3-02`, `BR-2.3-01`, `BR-2.3-03`, `AC-2.3-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.3-03: Build `QueueBottomSheet`, `TrackOverflowMenu`, and wire playback actions across screens**
  * **Commit unit:** Single commit after `T-2.3-02`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/player/QueueBottomSheetUiTest.kt` verifying Now Playing header, upcoming reorder constraint (`index > currentIndex`), swipe-to-remove, `"Reorder track"` `contentDescription` (`>= 48.dp`), and `TrackOverflowMenu` (`Play Next`, `Add to Queue`).
  * **Implementation:**
    * Create `QueueBottomSheet.kt` (`commonMain/ui/player/`) and `TrackOverflowMenu.kt` (`commonMain/ui/components/`).
    * Wire `MiniPlayerBar`, `NowPlayingSheet`, `QueueBottomSheet` into `NavifieldApp`, and connect Play / Shuffle / Track tap / `TrackOverflowMenu` on `Detail` and `Search` screens.
  * **Acceptance Criteria Covered:** `FR-2.3-03`, `FR-2.3-04`, `AC-2.3-01`, `AC-2.3-02`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-2.3-01` through `T-2.3-03` completed with one commit per task.
- [ ] Confirmed zero raw color/spacing literals and `>= 48.dp` touch bounds across player & queue controls.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
