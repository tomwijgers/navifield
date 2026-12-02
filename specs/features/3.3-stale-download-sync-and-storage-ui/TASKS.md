# Tasks: Stale Download Replacement & Storage Management UI

**Feature ID:** `3.3`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-3.3-01: Implement `StaleDownloadDetector`, `DownloadPostSyncReconciler`, and zero-downtime replacement**
  * **Commit unit:** Single commit on branch `feat/3.3-stale-download-sync-and-storage-ui` (chained from `3.2`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/storage/StaleDownloadDetectorTest.kt` verifying stale detection when `sizeBytes`, `durationSec`, `bitRateKbps`, `suffix`, or `createdAt` differ vs unchanged metadata.
    * Add `AndroidVerifiedStorageEngineTest` / replacement test verifying failed stale replacement deletes `.part` and leaves original `files/offline_verified/` file playable, while successful replacement atomically swaps and clears `isStale`.
  * **Implementation:**
    * Create `StorageUsageSummary.kt`, `StaleDownloadDetector.kt`, `LookaheadCacheCleaner.kt`, `StorageManagementRepository.kt` in `commonMain/domain/`.
    * Create `DownloadPostSyncReconciler.kt` (replacing no-op `PostSyncDownloadReconciler` in Koin) and ensure `OfflineDownloadWorker` handles `STALE_UPDATING` without deleting the existing file prior to verification.
  * **Acceptance Criteria Covered:** `FR-3.3-01`, `FR-3.3-02`, `BR-3.3-01`, `AC-3.3-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.3-02: Implement `DefaultStorageManagementRepository` with tier-isolated usage & cleanup**
  * **Commit unit:** Single commit after `T-3.3-01`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/storage/DefaultStorageManagementRepositoryTest.kt` verifying:
      * `observeStorageUsage()` reports exact bytes/counts for `files/offline_verified/`, `cache/lookahead_verified/`, and `cache/cover_art/`.
      * `clearCoverArtCache()` deletes only `cache/cover_art/` while preserving offline & lookahead files (`BR-3.3-02`).
      * `removeAllOfflineDownloads()` clears `DownloadPin`s + `files/offline_verified/` while preserving catalog metadata and deferring active playing track deletion safely.
  * **Implementation:**
    * Create `DefaultStorageManagementRepository.kt` and `NoOpLookaheadCacheCleaner.kt` in `commonMain/data/storage/` and bind in Koin.
  * **Acceptance Criteria Covered:** `FR-3.3-03`, `BR-3.3-02`, `AC-3.3-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.3-03: Build Settings Storage & Cache section UI with `LabelMono` byte breakdown & confirmation dialog**
  * **Commit unit:** Single commit after `T-3.3-02`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/settings/StorageAndCacheSettingsUiTest.kt` verifying formatted byte usage display (`LabelMono` `tnum`), confirmation dialog on **"Remove All Offline Downloads"**, **"Clear Cover Art Cache"** action, and `LookaheadCacheCleaner` slot.
  * **Implementation:**
    * Create `StorageAndCacheSettingsSection.kt`, wire into `SettingsViewModel` and `SettingsScreen`.
  * **Acceptance Criteria Covered:** `FR-3.3-03`, `AC-3.3-02`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-3.3-01` through `T-3.3-03` completed with one commit per task.
- [ ] Confirmed stale replacement failure preserves working offline file and cleanup actions strictly isolate storage tiers.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
