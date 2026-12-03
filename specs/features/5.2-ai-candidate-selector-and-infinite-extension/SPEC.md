# Feature Specification: AI Candidate Pre-Filtering & Infinite Extension

**Project:** Navifield  
**Milestone:** 5 — Gemini BYOK AI Curation (Lowest Priority)  
**Feature ID:** `5.2`  
**Est. PR Size:** M  
**Priority:** P3 (Lowest Priority)  
**Status:** Ready v1.1  
**Dependencies:** `2.6`, `4.1`, `4.2`, `5.1`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Implement single-shot deterministic local candidate pre-filtering for large libraries (> 1,000 tracks), AI-powered Infinite Queue continuation with silent deterministic fallback, and manual **"Extend Playlist"** on local playlists.
* **In Scope:**
  * **Single-Shot Deterministic Candidate Pre-Filtering** (`CatalogCandidateSelector`) for large libraries (> 1,000 tracks):
    * Scores and selects a bounded candidate pool (up to 300 `TrackCandidateSummary` records) plus `ListeningTasteSummary` from Room using prompt keyword/genre/era matching, top played artists/genres (`completedPlayCount`), and down-weighting heavily skipped tracks (`skipCount`), before sending a single `generateContent` request (`5.1`).
  * **AI-Powered Infinite Queue Continuation:** `GeminiInfiniteProvider` implementing `InfiniteTrackProvider` (`4.2`) when BYOK is configured and online, anchored on the last 5 queue tracks, falling back silently to `DeterministicInfiniteProvider` (`4.2`) if offline, unconfigured, or failing (`401`/`403`/`429`).
  * **Manual "Extend Playlist":** Button on any `LOCAL` or `LOCAL_AI` playlist Detail view requesting 10 new compatible tracks anchored on the playlist's last 5 tracks (excluding tracks already in the playlist) and appending them via `LocalPlaylistRepository.addTracks(...)`.
* **Out of Scope:**
  * Multi-turn tool calling against Room (explicitly excluded in favor of single-shot deterministic pre-filtering), AI Playlist Generator modal UI & Home "AI Mixes" shelf (`5.3`), and syncing AI playlists back to Navidrome.

## 2. User Flows & Functional Requirements

* **FR-5.2-01 (Single-Shot Large-Library Candidate Pre-Filtering):** Before calling Gemini, `CatalogCandidateSelector` builds a bounded candidate list (`<= 300` compact `TrackCandidateSummary` records) and a `ListeningTasteSummary` deterministically from Room so even 10,000+ track libraries fit within single-prompt token budgets.
* **FR-5.2-02 (Manual "Extend Playlist"):** On any local playlist detail screen (when BYOK is configured and online), tapping **"Extend Playlist"** passes the playlist's last 5 tracks + candidate pool to Gemini, validates/deduplicates up to 10 returned tracks against existing playlist items, appends them via `LocalPlaylistRepository.addTracks(...)`, and returns them.
* **FR-5.2-03 (Seamless Infinite Queue Integration):** When Infinite Play triggers (`4.2`) with a valid BYOK key and internet connection, `GeminiInfiniteProvider` supplies 10 continuation tracks anchored on the last 5 queue tracks; on any error, rate limit, or offline state, it falls back silently to `DeterministicInfiniteProvider` without interrupting playback.

## 3. Domain Rules & Business Logic

* **BR-5.2-01 (Candidate Pool Token Bound, Skip Penalty & Determinism):** `CatalogCandidateSelector` must cap candidate count (`<= 300` tracks), penalize/exclude tracks with high skip-to-play ratios unless explicitly matched by prompt artist/title, break ties deterministically (`score DESC, completedPlays DESC, id ASC`), and remain 100% deterministic in unit tests (`commonTest`) for a fixed Room snapshot and prompt.
* **BR-5.2-02 (Strict Local-Only Persistence):** Playlists extended via **"Extend Playlist"** live exclusively in Room (`4.1`) and never write to Navidrome.

## 4. Data Contracts & Interfaces

Uses `TrackCandidateSummary` and `ListeningTasteSummary` defined in `5.1`:

```kotlin
package com.navifield.domain.ai

interface CatalogCandidateSelector {
    suspend fun selectForPrompt(
        prompt: String,
        maxCandidates: Int = 300
    ): Pair<List<TrackCandidateSummary>, ListeningTasteSummary>

    suspend fun selectForExtension(
        seedTracks: List<Track>,
        excludedIds: Set<String>,
        maxCandidates: Int = 300
    ): List<TrackCandidateSummary>
}

interface PlaylistExtensionUseCase {
    suspend fun extendLocalPlaylist(playlistId: String, count: Int = 10): AppResult<List<Track>>
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **10,000+ Track Library Extension** | Catalog vastly exceeds prompt token limit. | `CatalogCandidateSelector` ranks tracks matching seed genres/artists + telemetry and caps at 300 candidates in `< 200ms` local query time. |
| **Infinite Queue Fails on `429` Quota Error** | Rate limit hit during background infinite extension. | `GeminiInfiniteProvider` catches `AiUnavailable` silently and invokes `DeterministicInfiniteProvider` (`4.2`) with zero playback pause or intrusive modal. |
| **Manual "Extend Playlist" While Offline or Invalid Key** | User taps Extend Playlist when offline or key returns `401`. | Shows non-blocking banner (`"Gemini unavailable — check API key or quota"`) without modifying the playlist. |

## 6. Acceptance Criteria

1. **AC-5.2-01 (Maps to FR-5.2-01, BR-5.2-01):** Given a `commonTest` catalog of 1,500+ tracks with varied genres, years, plays, and skips, when `CatalogCandidateSelector.selectForPrompt()` runs, then it returns `<= 300` deterministic candidates prioritizing prompt relevance and completed plays while down-ranking heavily skipped tracks.
2. **AC-5.2-02 (Maps to FR-5.2-02, FR-5.2-03, BR-5.2-02):** Given "Extend Playlist" or background Infinite Queue extension, when Gemini succeeds, up to 10 non-duplicate valid tracks append; when Gemini returns `401`/`429` or is offline, Infinite Queue falls back silently to `DeterministicInfiniteProvider`.
