# Feature Specification: Client-Local Playlists

**Project:** Navifield  
**Milestone:** 4 — Client-Local Playlists & Infinite Queue Continuation  
**Feature ID:** `4.1`  
**Est. PR Size:** M  
**Priority:** P2  
**Status:** Ready v1.1  
**Dependencies:** `1.5`, `1.6`, `2.3`, `2.5`, `3.2`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Support full client-local playlists (manual creation/editing + saving the active queue) stored strictly in Room without ever mutating playlists on the Navidrome server.
* **In Scope:**
  * Room-backed **Local Playlists** (`LocalPlaylist`, `LocalPlaylistEntry`, reusing `PlaylistOrigin` (`SERVER` / `LOCAL` / `LOCAL_AI`) defined in `1.4`).
  * `LocalPlaylistRepository` supporting:
    * Manual CRUD: Create playlist (`+` in Your Library or from Track `⋮` "Add to Local Playlist"), observe playlists & entries, rename, add tracks, reorder tracks, remove track entries, and delete playlist.
    * **"Save Current Queue as Local Playlist"** (`saveQueueAsLocalPlaylist`) action inside Queue Bottom Sheet (`2.5`).
  * Unified integration across `CatalogQueryRepository` (`1.5`: `LibraryFilter.PLAYLISTS` & `Search`), `CatalogDetailRepository` (`1.6`: `PlaylistDetail` with `PlaylistOrigin.LOCAL`/`LOCAL_AI`), and `PlaylistTrackIdResolver` (`3.2`) so `OfflineDownloadManager` pins/unpins local playlists seamlessly.
  * Visual **Local** source pill in Your Library & Playlist Detail (distinguished from read-only Navidrome **Server** playlists).
* **Out of Scope:**
  * Syncing local playlists back to Navidrome (explicitly forbidden by `CONSTITUTION.md`), Infinite Play auto-extension (`4.2`), and Gemini AI playlist generation/extension (`5.2`, `5.3`).

## 2. User Flows & Functional Requirements

* **FR-4.1-01 (Manual Local Playlist CRUD):** Users can create new local playlists, add tracks from any Search/Library/Detail/Now Playing `⋮` menu, reorder or remove tracks inside Local Playlist Detail, rename, and delete local playlists; all changes persist immediately in Room.
* **FR-4.1-02 (Save Queue as Local Playlist):** Tapping **"Save Queue as Local Playlist"** in the Queue sheet prompts for a non-empty name and saves the active queue (both manual and auto-queued tracks) as a new local playlist (`PlaylistOrigin.LOCAL`).
* **FR-4.1-03 (Origin Distinction & Offline Download Support):** Your Library and Playlist Detail clearly distinguish **Server** (read-only) vs **Local** playlists (`OriginPill`); users can trigger **Download Offline** on any local playlist (`3.2`) and deleting a local playlist cleanly removes its `DownloadPin`s (`3.2`).

## 3. Domain Rules & Business Logic

* **BR-4.1-01 (Strict Server Playlist Isolation):** Navidrome server playlists are read-only in Navifield; local playlists must never invoke `/rest/createPlaylist` or `/rest/updatePlaylist`.
* **BR-4.1-02 (Graceful Sync Pruning):** If catalog sync (`1.4`) removes a track deleted on the Navidrome server, local playlists omit that track cleanly in queries (`INNER JOIN tracks`) without corrupting ordering or crashing.
* **BR-4.1-03 (Non-Empty Playlist Name):** Create/Rename operations must reject blank names in UI validation and domain checks.

## 4. Data Contracts & Interfaces

Uses `PlaylistOrigin` defined in `1.4`:

```kotlin
package com.navifield.domain.model

import kotlinx.datetime.Instant

data class LocalPlaylist(
    val id: String,
    val name: String,
    val origin: PlaylistOrigin,
    val songCount: Int,
    val durationSec: Int,
    val coverArtId: String?,
    val createdAt: Instant,
    val updatedAt: Instant
)

data class LocalPlaylistEntry(
    val entryId: String,
    val playlistId: String,
    val position: Int,
    val track: Track
)
```

```kotlin
package com.navifield.domain.repository

interface LocalPlaylistRepository {
    fun observeLocalPlaylists(): Flow<List<LocalPlaylist>>
    fun observeLocalPlaylistEntries(playlistId: String): Flow<List<LocalPlaylistEntry>>
    suspend fun createPlaylist(
        name: String,
        initialTrackIds: List<String> = emptyList(),
        origin: PlaylistOrigin = PlaylistOrigin.LOCAL
    ): String
    suspend fun saveQueueAsLocalPlaylist(name: String, tracks: List<Track>): String
    suspend fun renamePlaylist(playlistId: String, newName: String)
    suspend fun addTracks(playlistId: String, trackIds: List<String>)
    suspend fun removeTrack(playlistId: String, entryId: String)
    suspend fun reorderTrack(playlistId: String, fromIndex: Int, toIndex: Int)
    suspend fun deletePlaylist(playlistId: String)
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Catalog Sync Removes a Track Referenced in Local Playlist** | Server deleted track ID `t_99`. | Query joins against `tracks` and omits missing track gracefully without corrupting remaining local playlist entries. |
| **User Deletes Local Playlist That Was Downloaded Offline** | Local playlist holds a `DownloadPin`. | Deleting the local playlist invokes `OfflineDownloadManager.removePlaylistDownload(playlistId)` (`3.2`), deleting unpinned track files while keeping shared pinned tracks intact. |
| **Empty Playlist Name Submitted** | User clears name input on Create/Rename dialog. | Confirm button remains disabled with inline validation without creating an unnamed playlist. |

## 6. Acceptance Criteria

1. **AC-4.1-01 (Maps to FR-4.1-01, FR-4.1-02, BR-4.1-01, BR-4.1-03):** Given a user creates a local playlist, adds/reorders tracks, or taps "Save Queue as Local Playlist", then the playlist persists in Room with `LOCAL` origin, appears in Your Library, and makes zero Navidrome write requests.
2. **AC-4.1-02 (Maps to FR-4.1-03, BR-4.1-02):** Given a local playlist containing 5 tracks where 1 track is later deleted during server sync, when opening Playlist Detail or downloading offline, then the 4 surviving tracks render and download cleanly, and deleting the playlist unpins its downloads safely.
