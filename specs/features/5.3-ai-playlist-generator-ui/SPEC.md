# Feature Specification: AI Playlist Generator UI & Home AI Mixes

**Project:** Navifield  
**Milestone:** 5 — Gemini BYOK AI Curation (Lowest Priority)  
**Feature ID:** `5.3`  
**Est. PR Size:** M  
**Priority:** P3 (Lowest Priority)  
**Status:** Ready v1.1  
**Dependencies:** `1.2`, `1.5`, `4.1`, `5.1`, `5.2`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Deliver the natural-language **AI Playlist Prompt Sheet** UI, target duration/track-count shaping, and the conditional **Home "AI Mixes"** shelf grounded in the user's indexed Navidrome catalog.
* **In Scope:**
  * `AiPlaylistGeneratorUseCase`: orchestrates `ConnectivityObserver` (`1.4`), `CatalogCandidateSelector` (`5.2`), `GeminiPlaylistClient` (`5.1`), `GeminiResponseValidator` (`5.1`), and `PlaylistDurationShaper`.
  * **AI Playlist Prompt Sheet** (accessible from Your Library `+` menu and Home AI Mixes CTA when BYOK is configured):
    * Natural-language prompt input (e.g., *"90s ambient electronic for late-night focus, 60 minutes"*), optional target duration or track-count chips, loading indicator, preview of validated tracks, **"Save Local Playlist"** (`LocalPlaylistRepository.createPlaylist(..., origin = PlaylistOrigin.LOCAL_AI)`), and **"Play Now"** (`QueueRepository.setQueue(preview.tracks, 0)`).
    * Non-blocking error banner (`DomainError.toUserMessage()`) on failure (`401`/`403`/`429`/offline) preserving the user's prompt text.
  * **Home "AI Mixes" Shelf:** Horizontal carousel on Home displaying saved `LOCAL_AI` playlists + "Create AI Mix" card (visible only when `LOCAL_AI` playlists exist or Gemini BYOK is configured).
* **Out of Scope:**
  * BYOK API key storage (`5.1`), large-library candidate selection & Infinite Queue extension (`5.2`), and syncing AI playlists back to Navidrome.

## 2. User Flows & Functional Requirements

* **FR-5.3-01 (Natural-Language Playlist Creation UI):** When a valid BYOK key is configured and online, users can submit a mood/activity/era prompt with optional target duration or track-count chips to generate a titled `LOCAL_AI` playlist preview containing only verified catalog tracks, then play immediately or save it locally (`4.1`).
* **FR-5.3-02 (Target Duration & Count Shaping):** When the user selects a target duration or target track count, `PlaylistDurationShaper` trims or bounds returned tracks cleanly to match the chosen target.
* **FR-5.3-03 (Non-Blocking Error Preservation):** If generation fails (`401`, `403`, `429`, or offline), the sheet renders a non-blocking banner without clearing the prompt input so the user can edit or retry.
* **FR-5.3-04 (Home AI Mixes Visibility):** Home displays the **AI Mixes** shelf only when at least one `LOCAL_AI` playlist exists or a Gemini BYOK key is configured, keeping the UI clean for users who skip Milestone 5 features.

## 3. Domain Rules & Business Logic

* **BR-5.3-01 (Target Duration Trim):** When the user specifies a target duration (e.g., 60 minutes) and Gemini returns more tracks than fit, `PlaylistDurationShaper` trims to the closest cumulative duration without exceeding `targetMinutes + 10 min` whenever at least 5 tracks are present (or keeps at least 5 tracks if fewer than 5 fit within `targetMinutes + 10 min` and Gemini returned >= 5).
* **BR-5.3-02 (Strict Local-Only Persistence):** Playlists saved from AI generation (`PlaylistOrigin.LOCAL_AI`) live exclusively in Room (`4.1`) and never write to Navidrome.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

data class GeneratedPlaylistPreview(
    val title: String,
    val tracks: List<Track>,
    val totalDurationSec: Int
)
```

```kotlin
package com.navifield.domain.ai

interface PlaylistDurationShaper {
    fun shape(
        tracks: List<Track>,
        targetDurationMin: Int? = null,
        targetTrackCount: Int? = null
    ): List<Track>
}

interface AiPlaylistGeneratorUseCase {
    suspend fun generatePlaylist(
        prompt: String,
        targetDurationMin: Int? = null,
        targetTrackCount: Int? = null
    ): AppResult<GeneratedPlaylistPreview>
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **User Submits Prompt Offline** | Device has no connectivity when tapping Generate. | Shows clear non-blocking banner (`"Offline — Gemini playlist generation requires internet"`) without closing the prompt dialog so user doesn't lose text. |
| **Gemini Returns Fewer Tracks Than Target** | Prompt matches niche subgenre with only 6 valid tracks. | Presents the 6 validated tracks cleanly without padding with unrequested/invalid tracks. |
| **User Saves AI Mix Offline Later** | User saved a `LOCAL_AI` playlist while online and opens Home offline. | Home continues displaying the **AI Mixes** shelf and lets the user play/download any locally available tracks (`3.2`). |

## 6. Acceptance Criteria

1. **AC-5.3-01 (Maps to FR-5.3-01, FR-5.3-02, BR-5.3-01, BR-5.3-02):** Given a valid BYOK key online, when the user submits a prompt with a 60-minute target duration and saves the preview, then a `LOCAL_AI` playlist is persisted in Room within duration bounds and with zero Navidrome server writes.
2. **AC-5.3-02 (Maps to FR-5.3-03, FR-5.3-04):** Given no BYOK key and no `LOCAL_AI` playlists, Home hides the AI Mixes shelf; given an invalid/offline key on prompt submit, the prompt sheet preserves input and renders a non-blocking banner.
