# Implementation Plan: Gemini BYOK Settings & Structured Output Client

**Project:** Navifield  
**Milestone:** 5 — Gemini BYOK AI Curation (Lowest Priority)  
**Feature ID:** `5.1`  
**Dependencies:** `1.3`, `1.4`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   └── GeminiModels.kt               # GeminiConfig, TrackCandidateSummary, ListeningTasteSummary, GeneratedPlaylistPayload
│   │   └── ai/
│   │       ├── GeminiResponseValidator.kt
│   │       ├── GeminiConfigRepository.kt
│   │       └── GeminiPlaylistClient.kt
│   ├── data/
│   │   ├── ai/
│   │   │   ├── DefaultGeminiResponseValidator.kt
│   │   │   ├── GeminiDtos.kt                 # generateContent request, responseSchema, response DTOs
│   │   │   ├── KtorGeminiPlaylistClient.kt   # POST generativelanguage.googleapis.com + x-goog-api-key header
│   │   │   └── DefaultGeminiConfigRepository.kt
│   └── ui/settings/
│       └── GeminiByokSettingsSection.kt      # Privacy disclosure, API key input, Test/Save/Clear, model selector
├── commonTest/
│   ├── resources/fixtures/
│   │   ├── gemini_playlist_success.json
│   │   ├── gemini_extension_success.json
│   │   ├── gemini_hallucinated_ids.json
│   │   ├── gemini_error_401.json
│   │   ├── gemini_error_429.json
│   │   └── gemini_malformed.json
│   └── kotlin/com/navifield/data/ai/
│       ├── DefaultGeminiResponseValidatorTest.kt
│       ├── KtorGeminiPlaylistClientTest.kt
│       └── DefaultGeminiConfigRepositoryTest.kt
└── androidUnitTest/kotlin/com/navifield/ui/settings/
    └── GeminiByokSettingsUiTest.kt
```

---

## 2. Key Technical Decisions

* **Zero Room Schema Change:** BYOK API key lives exclusively in `SecretStore` (`1.3` Android Keystore AES-256-GCM over DataStore); `modelId` (`"gemini-flash-latest"`) and `privacyAccepted` (`Boolean`) live in `AppPreferences` DataStore.
* **Structured Outputs (`responseSchema`):**
  * Playlist generation sends `generationConfig` with `responseMimeType = "application/json"` and `responseSchema` requiring `title` (`STRING`) and `trackIds` (`ARRAY<STRING>`).
  * Queue/playlist extension sends `responseSchema` requiring `trackIds` (`ARRAY<STRING>`).
* **Log Redaction & Non-Blocking Error Isolation (`BR-5.1-01`, `BR-5.1-03`):**
  * `HttpClientFactory` (`1.3`) redacts `x-goog-api-key` headers alongside Subsonic query tokens.
  * Every HTTP `401`/`403`, `429`, `5xx`, network timeout, or `SerializationException` maps strictly to `AppResult.Failure(DomainError.AiUnavailable(...))` — never `DomainError.Unauthorized`.
* **Catalog Validation (`BR-5.1-02`):**
  * `DefaultGeminiResponseValidator` preserves returned order, deduplicates via `LinkedHashSet`, removes `excludedTrackIds`, and drops any ID not in `existingCatalogIds`.
  * If zero valid IDs remain, `KtorGeminiPlaylistClient` / callers treat the result as `DomainError.AiUnavailable("No matching library tracks returned")`.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
