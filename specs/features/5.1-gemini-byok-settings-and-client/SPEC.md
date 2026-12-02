# Feature Specification: Gemini BYOK Settings & Structured Output Client

**Project:** Navifield  
**Milestone:** 5 — Gemini BYOK AI Curation (Lowest Priority)  
**Feature ID:** `5.1`  
**Est. PR Size:** M  
**Priority:** P3 (Lowest Priority)  
**Status:** Ready v1.1  
**Dependencies:** `1.3`, `1.4`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Enable optional Bring-Your-Own-Key (BYOK) Google AI Studio configuration in Settings with transparent privacy disclosure and build the hardened Ktor Gemini REST client with strict `responseSchema` Structured Outputs and catalog ID validation.
* **In Scope:**
  * Settings **Gemini AI (BYOK)** section backed by `GeminiConfigRepository`:
    * Explicit privacy notice before saving/enabling (explaining that prompt text, candidate track metadata, and aggregated listening/skip preferences are sent to Google's Gemini API, and that the feature is 100% optional).
    * API key input (`SecretStore` via Android Keystore AES-256-GCM), **"Test Key"**, **"Save Key"**, **"Clear Key"** (`SecretStore.clearGeminiApiKey()`), and model selector (defaulting to `gemini-flash-latest`).
  * `GeminiPlaylistClient` in `commonMain/data` reusing `1.3`'s log-redacting `HttpClientFactory` (`x-goog-api-key` redacted) to send Ktor POST requests to `https://generativelanguage.googleapis.com/v1beta/models/<modelId>:generateContent` with `x-goog-api-key` header and strict JSON `responseSchema`.
  * Response validator (`GeminiResponseValidator`) verifying returned track IDs against the local Room catalog, dropping any hallucinated/unknown IDs while preserving valid ordering, and stripping duplicates and excluded IDs.
  * Typed error mapping (`401`/`403` -> `AiUnavailable("Invalid Gemini API key — check Settings")`, `429` -> `AiUnavailable("Gemini rate limit or quota exceeded")`, network/timeout/malformed JSON -> `AiUnavailable`).
* **Out of Scope:**
  * Large-library candidate pre-filtering & AI Infinite Queue extension (`5.2`), and AI Playlist Generator prompt UI / Home "AI Mixes" shelf (`5.3`).

## 2. User Flows & Functional Requirements

* **FR-5.1-01 (Optional BYOK Configuration & Removal):** Users can enter, validate, save, or clear a personal Google AI Studio API key and choose a Gemini model ID in Settings; leaving the key empty keeps all core Navifield playback, offline downloads, and deterministic infinite play features 100% functional.
* **FR-5.1-02 (Privacy Disclosure):** Before storing a BYOK API key for the first time, Settings displays a concise privacy disclosure stating what metadata is sent to `generativelanguage.googleapis.com` and requires explicit user confirmation (`privacyAccepted = true`).
* **FR-5.1-03 (Structured Output Client):** `GeminiPlaylistClient` sends `generationConfig.responseMimeType = "application/json"` and a strict `responseSchema` requiring `{ "title": string, "trackIds": string[] }` (or `{ "trackIds": string[] }` for extensions) and decodes safely with `ignoreUnknownKeys = true`.
* **FR-5.1-04 (Catalog Grounding & Deduplication):** `GeminiResponseValidator` validates every returned `trackId` against existing IDs in Room, silently drops hallucinated or non-existent IDs while preserving the order of valid tracks, and removes duplicates and any caller-provided `excludedTrackIds`.

## 3. Domain Rules & Business Logic

* **BR-5.1-01 (Zero Key Leakage):** The Gemini BYOK API key must be stored exclusively in `SecretStore` and stripped/redacted from all Ktor HTTP logs (`x-goog-api-key`), analytics, and crash messages.
* **BR-5.1-02 (Strict Catalog Grounding):** No track ID returned by Gemini may ever be persisted into a playlist or queue unless confirmed present in the local Room `Track` table.
* **BR-5.1-03 (Non-Blocking Isolation):** Failures from `GeminiPlaylistClient` must always resolve strictly to `DomainError.AiUnavailable` (never colliding with Navidrome `DomainError.Unauthorized`) and never disrupt active audio playback or catalog integrity.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

data class GeminiConfig(
    val hasApiKey: Boolean,
    val modelId: String = "gemini-flash-latest",
    val privacyAccepted: Boolean = false
)

data class TrackCandidateSummary(
    val id: String,
    val title: String,
    val artist: String,
    val genre: String?,
    val year: Int?,
    val durationSec: Int,
    val completedPlays: Int,
    val skips: Int
)

data class ListeningTasteSummary(
    val topGenres: List<String>,
    val topArtists: List<String>,
    val frequentlySkippedArtists: List<String>
)

data class GeneratedPlaylistPayload(
    val title: String,
    val trackIds: List<String>
)
```

```kotlin
package com.navifield.domain.ai

interface GeminiResponseValidator {
    fun validate(
        rawTrackIds: List<String>,
        existingCatalogIds: Set<String>,
        excludedTrackIds: Set<String> = emptySet()
    ): List<String>
}

interface GeminiConfigRepository {
    fun observeConfig(): Flow<GeminiConfig>
    suspend fun setPrivacyAccepted(accepted: Boolean)
    suspend fun saveModelId(modelId: String)
    suspend fun saveApiKey(apiKey: String)
    suspend fun clearApiKey()
    suspend fun validateApiKey(apiKey: String, modelId: String): AppResult<Unit>
}

interface GeminiPlaylistClient {
    suspend fun validateApiKey(apiKey: String, modelId: String): AppResult<Unit>
    suspend fun generatePlaylist(
        prompt: String,
        candidates: List<TrackCandidateSummary>,
        tasteProfile: ListeningTasteSummary,
        targetCount: Int
    ): AppResult<GeneratedPlaylistPayload>
    suspend fun suggestContinuation(
        seedTracks: List<TrackCandidateSummary>,
        candidates: List<TrackCandidateSummary>,
        excludedTrackIds: Set<String>,
        count: Int
    ): AppResult<List<String>>
}
```

* **Gemini Endpoint:** `POST https://generativelanguage.googleapis.com/v1beta/models/<modelId>:generateContent`

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Invalid API Key (`401` / `403`)** | User enters wrong key or key is revoked. | Maps to `DomainError.AiUnavailable("Invalid Gemini API key — check Settings")` without crashing or touching Navidrome auth. |
| **Quota / Rate Limit (`429`)** | Free-tier quota exhausted. | Maps to `DomainError.AiUnavailable("Gemini rate limit or quota exceeded")` with non-blocking banner on manual prompts. |
| **Gemini Hallucinates Track IDs** | Model returns `["trk_1", "hallucinated_999", "trk_1", "trk_2"]`. | Validator drops `"hallucinated_999"` and duplicate `"trk_1"`, returning `["trk_1", "trk_2"]` in original order. |
| **All Returned IDs Invalid or Empty** | Model returns `[]` or zero valid catalog IDs. | Returns `DomainError.AiUnavailable("No matching library tracks returned")` so callers can show a message or trigger fallback. |

## 6. Acceptance Criteria

1. **AC-5.1-01 (Maps to FR-5.1-01, FR-5.1-02, BR-5.1-01):** Given Settings with no key configured, when the user accepts privacy disclosure, tests, and saves a valid BYOK key, then the key is encrypted in `SecretStore`, omitted from HTTP logs, and can be cleared cleanly.
2. **AC-5.1-02 (Maps to FR-5.1-03, FR-5.1-04, BR-5.1-02):** Given saved Gemini JSON fixture payloads in `commonTest` containing mixed valid, duplicate, excluded, and hallucinated track IDs, then `GeminiResponseValidator` outputs only unique, valid, non-excluded catalog track IDs in order.
3. **AC-5.1-03 (Maps to BR-5.1-03):** Given simulated HTTP `401`, `429`, and malformed JSON fixture responses in `commonTest`, then `GeminiPlaylistClient` maps each cleanly to `DomainError.AiUnavailable` without throwing uncaught exceptions.
