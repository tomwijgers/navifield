# Feature Specification: Verified Download Engine & Playback Source Resolver

**Project:** Navifield  
**Milestone:** 3 — Integrity-Verified Offline Downloads & 5-Track Lookahead Cache  
**Feature ID:** `3.1`  
**Est. PR Size:** M/L  
**Priority:** P1  
**Status:** Ready v1.1  
**Dependencies:** `1.3`, `1.4`, `2.1`, `2.2`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Build the core integrity-verified audio download/staging engine, isolated storage directories, offline quality preferences, and strict playback source priority resolver so zero truncated or corrupt audio files are ever persisted or played offline.
* **In Scope:**
  * Isolated app-private storage layout with **same-mount staging subdirectories**:
    * Permanent downloads: `files/offline_verified/` (staging in `files/offline_verified/.staging/<trackId>.part`)
    * Temporary lookahead cache: `cache/lookahead_verified/` (staging in `cache/lookahead_verified/.staging/<trackId>.part`)
  * Offline quality configuration in `PlaybackSettingsRepository` (`2.1`) & Settings: **Original (Lossless/Raw)** (`/rest/download` or `/rest/stream?format=raw`) vs **Transcoded** (`/rest/stream?format=<codec>&maxBitRate=<kbps>`).
  * Pre-promotion verification engine (`DownloadVerifier` using `DownloadVerificationMode` from `CONSTITUTION.md` §5):
    * Raw verification (`DownloadVerificationMode.ExactByteSize`)
    * Transcoded verification (`DownloadVerificationMode.TranscodedStream`) using Media3 `MetadataRetriever` (extractor-based) as primary container/duration inspector and platform `MediaMetadataRetriever` only as fallback.
  * Disk-space reserve checks via `DiskSpaceProvider` before initiating any download.
  * Room registry (`LocalMediaRegistry`) tracking verified file path, storage tier (`StorageTier` from `2.1`), verification mode, verified byte size, quality label, synced server metadata snapshot (`sizeBytes`, `durationSec`, `bitRateKbps`, `suffix`, `createdAt`), optional server `ETag` / `Last-Modified`, and `isStale` flag.
  * `OfflineFirstPlaybackSourceResolver` implementing `PlaybackSourceResolver` (`2.1`) with strict offline-first audio source resolution (`FR-3.1-04`), replacing `RemoteOnlyPlaybackSourceResolver` inside `NavifieldPlaybackService` (`2.2`).
  * Offline playback handling when a user attempts to play an uncached track while offline (clear inline notice + skip to next locally verified track or pause cleanly).
* **Out of Scope:**
  * Explicit user download queue UI / WorkManager scheduling (`3.2`), stale-file replacement & Settings storage UI (`3.3`), and automatic 5-track lookahead window orchestration (`3.4`).

## 2. User Flows & Functional Requirements

* **FR-3.1-01 (Offline Quality Configuration):** Users can configure their preferred audio quality for permanent offline downloads and Wi-Fi lookahead caching independently from Wi-Fi and Cellular streaming quality in Settings (`Original/Raw` vs `Transcoded` codec & bitrate; Cellular lookahead uses Cellular streaming quality per `3.4`).
* **FR-3.1-02 (Verified Staging & Atomic Promotion):** Every download (permanent or lookahead) streams into a `.part` file inside its destination's `.staging/` directory, runs verification, and only upon passing verification atomically renames (`renameTo` / `Files.move(..., ATOMIC_MOVE)`) into the verified directory and registers the track in `LocalMediaRegistry`.
* **FR-3.1-03 (Cleanup of Rejected Transfers):** Any `.part` file failing network completion, byte-size check, container header check, or ±2s duration check is deleted immediately, never registered as playable, and returns `DomainError.VerificationFailed`.
* **FR-3.1-04 (Strict Playback Source Priority Resolution):** When preparing any track for playback, `PlaybackSourceResolver` checks in strict order:
  1. Verified Permanent Offline Download (`files/offline_verified/`)
  2. Verified Temporary Lookahead Cache (`cache/lookahead_verified/`)
  3. Live Navidrome Stream (if online)
* **FR-3.1-05 (Offline Uncached Track Handling):** When offline and a track has neither a verified permanent file nor a verified lookahead file, `PlaybackController` emits `PlaybackEvent.OfflineTrackUnavailable(trackId)`, the UI surfaces an inline "Unavailable offline" message, and playback automatically advances to the next locally verified track in the queue (or pauses cleanly if none exist).

## 3. Domain Rules & Business Logic

* **BR-3.1-01 (Original/Raw Download Verification Rule):** A staged raw `.part` file passes verification if and only if:
  1. HTTP completes with `200`/`206` without stream error,
  2. `expectedBytes` is strictly `> 0` (taken from HTTP `Content-Length` and/or Navidrome `song.size`; if both are missing or `<= 0`, verification **fails** rather than trusting an unverified length), and
  3. `actualBytes == expectedBytes` with zero byte discrepancy (and if both `song.size > 0` and `Content-Length > 0` exist and disagree, verification fails unless reconciled).
* **BR-3.1-02 (Transcoded Stream Verification Rule):** A staged transcoded `.part` file passes verification if and only if:
  1. HTTP completes with `200`/`206` without stream interruption,
  2. `actualBytes > 0`,
  3. The file parses as a valid audio container/stream header via Media3 `MetadataRetriever` (fallback `MediaMetadataRetriever`), and
  4. Decoded audio duration is within **±2 seconds** of `track.durationSec` recorded in Room (for tracks with `durationSec > 0`).
* **BR-3.1-03 (Disk-Space Reserve Guardrail):** Before starting a download, check usable app storage via `DiskSpaceProvider`:
  * Permanent download requires `freeBytes >= 100 MB + expectedSizeBytes` (or `100 MB + estimatedTranscodeBytes`); otherwise abort with `DomainError.InsufficientStorage`.
  * Lookahead cache requires `freeBytes >= 250 MB`; otherwise skip silently.
* **BR-3.1-04 (Startup Orphan Staging Sweep):** On app initialization, any leftover `.part` files in `.staging/` directories not belonging to an active download task are deleted automatically.

## 4. Data Contracts & Interfaces

Uses `StorageTier`, `ResolvedMediaSource`, and `PlaybackSourceResolver` defined in `2.1`, and `DownloadVerificationMode` defined in `CONSTITUTION.md` §5:

```kotlin
package com.navifield.domain.model

import kotlinx.datetime.Instant

sealed interface DownloadVerificationMode {
    data class ExactByteSize(val expectedBytes: Long) : DownloadVerificationMode
    data class TranscodedStream(val expectedDurationSec: Int, val toleranceSec: Int = 2) : DownloadVerificationMode
}

data class VerifiedAudioMetadata(
    val byteSize: Long,
    val durationSec: Int?,
    val mimeType: String?
)

data class LocalMediaRecord(
    val trackId: String,
    val tier: StorageTier,
    val filePath: String,
    val verifiedBytes: Long,
    val qualityLabel: String,
    val isRaw: Boolean,
    val serverSizeBytes: Long,
    val serverDurationSec: Int,
    val serverBitRateKbps: Int?,
    val serverSuffix: String?,
    val serverCreatedAt: Instant?,
    val eTag: String? = null,
    val lastModified: String? = null,
    val isStale: Boolean = false,
    val verifiedAt: Instant
)
```

```kotlin
package com.navifield.domain.storage

interface DiskSpaceProvider {
    suspend fun usableBytes(directoryPath: String): Long
}

interface DownloadVerifier {
    suspend fun verify(stagedFilePath: String, mode: DownloadVerificationMode): AppResult<VerifiedAudioMetadata>
}

interface VerifiedStorageEngine {
    suspend fun downloadAndVerify(
        track: Track,
        tier: StorageTier,
        quality: StreamQualityConfig,
        onProgress: (Float) -> Unit = {}
    ): AppResult<LocalMediaRecord>
    suspend fun deleteFile(trackId: String, tier: StorageTier)
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Network Cuts at 98% of Raw FLAC** | `actualBytes < expectedBytes` or socket closes early. | `.part` file is deleted immediately; `DomainError.VerificationFailed` is returned; track is never marked offline-ready. |
| **Server Returns HTML Error Page with HTTP 200** | Reverse proxy returns an HTML login page instead of audio stream. | Raw byte check or transcoded Media3 `MetadataRetriever` header check rejects the file immediately and deletes `.part`. |
| **Server Omits Both `Content-Length` and `song.size` in Raw Mode** | `expectedBytes <= 0`. | `BR-3.1-01` rejects promotion (`VerificationFailed: missing expected byte size`) rather than trusting a potentially truncated file. |
| **Referenced Local File Deleted Externally by OS** | Cache file cleared by Android OS low-storage cleaner while Room row still exists. | `PlaybackSourceResolver` verifies `file.exists()` and `length() > 0`; if missing, prunes stale Room registry row and falls through to next source. |

## 6. Acceptance Criteria

1. **AC-3.1-01 (Maps to FR-3.1-02, FR-3.1-03, BR-3.1-01):** Given `commonTest` unit tests for `DownloadVerificationMode.ExactByteSize`, when given matching bytes vs truncated/extra bytes vs `expectedBytes == 0`, then only exact matches pass and all others fail with `.part` deletion.
2. **AC-3.1-02 (Maps to FR-3.1-02, FR-3.1-03, BR-3.1-02):** Given `androidUnitTest` integration tests with valid and truncated/corrupt audio fixtures, when `DownloadVerifier` validates `TranscodedStream`, then valid audio within ±2s promotes atomically and corrupt/out-of-range files are rejected and deleted.
3. **AC-3.1-03 (Maps to FR-3.1-04, FR-3.1-05):** Given a track existing in both permanent and lookahead storage, when `OfflineFirstPlaybackSourceResolver.resolve()` runs, then it selects `PERMANENT` first; when offline with no local file, it returns `UnavailableOffline` and playback emits `OfflineTrackUnavailable` and skips to the next verified queue item.
