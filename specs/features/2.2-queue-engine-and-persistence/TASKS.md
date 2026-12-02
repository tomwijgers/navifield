# Tasks: Queue Engine & Persistence

**Feature ID:** `2.2`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-2.2-01: Implement pure-Kotlin `QueueStateMachine` (mutations, reorder guard, reversible shuffle, repeat)**
  * **Commit unit:** Single commit on branch `feat/2.2-queue-engine-and-persistence` (chained from `2.1`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/model/QueueStateMachineTest.kt` testing:
      * `setQueue` (linear and `shuffle = true` anchoring `startIndex` track), `playNext` (inserts at `currentIndex + 1`), `addToQueue`, `appendTracks`.
      * `moveItem` succeeds for `fromIndex > currentIndex && toIndex > currentIndex` and rejects attempts to move `<= currentIndex` (`BR-2.2-03`).
      * `removeItem` on upcoming track vs active track vs last track.
      * `setShuffle(true)` then `setShuffle(false)` keeps `currentIndex` anchored on the active track and restores exact original `linearOrder` (`BR-2.2-01`).
      * `cycleRepeat()` cycles `OFF -> ALL -> ONE -> OFF`.
  * **Implementation:**
    * Create `QueueModels.kt`, `QueueStateMachine.kt`, and `QueueRepository.kt` in `commonMain/domain/`.
  * **Acceptance Criteria Covered:** `FR-2.2-01`, `FR-2.2-02`, `BR-2.2-01`, `BR-2.2-03`, `AC-2.2-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.2-02: Upgrade `NavifieldDatabase` to v3 with queue persistence entities, DAOs, and `MIGRATION_2_3`**
  * **Commit unit:** Single commit after `T-2.2-01`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/local/QueuePersistenceMigrationTest.kt` (Robolectric + Room) verifying:
      * `MIGRATION_2_3` preserves v2 catalog tables and creates `persisted_queue_items` and `persisted_queue_state`.
      * Transactional queue save + restore round-trips `items`, `linearPosition`, `currentIndex`, `shuffleEnabled`, `repeatMode`, and `positionMs`.
      * Restoring when one referenced track has been deleted from `tracks` drops the missing item cleanly and keeps `currentIndex` valid.
  * **Implementation:**
    * Create `PersistedQueueItemEntity.kt`, `PersistedQueueStateEntity.kt`, `QueuePersistenceDao.kt`, and update `NavifieldDatabase.kt` (`version = 3`, `MIGRATION_2_3`).
  * **Acceptance Criteria Covered:** `FR-2.2-03`, `AC-2.2-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.2-03: Implement `DefaultQueueRepository` with `PlaybackController` sync, 5s debounce, and cold-start restore**
  * **Commit unit:** Single commit after `T-2.2-02`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/repository/DefaultQueueRepositoryTest.kt` (fake `PlaybackController` + fake `QueuePersistenceDao` + virtual time) verifying:
      * Queue mutations push synced playlists to `PlaybackController.syncQueue(...)`.
      * Position persistence throttles to `>= 5_000ms` during continuous playback and flushes immediately on pause/track change (`BR-2.2-02`).
      * `restorePersistedQueue()` restores state in `Paused` mode (`autoPlay = false`) at saved `positionMs`.
      * `DisconnectCleaner` wipes persisted queue tables cleanly.
  * **Implementation:**
    * Create `DefaultQueueRepository.kt` in `commonMain/data/repository/`, register in Koin (alongside `DisconnectCleaner` and app startup cold-restore coordinator).
  * **Acceptance Criteria Covered:** `FR-2.2-01`, `FR-2.2-02`, `FR-2.2-03`, `BR-2.2-02`, `AC-2.2-01`, `AC-2.2-02`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-2.2-01` through `T-2.2-03` completed with one commit per task.
- [ ] Verified reversible shuffle preserves `linearOrder` and `BR-2.2-03` prevents displacing active track.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
