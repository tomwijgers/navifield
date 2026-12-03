# Implementation Plan: Queue Engine & Persistence

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.3`  
**Dependencies:** `1.4`, `2.1`, `2.2`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.2)

---

## 1. Architecture & File Map

```text
shared/
├── schemas/com.navifield.data.local.NavifieldDatabase/
│   └── 3.json                                # Exported Room v3 schema
└── src/
    ├── commonMain/kotlin/com/navifield/
    │   ├── domain/
    │   │   ├── model/
    │   │   │   ├── QueueModels.kt            # QueueItemSource, QueueItem, PlaybackQueueState, PersistedQueueSnapshot
    │   │   │   └── QueueStateMachine.kt      # Pure-Kotlin deterministic queue + reversible shuffle engine
    │   │   └── repository/
    │   │       └── QueueRepository.kt
    │   ├── data/
    │   │   ├── local/
    │   │   │   ├── NavifieldDatabase.kt      # version = 3, MIGRATION_2_3, ALL_NAVIFIELD_MIGRATIONS
    │   │   │   ├── entity/
    │   │   │   │   ├── PersistedQueueItemEntity.kt
    │   │   │   │   └── PersistedQueueStateEntity.kt
    │   │   │   └── dao/
    │   │   │       └── QueuePersistenceDao.kt
    │   │   └── repository/
    │   │       └── DefaultQueueRepository.kt
    │   └── di/
    │       └── SharedModule.kt               # Binds QueueRepository (+ DisconnectCleaner)
    ├── androidMain/kotlin/com/navifield/
    │   ├── data/local/DatabaseFactory.android.kt  # Uses *ALL_NAVIFIELD_MIGRATIONS
    │   └── di/PlatformModule.android.kt      # Exposes QueuePersistenceDao
    ├── commonTest/kotlin/com/navifield/
    │   ├── domain/model/QueueStateMachineTest.kt
    │   └── data/repository/DefaultQueueRepositoryTest.kt
    └── androidHostTest/kotlin/com/navifield/data/local/
        ├── CatalogDatabaseMigrationAndUpsertTest.kt # Uses *ALL_NAVIFIELD_MIGRATIONS
        └── QueuePersistenceMigrationTest.kt
```

---

## 2. Pure-Kotlin Queue State Engine (`QueueStateMachine`)

* Maintains:
  * `linearOrder: List<QueueItem>` (canonical unshuffled order)
  * `activeOrder: List<QueueItem>` (equals `linearOrder` when `!shuffleEnabled`, or `[activeItem] + shuffledRemaining` when `shuffleEnabled`)
  * `currentIndex: Int` (`-1` when empty)
  * `shuffleEnabled: Boolean`, `repeatMode: RepeatMode`
* **Pure-Kotlin Entry ID Generation (`BR-2.3-01`):**
  * Uses an injectable `entryIdGenerator: () -> String` (defaulting to a pure-Kotlin monotonic counter + `kotlin.random.Random` token) — never `java.util.UUID` in `commonMain/domain`.
* **Reversible Shuffle (`BR-2.3-01`):**
  * Enabling shuffle keeps `activeItem = activeOrder[currentIndex]` at index `0` and shuffles all other items from `linearOrder` using an injectable `kotlin.random.Random` (`Random.Default` in prod, seeded `Random(seed)` in tests).
  * Disabling shuffle restores `linearOrder`, locating `activeItem.queueEntryId` so `currentIndex` points to the exact same track without interrupting playback.
  * When `setQueue(tracks, startIndex, shuffle = true)` is called, `tracks[startIndex]` is placed first in the active shuffled order while `linearOrder` retains the original album/playlist track sequence.
* **Reorder Guard (`BR-2.3-03`):**
  * `moveItem(fromIndex, toIndex)` is a no-op if `fromIndex <= currentIndex || toIndex <= currentIndex` or out of bounds.

---

## 3. Room v3 Persistence (`MIGRATION_2_3`) & Debounced Position Saving

* **Schema (`version = 3`):**
  * `persisted_queue_items`: `queue_entry_id` (PK), `track_id`, `position` (active index), `linear_position`, `source` (`MANUAL` / `AUTO_INFINITE`). No cascading delete FK on `tracks` so sync pruning is reconciled cleanly on restore.
  * `persisted_queue_state`: `id` (singleton `0` PK), `current_index`, `shuffle_enabled`, `repeat_mode`, `position_ms`, `updated_at_ms`.
  * Define `val ALL_NAVIFIELD_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)` in `NavifieldDatabase.kt` and wire `*ALL_NAVIFIELD_MIGRATIONS` in `DatabaseFactory.android.kt` and `CatalogDatabaseMigrationAndUpsertTest.kt`.
* **Safe Restore Pruning:**
  * `restorePersistedQueue()` loads `persisted_queue_items` + `persisted_queue_state` and fetches matching `TrackEntity` rows via chunked `QueuePersistenceDao.selectTracksByIds(ids)` (chunks of `<= 500` to respect SQLite's 999-parameter cap).
  * Any `track_id` missing from `tracks` is dropped cleanly, remapping `currentIndex` by surviving `queueEntryId` (or clamping to `0` / `-1` if empty).
  * Restores into `PlaybackController.syncQueue(tracks, currentIndex, startPositionMs = savedPositionMs, autoPlay = false)` and `PlaybackController.setRepeatMode(restoredRepeatMode)`.
  * Guarded by a `Mutex` + `hasRestoredOrInitialized` flag so repeated calls never overwrite an active queue (`BR-2.3-04`).
* **`DefaultQueueRepository` Synchronization & Debounced Position Persistence (`BR-2.3-02`):**
  * All queue mutations acquire `queueMutex` to avoid feedback races with `PlaybackEvent.TrackIndexChanged`:
    * `setQueue(...)` -> `PlaybackController.syncQueue(tracks, currentIndex, startPositionMs = 0L, autoPlay = true)`
    * `playNext`, `addToQueue`, `appendTracks`, `moveItem`, `setShuffle`, removing an upcoming item -> `PlaybackController.syncQueue(tracks, currentIndex, startPositionMs = null, autoPlay = null)`
    * `skipToIndex(index)` -> `PlaybackController.skipToIndex(index)`
    * Removing the active item when items remain -> `PlaybackController.syncQueue(tracks, nextIndex, startPositionMs = 0L, autoPlay = wasPlaying)`
    * Queue becomes empty -> `PlaybackController.clearPlayback()`
    * `onExternalIndexChanged(newIndex)` -> ignores no-op `newIndex == currentIndex`; updates `currentIndex` and persists without echoing `syncQueue` back to ExoPlayer.
  * Observes `PlaybackController.state` & `events`: writes `positionMs` immediately on `Paused` / `TrackIndexChanged` / explicit `savePosition`, and throttles periodic saves during `Playing` to at most once every `5_000ms` (using injectable `nowMsProvider: () -> Long` for virtual-time tests).
  * Implements `DisconnectCleaner` (`PRIORITY_CANCEL_WORK`) to cancel background observation/saves, clear in-memory `QueueStateMachine` state, and wipe persisted queue tables (`QueuePersistenceDao.clearAll()`).

---

## 4. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
./gradlew :androidApp:assembleDebug
```
