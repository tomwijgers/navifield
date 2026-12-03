# Tasks: Queue Engine & Persistence

**Feature ID:** `2.3`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.2)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-2.3-01: Implement pure-Kotlin `QueueStateMachine` (mutations, reorder guard, reversible shuffle, repeat)**
  * **Commit unit:** Single commit on branch `feat/2.3-queue-engine-and-persistence` (chained from `2.2`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/model/QueueStateMachineTest.kt` testing:
      * `setQueue` (linear and `shuffle = true` anchoring `startIndex` track), `playNext` (inserts at `currentIndex + 1`), `addToQueue`, `appendTracks`.
      * `moveItem` succeeds for `fromIndex > currentIndex && toIndex > currentIndex` and rejects attempts to move `<= currentIndex` (`BR-2.3-03`).
      * `removeItem` on upcoming track vs active track vs last track.
      * `setShuffle(true)` then `setShuffle(false)` keeps `currentIndex` anchored on the active track and restores exact original `linearOrder` (`BR-2.3-01`).
      * `cycleRepeat()` cycles `OFF -> ALL -> ONE -> OFF`.
  * **Implementation:**
    * Create `QueueModels.kt`, `QueueStateMachine.kt` (zero `java.*` imports), and `QueueRepository.kt` in `commonMain/domain/`.
  * **Acceptance Criteria Covered:** `FR-2.3-01`, `FR-2.3-02`, `BR-2.3-01`, `BR-2.3-03`, `AC-2.3-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-2.3-02: Upgrade `NavifieldDatabase` to v3 with queue persistence entities, DAOs, and `MIGRATION_2_3`**
  * **Commit unit:** Single commit after `T-2.3-01`.
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/data/local/QueuePersistenceMigrationTest.kt` (Robolectric + Room) verifying:
      * `MIGRATION_2_3` preserves v2 catalog tables and creates `persisted_queue_items` and `persisted_queue_state`.
      * Transactional queue save + restore round-trips `items`, `linearPosition`, `currentIndex`, `shuffleEnabled`, `repeatMode`, and `positionMs`.
      * Chunked `selectTracksByIds` handles `> 500` IDs cleanly.
  * **Implementation:**
    * Create `PersistedQueueItemEntity.kt`, `PersistedQueueStateEntity.kt`, `QueuePersistenceDao.kt`, update `NavifieldDatabase.kt` (`CURRENT_VERSION = 3`, `MIGRATION_2_3`, `ALL_NAVIFIELD_MIGRATIONS`), update `DatabaseFactory.android.kt` & `CatalogDatabaseMigrationAndUpsertTest.kt` to use `*ALL_NAVIFIELD_MIGRATIONS`, expose `QueuePersistenceDao` in `PlatformModule.android.kt`, and commit exported `shared/schemas/com.navifield.data.local.NavifieldDatabase/3.json`.
  * **Acceptance Criteria Covered:** `FR-2.3-03`, `AC-2.3-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-2.3-03: Implement `DefaultQueueRepository` with `PlaybackController` sync, 5s debounce, idempotent restore, and `DisconnectCleaner`**
  * **Commit unit:** Single commit after `T-2.3-02`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/repository/DefaultQueueRepositoryTest.kt` (fake `PlaybackController` + fake `QueuePersistenceDao` + virtual time) verifying:
      * Queue mutations push synced playlists to `PlaybackController.syncQueue(...)` without interrupting active playback (`startPositionMs = null`) and `onExternalIndexChanged` avoids feedback loops.
      * Position persistence throttles to `>= 5_000ms` during continuous playback and flushes immediately on pause/track change (`BR-2.3-02`).
      * `restorePersistedQueue()` drops missing catalog track IDs cleanly, restores `Paused` mode (`autoPlay = false`) at saved `positionMs`, and is idempotent on repeat calls (`BR-2.3-04`).
      * `DisconnectCleaner.clearLocalData()` clears persisted queue tables and resets in-memory queue state (`BR-2.3-04`).
    * Update `KoinGraphTest.kt` to resolve `QueueRepository`.
  * **Implementation:**
    * Create `DefaultQueueRepository.kt` in `commonMain/data/repository/` and bind as `QueueRepository` + `DisconnectCleaner` in `SharedModule.kt`.
  * **Acceptance Criteria Covered:** `FR-2.3-01`, `FR-2.3-02`, `FR-2.3-03`, `BR-2.3-02`, `BR-2.3-04`, `AC-2.3-01`, `AC-2.3-02`.
  * **Verification Gate:**
    ```bash
    ./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
    ./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
    ./gradlew :androidApp:assembleDebug
    ```

---

## Feature Completion Checklist
- [ ] All tasks `T-2.3-01` through `T-2.3-03` completed with one commit per task.
- [ ] Verified `DomainLayerIsolationTest` passes, reversible shuffle preserves `linearOrder`, `BR-2.3-03` prevents displacing active track, and `3.json` schema is committed.
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest`, `./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest`, `./gradlew :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
