# Feature Specification: Stale Download Replacement & Storage Management UI

**Project:** Navifield  
**Milestone:** 3 — Integrity-Verified Offline Downloads & 5-Track Lookahead Cache  
**Feature ID:** `3.3`  
**Est. PR Size:** S/M  
**Priority:** P1  
**Status:** Ready v1.1  
**Dependencies:** `1.4`, `3.1`, `3.2`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Keep permanently downloaded audio files accurate when Navidrome tracks are re-tagged or replaced on the server, and provide a Settings Storage & Cache management UI for inspecting and reclaiming disk usage.
* **In Scope:**
  * Stale-file detection hooked into catalog sync (`1.4` via `PostSyncDownloadReconciler`): compares synced server metadata (`sizeBytes`, `durationSec`, `bitRateKbps`, `suffix`, `createdAt`, and optional `eTag`/`lastModified`) against verified permanent `LocalMediaRecord` snapshot fields (`3.1`); marks changed records `isStale = true` (`DownloadUiStatus.STALE_UPDATING`) and enqueues background replacement via `OfflineDownloadManager` (`3.2`).
  * Zero-downtime atomic replacement: keeps the previous verified file in `files/offline_verified/` playable until the new staged `.part` file passes verification.
  * Settings **Storage & Cache** panel displaying exact byte usage (`StorageUsageSummary`) for:
    * Permanent Offline Downloads (`files/offline_verified/`, count + bytes)
    * Lookahead Cache (`cache/lookahead_verified/`)
    * Cover Art Cache (`cache/cover_art/`)
  * Bulk cleanup actions: **"Remove All Offline Downloads"** (with confirmation dialog), **"Clear Cover Art Cache"**, and **"Clear Lookahead Cache"** slot via `LookaheadCacheCleaner` (no-op default in `3.3`, bound in `3.4`).
* **Out of Scope:**
  * Core `WorkManager` download queue (`3.2`) and lookahead cache window coordinator (`3.4`).

## 2. User Flows & Functional Requirements

* **FR-3.3-01 (Stale File Detection During Sync):** Whenever catalog sync (`1.4`) detects updated metadata (`sizeBytes`, `durationSec`, `bitRateKbps`, `suffix`, `createdAt`, or `eTag`/`lastModified`) for an already-downloaded track, the registry flags `isStale = true` and queues a background replacement download when network conditions permit.
* **FR-3.3-02 (Zero-Downtime Stale Replacement):** While a stale track is queued or downloading (`STALE_UPDATING`), the existing verified file remains playable offline; if replacement verification fails, `.part` is discarded and the existing verified file stays intact.
* **FR-3.3-03 (Settings Storage Breakdown & Cleanup):** Users can open Settings **Storage & Cache** to view live byte usage for Permanent Offline, Lookahead Cache, and Cover Art Cache, remove all offline downloads (clearing `DownloadPin`s and `files/offline_verified/`), or clear the Cover Art Cache.

## 3. Domain Rules & Business Logic

* **BR-3.3-01 (Stale Replacement Safety):** If re-downloading a stale track fails verification, the `.part` file is discarded and the existing verified file remains playable offline (marked with a subtle retryable update warning rather than deleting working offline audio).
* **BR-3.3-02 (Storage Tier Isolation on Cleanup):** Clearing Cover Art Cache must only delete `cache/cover_art/`, and removing all offline downloads must only clear `files/offline_verified/` and `DownloadPin`s without corrupting catalog metadata in Room.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

data class StorageUsageSummary(
    val permanentOfflineBytes: Long,
    val permanentTrackCount: Int,
    val lookaheadCacheBytes: Long,
    val coverArtCacheBytes: Long
)
```

```kotlin
package com.navifield.domain.storage

interface LookaheadCacheCleaner {
    suspend fun clearLookaheadCache()
}

interface StorageManagementRepository {
    fun observeStorageUsage(): Flow<StorageUsageSummary>
    suspend fun removeAllOfflineDownloads()
    suspend fun clearCoverArtCache()
    suspend fun reconcileStaleDownloads(updatedTrackIds: List<String>)
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Stale Replacement Fails Mid-Transfer** | Server track was re-encoded (`sizeBytes` changed), replacement download drops offline. | `.part` is deleted, original verified file remains playable offline, and replacement retries on next sync/manual Retry. |
| **User Clears All Offline Downloads While Playing Offline** | Active track is playing from `files/offline_verified/`. | Active file deletion is deferred cleanly until playback stops/advances or playback transitions gracefully without service crash. |

## 6. Acceptance Criteria

1. **AC-3.3-01 (Maps to FR-3.3-01, FR-3.3-02, BR-3.3-01):** Given a verified downloaded track whose server `sizeBytes` changes during sync, when replacement download fails mid-transfer, then the original verified file remains playable offline; when it succeeds, the new file swaps atomically and clears `isStale`.
2. **AC-3.3-02 (Maps to FR-3.3-03, BR-3.3-02):** Given populated offline, lookahead, and cover-art directories, when inspecting Settings Storage & Cache and invoking `clearCoverArtCache()` or `removeAllOfflineDownloads()`, then byte counts update accurately and only the targeted tier is cleared.
