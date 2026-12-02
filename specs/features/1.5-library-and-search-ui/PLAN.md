# Implementation Plan: Library, Search & Base Home UI

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.5`  
**Dependencies:** `1.2`, `1.4`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   ├── LibraryFilter.kt              # LibraryFilter, LibrarySort
│   │   │   ├── CatalogSearchResult.kt
│   │   │   └── LibraryItems.kt
│   │   └── repository/
│   │       └── CatalogQueryRepository.kt
│   ├── data/
│   │   ├── local/dao/
│   │   │   └── CatalogQueryDao.kt            # Pure Room Flow read queries (search, library, genres, shelves)
│   │   └── repository/
│   │       └── RoomCatalogQueryRepository.kt
│   └── ui/
│       ├── components/
│       │   ├── OriginPill.kt                 # Server / Local / AI origin badge
│       │   └── MediaCards.kt                 # Shared AlbumCard, PlaylistCard, ArtistRow, TrackSearchRow
│       ├── home/
│       │   ├── HomeViewModel.kt
│       │   └── HomeScreen.kt
│       ├── search/
│       │   ├── SearchViewModel.kt            # 150ms debounced query + genre chip state
│       │   └── SearchScreen.kt
│       └── library/
│           ├── LibraryViewModel.kt
│           └── LibraryScreen.kt
├── commonTest/kotlin/com/navifield/ui/
│   ├── home/HomeViewModelTest.kt
│   ├── search/SearchViewModelTest.kt
│   └── library/LibraryViewModelTest.kt
└── androidHostTest/kotlin/com/navifield/
    ├── data/repository/RoomCatalogQueryRepositoryTest.kt  # Robolectric + in-memory Room
    └── ui/
        ├── home/HomeScreenUiTest.kt
        ├── search/SearchScreenUiTest.kt
        └── library/LibraryScreenUiTest.kt
```

---

## 2. Room Query Design (`CatalogQueryDao` & `RoomCatalogQueryRepository`)

* **Pure Room Reads (`BR-1.5-01`):**
  * Zero network calls inside `CatalogQueryRepository`; every method returns a reactive Room `Flow` mapped via `CatalogEntityMappers`.
* **Search Query (`searchCatalog(query, genre)`):**
  * Escapes SQL `LIKE` wildcards (`%`, `_`) and wraps `'%escaped%'` with `ESCAPE '\\'`.
  * When `genre != null`, restricts `tracks` (`genre = :genre`), `albums` (`genre = :genre` or containing track with `genre`), and filters `artists`/`playlists` accordingly (or filters by query when `query.isNotBlank()`).
  * Returns empty sections cleanly when both `query.isBlank()` and `genre == null` (UI shows genre discovery chips and recent search prompt).
* **Library Query (`observeLibrary(filter, sort, offlineOnly)`):**
  * `offlineOnly == true` or `LibraryFilter.DOWNLOADED`: returns empty `LibraryItems` in Milestone 1 (since `3.1`/`3.2` verified download tables do not exist yet), displaying `"No offline downloads yet"` EmptyState.
  * `LibraryFilter.PLAYLISTS`: orders by `changedAt DESC, name ASC` (`RECENTS`) or `name COLLATE NOCASE ASC` (`ALPHABETICAL`).
  * `LibraryFilter.ALBUMS`: orders by `createdAt DESC, title ASC` (`RECENTS`) or `title COLLATE NOCASE ASC` (`ALPHABETICAL`).
  * `LibraryFilter.ARTISTS`: orders by `MAX(albums.created_at_ms) DESC, artists.name COLLATE NOCASE ASC` (`RECENTS`) or `artists.name COLLATE NOCASE ASC` (`ALPHABETICAL`).
  * `LibraryFilter.FAVORITES`: combines starred `albums` (`is_starred = 1`) and starred `tracks` (`is_starred = 1`) into `LibraryItems.Favorites(albums, tracks)`.
* **Home Queries:**
  * `observeRecentlyAddedAlbums(limit = 20)`: `ORDER BY created_at_ms DESC, title COLLATE NOCASE ASC LIMIT :limit`.
  * `observeServerPlaylists(limit = 20)`: `ORDER BY changed_at_ms DESC, name COLLATE NOCASE ASC LIMIT :limit`.

---

## 3. ViewModel & Global Chrome Integration

* **Search Debounce (`BR-1.5-02`):**
  * `SearchViewModel` uses `queryFlow.debounce(150.milliseconds)` combined with `selectedGenreFlow` via `flatMapLatest`, keeping immediate `TextField` state synchronous while avoiding redundant Room queries.
* **Global Offline Banner & Sync Progress Bar:**
  * Root `NavifieldApp` (or `AppShellViewModel`) observes `ConnectivityObserver.observeIsOnline()` and `CatalogSyncRepository.observeSyncStatus()`, feeding `isOffline`, `isSyncing`, and `syncProgress` (`completedAlbums / totalAlbums`) to `OfflineBanner` and `SyncProgressBar` across Home, Search, Library, and Detail screens.
* **Home Screen:**
  * Top bar with time-of-day greeting, **"Sync Now"** / refresh button (plus pull-to-refresh), and **Settings** gear button (`>= 48.dp x 48.dp`).
  * Horizontal **Recently Added** albums carousel and **Server Playlists** carousel using `CoverArtImage` (`CoverArtSizeBucket.CARD`), or `EmptyState("Your library is empty", "Sync Now")` when empty.
* **Your Library Screen:**
  * Horizontal filter chips (`Playlists`, `Albums`, `Artists`, `Downloaded`, `Favorites`), sort toggle (`Recents` / `Alphabetical`), `Offline Only` switch, and **Server** `OriginPill` on playlist rows. All interactive chips/switches meet `>= 48.dp` touch target height.

---

## 4. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug
```
