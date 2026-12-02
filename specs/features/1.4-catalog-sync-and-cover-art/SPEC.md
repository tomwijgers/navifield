# Feature Specification: Catalog Sync & Cover Art Caching

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.4`  
**Est. PR Size:** M/L  
**Priority:** P0  
**Status:** Ready v1.1  
**Dependencies:** `1.1`, `1.3`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Index the user's Navidrome library (artists, albums, tracks, genres, server playlists, and starred items) into Room KMP with `coverArtId`-keyed Coil 3 disk caching so catalog data and cover art remain available offline.
* **In Scope:**
  * Subsonic/OpenSubsonic catalog DTOs & Ktor client endpoints (`/rest/getScanStatus`, `/rest/getArtists`, `/rest/getAlbumList2`, `/rest/getAlbum`, `/rest/getGenres`, `/rest/getPlaylists`, `/rest/getPlaylist`, `/rest/getStarred2`, `/rest/getCoverArt`). (`/rest/getArtist` is not required by Milestone 1 sync since `/rest/getArtists` + `/rest/getAlbumList2` + `/rest/getAlbum` provide complete artist/album/track metadata.)
  * Room KMP entities & DAOs for `Artist`, `Album` (including `isStarred`), `Track` (including `durationSec`, `trackNumber`, `discNumber`, `genre`, `year`, `bitRateKbps`, `suffix`, `sizeBytes`, `coverArtId`, `createdAt`, `isStarred`), `Genre`, `ServerPlaylist`, `ServerPlaylistTrack`, and `SyncState`.
  * Full & incremental catalog sync engine (`CatalogSyncRepository`) with transactional `@Upsert` + pruning deletions and reactive `SyncStatus` progress reporting.
  * Coil 3 (`coil-compose` + `coil-network-ktor3`) cover-art pipeline passing non-null `CoverArtRequest` into `CoverArtImage` (zero I/O in `@Composable`) with a Coil `Interceptor` setting `memoryCacheKey` and `diskCacheKey` strictly from `coverArtId` + canonical size bucket (`cover_${coverArtId}_${sizeBucket.px}`, ignoring changing `t`/`s` auth params) and resolving signed URLs lazily (or falling back to a synthetic cache-only request offline) backed by a 250 MB LRU disk cache in `cache/cover_art/`.
  * Network connectivity observer (`ConnectivityObserver`), manual **"Sync Now"** wired into Settings → Server & Sync (`SettingsViewModel` / `SettingsScreen`), `PostAuthSyncTrigger` binding (`1.3`), and `DisconnectCleaner` registration (`1.3`) clearing catalog tables and Coil cover-art cache.
* **Out of Scope:**
  * Library/Search/Home browsing UI (`1.5`), Album/Artist/Playlist detail screens (`1.6`), audio playback (`2.1`), and audio downloads (`3.1`, `3.2`).

## 2. User Flows & Functional Requirements

* **FR-1.4-01 (Initial Full Sync):** Immediately after onboarding (`PostAuthSyncTrigger`) or tapping **"Sync Now"** in Settings → Server & Sync, the app fetches artists, paginated albums (`getAlbumList2` with `size = 500`), album track details (`getAlbum`), genres (`getGenres`), server playlists (`getPlaylists` + `getPlaylist`), and starred track/album/artist IDs (`getStarred2`), writing them transactionally into Room.
* **FR-1.4-02 (Incremental Sync Optimization):** Before running a full album-by-album fetch on subsequent launches/refreshes, the app calls `/rest/getScanStatus` and compares `lastScan` and `count` against `SyncState` (when `scanning == false` and `lastScan != null`); if unchanged, it only refreshes lightweight playlists/genres/starred lists; if changed (or `forceFull == true`), it snapshots local album `(songCount, createdAt)` metadata first, skips re-fetching unchanged albums whose `songCount` and `createdAt` match local records, and prunes deleted server items.
* **FR-1.4-03 (Resilient Cover Art Caching):** `CoverArtImage` passes a non-null `CoverArtRequest(coverArtId, sizeBucket)` into Coil 3 without executing `@Composable` I/O. A Coil `Interceptor` sets `memoryCacheKey` and `diskCacheKey` strictly to `"cover_${coverArtId}_${sizeBucket.px}"`, lazily resolves `/rest/getCoverArt?id=<coverArtId>&size=<px>` when online, and uses a synthetic URI + `CachePolicy.DISABLED` on network fetch when offline/unconfigured so cached art in `cache/cover_art/` (250 MB LRU cap) renders offline and is never invalidated by per-request auth salts.
* **FR-1.4-04 (Sync Status & Offline Short-Circuit):** Sync exposes `SyncStatus` (`Idle`, `Syncing(completedAlbums, totalAlbums)`, `Success(summary)`, `Error(error)`, `Offline`) so UI screens can display subtle progress or short-circuit cleanly when offline without wiping local data.

## 3. Domain Rules & Business Logic

* **BR-1.4-01 (Single Source of Truth in Room):** Catalog reads exposed to UI (`1.5`, `1.6`) must flow from Room `Flow` queries rather than holding transient network responses in memory.
* **BR-1.4-02 (Salted URL Cache Key Isolation & Zero Composable I/O):** `CoverArtImage` passes a non-null `CoverArtRequest` into Coil 3 (no `suspend` / DataStore reads in `@Composable`). Coil's `Interceptor` sets `memoryCacheKey` and `diskCacheKey` to `"cover_${coverArtId}_${sizeBucket.px}"` via `CoverArtUrlBuilder.cacheKey(...)` and never derives keys from the signed URL string.
* **BR-1.4-03 (Transactional Sync Consistency & Safe Upserts):** Room catalog persistence must use `@Upsert` (`ON CONFLICT DO UPDATE`)—never `@Insert(onConflict = REPLACE)`—so surviving track rows never trigger `ON DELETE CASCADE` on future local tables (`TrackTelemetry`, `LocalMediaRecord`, `LocalPlaylistTrack`). Pruning of deleted server items must run inside Room transactions so UI lists never show partial states.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

import kotlinx.datetime.Instant

enum class PlaylistOrigin { SERVER, LOCAL, LOCAL_AI }

enum class CoverArtSizeBucket(val px: Int) {
    THUMB(256),
    CARD(512),
    HERO(1024)
}

data class CoverArtRequest(
    val coverArtId: String,
    val sizeBucket: CoverArtSizeBucket
)

enum class NetworkTransport {
    NONE, WIFI, CELLULAR, OTHER
}

data class Artist(
    val id: String,
    val name: String,
    val albumCount: Int,
    val coverArtId: String?,
    val isStarred: Boolean
)

data class Album(
    val id: String,
    val artistId: String,
    val artistName: String,
    val title: String,
    val year: Int?,
    val genre: String?,
    val songCount: Int,
    val durationSec: Int,
    val coverArtId: String?,
    val createdAt: Instant?,
    val isStarred: Boolean
)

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

data class ServerPlaylist(
    val id: String,
    val name: String,
    val songCount: Int,
    val durationSec: Int,
    val coverArtId: String?,
    val changedAt: Instant?,
    val origin: PlaylistOrigin = PlaylistOrigin.SERVER
)

data class ServerPlaylistTrack(
    val playlistId: String,
    val position: Int,
    val trackId: String
)

data class Genre(
    val name: String,
    val songCount: Int,
    val albumCount: Int
)

data class SyncState(
    val lastScan: String?,
    val scanCount: Int?,
    val lastSyncedAt: Instant?
)

data class SyncSummary(
    val artistCount: Int,
    val albumCount: Int,
    val trackCount: Int,
    val playlistCount: Int,
    val genreCount: Int,
    val wasIncremental: Boolean,
    val syncedAt: Instant
)

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data class Syncing(val completedAlbums: Int, val totalAlbums: Int?) : SyncStatus
    data class Success(val summary: SyncSummary) : SyncStatus
    data object Offline : SyncStatus
    data class Error(val error: DomainError) : SyncStatus
}
```

```kotlin
package com.navifield.domain.repository

interface CatalogSyncRepository {
    fun observeSyncStatus(): Flow<SyncStatus>
    suspend fun syncCatalog(forceFull: Boolean = false): AppResult<SyncSummary>
}

interface ConnectivityObserver {
    fun observeIsOnline(): Flow<Boolean>
    suspend fun isCurrentlyOnline(): Boolean
    fun observeTransport(): Flow<NetworkTransport>
    suspend fun currentTransport(): NetworkTransport
}

interface CoverArtUrlBuilder {
    suspend fun buildUrl(coverArtId: String, sizeBucket: CoverArtSizeBucket): String?
    fun cacheKey(coverArtId: String, sizeBucket: CoverArtSizeBucket): String
}
```

* **Navidrome Endpoints:** `/rest/getScanStatus`, `/rest/getArtists`, `/rest/getAlbumList2`, `/rest/getAlbum`, `/rest/getGenres`, `/rest/getPlaylists`, `/rest/getPlaylist`, `/rest/getStarred2`, `/rest/getCoverArt`.

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **App Opened Offline After Sync** | Device is in Airplane Mode on launch. | Sync short-circuits with `SyncStatus.Offline` and `AppResult.Failure(DomainError.NetworkUnavailable)`; all indexed metadata and cached cover art remain intact in Room and Coil disk cache. |
| **Network Drops Mid-Sync** | Connection fails after syncing 40 of 100 albums. | Previously committed pages remain intact in Room; sync stops without wiping existing catalog and emits `SyncStatus.Error(NetworkUnavailable)`. |
| **Large Library (> 5,000 Tracks)** | `getAlbumList2` exceeds 500 items. | Paginates with `offset` until empty batch, committing per-page transactions to avoid UI frame drops or memory spikes. |
| **Missing Track Metadata Fields** | Navidrome track omits `genre`, `year`, or `size`. | JSON mapper (`ignoreUnknownKeys = true`) safely defaults optional metadata (`genre = null`, `sizeBytes = 0L`) without failing the album sync. |
| **Server Currently Scanning or `lastScan == null`** | `/rest/getScanStatus` returns `scanning == true` or omits `lastScan`. | Sync runs per-album `songCount`/`createdAt` diff; if `scanning == true`, `SyncState.lastScan` is not advanced so the subsequent refresh captures the completed scan. |

## 6. Acceptance Criteria

1. **AC-1.4-01 (Maps to FR-1.4-01, BR-1.4-01, BR-1.4-03):** Given valid Navidrome JSON fixture responses in `commonTest`, when `syncCatalog()` runs, then artists, albums, tracks (with `createdAt`), genres, playlists, and starred flags are persisted transactionally in Room using `@Upsert`.
2. **AC-1.4-02 (Maps to FR-1.4-02, FR-1.4-04, BR-1.4-03):** Given an already-synced catalog where `getScanStatus` reports unchanged `lastScan` and `count` (with `scanning == false`), when incremental sync runs, then unchanged albums are skipped; when an album is removed on the server, it is pruned cleanly from Room; when offline, sync emits `SyncStatus.Offline` without data loss.
3. **AC-1.4-03 (Maps to FR-1.4-03, BR-1.4-02):** Given two cover art requests for the same `coverArtId` signed with different auth salts, when `CoverArtUrlBuilder` and Coil resolve the cache key, then both map to `"cover_${coverArtId}_${sizeBucket.px}"` in `cache/cover_art/` and render offline.
