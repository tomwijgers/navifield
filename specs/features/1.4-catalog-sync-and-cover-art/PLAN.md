# Implementation Plan: Catalog Sync & Cover Art Caching

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.4`  
**Dependencies:** `1.1`, `1.3`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   ├── Artist.kt
│   │   │   ├── Album.kt
│   │   │   ├── Track.kt
│   │   │   ├── ServerPlaylist.kt         # includes PlaylistOrigin enum
│   │   │   ├── Genre.kt
│   │   │   ├── SyncState.kt              # SyncState, SyncSummary, SyncStatus
│   │   │   └── CoverArtSizeBucket.kt
│   │   └── repository/
│   │       ├── CatalogSyncRepository.kt
│   │       ├── ConnectivityObserver.kt
│   │       └── CoverArtUrlBuilder.kt
│   ├── data/
│   │   ├── local/
│   │   │   ├── NavifieldDatabase.kt      # upgraded to version = 2 with Migration(1, 2)
│   │   │   ├── InstantConverters.kt      # Room TypeConverter for kotlinx.datetime.Instant? (epochMs)
│   │   │   ├── entity/
│   │   │   │   ├── ArtistEntity.kt
│   │   │   │   ├── AlbumEntity.kt
│   │   │   │   ├── TrackEntity.kt
│   │   │   │   ├── GenreEntity.kt
│   │   │   │   ├── ServerPlaylistEntity.kt
│   │   │   │   ├── ServerPlaylistTrackEntity.kt
│   │   │   │   └── SyncStateEntity.kt
│   │   │   ├── dao/
│   │   │   │   ├── CatalogDao.kt         # @Upsert + transactional prune + SyncState access
│   │   │   │   └── ...                   # split cleanly per table group if clearer
│   │   │   └── mapper/
│   │   │       └── CatalogEntityMappers.kt
│   │   ├── network/
│   │   │   ├── dto/SubsonicCatalogDtos.kt
│   │   │   ├── NavidromeCatalogApi.kt    # getScanStatus, getArtists, getAlbumList2, getAlbum, getGenres, getPlaylists, getPlaylist, getStarred2
│   │   │   └── mapper/SubsonicCatalogMappers.kt
│   │   ├── sync/
│   │   │   ├── DefaultCatalogSyncRepository.kt
│   │   │   ├── CatalogPostAuthSyncTrigger.kt
│   │   │   ├── PreSyncFavoritesHook.kt         # default no-op, bound in Feature 2.5
│   │   │   └── PostSyncDownloadReconciler.kt   # default no-op, bound in Feature 3.3
│   │   └── art/
│   │       ├── DefaultCoverArtUrlBuilder.kt
│   │       └── CoverArtCacheManager.kt   # cache/cover_art/ (250 MB LRU cap) + DisconnectCleaner
│   └── ui/components/
│       └── CoverArtImage.kt              # Coil 3 AsyncImage wrapper setting memoryCacheKey & diskCacheKey
├── androidMain/kotlin/com/navifield/
│   ├── data/network/AndroidConnectivityObserver.kt
│   └── ui/art/CoilImageLoaderFactory.android.kt
├── commonTest/
│   ├── resources/fixtures/
│   │   ├── scan_status_idle.json
│   │   ├── scan_status_scanning.json
│   │   ├── get_artists.json
│   │   ├── get_album_list2_page1.json
│   │   ├── get_album_multi_disc.json
│   │   ├── get_genres.json
│   │   ├── get_playlists.json
│   │   ├── get_playlist_detail.json
│   │   └── get_starred2.json
│   └── kotlin/com/navifield/
│       ├── data/network/mapper/SubsonicCatalogMappersTest.kt
│       ├── data/art/DefaultCoverArtUrlBuilderTest.kt
│       └── data/sync/DefaultCatalogSyncRepositoryTest.kt
└── androidUnitTest/kotlin/com/navifield/
    ├── data/local/CatalogDatabaseMigrationAndUpsertTest.kt
    └── ui/art/CoverArtCacheKeyTest.kt
androidApp/src/main/kotlin/com/navifield/app/
└── NavifieldApplication.kt               # Initializes SingletonImageLoader with CoilImageLoaderFactory
```

---

## 2. Room Schema v2 & Safe Upsert Strategy

* **Migration `1 -> 2`:**
  * `NavifieldDatabase` moves from `version = 1` (`SchemaMetaEntity`) to `version = 2` adding `artists`, `albums`, `tracks`, `genres`, `server_playlists`, `server_playlist_tracks`, and `sync_state`.
  * Explicit `MIGRATION_1_2` (`Migration(1, 2)`) creates the new tables and indexes cleanly without `fallbackToDestructiveMigration()`.
* **Indexes & Foreign Keys:**
  * `albums`: index on `artist_id`, `created_at_ms`, `is_starred`.
  * `tracks`: index on `album_id`, `artist_id`, `genre`, `created_at_ms`, `is_starred`.
  * `server_playlist_tracks`: composite PK `(playlist_id, position)`, FK `playlist_id` -> `server_playlists(id)` `ON DELETE CASCADE`, index on `track_id`.
* **`@Upsert` Mandate (`BR-1.4-03`):**
  * All catalog DAOs use Room `@Upsert` (`ON CONFLICT DO UPDATE`), never `@Insert(onConflict = REPLACE)`, so existing tracks keep their row identity across syncs and never trigger cascading deletes in downstream tables (`2.4`, `3.1`, `4.1`).
  * Pruning removes only IDs absent from the authoritative server snapshot inside a `@Transaction`.

---

## 3. Incremental Sync Engine (`DefaultCatalogSyncRepository`)

1. Check `ConnectivityObserver.isCurrentlyOnline()`; if `false`, emit `SyncStatus.Offline` and return `AppResult.Failure(DomainError.NetworkUnavailable)` without modifying Room.
2. Read `ServerConfig` + password from `AppPreferencesRepository` / `SecretStore`; if missing, emit `SyncStatus.Error(DomainError.Unauthorized)` and fail cleanly.
3. Run `PreSyncFavoritesHook.flushBeforeSync()` (no-op in `1.4`; flushes pending offline star mutations in `2.5` before reading `getStarred2`).
4. Call `/rest/getScanStatus` (`scanning`, `count`, `lastScan`):
   * **Fast path (`!forceFull && !scanning && syncState != null && lastScan != null && lastScan == syncState.lastScan && count == syncState.scanCount`):** refresh lightweight `getGenres`, `getPlaylists` (+ `getPlaylist`), and `getStarred2` flags; emit `SyncStatus.Success(summary.copy(wasIncremental = true))`.
   * **Diff / Full path:**
     * Fetch `getArtists`, paginate `getAlbumList2(type="newest", size=500, offset=...)` until empty page, committing album summaries per page.
     * Compare incoming albums against existing local `(songCount, createdAt)` map: only fetch `/rest/getAlbum?id=...` for new or modified albums (or all albums when `forceFull == true`), updating `SyncStatus.Syncing(completed, total)`.
     * Fetch `getGenres`, `getPlaylists` + `getPlaylist`, and `getStarred2`, applying `isStarred` flags to artists/albums/tracks.
     * In a transaction, prune artists, albums, tracks, genres, and server playlists no longer present on the server.
     * Persist `SyncState` (`lastScan` updated only when `scanning == false`; otherwise keep previous `lastScan` so the next refresh catches scan completion).
5. Invoke `PostSyncDownloadReconciler.onTracksUpdated(updatedTrackIds)` (no-op in `1.4`; detects stale permanent downloads in `3.3`).

---

## 4. Coil 3 `coverArtId`-Keyed Cover Art Pipeline

* `DefaultCoverArtUrlBuilder`:
  * `cacheKey(coverArtId, sizeBucket)` always returns `"cover_${coverArtId}_${sizeBucket.px}"`.
  * `buildUrl(coverArtId, sizeBucket)` builds `<baseUrl>/rest/getCoverArt?id=<coverArtId>&size=<px>&...signedParams` using `SubsonicAuthSigner`.
* `CoilImageLoaderFactory`:
  * Configures Coil 3 `ImageLoader` with `KtorNetworkFetcherFactory(httpClient)`, `DiskCache.Builder()` pointing to `File(context.cacheDir, "cover_art")` with `maxSizeBytes(250L * 1024L * 1024L)` (250 MB LRU cap).
  * `CoverArtImage` always constructs `ImageRequest.Builder` with `.data(urlOrNull)`, `.memoryCacheKey(cacheKey)`, and `.diskCacheKey(cacheKey)`, and when offline (`urlOrNull == null` or offline), Coil still resolves disk/memory cache hits via the stable `cover_${coverArtId}_${sizeBucket.px}` key.
* Registers a `DisconnectCleaner` that clears the Coil memory & disk cache (`cache/cover_art/`) alongside catalog tables.

---

## 5. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
