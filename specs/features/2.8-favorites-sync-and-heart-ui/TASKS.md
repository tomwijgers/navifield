# Tasks: Favorites Sync & Heart UI

**Feature ID:** `2.8`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.2)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-2.8-01: Implement `FavoritesRepository`, `CatalogDao` star helpers, and `DefaultFavoritesRepository`**
  * **Commit unit:** Single commit on branch `feat/2.8-favorites-sync-and-heart-ui` (chained from `2.7`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/repository/DefaultFavoritesRepositoryTest.kt` verifying:
      * Optimistic `isStarred` Room toggle updates immediately for both tracks and albums while offline.
      * Rapid toggle star -> unstar -> star offline coalesces to a single `PendingStarMutation` (`BR-2.8-01`).
      * Compare-and-delete preserves a newer mutation written while an earlier network call was in flight (`BR-2.8-01`).
      * `flushPendingFavorites()` sends `/rest/star` or `/rest/unstar`, drops Subsonic code `70` poison rows, and stops cleanly on transient errors.
  * **Implementation:**
    * Create `FavoritesRepository.kt` in `commonMain/domain/repository/`.
    * Add single-item star queries/updates and `observeStarredTrackIds()` to `CatalogDao.kt`.
    * Create `DefaultFavoritesRepository.kt` and bind as `FavoritesRepository` + `OfflineQueueFlusher` in `SharedModule.kt`.
  * **Acceptance Criteria Covered:** `FR-2.8-01`, `BR-2.8-01`, `AC-2.8-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-2.8-02: Extend `PreSyncFavoritesHook` + `DefaultCatalogSyncRepository` and implement `FavoritesPreSyncHook`**
  * **Commit unit:** Single commit after `T-2.8-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/sync/FavoritesPreSyncHookTest.kt` verifying `flushBeforeSync()` flushes pending mutations and `applyPendingOverrides()` preserves still-unflushed star/unstar toggles over incoming `getStarred2` `StarredIds` (`BR-2.8-02`).
    * Update `DefaultCatalogSyncRepositoryTest.kt` to verify pending local overrides are preserved after both full sync and lightweight incremental sync.
  * **Implementation:**
    * Update `PreSyncFavoritesHook.kt` and `DefaultCatalogSyncRepository.kt`.
    * Create `FavoritesPreSyncHook.kt` and replace `NoOpPreSyncFavoritesHook` in `SharedModule.kt`.
  * **Acceptance Criteria Covered:** `FR-2.8-02`, `BR-2.8-02`, `AC-2.8-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-2.8-03: Create `FavoriteHeartButton` and wire Heart toggles + Home Favorites carousel across all surfaces**
  * **Commit unit:** Single commit after `T-2.8-02`.
  * **Tests First:**
    * Update `PlayerViewModelTest.kt`, `HomeViewModelTest.kt`, and `KoinGraphTest.kt` to verify live `isFavorite`, `toggleCurrentTrackFavorite()`, and Home `favoriteAlbums` / `favoriteTracks` emissions.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/FavoritesUiTest.kt` verifying:
      * `FavoriteHeartButton` maintains `>= 48.dp x 48.dp` touch bounds and `"Add to favorites"` / `"Remove from favorites"` `contentDescription` on Mini-Player, Now Playing, Album header, and `TrackRow` (`BR-2.8-03`).
      * Home **Favorites** carousel renders starred albums and tracks and hides cleanly when empty (`FR-2.8-03`).
  * **Implementation:**
    * Create `FavoriteHeartButton.kt` in `commonMain/ui/components/`.
    * Update `PlayerViewModel.kt`, `MiniPlayerBar.kt`, `NowPlayingSheet.kt`, `DetailSharedComponents.kt` (`DetailActionRow` album heart), `AlbumDetailScreen.kt`, `ArtistDetailScreen.kt`, `PlaylistDetailScreen.kt`, `HomeViewModel.kt`, `HomeScreen.kt`, and `NavifieldRoot.kt` / `NavifieldNavHost.kt`.
  * **Acceptance Criteria Covered:** `FR-2.8-01`, `FR-2.8-03`, `BR-2.8-03`, `AC-2.8-02`.
  * **Verification Gate:**
    ```bash
    ./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
    ./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
    ./gradlew :androidApp:assembleDebug
    ```

---

## Feature Completion Checklist
- [ ] All tasks `T-2.8-01` through `T-2.8-03` completed with one commit per task.
- [ ] Confirmed `PendingStarMutation` coalesces cleanly, `PreSyncFavoritesHook` prevents sync flicker, and all Heart buttons meet `>= 48.dp` WCAG bounds.
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest`, `./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest`, `./gradlew :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
