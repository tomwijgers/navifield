# Feature Specification: Local Listening Telemetry & Home Shelves

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.4`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Draft v1.0  
**Dependencies:** `1.4`, `1.5`, `2.1`, `2.2`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Record local Room listening telemetry (plays, completions, early skips, recency) and populate Home's Spotify-inspired **Quick-Resume 2-column compact grid** and discovery carousels.
* **In Scope:**
  * Room telemetry entity & DAO (`TrackTelemetry`: `playCount`, `completedPlayCount`, `skipCount` when skipped within the first 20 seconds, `lastPlayedAt` UTC `Instant`) plus album/playlist recency (`lastPlayedAt`).
  * Playback telemetry observer hooked into `PlaybackController` / `QueueRepository` events.
  * Full Home screen discovery layout per `DESIGN_SYSTEM.md`:
    * **Quick-Resume 2-column compact grid** (top 6 recently played albums/playlists)
    * Horizontal carousels for **Recently Added**, **Most Played**, and **Recently Played** (plus **Favorites** slot wired in `2.5` and conditional **AI Mixes** slot wired in `5.3`).
* **Out of Scope:**
  * Navidrome scrobble submissions & Favorites (`/rest/star`) sync (`2.5`), and Gemini consumption of telemetry (`5.2`).

## 2. User Flows & Functional Requirements

* **FR-2.4-01 (Local Play, Completion & Skip Telemetry):** Whenever playback of a track progresses past 5 seconds, increment `playCount` and update `lastPlayedAt` (and parent album/playlist recency); when playback completes (or crosses `>= 80%` / `>= 240s` of track duration), increment `completedPlayCount`; when the user explicitly skips next while elapsed playback is `< 20 seconds`, increment `skipCount`.
* **FR-2.4-02 (Home Quick-Resume & Discovery Shelves):** Home renders the 2-column compact grid of the top 6 most recently played albums/playlists alongside horizontal carousels for **Recently Added**, **Most Played**, and **Recently Played** directly from local Room queries.

## 3. Domain Rules & Business Logic

* **BR-2.4-01 (20-Second Skip Threshold):** Only user-initiated Next/Track-Select transitions occurring when current track playback position is `< 20_000ms` (excluding scrubbing/seeking or track-end completion) increment `skipCount`.
* **BR-2.4-02 (Single Completion Per Play Session):** A single continuous playback of a track must trigger at most one `completedPlayCount` increment, even if the user pauses and resumes or scrubs backward slightly.

## 4. Data Contracts & Interfaces

```kotlin
data class TrackTelemetry(
    val trackId: String,
    val playCount: Int,
    val completedPlayCount: Int,
    val skipCount: Int,
    val lastPlayedAt: Instant?
)

interface TelemetryRepository {
    suspend fun recordPlayStarted(trackId: String, timestamp: Instant)
    suspend fun recordTrackCompleted(trackId: String, timestamp: Instant)
    suspend fun recordEarlySkip(trackId: String, elapsedMs: Long)
    fun observeMostPlayed(limit: Int = 20): Flow<List<Track>>
    fun observeRecentlyPlayed(limit: Int = 20): Flow<List<Track>>
    fun observeQuickResume(limit: Int = 6): Flow<List<QuickResumeItem>>
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Track Skipped at 5s** | User hits Next at `5_000ms` into track. | `skipCount` increments by 1; `completedPlayCount` is not incremented. |
| **Zero History on Fresh Sync** | User has just synced for the first time and hasn't played anything. | Quick-Resume and Most Played gracefully hide or fall back to Recently Added without empty broken boxes. |
| **User Scrubs Backward Past 80% Twice** | User rewinds from 90% to 75% and finishes track. | `completedPlayCount` increments only once for that play session (`BR-2.4-02`). |

## 6. Acceptance Criteria

1. **AC-2.4-01 (Maps to FR-2.4-01, BR-2.4-01, BR-2.4-02):** Given playback telemetry unit tests in `commonTest`, when simulating a 10-second skip vs a full track completion (with rewind), then the skip increments `skipCount` only and completion increments `completedPlayCount` exactly once.
2. **AC-2.4-02 (Maps to FR-2.4-02):** Given recorded plays in Room, when Home renders offline, then Quick-Resume displays up to 6 recent items and Most Played / Recently Played carousels match telemetry ordering.
