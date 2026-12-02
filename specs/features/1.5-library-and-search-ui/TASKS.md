# Tasks: Library, Search & Base Home UI

**Feature ID:** `1.5`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-1.5-01: Implement `CatalogQueryDao` and `RoomCatalogQueryRepository` with Room query tests**
  * **Commit unit:** Single commit on branch `feat/1.5-library-and-search-ui` (chained from `1.4`).
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/data/repository/RoomCatalogQueryRepositoryTest.kt` (Robolectric + in-memory `NavifieldDatabase`) testing:
      * `observeLibrary` across all 5 `LibraryFilter` values (`PLAYLISTS`, `ALBUMS`, `ARTISTS`, `DOWNLOADED`, `FAVORITES`), both `RECENTS` and `ALPHABETICAL` sorts, and `offlineOnly = true` returning empty gracefully.
      * `searchCatalog(query, genre)` matching track titles, album titles, artist names, and playlist names, escaping SQL wildcard chars (`%`, `_`), and narrowing by genre.
      * `observeGenres()`, `observeRecentlyAddedAlbums()`, and `observeServerPlaylists()`.
  * **Implementation:**
    * Create `LibraryFilter.kt`, `CatalogSearchResult.kt`, `LibraryItems.kt`, `CatalogQueryRepository.kt` in `commonMain/domain/`.
    * Create `CatalogQueryDao.kt` (registered on `NavifieldDatabase`) and `RoomCatalogQueryRepository.kt` in `commonMain/data/`, and bind `CatalogQueryRepository` in Koin.
  * **Acceptance Criteria Covered:** `FR-1.5-01`, `FR-1.5-02`, `BR-1.5-01`, `BR-1.5-03`, `AC-1.5-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-1.5-02: Implement `HomeViewModel`, `SearchViewModel` (150ms debounce), and `LibraryViewModel`**
  * **Commit unit:** Single commit after `T-1.5-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/home/HomeViewModelTest.kt` testing `Recently Added` / `Server Playlists` state, `SyncStatus` updates, and `onSyncNow()`.
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/search/SearchViewModelTest.kt` (using `StandardTestDispatcher` + `Turbine`) verifying `150ms` query debounce, genre chip toggle, and `clearFilters()`.
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/library/LibraryViewModelTest.kt` verifying filter chip switching, sort toggling, and `offlineOnly` switch.
  * **Implementation:**
    * Create `HomeViewModel.kt`, `SearchViewModel.kt`, and `LibraryViewModel.kt` in `commonMain/ui/` and register them in Koin.
  * **Acceptance Criteria Covered:** `FR-1.5-01`, `FR-1.5-02`, `FR-1.5-03`, `BR-1.5-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-1.5-03: Build Home, Search, and Library Compose screens and wire global Offline/Sync chrome**
  * **Commit unit:** Single commit after `T-1.5-02`.
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/home/HomeScreenUiTest.kt`, `SearchScreenUiTest.kt`, and `LibraryScreenUiTest.kt` (Robolectric Compose UI) verifying:
      * Home displays Recently Added albums, Server Playlists, Settings gear (`>= 48.dp`), Sync Now action on empty library, and global `OfflineBanner` / `SyncProgressBar`.
      * Search displays genre chips, search input, results across sections, and "Clear Filters" EmptyState on zero matches.
      * Library switches filters (`Playlists`, `Albums`, `Artists`, `Downloaded`, `Favorites`), shows **Server** `OriginPill`, and renders `"No offline downloads yet"` on `Downloaded` / `Offline Only`.
  * **Implementation:**
    * Create `OriginPill.kt`, `MediaCards.kt`, `HomeScreen.kt`, `SearchScreen.kt`, and `LibraryScreen.kt` in `commonMain/ui/`.
    * Wire `HomeScreen`, `SearchScreen`, `LibraryScreen`, `ConnectivityObserver`, and `CatalogSyncRepository.observeSyncStatus()` into `NavifieldApp` + `MainActivity`.
  * **Acceptance Criteria Covered:** `FR-1.5-01`, `FR-1.5-02`, `FR-1.5-03`, `FR-1.5-04`, `AC-1.5-01`, `AC-1.5-02`, `AC-1.5-03`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-1.5-01` through `T-1.5-03` completed with one commit per task.
- [ ] Verified zero network calls in `CatalogQueryRepository` and `150ms` debounce in `SearchViewModel`.
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
