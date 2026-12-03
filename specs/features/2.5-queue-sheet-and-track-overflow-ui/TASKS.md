# Tasks: Interactive Queue Sheet & Track Overflow Menu UI

**Feature ID:** `2.5`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.2)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-2.5-01: Implement `QueueSheetViewModel` and `QueueBottomSheet` (drag reorder, accessibility actions, swipe-to-remove)**
  * **Commit unit:** Single commit on branch `feat/2.5-queue-sheet-and-track-overflow-ui` (chained from `2.4`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/player/QueueSheetViewModelTest.kt` testing `QueueSheetUiState` derivation (`nowPlaying` vs `upcomingItems`), `moveUpcomingItem` index translation (`> currentIndex`), `removeItem`, and `skipToUpcomingItem`.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/player/QueueBottomSheetUiTest.kt` verifying:
      * Pinned **Now Playing** renders without drag handle or swipe dismiss (`BR-2.5-01`).
      * Upcoming rows expose `"Reorder track"` `contentDescription` (`>= 48.dp`), accessibility `"Move up"`/`"Move down"` `customActions`, tap-to-skip, and `SwipeToDismissBox` end-to-start removal.
      * Optional `4.1`/`4.2` extension slots render/hide cleanly (`BR-2.5-03`).
  * **Implementation:**
    * Create `QueueSheetViewModel.kt` and `QueueBottomSheet.kt` in `commonMain/ui/player/`, and register `QueueSheetViewModel` in `SharedModule.kt`.
  * **Acceptance Criteria Covered:** `FR-2.5-01`, `BR-2.5-01`, `BR-2.5-02`, `BR-2.5-03`, `AC-2.5-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-2.5-02: Implement `TrackOverflowMenu`, upgrade `TrackSearchRow`, and wire Queue sheet + `⋮` menus across screens**
  * **Commit unit:** Single commit after `T-2.5-01`.
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/components/TrackOverflowMenuUiTest.kt` verifying **Play Next** and **Add to Queue** callbacks, `>= 48.dp` menu item & `TrackSearchRow` `⋮` touch bounds, and disabled/hidden Milestone 3–4 slots (`BR-2.5-03`).
    * Update `DetailScreensUiTest.kt`, `SearchScreenUiTest.kt`, and `KoinGraphTest.kt` to verify `⋮` overflow actions and `QueueSheetViewModel` DI resolution.
  * **Implementation:**
    * Create `TrackOverflowMenu.kt` in `commonMain/ui/components/` and update `TrackSearchRow` in `MediaCards.kt`.
    * Wire the **Queue** button in `NowPlayingSheet` to open `QueueBottomSheet` inside `NavifieldRoot.kt`, and connect `TrackOverflowMenu` (`Play Next`, `Add to Queue`) on `AlbumDetailScreen`, `ArtistDetailScreen`, `PlaylistDetailScreen`, and `SearchScreen`.
  * **Acceptance Criteria Covered:** `FR-2.5-01`, `FR-2.5-02`, `BR-2.5-02`, `AC-2.5-01`, `AC-2.5-02`.
  * **Verification Gate:**
    ```bash
    ./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
    ./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
    ./gradlew :androidApp:assembleDebug
    ```

---

## Feature Completion Checklist
- [ ] All tasks `T-2.5-01` through `T-2.5-02` completed with one commit per task.
- [ ] Confirmed zero raw color/spacing literals, `>= 48.dp` touch bounds on drag handles and overflow menus, and `Now Playing` reorder/swipe protection.
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest`, `./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest`, `./gradlew :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
