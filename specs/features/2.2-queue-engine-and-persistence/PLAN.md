# Implementation Plan: Queue Engine & Persistence

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.2`  
**Dependencies:** `1.4`, `2.1`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   ├── QueueModels.kt                # QueueItemSource, QueueItem, PlaybackQueueState, PersistedQueueSnapshot
│   │   │   └── QueueStateMachine.kt          # Pure-Kotlin deterministic queue + reversible shuffle engine
│   │   └── repository/
│   │       └── QueueRepository.kt
│   └── data/
│       ├── local/
│       │   ├── NavifieldDatabase.kt          # version = 3 with MIGRATION_2_3
│       │   ├── entity/
│       │   │   ├── PersistedQueueItemEntity.kt
│       │   │   └── PersistedQueueStateEntity.kt
│       │   └── dao/
│       │       └── QueuePersistenceDao.kt
│       └── repository/
│           └── DefaultQueueRepository.kt
├── commonTest/kotlin/com/navifield/
│   ├── domain/model/QueueStateMachineTest.kt
│   └── data/repository/DefaultQueueRepositoryTest.kt
└── androidUnitTest/kotlin/com/navifield/
    └── data/local/QueuePersistenceMigrationTest.kt
```

---

## 2. Pure-Kotlin Queue State Engine (`QueueStateMachine`)

* Maintains:
  * `linearOrder: List<QueueItem>` (canonical unshuffled order)
  * `activeOrder: List<QueueItem>` (equals `linearOrder` when `!shuffleEnabled`, or `[activeItem] + shuffledRemaining` when `shuffleEnabled`)
  * `currentIndex: Int` (`-1` when empty)
  * `shuffleEnabled: Boolean`, `repeatMode: RepeatMode`
* **Reversible Shuffle (`BR-2.2-01`):**
  * Enabling shuffle keeps `activeItem = activeOrder[currentIndex]` at index `0` (or keeps `currentIndex` anchored cleanly on `activeItem`) and shuffles all other items from `linearOrder` using an injectable `Random` (`Random.Default` in prod, seeded `Random(seed)` in tests).
  * Disabling shuffle restores `linearOrder`, locating `activeItem.queueEntryId` so `currentIndex` points to the exact same track without interrupting playback.
  * When `setQueue(tracks, startIndex, shuffle = true)` is called, `tracks[startIndex]` is placed first in the active shuffled order while `linearOrder` retains the original album/playlist track sequence.
* **Reorder Guard (`BR-2.2-03`):**
  * `moveItem(fromIndex, toIndex)` is a no-op if `fromIndex <= currentIndex || toIndex <= currentIndex` or out of bounds.

---

## 3. Room v3 Persistence (`MIGRATION_2_3`) & Debounced Position Saving

* **Schema (`version = 3`):**
  * `persisted_queue_items`: `queue_entry_id` (PK), `track_id`, `position` (active index), `linear_position`, `source` (`MANUAL` / `AUTO_INFINITE`).
  * `persisted_queue_state`: `id` (singleton `0` PK), `current_index`, `shuffle_enabled`, `repeat_mode`, `position_ms`, `updated_at_ms`.
* **Safe Restore Pruning:**
  * `restorePersistedQueue()` fetches `persisted_queue_items` + `persisted_queue_state` and joins/looks up `tracks` from `CatalogDao`; any `track_id` removed by server sync is dropped cleanly, remapping `currentIndex` by surviving `queueEntryId` (or clamping to `0` / `-1` if empty).
  * Note: `persisted_queue_items` does NOT declare a cascading delete FK on `tracks` so sync pruning or transient edits can be reconciled cleanly on restore.
* **Debounced Position Persistence (`BR-2.2-02`):**
  * `DefaultQueueRepository` observes `PlaybackController.state` & `events`: writes `positionMs` immediately on `Paused` / `TrackIndexChanged` / explicit `savePosition`, and throttles periodic saves during `Playing` to at most once every `5_000ms`.
  * Register `QueuePersistenceDao.clearAll()` inside a `DisconnectCleaner` (`1.3`) so Disconnect wipes persisted queue state too.

---

## 4. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
