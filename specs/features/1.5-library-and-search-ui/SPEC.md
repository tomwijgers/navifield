# Feature Specification: Library, Search & Base Home UI

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.5`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.1  
**Dependencies:** `1.2`, `1.4`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Deliver the offline-capable **Your Library**, **Search**, and base **Home** screens backed strictly by Room `Flow` queries, along with the global Offline Banner and Sync Progress Bar.
* **In Scope:**
  * **Your Library** screen: filter chips (`Playlists`, `Albums`, `Artists`, `Downloaded`, `Favorites`), sort toggle (`Recents`, `Alphabetical`), `Offline Only` filter switch, and **Server** origin pill on server playlists.
  * **Search** screen: full-width search pill querying Room across Tracks, Albums, Artists, and Playlists, plus horizontal genre quick-filter chips.
  * **Home** base screen: top bar with greeting, sync status / pull-to-refresh, Settings gear action, and initial **Recently Added** albums & **Server Playlists** shelves (expanded with telemetry Quick-Resume & discovery shelves in `2.4`/`2.5`).
  * Global non-intrusive **Offline Banner** and subtle **Sync Progress Bar** wired to `ConnectivityObserver` and `CatalogSyncRepository.observeSyncStatus()`.
  * `CatalogQueryRepository` exposing reactive Room-backed search, library, genre, and Home shelf queries.
* **Out of Scope:**
  * Album/Artist/Playlist detail screens (`1.6`), playback/queue actions (`2.1`–`2.3`), telemetry-driven Home shelves (`2.4`), and local/AI playlist creation (`4.1`, `5.3`).

## 2. User Flows & Functional Requirements

* **FR-1.5-01 (Offline Library Filtering & Sorting):** Users can browse **Your Library**, switch between `Playlists`, `Albums`, `Artists`, `Downloaded`, and `Favorites`, toggle sort (`Recents` vs `Alphabetical`), and toggle `Offline Only` instantaneously offline via Room queries.
* **FR-1.5-02 (Instant Local Search & Genre Chips):** Typing in the **Search** bar filters Tracks, Albums, Artists, and Playlists locally in real time without network calls, optionally narrowed by tapping a genre chip.
* **FR-1.5-03 (Base Home & Manual Sync Trigger):** **Home** renders synced **Recently Added** albums and **Server Playlists** shelves, exposes pull-to-refresh / sync trigger, and opens **Settings** (`1.3`) via the top-bar gear icon.
* **FR-1.5-04 (Non-Intrusive Offline & Sync Indicators):** When `SyncStatus` is `Syncing`, a subtle progress bar renders below the top bar; when `ConnectivityObserver` reports offline (or `SyncStatus.Offline`), the compact Offline Banner appears without blocking browsing.

## 3. Domain Rules & Business Logic

* **BR-1.5-01 (Pure Room Read Queries):** Search and Library filters must execute exclusively against local Room tables so Airplane Mode produces zero errors and `< 100ms` query latency on typical catalogs.
* **BR-1.5-02 (Debounced Search Input):** Search input queries are debounced (`150ms`) in the ViewModel before hitting Room to avoid wasted queries while typing rapidly.
* **BR-1.5-03 (Favorites, Recents & Offline-Only Semantics in Milestone 1):**
  * `LibraryFilter.FAVORITES` returns both starred albums (`Album.isStarred`) and starred tracks (`Track.isStarred`), displayed in grouped sections.
  * `LibrarySort.RECENTS` orders `Albums` by `createdAt DESC, title ASC`; `Playlists` by `changedAt DESC, name ASC`; `Artists` by most recent album `createdAt DESC, name ASC`; `Favorites` by `createdAt DESC`; `Downloaded` by `createdAt DESC` (superseded by telemetry/download timestamps in Milestones 2–3).
  * `offlineOnly = true` (and `LibraryFilter.DOWNLOADED`) filters to items backed by verified local downloads; in Milestone 1 before Milestone 3 download tables are populated, these return empty collections gracefully with `"No offline downloads yet"`.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

enum class LibraryFilter { PLAYLISTS, ALBUMS, ARTISTS, DOWNLOADED, FAVORITES }
enum class LibrarySort { RECENTS, ALPHABETICAL }

data class CatalogSearchResult(
    val tracks: List<Track>,
    val albums: List<Album>,
    val artists: List<Artist>,
    val playlists: List<ServerPlaylist>
)

sealed interface LibraryItems {
    data class Playlists(val items: List<ServerPlaylist>) : LibraryItems
    data class Albums(val items: List<Album>) : LibraryItems
    data class Artists(val items: List<Artist>) : LibraryItems
    data class Downloaded(val tracks: List<Track>) : LibraryItems
    data class Favorites(val albums: List<Album>, val tracks: List<Track>) : LibraryItems
}
```

```kotlin
package com.navifield.domain.repository

interface CatalogQueryRepository {
    fun searchCatalog(query: String, genre: String?): Flow<CatalogSearchResult>
    fun observeLibrary(filter: LibraryFilter, sort: LibrarySort, offlineOnly: Boolean): Flow<LibraryItems>
    fun observeGenres(): Flow<List<String>>
    fun observeRecentlyAddedAlbums(limit: Int = 20): Flow<List<Album>>
    fun observeServerPlaylists(limit: Int = 20): Flow<List<ServerPlaylist>>
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Empty Library Before First Sync** | User skipped or sync failed on initial load. | Shows reusable Empty State with concise explanation and a primary **Sync Now** action button. |
| **Search Query With Zero Matches** | User types an unmatched query or genre filter. | Displays clean "No results" Empty State with a one-tap **Clear Filters** action. |
| **Downloaded Filter Before Milestone 3** | User taps `Downloaded` or `Offline Only` before download features (`3.2`) are populated. | Returns empty list gracefully with helpful Empty State ("No offline downloads yet"). |

## 6. Acceptance Criteria

1. **AC-1.5-01 (Maps to FR-1.5-01, BR-1.5-01, BR-1.5-03):** Given a synced catalog in Airplane Mode, when toggling `LibraryFilter` (`Playlists`, `Albums`, `Artists`, `Downloaded`, `Favorites`), `LibrarySort`, and `Offline Only`, then Room queries update the displayed list accurately without network calls.
2. **AC-1.5-02 (Maps to FR-1.5-02, BR-1.5-02):** Given synced tracks across multiple genres, when searching by track/artist/album substring or tapping a genre chip, then matching results appear cleanly across Tracks, Albums, Artists, and Playlists.
3. **AC-1.5-03 (Maps to FR-1.5-03, FR-1.5-04):** Given `ConnectivityObserver` offline vs `SyncStatus.Syncing`, when Home/Search/Library are displayed, then the Offline Banner and Sync Progress Bar appear non-intrusively and Home renders Recently Added albums and Server Playlists.
