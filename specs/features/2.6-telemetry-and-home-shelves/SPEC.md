# Feature Specification: Local Listening Telemetry & Home Shelves

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.6`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.2  
**Dependencies:** `1.4`, `1.5`, `2.2`, `2.3`, `2.4`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Record local Room listening telemetry (plays, completions, early skips, container recency) and populate Home's Spotify-inspired **Quick-Resume 2-column compact grid** and **Most Played** / **Recently Played** discovery carousels.
* **In Scope:**
  * Room v4 telemetry entities & DAO (`MIGRATION_3_4`, exported `4.json`):
    * `TrackTelemetry` (`playCount`, `completedPlayCount`, `skipCount` when skipped within the first 20 seconds, `lastPlayedAt` UTC `Instant`)
    * `ContainerRecency` (`lastPlayedAt` for `ALBUM`, `SERVER_PLAYLIST`, and `LOCAL_PLAYLIST`)
    * Persisting `container_id` and `container_type` on `persisted_queue_state` so cold-start queue restoration preserves Quick-Resume container attribution
  * Pure-Kotlin `TelemetrySessionTracker` (tracking cumulative active playing elapsed time for 5s play / 80% or 240s completion thresholds) and `PlaybackTelemetryObserver` hooked into `PlaybackController` (`events` & `state`) plus container-start context from `PlayerViewModel` (`2.4`) and an extensible `PlaybackTelemetryHook` boundary for `2.7`.
  * Full Home screen discovery layout per `DESIGN_SYSTEM.md`:
    * **Quick-Resume 2-column compact grid** (top 6 recently played albums/playlists, rendered safely inside `HomeScreen`'s scrollable layout without nested scrolling grid crashes)
    * Horizontal carousels for **Recently Added**, **Most Played**, **Recently Played**, and **Server Playlists** (plus optional slots for **Favorites** wired in `2.8` and conditional **AI Mixes** wired in `5.3`).
  * Upgrading `LibrarySort.RECENTS` (`1.5` `CatalogQueryDao`) to prioritize played items (`(cr.last_played_at_ms IS NOT NULL) DESC`) ahead of unplayed catalog entries by `COALESCE(lastPlayedAt, createdAt/changedAt) DESC`.
* **Out of Scope:**
  * Navidrome scrobble submissions (`2.7`), Favorites (`/rest/star`) sync (`2.8`), and Gemini consumption of telemetry (`5.2`).

## 2. User Flows & Functional Requirements

* **FR-2.6-01 (Local Play, Completion & Skip Telemetry):** Whenever playback of a track progresses past 5 seconds, increment `playCount` and update `lastPlayedAt` (and active container recency — album or playlist); when playback completes (or crosses `>= 80%` / `>= 240s` of track duration), increment `completedPlayCount` once per session; when the user explicitly skips next while elapsed playback is `< 20 seconds`, increment `skipCount`.
* **FR-2.6-02 (Home Quick-Resume & Discovery Shelves):** Home renders the 2-column compact grid of the top 6 most recently played albums/playlists alongside horizontal carousels for **Recently Added**, **Most Played**, **Recently Played**, and **Server Playlists** directly from local Room queries; tapping a Quick-Resume tile opens its Album/Playlist Detail screen, and tapping a track card in Most/Recently Played starts playback.

## 3. Domain Rules & Business Logic

* **BR-2.6-01 (20-Second Skip Threshold):** Only user-initiated Next/Track-Select transitions occurring when current track playback position is `< 20_000ms` (excluding scrubbing/seeking or track-end completion) increment `skipCount`. Note: skipping at `10_000ms` (after passing the `5_000ms` play threshold) increments both `playCount` and `skipCount`; skipping at `3_000ms` increments `skipCount` only.
* **BR-2.6-02 (Single Completion Per Play Session):** A single continuous playback of a track must trigger at most one `completedPlayCount` increment (and at most one `playCount` increment), even if the user pauses and resumes or scrubs backward slightly.
* **BR-2.6-03 (App-Scoped Observation & Disconnect Reset):** `PlaybackTelemetryObserver` starts once at application startup in `APP_BACKGROUND_SCOPE_QUALIFIER`, implements `DisconnectCleaner` (`PRIORITY_CANCEL_WORK`) to reset in-memory session/container state on Disconnect, and clears Room telemetry tables via `TelemetryDao.clearAll()`.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

import kotlinx.datetime.Instant

enum class QuickResumeType { ALBUM, SERVER_PLAYLIST, LOCAL_PLAYLIST }

data class PlaybackContainerContext(
    val id: String,
    val type: QuickResumeType
)

data class QuickResumeItem(
    val id: String,
    val type: QuickResumeType,
    val title: String,
    val coverArtId: String?,
    val lastPlayedAt: Instant
)

data class TrackTelemetry(
    val trackId: String,
    val playCount: Int,
    val completedPlayCount: Int,
    val skipCount: Int,
    val lastPlayedAt: Instant?
)
```

```kotlin
package com.navifield.domain.repository

import com.navifield.domain.model.QuickResumeItem
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.Track
import com.navifield.domain.model.TrackTelemetry
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

interface TelemetryRepository {
    suspend fun recordPlayStarted(trackId: String, timestamp: Instant)
    suspend fun recordTrackCompleted(trackId: String, timestamp: Instant)
    suspend fun recordEarlySkip(trackId: String, elapsedMs: Long)
    suspend fun recordContainerPlayed(containerId: String, type: QuickResumeType, timestamp: Instant)
    suspend fun getAllTelemetry(): List<TrackTelemetry>
    fun observeMostPlayed(limit: Int = 20): Flow<List<Track>>
    fun observeRecentlyPlayed(limit: Int = 20): Flow<List<Track>>
    fun observeQuickResume(limit: Int = 6): Flow<List<QuickResumeItem>>
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Track Skipped at 3s vs 10s** | User hits Next at `3_000ms` vs `10_000ms`. | At `3s`: `skipCount` increments by 1 (`playCount` unchanged). At `10s`: `playCount` (already recorded at `5s`) and `skipCount` increment by 1; `completedPlayCount` stays unchanged in both cases. |
| **Zero History on Fresh Sync** | User has just synced for the first time and hasn't played anything. | Quick-Resume and Most Played / Recently Played hide cleanly without empty broken boxes while Recently Added & Server Playlists remain visible. |
| **User Scrubs Backward Past 80% Twice** | User rewinds from 90% to 75% and finishes track. | `completedPlayCount` increments only once for that play session (`BR-2.6-02`). |
| **Deleted Container in Quick-Resume** | Server sync removed a previously played album or playlist. | `observeQuickResume` joins `container_recency` against `albums` / `server_playlists` so deleted containers never surface. |

## 6. Acceptance Criteria

1. **AC-2.6-01 (Maps to FR-2.6-01, BR-2.6-01, BR-2.6-02):** Given `TelemetrySessionTracker` unit tests in `commonTest`, when simulating a 3s skip, a 10s skip, and a full track completion (with rewind), then plays/skips follow the 5s/20s thresholds and completion increments `completedPlayCount` exactly once.
2. **AC-2.6-02 (Maps to FR-2.6-02, BR-2.6-03):** Given recorded plays in Room, when Home renders offline or Library sorts by `RECENTS`, then Quick-Resume displays up to 6 recent items in a 2-column grid, Most Played / Recently Played carousels match telemetry ordering, and `DisconnectCleaner` clears all telemetry cleanly.
