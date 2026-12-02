# Tasks: Verified Download Engine & Playback Source Resolver

**Feature ID:** `3.1`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-3.1-01: Implement pure-Kotlin verification rules, disk-space guardrails, and domain interfaces**
  * **Commit unit:** Single commit on branch `feat/3.1-verified-download-engine` (chained from Milestone 2).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/storage/VerificationRulesTest.kt` testing:
      * `ExactByteSize`: exact match passes, truncated/oversized fails, `expectedBytes <= 0` fails, mismatched `song.size` vs `Content-Length` fails (`BR-3.1-01`).
      * `TranscodedStream`: duration within `±2s` passes, `±3s` fails, non-audio MIME fails (`BR-3.1-02`).
      * `DiskSpaceGuardrail`: permanent `< 100 MB + fileSize` returns `InsufficientStorage`; lookahead `< 250 MB` rejects (`BR-3.1-03`).
  * **Implementation:**
    * Create `DownloadVerificationMode.kt`, `VerifiedAudioMetadata.kt`, `LocalMediaRecord.kt`, `DiskSpaceProvider.kt`, `DownloadVerifier.kt`, `VerifiedStorageEngine.kt`, and `VerificationRules.kt` in `commonMain/domain/`.
  * **Acceptance Criteria Covered:** `BR-3.1-01`, `BR-3.1-02`, `BR-3.1-03`, `AC-3.1-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.1-02: Upgrade `NavifieldDatabase` to v6 (`MIGRATION_5_6`) and build `StorageDirectoryManager`**
  * **Commit unit:** Single commit after `T-3.1-01`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/local/LocalMediaRegistryMigrationTest.kt` testing `MIGRATION_5_6` and CRUD/upsert on `LocalMediaRegistryDao` for `(trackId, PERMANENT)` and `(trackId, LOOKAHEAD)`.
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/storage/StorageDirectoryManagerTest.kt` testing isolated paths (`files/offline_verified/` vs `cache/lookahead_verified/`), same-mount `.staging/<id>.part` atomic rename, and startup orphan `.part` sweep (`BR-3.1-04`).
  * **Implementation:**
    * Create `LocalMediaRecordEntity.kt`, `LocalMediaRegistryDao.kt`, update `NavifieldDatabase.kt` (`version = 6`, `MIGRATION_5_6`), and create `StorageDirectoryManager.kt` + `AndroidDiskSpaceProvider.kt` in `androidMain/data/storage/`.
  * **Acceptance Criteria Covered:** `FR-3.1-02`, `BR-3.1-04`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.1-03: Implement `Media3DownloadVerifier` and `AndroidVerifiedStorageEngine`**
  * **Commit unit:** Single commit after `T-3.1-02`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/storage/Media3DownloadVerifierTest.kt` testing valid audio fixture promotion vs truncated audio, HTML 200 payload, and out-of-range duration (`> ±2s`) rejection + immediate `.part` deletion.
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/storage/AndroidVerifiedStorageEngineTest.kt` (Ktor `MockEngine`) testing end-to-end streaming to `.part`, `ETag`/`Last-Modified` capture, failed transfer `.part` cleanup (`DomainError.VerificationFailed`), and zero unverified Room rows on failure.
  * **Implementation:**
    * Create `Media3DownloadVerifier.kt` (Media3 `MetadataRetriever` primary, `MediaMetadataRetriever` fallback) and `AndroidVerifiedStorageEngine.kt` in `androidMain/data/storage/`.
  * **Acceptance Criteria Covered:** `FR-3.1-02`, `FR-3.1-03`, `BR-3.1-01`, `BR-3.1-02`, `AC-3.1-01`, `AC-3.1-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.1-04: Implement `OfflineFirstPlaybackSourceResolver` and offline uncached skip handling**
  * **Commit unit:** Single commit after `T-3.1-03`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/storage/OfflineFirstPlaybackSourceResolverTest.kt` verifying priority `PERMANENT` > `LOOKAHEAD` > `RemoteStream` > `UnavailableOffline`, plus pruning stale DB row if the underlying local file was deleted externally.
    * Add `AndroidMedia3PlaybackController` test verifying offline uncached track emits `OfflineTrackUnavailable` and advances to next verified track (or pauses cleanly).
  * **Implementation:**
    * Create `OfflineFirstPlaybackSourceResolver.kt`, bind it as `PlaybackSourceResolver` in Koin (replacing `RemoteOnlyPlaybackSourceResolver`), and wire `OfflineTrackUnavailable` skip/banner handling in `AndroidMedia3PlaybackController` + `PlayerViewModel`.
  * **Acceptance Criteria Covered:** `FR-3.1-04`, `FR-3.1-05`, `AC-3.1-03`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-3.1-05: Add Offline Download Quality selector to `PlaybackSettingsRepository` & `SettingsScreen`**
  * **Commit unit:** Single commit after `T-3.1-04`.
  * **Tests First:**
    * Update `PlaybackSettingsMappingTest` for `offlineDownloadQuality` default (`ORIGINAL_RAW`) and persistence.
    * Add Compose UI test verifying **Offline Download Quality** preset selector in `SettingsScreen`.
  * **Implementation:**
    * Extend `PlaybackSettingsRepository`, `DataStorePlaybackSettingsRepository`, `SettingsViewModel`, and `PlaybackQualitySettingsSection.kt` (`SettingsScreen`).
  * **Acceptance Criteria Covered:** `FR-3.1-01`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-3.1-01` through `T-3.1-05` completed with one commit per task.
- [ ] Confirmed zero unverified `.part` files ever promote or register in `local_media_registry`.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
