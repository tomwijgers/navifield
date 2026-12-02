# Tasks: Local Listening Telemetry & Home Shelves

**Feature ID:** `2.4`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-2.4-01: Implement pure-Kotlin `TelemetrySessionTracker` and domain contracts**
  * **Commit unit:** Single commit on branch `feat/2.4-telemetry-and-home-shelves` (chained from `2.3`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/telemetry/TelemetrySessionTrackerTest.kt` verifying:
      * Play triggers once at `>= 5_000ms` (even across pause/resume).
      * Completion triggers once at `>= 80%` or `>= 240_000ms` even after rewinding below 80% and re-crossing (`BR-2.4-02`).
      * Skip at `3_000ms` triggers `EarlySkip` without `PlayStarted`; skip at `10_000ms` triggers `EarlySkip` (`BR-2.4-01`) without `TrackCompleted`.
  * **Implementation:**
    * Create `TelemetryModels.kt` and `TelemetryRepository.kt` in `commonMain/domain/`.
    * Create `TelemetrySessionTracker.kt` in `commonMain/data/telemetry/`.
  * **Acceptance Criteria Covered:** `FR-2.4-01`, `BR-2.4-01`, `BR-2.4-02`, `AC-2.4-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.4-02: Upgrade `NavifieldDatabase` to v4 with telemetry tables, `RoomTelemetryRepository`, and observer**
  * **Commit unit:** Single commit after `T-2.4-01`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/local/TelemetryMigrationAndDaoTest.kt` (Robolectric + Room) verifying:
      * `MIGRATION_3_4` preserves v1–v3 tables and creates `track_telemetry` and `container_recency`.
      * `observeMostPlayed`, `observeRecentlyPlayed`, and `observeQuickResume(6)` return accurately ordered results and filter out deleted containers.
      * `DisconnectCleaner` wipes telemetry tables cleanly.
  * **Implementation:**
    * Create `TrackTelemetryEntity.kt`, `ContainerRecencyEntity.kt`, `TelemetryDao.kt`, update `NavifieldDatabase.kt` (`version = 4`, `MIGRATION_3_4`), create `RoomTelemetryRepository.kt` and `PlaybackTelemetryObserver.kt`, update `RoomCatalogQueryRepository` `RECENTS` sort, and wire Koin.
  * **Acceptance Criteria Covered:** `FR-2.4-01`, `FR-2.4-02`, `AC-2.4-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.4-03: Upgrade `HomeViewModel` and `HomeScreen` with Quick-Resume grid and Most/Recently Played carousels**
  * **Commit unit:** Single commit after `T-2.4-02`.
  * **Tests First:**
    * Update `HomeViewModelTest` to assert Quick-Resume, Most Played, and Recently Played state emissions.
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/home/HomeDiscoveryShelvesUiTest.kt` verifying 2-column Quick-Resume grid (6 items), Most Played & Recently Played horizontal carousels, and clean hiding when history is empty.
  * **Implementation:**
    * Update `HomeViewModel.kt`, `HomeScreen.kt`, and detail/player play-container hooks to record `QuickResumeType` recency.
  * **Acceptance Criteria Covered:** `FR-2.4-02`, `AC-2.4-02`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-2.4-01` through `T-2.4-03` completed with one commit per task.
- [ ] Verified single-completion-per-session (`BR-2.4-02`) and 20s skip rule (`BR-2.4-01`).
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
