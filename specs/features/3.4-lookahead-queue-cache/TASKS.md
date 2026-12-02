# Tasks: Temporary 5-Track Lookahead Queue Cache

**Feature ID:** `3.4`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-3.4-01: Implement pure-Kotlin `LookaheadWindowCalculator` with wraparound & deduplication tests**
  * **Commit unit:** Single commit on branch `feat/3.4-lookahead-queue-cache` (chained from `3.3`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/storage/LookaheadWindowCalculatorTest.kt` testing:
      * 10-track queue at index 0 -> fetch targets 1..5; advance to index 1 -> evicts 0, fetches 6 (`AC-3.4-01`).
      * Permanently downloaded tracks skipped from fetch targets (`AC-3.4-02`).
      * Duplicate `trackId` in queue retained until last occurrence leaves `[currentIndex .. currentIndex + 5]`.
      * `RepeatMode.ALL` wraps modulo `queue.size` up to 5 distinct upcoming tracks (`BR-3.4-03`).
  * **Implementation:**
    * Create `LookaheadWindowCalculator.kt` and `LookaheadCacheCoordinator.kt` in `commonMain/domain/storage/`.
  * **Acceptance Criteria Covered:** `FR-3.4-01`, `FR-3.4-02`, `FR-3.4-03`, `BR-3.4-01`, `BR-3.4-03`, `AC-3.4-01`, `AC-3.4-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.4-02: Implement `DefaultLookaheadCacheCoordinator` with transport quality policy and eviction safety**
  * **Commit unit:** Single commit after `T-3.4-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/storage/DefaultLookaheadCacheCoordinatorTest.kt` verifying:
      * Cellular default uses Cellular quality preset; `wifiOnlyLookahead = true` suspends new cellular pre-fetches without evicting existing cache (`AC-3.4-03`).
      * `< 250 MB` `InsufficientStorage` / `VerificationFailed` skips silently without throwing (`BR-3.4-02`).
      * Eviction never deletes `PERMANENT` files and defers deletion of an active playing file until track changes.
      * `clearAllLookaheadCache()` clears `LOOKAHEAD` tier cleanly (`LookaheadCacheCleaner`).
  * **Implementation:**
    * Extend `PlaybackSettingsRepository` with `wifiOnlyLookahead` (default `false`), create `DefaultLookaheadCacheCoordinator.kt`, and bind as `LookaheadCacheCoordinator` + `LookaheadCacheCleaner` in Koin.
  * **Acceptance Criteria Covered:** `FR-3.4-01`, `FR-3.4-02`, `FR-3.4-03`, `FR-3.4-04`, `BR-3.4-02`, `AC-3.4-02`, `AC-3.4-03`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.4-03: Wire `LOOKAHEAD_CACHED` badges, Wi-Fi-only toggle, and Clear Lookahead Cache UI**
  * **Commit unit:** Single commit after `T-3.4-02`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/LookaheadBadgeAndSettingsUiTest.kt` verifying:
      * Lookahead-cached tracks show `StatusLookaheadCached` bolt badge + `"Temporarily cached for lookahead"` `contentDescription` in Queue, Mini-Player, and `TrackRow` (yielding to `OFFLINE_VERIFIED` if also permanent).
      * Settings displays **"Wi-Fi only lookahead caching"** toggle and working **"Clear Lookahead Cache"** button.
  * **Implementation:**
    * Wire `LookaheadCacheCoordinator.observeLookaheadTrackIds()` into `PlayerViewModel`, `QueueSheetViewModel`, and `DetailViewModels`; wire toggle & clear action in `SettingsViewModel` / `SettingsScreen`.
  * **Acceptance Criteria Covered:** `FR-3.4-05`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-3.4-01` through `T-3.4-03` completed with one commit per task.
- [ ] Confirmed lookahead eviction never touches `files/offline_verified/` and respects the `250 MB` disk reserve.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
