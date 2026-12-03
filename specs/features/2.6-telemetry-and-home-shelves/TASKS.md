# Tasks: Local Listening Telemetry & Home Shelves

**Feature ID:** `2.6`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.2)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-2.6-01: Implement pure-Kotlin `TelemetrySessionTracker`, `PlaybackTelemetryHook`, and domain contracts**
  * **Commit unit:** Single commit on branch `feat/2.6-telemetry-and-home-shelves` (chained from `2.5`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/telemetry/TelemetrySessionTrackerTest.kt` verifying:
      * Play triggers once at `>= 5_000ms` (even across pause/resume).
      * Completion triggers once at `>= 80%` or `>= 240_000ms` even after rewinding below 80% and re-crossing (`BR-2.6-02`).
      * Skip at `3_000ms` triggers `EarlySkip` without `PlayStarted`; skip at `10_000ms` triggers `EarlySkip` (`BR-2.6-01`) without `TrackCompleted`.
  * **Implementation:**
    * Create `TelemetryModels.kt` and `TelemetryRepository.kt` in `commonMain/domain/`.
    * Create `TelemetrySessionTracker.kt` and `PlaybackTelemetryHook.kt` in `commonMain/data/telemetry/`.
  * **Acceptance Criteria Covered:** `FR-2.6-01`, `BR-2.6-01`, `BR-2.6-02`, `AC-2.6-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-2.6-02: Upgrade `NavifieldDatabase` to v4 (`MIGRATION_3_4`), implement `RoomTelemetryRepository`, `PlaybackTelemetryObserver`, and `RECENTS` sort**
  * **Commit unit:** Single commit after `T-2.6-01`.
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/data/local/TelemetryMigrationAndDaoTest.kt` (Robolectric + Room) verifying:
      * `MIGRATION_3_4` preserves v1–v3 tables and creates `track_telemetry` and `container_recency`.
      * `observeMostPlayed`, `observeRecentlyPlayed`, and `observeQuickResume(6)` return accurately ordered results and filter out deleted containers.
      * `CatalogQueryDao` `observeAlbumsByRecents` / `observePlaylistsByRecents` prioritize `container_recency` and fall back cleanly when unplayed.
      * `DisconnectCleaner` wipes telemetry tables and resets `PlaybackTelemetryObserver` session state (`BR-2.6-03`).
  * **Implementation:**
    * Create `TrackTelemetryEntity.kt`, `ContainerRecencyEntity.kt`, `TelemetryDao.kt`, update `NavifieldDatabase.kt` (`CURRENT_VERSION = 4`, `MIGRATION_3_4`, `ALL_NAVIFIELD_MIGRATIONS`), commit exported `4.json`, update `CatalogQueryDao.kt` & `PlatformModule.android.kt`.
    * Create `RoomTelemetryRepository.kt` and `PlaybackTelemetryObserver.kt`, bind in `SharedModule.kt`, and start `PlaybackTelemetryObserver.start()` idempotently in `NavifieldApplication.kt`.
  * **Acceptance Criteria Covered:** `FR-2.6-01`, `FR-2.6-02`, `BR-2.6-03`, `AC-2.6-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-2.6-03: Upgrade `HomeViewModel` and `HomeScreen` with Quick-Resume grid, Most/Recently Played carousels, and container hooks**
  * **Commit unit:** Single commit after `T-2.6-02`.
  * **Tests First:**
    * Update `HomeViewModelTest.kt` (and `KoinGraphTest.kt`) to assert Quick-Resume, Most Played, and Recently Played state emissions.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/home/HomeDiscoveryShelvesUiTest.kt` verifying 2-column Quick-Resume grid (6 items), Most Played & Recently Played horizontal carousels, tap-to-play / tap-to-open-container, and clean hiding when history is empty.
  * **Implementation:**
    * Add `QuickResumeTile` and `TrackCard` in `MediaCards.kt`.
    * Update `PlayerViewModel.kt`, `HomeViewModel.kt`, `HomeScreen.kt`, and `NavifieldRoot.kt` / `NavifieldNavHost.kt` to pass `PlaybackContainerContext` from Album/Playlist detail starts and play tracks from Home shelves.
  * **Acceptance Criteria Covered:** `FR-2.6-02`, `AC-2.6-02`.
  * **Verification Gate:**
    ```bash
    ./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
    ./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
    ./gradlew :androidApp:assembleDebug
    ```

---

## Feature Completion Checklist
- [ ] All tasks `T-2.6-01` through `T-2.6-03` completed with one commit per task.
- [ ] Verified single-completion-per-session (`BR-2.6-02`), 20s skip rule (`BR-2.6-01`), and `4.json` schema committed.
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest`, `./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest`, `./gradlew :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
