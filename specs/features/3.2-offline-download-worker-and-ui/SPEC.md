# Feature Specification: Offline Download Worker & UI Controls

**Project:** Navifield  
**Milestone:** 3 — Integrity-Verified Offline Downloads & 5-Track Lookahead Cache  
**Feature ID:** `3.2`  
**Est. PR Size:** M/L  
**Priority:** P1  
**Status:** Ready v1.1  
**Dependencies:** `1.6`, `2.4`, `2.5`, `3.1`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Allow users to explicitly download tracks, albums, and playlists into permanent verified offline storage via a background `WorkManager` queue and monitor progress, verification status, retries, and removals in the UI.
* **In Scope:**
  * Reference-counted `DownloadPin` Room table (`TRACK`, `ALBUM`, `PLAYLIST` pins referencing `Track` IDs) and `DownloadJob` queue state table.
  * `WorkManager` background download orchestrator (`OfflineDownloadWorker`) with foreground progress notification, bounded concurrency (max 2 parallel downloads), and **"Wi-Fi only explicit downloads"** Settings toggle (`WAITING_FOR_WIFI` state) in `PlaybackSettingsRepository`.
  * `OfflineDownloadManager` interface for enqueueing, retrying, cancelling, and removing track, album, or playlist downloads, plus `PlaylistTrackIdResolver` (supporting server playlists in `3.2` and local playlists in `4.1`).
  * Download & delete actions on Track `⋮` overflow menus (`2.5`), Album Detail (`1.6`), Playlist Detail (`1.6`), and Now Playing (`2.4`).
  * Real-time status badges across track rows, album/playlist headers, and Mini-Player using `NavifieldTheme.colors`:
    * `StatusDownloading` (progress indicator)
    * `StatusOfflineVerified` (checkmark icon)
    * `StatusVerificationFailed` (warning icon + one-tap **Retry**)
  * Wiring `RoomCatalogQueryRepository` (`1.5`) so `LibraryFilter.DOWNLOADED` and `offlineOnly` join `local_media_registry` (`tier = PERMANENT`) to display verified offline downloads.
* **Out of Scope:**
  * Stale downloaded track detection on catalog sync & Settings Storage Management UI (`3.3`), and automatic 5-track queue lookahead caching (`3.4`).

## 2. User Flows & Functional Requirements

* **FR-3.2-01 (Explicit Download Triggers):** Users can tap **Download Offline** on any track, album, or playlist to add its pins and enqueue tracks into `OfflineDownloadManager`.
* **FR-3.2-02 (Background Queue & Wi-Fi Constraint):** `WorkManager` executes queued downloads reliably in the background and respects the **"Wi-Fi only explicit downloads"** toggle (pausing cleanly as `WAITING_FOR_WIFI` when on cellular if enabled).
* **FR-3.2-03 (Status Badges & Retry Flow):** Track rows, headers, and Mini-Player display real-time download state (`StatusDownloading`, `StatusOfflineVerified`, or `StatusVerificationFailed`); failed tracks expose a one-tap **Retry** action and can also be cancelled/removed.
* **FR-3.2-04 (Pin-Safe Removal):** Users can delete individual track, album, or playlist downloads; files in `files/offline_verified/` are deleted only when zero `DownloadPin` references remain for that track.

## 3. Domain Rules & Business Logic

* **BR-3.2-01 (Reference-Counted Album/Playlist Pins):** If a user downloads both Album A and Playlist P which share Track T, deleting Playlist P's offline download must unpin Playlist P without deleting Track T's verified file while Album A (or an individual track pin) still references it.
* **BR-3.2-02 (Permanent Storage Isolation):** Explicit offline downloads reside strictly in `files/offline_verified/` and must never be touched by lookahead cache eviction (`3.4`) or cover art cache eviction (`1.4`).

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

enum class DownloadPinType { TRACK, ALBUM, PLAYLIST }

data class DownloadPin(
    val pinType: DownloadPinType,
    val ownerId: String,
    val trackId: String
)

enum class DownloadUiStatus {
    NOT_DOWNLOADED, QUEUED, WAITING_FOR_WIFI, DOWNLOADING, VERIFIED, FAILED, STALE_UPDATING
}
```

```kotlin
package com.navifield.domain.repository

interface PlaylistTrackIdResolver {
    suspend fun getTrackIdsForPlaylist(playlistId: String): List<String>
}

interface OfflineDownloadManager {
    suspend fun enqueueTrack(trackId: String)
    suspend fun enqueueAlbum(albumId: String)
    suspend fun enqueuePlaylist(playlistId: String)
    suspend fun retryFailed(trackId: String)
    suspend fun cancelDownload(trackId: String)
    suspend fun removeTrackDownload(trackId: String)
    suspend fun removeAlbumDownload(albumId: String)
    suspend fun removePlaylistDownload(playlistId: String)
    fun observeTrackStatus(trackId: String): Flow<DownloadUiStatus>
    fun observeTrackProgress(trackId: String): Flow<Float?>
    fun observeAllTrackStatuses(): Flow<Map<String, DownloadUiStatus>>
}
```

* Extend `PlaybackSettingsRepository` with:
  * `fun observeWifiOnlyExplicitDownloads(): Flow<Boolean>`
  * `suspend fun setWifiOnlyExplicitDownloads(enabled: Boolean)`

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Insufficient Storage Mid-Album Download** | Device drops below `100 MB + fileSize` reserve on track 6 of 12. | Remaining tracks fail with `InsufficientStorage` / `StatusVerificationFailed`, already-verified tracks 1–5 remain intact, and a clear storage warning links to Settings Storage (`3.3`). |
| **Shared Track Across Pinned Album & Playlist** | User removes offline download from Playlist P while Album A is still pinned. | Track remains `VERIFIED` on disk because Album A still holds a pin in `DownloadPin` table. |
| **User Taps Cancel While Downloading** | User cancels an active download. | Worker cancels stream, deletes `.part` staging file, clears pin, and reverts track badge to `NOT_DOWNLOADED`. |
| **App Killed Mid-Download** | OS kills background process during WorkManager run. | `WorkManager` reschedules incomplete jobs; incomplete `.part` files are cleaned/overwritten and verified tracks stay `VERIFIED`. |

## 6. Acceptance Criteria

1. **AC-3.2-01 (Maps to FR-3.2-01, FR-3.2-02, FR-3.2-03, BR-3.2-02):** Given an album download in Original or Transcoded mode, when all tracks pass verification, then every track displays `StatusOfflineVerified` (`NavifieldTheme.colors.statusOfflineVerified` + check icon) and plays in Airplane Mode; any simulated truncated track deletes `.part` and displays `StatusVerificationFailed` with Retry.
2. **AC-3.2-02 (Maps to FR-3.2-04, BR-3.2-01):** Given a track pinned by both Album A and Playlist P, when `removePlaylistDownload(P)` runs, then the track file remains on disk; when `removeAlbumDownload(A)` also runs, the file is deleted.
