# Feature Specification: Scrobbling & Favorites Sync

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.5`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.1  
**Dependencies:** `1.4`, `2.3`, `2.4`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Sync Navidrome playback scrobbles (`/rest/scrobble`) and user Favorites (`/rest/star`, `/rest/unstar`) optimistically with Room-backed offline retry queues and Settings controls.
* **In Scope:**
  * Navidrome Scrobbling (`/rest/scrobble?id=<id>&submission=false|true&time=<epochMs>`): Settings toggle (enabled by default), submits "now playing" and completed scrobble when online, or persists `PendingScrobble` in Room (showing pending count in Settings) and flushes chronologically on reconnect.
  * Favorites (`FavoritesRepository`): optimistic Room `isStarred` toggle on Tracks and Albums + `/rest/star` or `/rest/unstar` when online, or coalesced `PendingStarMutation` offline queue flushed on reconnect and merged via `PreSyncFavoritesHook` (`1.4`) before `getStarred2` during catalog sync.
  * Wiring the **Heart/Favorite toggle** (`>= 48.dp x 48.dp`, `"Add to favorites"` / `"Remove from favorites"` `contentDescription`) across **Mini-Player**, **Now Playing**, **Album/Artist/Playlist Detail**, and **Home Favorites** carousel.
* **Out of Scope:**
  * Local telemetry tracking (`2.4`) and client-local playlists (`4.1`).

## 2. User Flows & Functional Requirements

* **FR-2.5-01 (Scrobbling with Offline Retry Queue):** When scrobbling is enabled in Settings, completed plays submit `/rest/scrobble?submission=true` with UTC timestamp; if offline or failing with a transient network error, the event persists in `PendingScrobble` (Settings displays pending count) and flushes in chronological order once online.
* **FR-2.5-02 (Favorites Sync with Offline Retry Queue):** Tapping the Heart button on Mini-Player, Now Playing, or a track/album row immediately toggles `isStarred` in Room (`Favorites` filter in Your Library and Home **Favorites** carousel update instantaneously) and sends `/rest/star` or `/rest/unstar` (or queues the latest desired state in `PendingStarMutation` if offline).
* **FR-2.5-03 (Settings Scrobbling Toggle):** Users can enable/disable Navidrome scrobbling in Settings and view/manually flush any pending offline scrobbles.

## 3. Domain Rules & Business Logic

* **BR-2.5-01 (Single Scrobble Per Play Session):** Consistent with `BR-2.4-02`, a single continuous track play session must enqueue at most one `PendingScrobble` submission.
* **BR-2.5-02 (Coalesced Offline Star Queue):** If a user stars and unstars the same item multiple times while offline, `PendingStarMutation` must overwrite the pending operation per `(itemType, itemId)` rather than piling up redundant operations, and catalog sync (`1.4` via `PreSyncFavoritesHook`) must apply/flush pending local mutations before overwriting `isStarred` from server `getStarred2`.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

import kotlinx.datetime.Instant

enum class StarItemType { TRACK, ALBUM }

data class PendingScrobble(
    val id: Long,
    val trackId: String,
    val playedAt: Instant
)

data class PendingStarMutation(
    val itemType: StarItemType,
    val itemId: String,
    val desiredStarred: Boolean,
    val updatedAt: Instant
)
```

```kotlin
package com.navifield.domain.repository

interface ScrobbleRepository {
    fun observePendingScrobbleCount(): Flow<Int>
    fun observeScrobblingEnabled(): Flow<Boolean>
    suspend fun setScrobblingEnabled(enabled: Boolean)
    suspend fun submitNowPlaying(trackId: String)
    suspend fun submitCompletedScrobble(trackId: String, timestamp: Instant)
    suspend fun flushPendingScrobbles(): AppResult<Int>
}

interface FavoritesRepository {
    fun observeFavoriteTracks(limit: Int = 20): Flow<List<Track>>
    fun observeFavoriteAlbums(limit: Int = 20): Flow<List<Album>>
    suspend fun toggleTrackFavorite(trackId: String): AppResult<Boolean>
    suspend fun toggleAlbumFavorite(albumId: String): AppResult<Boolean>
    suspend fun flushPendingFavorites(): AppResult<Int>
}
```

* **Navidrome Endpoints:** `GET <baseUrl>/rest/scrobble`, `GET <baseUrl>/rest/star`, `GET <baseUrl>/rest/unstar`.

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Offline Star + Immediate Sync** | User stars Track A offline, then reconnects and triggers catalog sync. | `PreSyncFavoritesHook` flushes pending `STAR` mutation (or merges over server `getStarred2` state if flush fails) so Track A does not flicker back to unstarred. |
| **Scrobbling Disabled in Settings** | User turns off Navidrome scrobbling toggle. | Local telemetry (`2.4`) continues recording normally, while `/rest/scrobble` calls and `PendingScrobble` queueing are skipped. |
| **Rapid Double-Tap on Heart Button** | User taps Heart twice quickly offline. | `PendingStarMutation` coalesces to the final state without duplicate API calls on reconnect. |

## 6. Acceptance Criteria

1. **AC-2.5-01 (Maps to FR-2.5-01, FR-2.5-03, BR-2.5-01):** Given scrobbling enabled while offline, when a track completes, then a single `PendingScrobble` row is persisted in Room and flushed chronologically via `/rest/scrobble` upon calling `flushPendingScrobbles()`.
2. **AC-2.5-02 (Maps to FR-2.5-02, BR-2.5-02):** Given a track starred and unstarred offline, when `PendingStarMutation` coalesces and flushes on reconnect, then only the final state is sent to `/rest/star` or `/rest/unstar` and Home/Library Favorites stay consistent.
