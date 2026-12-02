# Implementation Plan: Scrobbling & Favorites Sync

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.5`  
**Dependencies:** `1.4`, `2.3`, `2.4`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   └── SyncQueueModels.kt            # StarItemType, PendingScrobble, PendingStarMutation
│   │   └── repository/
│   │       ├── ScrobbleRepository.kt
│   │       └── FavoritesRepository.kt
│   ├── data/
│   │   ├── local/
│   │   │   ├── NavifieldDatabase.kt          # version = 5 with MIGRATION_4_5
│   │   │   ├── entity/
│   │   │   │   ├── PendingScrobbleEntity.kt
│   │   │   │   └── PendingStarMutationEntity.kt
│   │   │   └── dao/
│   │   │       └── OfflineSyncQueueDao.kt
│   │   ├── network/
│   │   │   └── NavidromeFeedbackApi.kt       # /rest/scrobble, /rest/star, /rest/unstar
│   │   └── repository/
│   │       ├── DefaultScrobbleRepository.kt
│   │       ├── DefaultFavoritesRepository.kt
│   │       ├── FavoritesPreSyncHook.kt       # Replaces no-op PreSyncFavoritesHook from 1.4
│   │       └── ReconnectSyncFlusher.kt       # Flushes queues when ConnectivityObserver transitions online
│   └── ui/
│       ├── components/
│       │   └── FavoriteHeartButton.kt        # >= 48.dp, "Add to favorites" / "Remove from favorites"
│       └── settings/
│           └── ScrobblingSettingsSection.kt  # Toggle + pending count + Flush Now action
├── commonTest/
│   ├── resources/fixtures/
│   │   ├── scrobble_ok.json
│   │   └── star_ok.json
│   └── kotlin/com/navifield/data/repository/
│       ├── DefaultScrobbleRepositoryTest.kt
│       └── DefaultFavoritesRepositoryTest.kt
└── androidUnitTest/kotlin/com/navifield/
    ├── data/local/OfflineSyncQueueMigrationTest.kt
    └── ui/FavoritesAndScrobblingUiTest.kt
```

---

## 2. Room v5 (`MIGRATION_4_5`) & Offline Queue Guarantees

* **Schema (`version = 5`):**
  * `pending_scrobbles`: `id` (autoGenerate PK), `track_id`, `played_at_ms` (ordered `ORDER BY played_at_ms ASC, id ASC`).
  * `pending_star_mutations`: composite PK `(item_type, item_id)` (`TRACK` / `ALBUM`), `desired_starred`, `updated_at_ms`. Using `@Upsert` automatically coalesces repeated offline toggles per `(itemType, itemId)` (`BR-2.5-02`).
* **Scrobble Flow:**
  * `PlaybackTelemetryObserver` (`2.4`) notifies `ScrobbleRepository.submitNowPlaying(trackId)` at 5s play threshold and `submitCompletedScrobble(trackId, timestamp)` on single-session completion (`BR-2.5-01`).
  * If `!scrobblingEnabled`, both methods return immediately without network or Room writes.
  * When online, attempts `GET /rest/scrobble?id=...&submission=true&time=<epochMs>`; on `NetworkUnavailable`/`TlsError`/`ServerError`, enqueues into `pending_scrobbles`.
  * `flushPendingScrobbles()` drains rows chronologically, deleting each row only upon `AppResult.Success`, stopping on first network failure and returning the count flushed.
* **Favorites Flow:**
  * `toggleTrackFavorite(trackId)` / `toggleAlbumFavorite(albumId)` runs inside a Room transaction to flip `tracks.is_starred` / `albums.is_starred` immediately, then attempts `/rest/star` or `/rest/unstar` when online; on offline or transient failure, `@Upsert`s into `pending_star_mutations`.
  * `FavoritesPreSyncHook` (`PreSyncFavoritesHook` bound in Koin) runs `flushPendingFavorites()` before `getStarred2` during catalog sync (`1.4`), and any still-unflushed mutations override `getStarred2` flags so local toggles never flicker back.
  * `ReconnectSyncFlusher` observes `ConnectivityObserver.observeIsOnline()` and flushes both queues automatically on transitions to `true`.
* **Disconnect Cleanup:** Register `OfflineSyncQueueDao.clearAll()` inside `DisconnectCleaner`.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
