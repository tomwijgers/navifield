# Implementation Plan: Favorites Sync & Heart UI

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.8`  
**Dependencies:** `1.4`, `2.4`, `2.6`, `2.7`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.2)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/repository/
│   │   └── FavoritesRepository.kt
│   ├── data/
│   │   ├── local/dao/
│   │   │   └── CatalogDao.kt                 # Single-item star queries/updates & observeStarredTrackIds()
│   │   ├── sync/
│   │   │   ├── PreSyncFavoritesHook.kt       # Adds default applyPendingOverrides(StarredIds): StarredIds
│   │   │   └── DefaultCatalogSyncRepository.kt # Calls preSyncFavoritesHook.applyPendingOverrides(starred)
│   │   └── repository/
│   │       ├── DefaultFavoritesRepository.kt # Race-free compare-and-delete coalescing + OfflineQueueFlusher
│   │       └── FavoritesPreSyncHook.kt       # Replaces NoOpPreSyncFavoritesHook in Koin
│   ├── di/
│   │   └── SharedModule.kt                   # Binds FavoritesRepository (+ OfflineQueueFlusher), FavoritesPreSyncHook
│   └── ui/
│       ├── components/
│       │   └── FavoriteHeartButton.kt        # >= 48.dp, "Add to favorites" / "Remove from favorites"
│       ├── player/
│       │   ├── PlayerViewModel.kt            # Observes favoriteTrackIds for live PlayerUiState.isFavorite + toggleCurrentTrackFavorite()
│       │   ├── MiniPlayerBar.kt              # Wires FavoriteHeartButton
│       │   └── NowPlayingSheet.kt            # Wires FavoriteHeartButton
│       ├── detail/
│       │   ├── DetailSharedComponents.kt     # Adds optional isAlbumStarred + onToggleAlbumFavorite to DetailActionRow
│       │   ├── AlbumDetailScreen.kt          # Wires album header & track row favorite toggles
│       │   ├── ArtistDetailScreen.kt         # Wires track row favorite toggles
│       │   └── PlaylistDetailScreen.kt       # Wires track row favorite toggles
│       ├── home/
│       │   ├── HomeViewModel.kt              # Observes favoriteTracks & favoriteAlbums
│       │   └── HomeScreen.kt                 # Renders Favorites horizontal carousel
│       └── NavifieldRoot.kt                  # Connects Favorites actions across Player, Detail & Home
├── commonTest/kotlin/com/navifield/data/
│   ├── repository/DefaultFavoritesRepositoryTest.kt
│   └── sync/
│       ├── FavoritesPreSyncHookTest.kt
│       └── DefaultCatalogSyncRepositoryTest.kt # Tests pending star override preservation across sync
└── androidHostTest/kotlin/com/navifield/ui/
    └── FavoritesUiTest.kt                    # Heart bounds, labels, Mini-Player/NowPlaying/Detail & Home Favorites
```

---

## 2. Optimistic Coalescing, Pre-Sync Merge, & UI Wiring

* **`CatalogDao` Additions:**
  * `suspend fun isTrackStarred(trackId: String): Boolean?`
  * `suspend fun setTrackStarred(trackId: String, isStarred: Boolean)`
  * `suspend fun isAlbumStarred(albumId: String): Boolean?`
  * `suspend fun setAlbumStarred(albumId: String, isStarred: Boolean)`
  * `fun observeStarredTrackIds(): Flow<List<String>>` (mapped to `Set<String>` in `DefaultFavoritesRepository` so `PlayerViewModel` and `TrackRow` stay reactive).
* **Race-Free `DefaultFavoritesRepository` (`BR-2.8-01`):**
  * `toggleTrackFavorite(trackId)` / `toggleAlbumFavorite(albumId)`:
    * Inside `database.useWriterConnection { writer -> writer.immediateTransaction { ... } }`: reads current `isStarred`, returns `AppResult.Failure(DomainError.ServerError(0, "Item not found locally"))` if null, flips `desiredStarred = !current`, updates `tracks`/`albums` row immediately, and `@Upsert`s `PendingStarMutationEntity(itemType, itemId, desiredStarred, updatedAtMs)`.
    * Outside transaction, if `connectivityObserver.isCurrentlyOnline()`, invokes `NavidromeFeedbackApi.star` / `unstar`:
      * On `AppResult.Success`: calls `offlineSyncQueueDao.deleteMutationIfTimestampMatches(itemType, itemId, updatedAtMs)` so a newer concurrent toggle is never accidentally deleted.
      * On `AppResult.Failure`: leaves the pending mutation queued for reconnect/sync flush and returns `AppResult.Success(desiredStarred)` (since local optimistic toggle succeeded and sync is queued).
  * `flushPendingFavorites()` runs under a `Mutex`, drains all rows ordered by `updated_at_ms ASC`, uses `deleteMutationIfTimestampMatches` on `Success` (or Subsonic error `70`), and stops on first transient failure.
  * Bound into `OfflineQueueFlusher` alongside `DefaultScrobbleRepository` so `ReconnectSyncFlusher` (`2.7`) flushes both queues automatically.
* **Flicker-Free `PreSyncFavoritesHook` (`BR-2.8-02`):**
  * Convert `PreSyncFavoritesHook` in `commonMain/data/sync/PreSyncFavoritesHook.kt` from `fun interface` to a standard `interface` with:
    * `suspend fun flushBeforeSync()`
    * `suspend fun applyPendingOverrides(serverStarred: StarredIds): StarredIds = serverStarred`
  * Update `DefaultCatalogSyncRepository` (both full sync and `refreshLightweightMetadata`) to call `localStore.applyStarred(preSyncFavoritesHook.applyPendingOverrides(starred))`.
  * `FavoritesPreSyncHook` calls `favoritesRepository.flushPendingFavorites()` in `flushBeforeSync()`, and in `applyPendingOverrides(serverStarred)` merges any remaining `pending_star_mutations` (`TRACK` / `ALBUM`) onto `serverStarred.trackIds` / `serverStarred.albumIds`.
* **UI Wiring (`FR-2.8-01`, `FR-2.8-03`, `BR-2.8-03`):**
  * Create `FavoriteHeartButton(isFavorite: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier)` (`>= 48.dp x 48.dp`, `Icons.Filled.Favorite` in `AccentPrimary` `"Remove from favorites"` vs `Icons.Filled.FavoriteBorder` in `TextSecondary` `"Add to favorites"`).
  * Update `PlayerViewModel` to observe `favoritesRepository.observeFavoriteTrackIds()` (with optional default/nullable handling if needed in isolated `PlayerViewModelTest`) and expose `toggleCurrentTrackFavorite()` + `toggleTrackFavorite(trackId)` + `toggleAlbumFavorite(albumId)`.
  * Wire `FavoriteHeartButton` into `MiniPlayerBar`, `NowPlayingSheet`, `DetailActionRow` (`AlbumDetailScreen` album header), `TrackRow` on `AlbumDetailScreen` / `ArtistDetailScreen` / `PlaylistDetailScreen`, and add the **Favorites** horizontal `LazyRow` carousel (`AlbumCard` + `TrackCard`) to `HomeViewModel` & `HomeScreen`.

---

## 3. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
./gradlew :androidApp:assembleDebug
```
