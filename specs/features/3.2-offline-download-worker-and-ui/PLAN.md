# Implementation Plan: Offline Download Worker & UI Controls

**Project:** Navifield  
**Milestone:** 3 — Integrity-Verified Offline Downloads & 5-Track Lookahead Cache  
**Feature ID:** `3.2`  
**Dependencies:** `1.6`, `2.4`, `2.5`, `3.1`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   ├── DownloadPin.kt                # DownloadPinType, DownloadPin
│   │   │   └── DownloadUiStatus.kt
│   │   └── repository/
│   │       ├── PlaylistTrackIdResolver.kt
│   │       └── OfflineDownloadManager.kt
│   └── data/
│       ├── local/
│       │   ├── NavifieldDatabase.kt          # version = 7 with MIGRATION_6_7
│       │   ├── entity/
│       │   │   ├── DownloadPinEntity.kt
│       │   │   └── DownloadJobEntity.kt
│       │   └── dao/
│       │       └── DownloadQueueDao.kt
│       └── repository/
│           ├── ServerPlaylistTrackIdResolver.kt
│           └── RoomCatalogQueryRepository.kt # Updated for LibraryFilter.DOWNLOADED & offlineOnly joins
├── androidMain/kotlin/com/navifield/data/download/
│   ├── OfflineDownloadWorker.kt              # WorkManager CoroutineWorker (max 2 parallel, foreground notif)
│   └── WorkManagerOfflineDownloadManager.kt
├── commonTest/kotlin/com/navifield/data/download/
│   └── DownloadPinReferenceCountTest.kt
└── androidUnitTest/kotlin/com/navifield/
    ├── data/local/DownloadQueueMigrationAndQueryTest.kt
    ├── data/download/WorkManagerOfflineDownloadManagerTest.kt
    └── ui/OfflineDownloadUiTest.kt
```

---

## 2. Room v7 (`MIGRATION_6_7`) & Reference-Counted Pins

* **Schema (`version = 7`):**
  * `download_pins`: composite PK `(pin_type, owner_id, track_id)`, index on `track_id`.
  * `download_jobs`: `track_id` (PK), `status` (`QUEUED`, `WAITING_FOR_WIFI`, `DOWNLOADING`, `VERIFIED`, `FAILED`, `STALE_UPDATING`), `progress`, `error_reason`, `updated_at_ms`.
* **Reference-Counted Removal (`BR-3.2-01`):**
  * `removeTrackDownload(trackId)` / `removeAlbumDownload(albumId)` / `removePlaylistDownload(playlistId)` deletes matching rows from `download_pins` inside a transaction, then queries `COUNT(*) FROM download_pins WHERE track_id = :trackId`; only when count reaches `0` does it cancel any active job, delete `files/offline_verified/` via `VerifiedStorageEngine.deleteFile(trackId, StorageTier.PERMANENT)`, and clear `local_media_registry` + `download_jobs` for that track.
* **`WorkManager` Orchestration (`OfflineDownloadWorker`):**
  * Enqueued with `ExistingWorkPolicy.KEEP` / unique tag `"navifield_offline_downloads"` and constraint `NetworkType.UNMETERED` when `wifiOnlyExplicitDownloads == true` (setting pending jobs to `WAITING_FOR_WIFI`), or `NetworkType.CONNECTED` otherwise.
  * Runs up to `2` concurrent track transfers using a `Semaphore(2)`, updating foreground notification progress and `download_jobs.progress`.
  * Register `DownloadQueueDao.clearAll()` inside `DisconnectCleaner`.
* **`RoomCatalogQueryRepository` Update:**
  * Joins `local_media_registry` (`tier = 'PERMANENT'`) for `LibraryFilter.DOWNLOADED` and `offlineOnly = true` across Albums, Artists, Playlists, Tracks, and Favorites.

---

## 3. UI & Accessibility Wiring

* Wire **Download Offline** / **Remove Offline** / **Retry** actions into:
  * `AlbumDetailScreen`, `PlaylistDetailScreen` (aggregate header state: Download / Downloading / Downloaded / Remove).
  * `TrackRow` (`VerificationBadge` + `TrackOverflowMenu` `"Download Offline"` / `"Remove Download"` / `"Retry Download"`).
  * `NowPlayingSheet` & `MiniPlayerBar`.
  * `SettingsScreen` (**"Wi-Fi only explicit downloads"** switch).
* All status badges use `NavifieldTheme.colors` tokens (`StatusDownloading`, `StatusOfflineVerified`, `StatusVerificationFailed`) paired with icons and `contentDescription` labels.

---

## 4. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
