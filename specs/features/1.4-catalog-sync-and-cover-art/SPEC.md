# Feature Specification: Catalog Sync & Cover Art Caching

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.4`  
**Est. PR Size:** M/L  
**Priority:** P0  
**Status:** Draft v1.0  
**Dependencies:** `1.1`, `1.3`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Index the user's Navidrome library (artists, albums, tracks, genres, server playlists, and starred items) into Room KMP with `coverArtId`-keyed Coil 3 disk caching so catalog data and cover art remain available offline.
* **In Scope:**
  * Subsonic/OpenSubsonic catalog DTOs & Ktor client endpoints (`/rest/getScanStatus`, `/rest/getArtists`, `/rest/getArtist`, `/rest/getAlbumList2`, `/rest/getAlbum`, `/rest/getGenres`, `/rest/getPlaylists`, `/rest/getPlaylist`, `/rest/getStarred2`, `/rest/getCoverArt`).
  * Room KMP entities & DAOs for `Artist`, `Album` (including `isStarred`), `Track` (including `durationSec`, `trackNumber`, `discNumber`, `genre`, `year`, `bitRateKbps`, `suffix`, `sizeBytes`, `coverArtId`, `createdAt`, `isStarred`), `ServerPlaylist`, `ServerPlaylistTrack`, and `SyncState`.
  * Full & incremental catalog sync engine (`CatalogSyncRepository`) with transactional upserts/deletions and reactive `SyncStatus` progress reporting.
  * Coil 3 (`coil-compose` + `coil-network-ktor3`) cover-art pipeline with a custom cache key derived strictly from `coverArtId` (ignoring changing `t`/`s` auth params) backed by a 250 MB LRU disk cache in `cache/cover_art/`.
  * Network connectivity observer (`ConnectivityObserver`) and manual **"Sync Now"** / automatic on-launch sync triggers.
* **Out of Scope:**
  * Library/Search/Home browsing UI (`1.5`), Album/Artist/Playlist detail screens (`1.6`), audio playback (`2.1`), and audio downloads (`3.1`, `3.2`).

## 2. User Flows & Functional Requirements

* **FR-1.4-01 (Initial Full Sync):** Immediately after onboarding or tapping **"Sync Now"**, the app fetches artists, paginated albums (`getAlbumList2` with `size = 500`), album track details (`getAlbum`), genres, server playlists (`getPlaylists` + `getPlaylist`), and starred track/album IDs (`getStarred2`), writing them transactionally into Room.
* **FR-1.4-02 (Incremental Sync Optimization):** Before running a full album-by-album fetch on subsequent launches/refreshes, the app calls `/rest/getScanStatus` and compares `lastScan` and `count` against `SyncState`; if unchanged, it only refreshes lightweight playlists/starred lists; if changed, it skips re-fetching unchanged albums whose `songCount` and `created` match local records, and removes deleted server items.
* **FR-1.4-03 (Resilient Cover Art Caching):** Cover art requested via `/rest/getCoverArt?id=<coverArtId>&size=<px>` caches in `cache/cover_art/` (250 MB LRU cap) keyed strictly by `coverArtId` + target size bucket so cached art renders offline and is never invalidated by per-request auth salts.
* **FR-1.4-04 (Sync Status & Offline Short-Circuit):** Sync exposes `SyncStatus` (`Idle`, `Syncing(progress)`, `Success`, `Error`, `Offline`) so UI screens can display subtle progress or short-circuit cleanly when offline without wiping local data.

## 3. Domain Rules & Business Logic

* **BR-1.4-01 (Single Source of Truth in Room):** Catalog reads exposed to UI (`1.5`, `1.6`) must flow from Room `Flow` queries rather than holding transient network responses in memory.
* **BR-1.4-02 (Salted URL Cache Key Isolation):** Coil `ImageRequest` `memoryCacheKey` and `diskCacheKey` must be set to `"cover_${coverArtId}_${sizeBucket}"` and never derived from the signed URL string.
* **BR-1.4-03 (Transactional Sync Consistency):** Catalog deletions (tracks/albums/playlists removed on the Navidrome server) must run inside a Room transaction alongside upserts so foreign keys and UI lists never show partial states; local-only telemetry and download records must be preserved for surviving track IDs.

## 4. Data Contracts & Interfaces

```kotlin
data class Track(
    val id: String,
    val albumId: String,
    val artistId: String,
    val title: String,
    val artistName: String,
    val albumTitle: String,
    val durationSec: Int,
    val trackNumber: Int,
    val discNumber: Int,
    val genre: String?,
    val year: Int?,
    val bitRateKbps: Int?,
    val suffix: String?,
    val sizeBytes: Long,
    val coverArtId: String?,
    val createdAt: Instant?,
    val isStarred: Boolean
)

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data class Syncing(val completedAlbums: Int, val totalAlbums: Int?) : SyncStatus
    data object Offline : SyncStatus
    data class Error(val error: DomainError) : SyncStatus
}

interface CatalogSyncRepository {
    fun observeSyncStatus(): Flow<SyncStatus>
    suspend fun syncCatalog(forceFull: Boolean = false): Result<SyncSummary>
}
```

* **Navidrome Endpoints:** `/rest/getScanStatus`, `/rest/getArtists`, `/rest/getArtist`, `/rest/getAlbumList2`, `/rest/getAlbum`, `/rest/getGenres`, `/rest/getPlaylists`, `/rest/getPlaylist`, `/rest/getStarred2`, `/rest/getCoverArt`.

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **App Opened Offline After Sync** | Device is in Airplane Mode on launch. | Sync short-circuits with `SyncStatus.Offline`; all indexed metadata and cached cover art remain intact in Room and Coil disk cache. |
| **Network Drops Mid-Sync** | Connection fails after syncing 40 of 100 albums. | Previously committed albums remain intact in Room; sync stops without wiping existing catalog and emits `SyncStatus.Error(NetworkUnavailable)`. |
| **Large Library (> 5,000 Tracks)** | `getAlbumList2` exceeds 500 items. | Paginates with `offset` until empty batch, committing per-page transactions to avoid UI frame drops or memory spikes. |
| **Missing Track Metadata Fields** | Navidrome track omits `genre`, `year`, or `size`. | JSON mapper (`ignoreUnknownKeys = true`) safely defaults optional metadata (`genre = null`, `sizeBytes = 0L`) without failing the album sync. |

## 6. Acceptance Criteria

1. **AC-1.4-01 (Maps to FR-1.4-01, BR-1.4-01):** Given valid Navidrome JSON fixture responses in `commonTest`, when `syncCatalog()` runs, then artists, albums, tracks (with `createdAt`), genres, playlists, and starred flags are persisted transactionally in Room.
2. **AC-1.4-02 (Maps to FR-1.4-02, BR-1.4-03):** Given an already-synced catalog where `getScanStatus` reports unchanged `lastScan` and `count`, when incremental sync runs, then unchanged albums are skipped; when an album is removed on the server, it is pruned cleanly from Room.
3. **AC-1.4-03 (Maps to FR-1.4-03, BR-1.4-02):** Given two cover art requests for the same `coverArtId` signed with different auth salts, when Coil resolves the cache key, then both map to the exact same `cover_<coverArtId>_<size>` disk cache entry and render offline.
