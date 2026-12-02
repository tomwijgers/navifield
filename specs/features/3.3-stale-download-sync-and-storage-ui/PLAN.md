# Implementation Plan: Stale Download Replacement & Storage Management UI

**Project:** Navifield  
**Milestone:** 3 — Integrity-Verified Offline Downloads & 5-Track Lookahead Cache  
**Feature ID:** `3.3`  
**Dependencies:** `1.4`, `3.1`, `3.2`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   └── StorageUsageSummary.kt
│   │   └── storage/
│   │       ├── StaleDownloadDetector.kt      # Pure-Kotlin metadata diff rule
│   │       ├── LookaheadCacheCleaner.kt      # No-op default in 3.3, bound in 3.4
│   │       └── StorageManagementRepository.kt
│   ├── data/storage/
│   │   ├── DefaultStorageManagementRepository.kt
│   │   ├── DownloadPostSyncReconciler.kt     # Replaces no-op PostSyncDownloadReconciler from 1.4
│   │   └── NoOpLookaheadCacheCleaner.kt
│   └── ui/settings/
│       └── StorageAndCacheSettingsSection.kt # Usage breakdown (LabelMono tnum) + cleanup actions
├── commonTest/kotlin/com/navifield/domain/storage/
│   └── StaleDownloadDetectorTest.kt
└── androidUnitTest/kotlin/com/navifield/
    ├── data/storage/DefaultStorageManagementRepositoryTest.kt
    └── ui/settings/StorageAndCacheSettingsUiTest.kt
```

---

## 2. Stale Detection & Storage Cleanup Decisions

* **Zero Room Schema Change:** Uses `local_media_registry` fields introduced in `3.1` (`v6`: `server_size_bytes`, `server_duration_sec`, `server_bit_rate_kbps`, `server_suffix`, `server_created_at_ms`, `e_tag`, `last_modified`, `is_stale`) and `download_jobs` (`STALE_UPDATING`) from `3.2`.
* **`StaleDownloadDetector`:**
  * Compares current Room `Track` fields (`sizeBytes`, `durationSec`, `bitRateKbps`, `suffix`, `createdAt`) against `LocalMediaRecord` snapshot (`serverSizeBytes`, `serverDurationSec`, `serverBitRateKbps`, `serverSuffix`, `serverCreatedAt`). Returns `true` if any changed.
* **Zero-Downtime Replacement (`BR-3.3-01`):**
  * `reconcileStaleDownloads(updatedTrackIds)` flags matching `PERMANENT` rows `is_stale = true` and `download_jobs.status = STALE_UPDATING` without deleting the existing file in `files/offline_verified/`.
  * When `OfflineDownloadWorker` re-downloads a `STALE_UPDATING` track, it writes to `.staging/<trackId>.part`; only on verification success does `StorageDirectoryManager` atomically replace the old file (`REPLACE_EXISTING`), update `LocalMediaRecord` with `isStale = false`, and set `VERIFIED`. If verification fails, `.part` is deleted and the existing file remains playable (`PlaybackSourceResolver` still resolves `PERMANENT`).
* **Tier-Isolated Cleanup (`BR-3.3-02`):**
  * `removeAllOfflineDownloads()`: cancels active download jobs, clears `download_pins`, `download_jobs`, and `PERMANENT` rows in `local_media_registry`, and deletes files in `files/offline_verified/` (deferring deletion of any currently playing file path until `PlaybackController.state` switches away from that track).
  * `clearCoverArtCache()`: clears Coil memory + `cache/cover_art/` only, preserving `files/offline_verified/`, `cache/lookahead_verified/`, and all Room catalog rows.
  * `observeStorageUsage()`: computes exact byte totals across `files/offline_verified/`, `cache/lookahead_verified/`, and `cache/cover_art/` and refreshes on directory mutations / cleanup calls.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
