# Tasks: Catalog Sync & Cover Art Caching

**Feature ID:** `1.4`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-1.4-01: Add domain catalog models, Subsonic catalog DTOs, and JSON fixture mapper tests**
  * **Commit unit:** Single commit on branch `feat/1.4-catalog-sync-and-cover-art` (chained from `1.3`).
  * **Tests First:**
    * Add saved JSON fixtures under `shared/src/commonTest/resources/fixtures/` (`scan_status_idle.json`, `scan_status_scanning.json`, `get_artists.json`, `get_album_list2_page1.json`, `get_album_multi_disc.json`, `get_genres.json`, `get_playlists.json`, `get_playlist_detail.json`, `get_starred2.json`, plus edge-case fixture with missing optional `genre`/`year`/`size`).
    * Create `shared/src/commonTest/kotlin/com/navifield/data/network/mapper/SubsonicCatalogMappersTest.kt` verifying DTO decoding (`ignoreUnknownKeys = true`), `createdAt` `Instant` parsing, defaulting missing optional fields (`genre = null`, `sizeBytes = 0L`), and starred flags.
  * **Implementation:**
    * Create `Artist.kt`, `Album.kt`, `Track.kt`, `ServerPlaylist.kt`, `Genre.kt`, `SyncState.kt`, `CoverArtSizeBucket.kt` (including `CoverArtRequest`), `NetworkTransport.kt` in `commonMain/domain/model/`, plus `CatalogSyncRepository.kt`, `ConnectivityObserver.kt`, `CoverArtUrlBuilder.kt` in `commonMain/domain/repository/`.
    * Create `SubsonicCatalogDtos.kt`, `SubsonicCatalogMappers.kt`, and `NavidromeCatalogApi.kt` in `commonMain/data/network/`.
  * **Acceptance Criteria Covered:** `FR-1.4-01`, `AC-1.4-01` (DTO/mapper layer).
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.4-02: Upgrade `NavifieldDatabase` to v2 with catalog entities, DAOs (`@Upsert`), and migration `1 -> 2`**
  * **Commit unit:** Single commit after `T-1.4-01`.
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/data/local/CatalogDatabaseMigrationAndUpsertTest.kt` (Robolectric + Room) verifying:
      * Migration `1 -> 2` preserves `schema_meta` and creates all 7 catalog tables.
      * `@Upsert` updates existing album/track metadata without deleting/recreating rows (`ON CONFLICT DO UPDATE` semantics).
      * Transactional pruning removes deleted server albums/tracks/playlists cleanly.
  * **Implementation:**
    * Create entities (`ArtistEntity`, `AlbumEntity`, `TrackEntity`, `GenreEntity`, `ServerPlaylistEntity`, `ServerPlaylistTrackEntity`, `SyncStateEntity`), `InstantConverters.kt`, `CatalogDao.kt`, `CatalogEntityMappers.kt`, and update `NavifieldDatabase.kt` (`version = 2`, `MIGRATION_1_2`).
  * **Acceptance Criteria Covered:** `BR-1.4-01`, `BR-1.4-03`, `AC-1.4-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.4-03: Implement `DefaultCatalogSyncRepository`, incremental scan diffing, `AndroidConnectivityObserver`, and Settings manual sync**
  * **Commit unit:** Single commit after `T-1.4-02`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/sync/DefaultCatalogSyncRepositoryTest.kt` (using `MockEngine` + fake/in-memory catalog store + `Turbine`) testing:
      * Full sync across paginated `getAlbumList2` (`size = 500`, multi-page), `getAlbum`, `getGenres`, `getPlaylists`, `getStarred2`.
      * Incremental sync skipping `getAlbum` when `getScanStatus` `lastScan` & `count` match (`scanning = false`), and snapshotting local `(songCount, createdAt)` before upsert to skip unchanged albums when scan changed.
      * `scanning == true` sync keeping previous `SyncState.lastScan`.
      * Offline short-circuit emitting `SyncStatus.Offline` with zero catalog wipe.
      * Mid-sync network failure preserving previously committed pages and emitting `SyncStatus.Error(NetworkUnavailable)`.
    * Update `SettingsViewModelTest.kt` / `SettingsScreenUiTest.kt` to verify manual **"Sync Now"** invokes `CatalogSyncRepository.syncCatalog()` and displays live sync status.
  * **Implementation:**
    * Create `DefaultCatalogSyncRepository.kt`, `CatalogPostAuthSyncTrigger.kt`, `PreSyncFavoritesHook.kt` (no-op default), and `PostSyncDownloadReconciler.kt` (no-op default) in `commonMain/data/sync/`.
    * Create `AndroidConnectivityObserver.kt` (`observeIsOnline`, `observeTransport` returning `NetworkTransport`) in `androidMain/data/network/`.
    * Bind repositories, `PostAuthSyncTrigger`, and `ConnectivityObserver` in Koin, and wire `CatalogSyncRepository` into `SettingsViewModel` / `SettingsScreen` Server & Sync section.
  * **Acceptance Criteria Covered:** `FR-1.4-01`, `FR-1.4-02`, `FR-1.4-04`, `AC-1.4-01`, `AC-1.4-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-1.4-04: Implement `CoverArtUrlBuilder`, Coil 3 `CoverArtInterceptor` + `cache/cover_art/` (250 MB LRU) pipeline, and `CoverArtImage`**
  * **Commit unit:** Single commit after `T-1.4-03`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/art/DefaultCoverArtUrlBuilderTest.kt` verifying two signed URLs with different random salts (`s`/`t`) for the same `(coverArtId, sizeBucket)` yield identical `cacheKey == "cover_${coverArtId}_${sizeBucket.px}"`.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/art/CoverArtCacheKeyTest.kt` verifying `CoilImageLoaderFactory` targets `cache/cover_art/` with 250 MB max size, `CoverArtImage` passes non-null `CoverArtRequest` (zero Composable I/O), and `CoverArtInterceptor` attaches `memoryCacheKey` + `diskCacheKey` strictly from `CoverArtUrlBuilder.cacheKey(...)` and resolves disk cache hits offline.
  * **Implementation:**
    * Create `DefaultCoverArtUrlBuilder.kt` and `CoverArtCacheManager.kt` (including `DisconnectCleaner`) in `commonMain/data/art/`.
    * Create `CoverArtInterceptor.kt` and `CoilImageLoaderFactory.android.kt` in `androidMain/ui/art/` and `CoverArtImage.kt` in `commonMain/ui/components/`.
    * Update `NavifieldApplication.kt` to configure Coil `SingletonImageLoader` and register `DisconnectCleaner` in Koin.
  * **Acceptance Criteria Covered:** `FR-1.4-03`, `BR-1.4-02`, `AC-1.4-03`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-1.4-01` through `T-1.4-04` completed with one commit per task.
- [ ] Verified `@Upsert` used across all catalog DAOs (zero `OnConflictStrategy.REPLACE`).
- [ ] Verified Coil `memoryCacheKey` and `diskCacheKey` use `cover_${coverArtId}_${sizeBucket.px}` exclusively.
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
