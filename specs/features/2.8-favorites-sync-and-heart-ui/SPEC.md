# Feature Specification: Favorites Sync & Heart UI

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.8`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.2  
**Dependencies:** `1.4`, `2.4`, `2.6`, `2.7`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Implement optimistic Navidrome Favorites sync (`/rest/star`, `/rest/unstar`) with coalesced offline retry queues, pre-sync merge protection (`PreSyncFavoritesHook`), live Heart/Favorite toggles across all player & detail surfaces, and the Home **Favorites** carousel.
* **In Scope:**
  * `FavoritesRepository` & `DefaultFavoritesRepository`:
    * Optimistic transactional Room `isStarred` + `starred_at_ms` toggle on Tracks and Albums (`Room` v6 `MIGRATION_5_6`), serializing online `/rest/star` / `/rest/unstar` dispatch through `flushPendingFavorites()` (`flushMutex`) and coalescing `PendingStarMutation` rows using race-safe timestamp compare-and-delete plus a monotonic `mutationEpoch`.
    * `observeFavoriteTracks`, `observeFavoriteAlbums`, `observeFavoriteTrackIds`, and `flushPendingFavorites` (plugged into `ReconnectSyncFlusher` from `2.7`).
  * Extending `PreSyncFavoritesHook` (`1.4`) backwards-compatibly with `applyPendingOverrides(serverStarred)` and `currentMutationEpoch()` inside `DefaultCatalogSyncRepository` and implementing `FavoritesPreSyncHook` so unflushed or mid-sync concurrent toggles never flicker back or revert during catalog sync (`BR-2.8-02`).
  * Reusable `FavoriteHeartButton` (`>= 48.dp x 48.dp`, `"Add to favorites"` / `"Remove from favorites"` `contentDescription`, `AccentPrimary` vs `TextSecondary`).
  * Wiring Heart toggles into **Mini-Player** (`2.4`), **Now Playing** (`2.4`), **Album Detail** (both Album header in `DetailActionRow` and track rows), **Artist Detail**, **Playlist Detail**, and adding the **Favorites** carousel to **Home** (`2.6`, ordered by starred recency `(starred_at_ms IS NOT NULL) DESC, starred_at_ms DESC, created_at_ms DESC, title COLLATE NOCASE ASC`, with active-track highlight and `⋮` overflow menu parity on track cards).
* **Out of Scope:**
  * Scrobbling & Room v5 migration (`2.7`), client-local playlists (`4.1`), and offline downloads (`3.2`).

## 2. User Flows & Functional Requirements

* **FR-2.8-01 (Optimistic Favorites Toggle & Offline Coalescing):** Tapping the Heart button on Mini-Player, Now Playing, Album header, or any track row immediately updates `isStarred` and `starred_at_ms` in Room (refreshing `LibraryFilter.FAVORITES` and placing newly starred items at the front of Home **Favorites** instantaneously) and, when online, flushes serially through `flushPendingFavorites()` to `/rest/star` or `/rest/unstar`, or persists the latest desired state in `PendingStarMutation` when offline/failing.
* **FR-2.8-02 (Sync Merge & Reconnect Flush):** On reconnect or before catalog sync (`FavoritesPreSyncHook`), pending star mutations flush to Navidrome; any still-unflushed mutations override server `getStarred2` flags and `DefaultCatalogSyncRepository` guards `getStarred2 -> applyStarred` with `currentMutationEpoch()` so local toggles never revert unexpectedly.
* **FR-2.8-03 (Home Favorites Carousel):** Home renders a horizontal **Favorites** carousel displaying starred albums and tracks ordered by starred recency (`starred_at_ms DESC` before legacy `NULL` timestamps sorted by `created_at_ms DESC`), with `isActive` highlight and `⋮` overflow actions on track cards (tapping an album opens Album Detail; tapping a track plays that track), hiding cleanly when the user has no favorites.

## 3. Domain Rules & Business Logic

* **BR-2.8-01 (Race-Free Coalesced & Serialized Star Queue):** Rapid offline or in-flight star/unstar toggles on the same `(itemType, itemId)` must `@Upsert` overwrite the pending row with an updated timestamp, serialize online HTTP dispatch under `flushPendingFavorites()` (`flushMutex`), and delete the pending row **only if its `updated_at_ms` still matches** the flushed mutation so rapid or overlapping taps cannot arrive out-of-order on Navidrome.
* **BR-2.8-02 (Pre-Sync Merge Override & Mutation-Epoch Guard):** `PreSyncFavoritesHook` must flush pending mutations before `getStarred2`, expose a monotonic `currentMutationEpoch()`, and apply any still-pending local mutations over the incoming `StarredIds` inside `DefaultCatalogSyncRepository`; if `currentMutationEpoch()` advances while `getStarred2` is in flight, sync must flush and re-fetch (or skip stale `applyStarred` after bounded retries) rather than reverting concurrent local toggles.
* **BR-2.8-03 (WCAG Heart Accessibility):** Every `FavoriteHeartButton` across Mini-Player, Now Playing, `DetailActionRow`, and `TrackRow` must enforce `>= 48.dp x 48.dp` touch bounds and `"Add to favorites"` / `"Remove from favorites"` `contentDescription` paired with `Icons.Filled.Favorite` / `Icons.Filled.FavoriteBorder`.

## 4. Data Contracts & Interfaces

Uses `StarItemType` and `PendingStarMutation` defined in `2.7`:

```kotlin
package com.navifield.domain.repository

import com.navifield.domain.model.Album
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface FavoritesRepository {
    fun observeFavoriteTracks(limit: Int = 20): Flow<List<Track>>
    fun observeFavoriteAlbums(limit: Int = 20): Flow<List<Album>>
    fun observeFavoriteTrackIds(): Flow<Set<String>>
    suspend fun toggleTrackFavorite(trackId: String): AppResult<Boolean>
    suspend fun toggleAlbumFavorite(albumId: String): AppResult<Boolean>
    suspend fun flushPendingFavorites(): AppResult<Int>
}
```

* **Navidrome Endpoints:** `GET <baseUrl>/rest/star?id=<trackId>|albumId=<albumId>`, `GET <baseUrl>/rest/unstar?id=<trackId>|albumId=<albumId>`.

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Offline Star + Immediate Sync (Flush Fails)** | User stars Track A offline; sync runs while `/rest/star` fails transiently before `getStarred2` succeeds. | `FavoritesPreSyncHook.applyPendingOverrides` merges Track A as starred over `getStarred2`, preventing UI flicker (`BR-2.8-02`). |
| **Rapid Double-Tap on Heart Button** | User taps Heart twice quickly offline or while a network call is in flight. | `PendingStarMutation` coalesces to the final state; compare-and-delete prevents the first response from erasing the second tap's mutation (`BR-2.8-01`). |
| **Track Deleted From Catalog Before Flush** | Server deleted track ID `t_99` before queued star mutation flushed. | Subsonic error `70` (`Data not found`) drops the unrecoverable mutation cleanly so remaining pending mutations flush normally. |

## 6. Acceptance Criteria

1. **AC-2.8-01 (Maps to FR-2.8-01, FR-2.8-02, BR-2.8-01, BR-2.8-02):** Given a track starred -> unstarred -> starred offline, when `PendingStarMutation` coalesces, `FavoritesPreSyncHook` runs during sync, and `flushPendingFavorites()` runs on reconnect, then only the final state sends to `/rest/star` or `/rest/unstar`, sync never reverts unflushed toggles, and `isStarred` stays consistent.
2. **AC-2.8-02 (Maps to FR-2.8-03, BR-2.8-03):** Given `FavoriteHeartButton` across Mini-Player, Now Playing, Album header, `TrackRow`, and Home **Favorites** carousel, when verifying accessibility and state updates, then all Heart buttons maintain `>= 48.dp x 48.dp` touch bounds, accurate `contentDescription`s, and live `isFavorite` / Favorites shelf updates.
