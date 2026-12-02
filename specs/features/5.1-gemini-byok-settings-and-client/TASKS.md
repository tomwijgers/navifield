# Tasks: Gemini BYOK Settings & Structured Output Client

**Feature ID:** `5.1`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-5.1-01: Implement `GeminiResponseValidator`, Gemini DTOs, and JSON fixture tests**
  * **Commit unit:** Single commit on branch `feat/5.1-gemini-byok-settings-and-client` (chained from Milestone 4).
  * **Tests First:**
    * Add saved JSON fixtures under `shared/src/commonTest/resources/fixtures/` (`gemini_playlist_success.json`, `gemini_extension_success.json`, `gemini_hallucinated_ids.json`, `gemini_error_401.json`, `gemini_error_429.json`, `gemini_malformed.json`).
    * Create `shared/src/commonTest/kotlin/com/navifield/data/ai/DefaultGeminiResponseValidatorTest.kt` verifying hallucinated IDs, duplicates, and `excludedTrackIds` are dropped while valid track order is preserved (`AC-5.1-02`).
  * **Implementation:**
    * Create `GeminiModels.kt`, `GeminiResponseValidator.kt`, `GeminiConfigRepository.kt`, `GeminiPlaylistClient.kt` in `commonMain/domain/`.
    * Create `DefaultGeminiResponseValidator.kt` and `GeminiDtos.kt` in `commonMain/data/ai/`.
  * **Acceptance Criteria Covered:** `FR-5.1-03`, `FR-5.1-04`, `BR-5.1-02`, `AC-5.1-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-5.1-02: Implement `KtorGeminiPlaylistClient` and `DefaultGeminiConfigRepository`**
  * **Commit unit:** Single commit after `T-5.1-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/ai/KtorGeminiPlaylistClientTest.kt` (`MockEngine` + log capture) verifying:
      * Endpoint URL, `x-goog-api-key` header (redacted from HTTP logs, `BR-5.1-01`), `responseMimeType = "application/json"`, and `responseSchema`.
      * `401`/`403`, `429`, malformed JSON, and network failure map to `DomainError.AiUnavailable` (`AC-5.1-03`).
    * Create `shared/src/commonTest/kotlin/com/navifield/data/ai/DefaultGeminiConfigRepositoryTest.kt` testing `SecretStore` key save/clear and `privacyAccepted` / `modelId` persistence.
  * **Implementation:**
    * Create `KtorGeminiPlaylistClient.kt` and `DefaultGeminiConfigRepository.kt` in `commonMain/data/ai/` and bind in Koin.
  * **Acceptance Criteria Covered:** `FR-5.1-01`, `FR-5.1-03`, `BR-5.1-01`, `BR-5.1-03`, `AC-5.1-03`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-5.1-03: Build Settings Gemini AI (BYOK) section with privacy disclosure & key management UI**
  * **Commit unit:** Single commit after `T-5.1-02`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/settings/GeminiByokSettingsUiTest.kt` verifying privacy disclosure confirmation gate before saving a key, obscured key input (`>= 48.dp` toggle), **"Test Key"**, **"Save Key"**, **"Clear Key"**, and model selector defaulting to `gemini-flash-latest`.
  * **Implementation:**
    * Create `GeminiByokSettingsSection.kt` and wire into `SettingsViewModel` and `SettingsScreen`.
  * **Acceptance Criteria Covered:** `FR-5.1-01`, `FR-5.1-02`, `AC-5.1-01`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-5.1-01` through `T-5.1-03` completed with one commit per task.
- [ ] Confirmed `x-goog-api-key` never appears in logs and failures never emit `DomainError.Unauthorized`.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
