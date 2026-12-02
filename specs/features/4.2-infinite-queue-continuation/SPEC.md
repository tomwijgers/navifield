# Feature Specification: Infinite Queue Continuation (Deterministic & Similar Songs)

**Project:** Navifield  
**Milestone:** 4 — Client-Local Playlists & Infinite Queue Continuation  
**Feature ID:** `4.2`  
**Est. PR Size:** M  
**Priority:** P2  
**Status:** Ready v1.1  
**Dependencies:** `2.2`, `2.3`, `2.4`, `3.4`, `4.1`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Automatically append compatible continuation tracks behind the scenes when a playback queue nears its end without mutating Navidrome server playlists, using deterministic local similarity and `/rest/getSimilarSongs2`.
* **In Scope:**
  * Per-queue **Infinite Play** toggle in the Queue Bottom Sheet (enabled by default when starting playback from playlists, albums, or mixes; pauses automatically when `RepeatMode != OFF`).
  * `InfiniteQueueCoordinator` observing `PlaybackQueueState`: when remaining unplayed tracks (`queue.lastIndex - currentIndex`) drop to **`<= 3`**, automatically selects/fetches a batch of **10 candidate tracks** and appends them via `QueueRepository.appendTracks(..., QueueItemSource.AUTO_INFINITE)`.
  * Pluggable `InfiniteTrackProvider` interface + `DeterministicInfiniteProvider` implementation (bound in Koin here, extended/wrapped by `GeminiInfiniteProvider` in `5.2`):
    * Anchored on the last 5 tracks in the queue, excluding all `trackId`s currently in the queue or recently played in the session.
    * When online: blends `NavidromeSimilarSongsApi` (`/rest/getSimilarSongs2`) recommendations with local catalog matching (genre, artist, high `completedPlayCount`, low `skipCount`).
    * When offline: skips network calls immediately and selects compatible tracks from locally verified (`PERMANENT` / `LOOKAHEAD`) tracks first, falling back to local catalog metadata if needed.
  * Queue Bottom Sheet **Auto-Queued** section (`AccentSecondary` badge + `"Auto-queued track"` `contentDescription`).
  * Seamless handoff to `LookaheadCacheCoordinator` (`3.4`) so newly appended tracks enter the 5-track lookahead window automatically.
* **Out of Scope:**
  * Gemini AI continuation provider (`5.2`, which plugs into `InfiniteTrackProvider` defined here).

## 2. User Flows & Functional Requirements

* **FR-4.2-01 (Automatic Infinite Queue Trigger):** When Infinite Play is enabled and `RepeatMode == OFF`, whenever `remainingTracks <= 3`, the engine requests 10 continuation tracks in the background and appends them seamlessly without interrupting current audio or Media3 playback.
* **FR-4.2-02 (Deterministic Local & Similar-Songs Selection):** `DeterministicInfiniteProvider` selects up to 10 compatible, non-duplicate tracks anchored on the last 5 queue tracks using `/rest/getSimilarSongs2` (when online) and local genre/artist/telemetry scoring.
* **FR-4.2-03 (Offline Infinite Continuation):** When offline and `remainingTracks <= 3`, the engine bypasses network calls immediately and selects up to 10 compatible tracks from locally available (`PERMANENT` or `LOOKAHEAD`) tracks first so music continues uninterrupted.
* **FR-4.2-04 (Auto-Queued UI & Lookahead Handoff):** Appended tracks render under the **Auto-Queued** section in the Queue sheet (`AccentSecondary` badge) and immediately trigger `LookaheadCacheCoordinator` (`3.4`).

## 3. Domain Rules & Business Logic

* **BR-4.2-01 (In-Flight Trigger Debounce & Deduplication):** While an infinite continuation batch is already being fetched for the current queue tail, duplicate triggers (`<= 3` remaining) must be ignored; returned tracks must exclude all `trackId`s currently in the queue.
* **BR-4.2-02 (Repeat Precedence):** When `RepeatMode` is `ALL` or `ONE`, Infinite Play auto-extension must pause (does not append endless tracks while repeating).
* **BR-4.2-03 (Client-Side Isolation):** Infinite continuation operates strictly inside the active local queue (`2.2`) and never writes back to Navidrome server playlists.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.queue

interface NavidromeSimilarSongsApi {
    suspend fun getSimilarSongIds(seedTrackId: String, count: Int = 20): AppResult<List<String>>
}

interface InfiniteTrackProvider {
    suspend fun nextTracks(
        seedTracks: List<Track>,
        excludedTrackIds: Set<String>,
        count: Int = 10,
        isOnline: Boolean
    ): AppResult<List<Track>>
}

interface InfiniteQueueCoordinator {
    fun startObserving()
    fun observeInfinitePlayEnabled(): Flow<Boolean>
    suspend fun setInfinitePlayEnabled(enabled: Boolean)
}
```

* **Navidrome Endpoint (Optional Online Enrichment):** `GET <baseUrl>/rest/getSimilarSongs2?id=<seedTrackId>&count=20`

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Catalog Has Fewer Than 10 Unqueued Tracks** | User's total library has only 12 tracks and 8 are already queued. | Appends the remaining available compatible tracks without crashing or duplicating queued tracks. |
| **Offline With Only 2 Downloaded Tracks Remaining** | Offline mode with Infinite Play enabled and small downloaded set. | Prefers verified downloaded tracks not recently played; if zero unplayed offline tracks exist, finishes current queue cleanly without stalling on uncached tracks. |
| **User Toggles Infinite Play Off** | User disables Infinite Play in Queue sheet. | Stops future auto-extensions immediately; already-appended `AUTO_INFINITE` tracks remain manageable or swipeable individually. |

## 6. Acceptance Criteria

1. **AC-4.2-01 (Maps to FR-4.2-01, FR-4.2-04, BR-4.2-01, BR-4.2-02, BR-4.2-03):** Given a 6-track queue with Infinite Play enabled and `RepeatMode.OFF`, when playback reaches index 2 (`3` remaining), then up to 10 deduplicated `AUTO_INFINITE` tracks append once in the background and enter `LookaheadCacheCoordinator`'s window.
2. **AC-4.2-02 (Maps to FR-4.2-02, FR-4.2-03):** Given Airplane Mode with downloaded tracks in Room, when Infinite Play triggers, then zero network requests are attempted and compatible locally available tracks are appended cleanly.
