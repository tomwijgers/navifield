# Tasks: Offline Download Worker & UI Controls

**Feature ID:** `3.2`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-3.2-01: Upgrade `NavifieldDatabase` to v7 (`MIGRATION_6_7`), pin reference-counting, and `DOWNLOADED` library join**
  * **Commit unit:** Single commit on branch `feat/3.2-offline-download-worker-and-ui` (chained from `3.1`).
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/local/DownloadQueueMigrationAndQueryTest.kt` verifying:
      * `MIGRATION_6_7` creates `download_pins` and `download_jobs`.
      * Shared track pinned by Album A & Playlist P retains pin count `1` after unpinning Playlist P and drops to `0` after unpinning Album A (`BR-3.2-01`).
      * `RoomCatalogQueryRepository` `LibraryFilter.DOWNLOADED` and `offlineOnly = true` return verified `PERMANENT` tracks/containers accurately.
  * **Implementation:**
    * Create `DownloadPin.kt`, `DownloadUiStatus.kt`, `PlaylistTrackIdResolver.kt`, `OfflineDownloadManager.kt` in `commonMain/domain/`.
    * Create `DownloadPinEntity.kt`, `DownloadJobEntity.kt`, `DownloadQueueDao.kt`, `ServerPlaylistTrackIdResolver.kt`, update `NavifieldDatabase.kt` (`version = 7`, `MIGRATION_6_7`), and update `RoomCatalogQueryRepository.kt`.
  * **Acceptance Criteria Covered:** `FR-3.2-04`, `BR-3.2-01`, `AC-3.2-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.2-02: Implement `OfflineDownloadWorker` (`WorkManager`) and `WorkManagerOfflineDownloadManager`**
  * **Commit unit:** Single commit after `T-3.2-01`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/download/WorkManagerOfflineDownloadManagerTest.kt` (WorkManager `WorkManagerTestInitHelper` + fake `VerifiedStorageEngine`) verifying:
      * `enqueueAlbum` pins all album tracks and processes up to 2 parallel downloads.
      * Wi-Fi-only toggle enforces `NetworkType.UNMETERED` and sets `WAITING_FOR_WIFI` on cellular.
      * `cancelDownload` stops job, deletes `.part`, and clears pin.
      * `InsufficientStorage` mid-album preserves already-verified tracks and marks remaining `FAILED`.
  * **Implementation:**
    * Add `work-runtime-ktx` & `work-testing` to `libs.versions.toml` and `shared/build.gradle.kts` (`androidMain` / `androidUnitTest`).
    * Extend `PlaybackSettingsRepository` with `wifiOnlyExplicitDownloads`, implement `OfflineDownloadWorker.kt` and `WorkManagerOfflineDownloadManager.kt`, and bind in Koin + `DisconnectCleaner`.
  * **Acceptance Criteria Covered:** `FR-3.2-01`, `FR-3.2-02`, `FR-3.2-04`, `BR-3.2-02`, `AC-3.2-01`, `AC-3.2-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.2-03: Wire download triggers, Retry actions, `VerificationBadge`, and Wi-Fi-only toggle into UI**
  * **Commit unit:** Single commit after `T-3.2-02`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/OfflineDownloadUiTest.kt` verifying:
      * `TrackRow` displays `StatusDownloading`, `StatusOfflineVerified`, and `StatusVerificationFailed` with accessible Retry trigger (`>= 48.dp`).
      * `AlbumDetailScreen`, `PlaylistDetailScreen`, `NowPlayingSheet`, and `TrackOverflowMenu` expose Download / Remove / Retry actions.
      * `SettingsScreen` exposes **"Wi-Fi only explicit downloads"** toggle.
  * **Implementation:**
    * Wire `OfflineDownloadManager` into `AlbumDetailViewModel`, `PlaylistDetailViewModel`, `PlayerViewModel`, `LibraryViewModel`, `TrackRow`, `TrackOverflowMenu`, `NowPlayingSheet`, `MiniPlayerBar`, and `SettingsScreen`.
  * **Acceptance Criteria Covered:** `FR-3.2-01`, `FR-3.2-03`, `AC-3.2-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.2-04: Add end-to-end Airplane Mode & shared-pin verification tests**
  * **Commit unit:** Single commit after `T-3.2-03`.
  * **Tests First & Implementation:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/download/DownloadPinReferenceCountTest.kt` and expand integration tests verifying full flow: download album & playlist sharing a track -> remove playlist -> verify track remains playable offline in `OfflineFirstPlaybackSourceResolver` -> remove album -> verify track file deleted.
  * **Acceptance Criteria Covered:** `AC-3.2-01`, `AC-3.2-02`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-3.2-01` through `T-3.2-04` completed with one commit per task.
- [ ] Confirmed pin reference-counting prevents premature deletion of shared tracks and zero raw hex colors exist in download badges.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
