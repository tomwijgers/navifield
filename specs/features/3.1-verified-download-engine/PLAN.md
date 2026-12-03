# Implementation Plan: Verified Download Engine & Playback Source Resolver

**Project:** Navifield  
**Milestone:** 3 — Integrity-Verified Offline Downloads & 5-Track Lookahead Cache  
**Feature ID:** `3.1`  
**Dependencies:** `1.3`, `1.4`, `2.1`, `2.2`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   ├── DownloadVerificationMode.kt
│   │   │   ├── VerifiedAudioMetadata.kt
│   │   │   └── LocalMediaRecord.kt
│   │   └── storage/
│   │       ├── DiskSpaceProvider.kt
│   │       ├── DownloadVerifier.kt
│   │       ├── VerifiedStorageEngine.kt
│   │       ├── VerificationRules.kt          # Pure-Kotlin ExactByteSize, TranscodedDuration & DiskReserve checks
│   │       └── OfflineFirstPlaybackSourceResolver.kt
│   ├── data/
│   │   ├── local/
│   │   │   ├── NavifieldDatabase.kt          # version = 6 with MIGRATION_5_6
│   │   │   ├── entity/LocalMediaRecordEntity.kt
│   │   │   └── dao/LocalMediaRegistryDao.kt
│   │   └── preferences/
│   │       └── PlaybackSettingsRepository.kt # Extended with observeOfflineDownloadQuality / setOfflineDownloadQuality
│   └── ui/settings/
│       └── PlaybackQualitySettingsSection.kt # Adds Offline Download Quality selector
├── androidMain/kotlin/com/navifield/data/storage/
│   ├── AndroidDiskSpaceProvider.kt
│   ├── StorageDirectoryManager.kt            # files/offline_verified/.staging & cache/lookahead_verified/.staging + atomic rename
│   ├── Media3DownloadVerifier.kt             # Media3 MetadataRetriever primary + MediaMetadataRetriever fallback
│   └── AndroidVerifiedStorageEngine.kt       # Streaming download -> .part -> verify -> atomic promote -> Room upsert
├── commonTest/kotlin/com/navifield/domain/storage/
│   ├── VerificationRulesTest.kt
│   └── OfflineFirstPlaybackSourceResolverTest.kt
└── androidUnitTest/kotlin/com/navifield/data/
    ├── local/LocalMediaRegistryMigrationTest.kt
    └── storage/
        ├── StorageDirectoryManagerTest.kt    # Atomic move + startup orphan .part sweep
        ├── Media3DownloadVerifierTest.kt     # Real/fixture audio vs truncated/HTML-200 rejection
        └── AndroidVerifiedStorageEngineTest.kt
```

---

## 2. Room v6 (`MIGRATION_5_6`) & Isolated Directory Architecture

* **Room Schema (`version = 6`):**
  * Table `local_media_registry` with composite PK `(track_id, tier)`:
    * `track_id`, `tier` (`PERMANENT` / `LOOKAHEAD`), `file_path`, `verified_bytes`, `quality_label`, `is_raw`, `server_size_bytes`, `server_duration_sec`, `server_bit_rate_kbps`, `server_suffix`, `server_created_at_ms`, `e_tag`, `last_modified`, `is_stale`, `verified_at_ms`.
* **Same-Mount Staging & Atomic Promotion (`BR-3.1-04`):**
  * `files/offline_verified/.staging/<trackId>.part` -> `files/offline_verified/<trackId>.<ext>`
  * `cache/lookahead_verified/.staging/<trackId>.part` -> `cache/lookahead_verified/<trackId>.<ext>`
  * `Files.move(partPath, destPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)` (falling back to `renameTo` on same mount).
  * `StorageDirectoryManager.sweepOrphanStagingFiles(activeTrackIds)` runs at startup via `NavifieldApplication` / Koin initializer.
* **Verification Rules (`BR-3.1-01`, `BR-3.1-02`, `BR-3.1-03`):**
  * `RawByteSizeVerificationRule`: requires `expectedBytes > 0`, `actualBytes == expectedBytes`, and if both `song.size > 0` and HTTP `Content-Length > 0` exist they must match.
  * `TranscodedDurationVerificationRule`: requires `actualBytes > 0`, valid audio container/stream MIME (`audio/*`), and `abs(decodedDurationSec - expectedDurationSec) <= 2` when `expectedDurationSec > 0`.
  * `DiskSpaceGuardrail`:
    * `PERMANENT`: `usableBytes >= 100L * 1024 * 1024 + expectedBytes` (or `DomainError.InsufficientStorage`).
    * `LOOKAHEAD`: `usableBytes >= 250L * 1024 * 1024` (returns `InsufficientStorage` so lookahead coordinator skips silently).
* **Offline Source Priority & Uncached Skip (`FR-3.1-04`, `FR-3.1-05`):**
  * `OfflineFirstPlaybackSourceResolver` checks `PERMANENT` (verifies `file.exists() && file.length() > 0`, pruning stale DB row if missing), then `LOOKAHEAD` (same file existence check), then `RemoteStream` if `isOnline`, else `UnavailableOffline`.
  * `AndroidMedia3PlaybackController` (`2.2`) handles `UnavailableOffline` by emitting `PlaybackEvent.OfflineTrackUnavailable(trackId)` and advancing to the next verified track or pausing cleanly.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
