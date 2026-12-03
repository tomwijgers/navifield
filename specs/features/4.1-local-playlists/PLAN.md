# Implementation Plan: Client-Local Playlists

**Project:** Navifield  
**Milestone:** 4 — Client-Local Playlists & Infinite Queue Continuation  
**Feature ID:** `4.1`  
**Dependencies:** `1.5`, `1.6`, `2.3`, `2.5`, `3.2`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   └── LocalPlaylistModels.kt        # LocalPlaylist, LocalPlaylistEntry
│   │   └── repository/
│   │       └── LocalPlaylistRepository.kt
│   ├── data/
│   │   ├── local/
│   │   │   ├── NavifieldDatabase.kt          # version = 8 with MIGRATION_7_8
│   │   │   ├── entity/
│   │   │   │   ├── LocalPlaylistEntity.kt
│   │   │   │   └── LocalPlaylistTrackEntity.kt
│   │   │   └── dao/
│   │   │       └── LocalPlaylistDao.kt
│   │   └── repository/
│   │       ├── RoomLocalPlaylistRepository.kt
│   │       ├── UnifiedPlaylistTrackIdResolver.kt   # Replaces ServerPlaylistTrackIdResolver from 3.2
│   │       ├── RoomCatalogQueryRepository.kt       # Includes LOCAL / LOCAL_AI in Playlists & Search
│   │       └── RoomCatalogDetailRepository.kt      # Resolves LOCAL / LOCAL_AI PlaylistDetail
│   └── ui/
│       ├── components/
│       │   └── LocalPlaylistDialogs.kt       # Create / Rename / Add-to-Local-Playlist dialogs
│       └── detail/
│           └── PlaylistDetailScreen.kt       # Edit/reorder/remove/rename/delete controls for LOCAL/LOCAL_AI
├── commonTest/kotlin/com/navifield/ui/
│   └── library/LocalPlaylistDialogsAndValidationTest.kt
└── androidUnitTest/kotlin/com/navifield/
    ├── data/local/LocalPlaylistMigrationAndRepoTest.kt
    └── ui/LocalPlaylistUiTest.kt
```

---

## 2. Room v8 (`MIGRATION_7_8`) & Sync-Pruning Safety

* **Schema (`version = 8`):**
  * `local_playlists`: `id` (UUID string PK), `name`, `origin` (`LOCAL` / `LOCAL_AI`), `created_at_ms`, `updated_at_ms`.
  * `local_playlist_tracks`: `entry_id` (UUID string PK), `playlist_id` (indexed FK -> `local_playlists(id)` `ON DELETE CASCADE`), `track_id` (indexed, **NO FK cascade** so catalog sync pruning never deletes or corrupts playlist positions), `position` (`Int`).
* **Sync-Pruned Track Resilience (`BR-4.1-02`):**
  * `LocalPlaylistDao` queries `local_playlist_tracks INNER JOIN tracks ON tracks.id = local_playlist_tracks.track_id ORDER BY position ASC`. Missing tracks are omitted automatically while surviving entries preserve order; `songCount`, `durationSec`, and `coverArtId` (first track's `coverArtId`) compute dynamically from surviving tracks.
* **Unified Query, Detail & Download Integration:**
  * `RoomCatalogQueryRepository` merges `server_playlists` and `local_playlists` for `LibraryFilter.PLAYLISTS` and `Search` (preserving `PlaylistOrigin`).
  * `RoomCatalogDetailRepository` resolves either `local_playlists` or `server_playlists` in `observePlaylistDetail(playlistId)`.
  * `UnifiedPlaylistTrackIdResolver` resolves track IDs from either table for `OfflineDownloadManager` (`3.2`).
  * `RoomLocalPlaylistRepository.deletePlaylist(playlistId)` removes its `DownloadPin`s via `OfflineDownloadManager.removePlaylistDownload(playlistId)` before deleting the playlist row (`FR-4.1-03`).
  * Register `LocalPlaylistDao.clearAll()` inside `DisconnectCleaner`.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
