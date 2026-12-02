# Tasks: AI Candidate Pre-Filtering & Infinite Extension

**Feature ID:** `5.2`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-5.2-01: Implement `CandidateScoringEngine` and `RoomCatalogCandidateSelector` (`<= 300` cap)**
  * **Commit unit:** Single commit on branch `feat/5.2-ai-candidate-selector-and-infinite-extension` (chained from `5.1`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/ai/CandidateScoringEngineTest.kt` with a synthetic `1,500+` track catalog verifying:
      * Output never exceeds `300` candidates (`FR-5.2-01`).
      * Prompt keywords/genre/era (`90s`) and high `completedPlays` rank at the top, heavily skipped tracks are down-ranked (`BR-5.2-01`), and repeated runs produce byte-for-byte identical ordering.
      * `selectForExtension` excludes `excludedIds` cleanly.
  * **Implementation:**
    * Create `CatalogCandidateSelector.kt`, `PlaylistExtensionUseCase.kt`, and `CandidateScoringEngine.kt` in `commonMain/domain/ai/`.
    * Create `RoomCatalogCandidateSelector.kt` in `commonMain/data/ai/` and bind in Koin.
  * **Acceptance Criteria Covered:** `FR-5.2-01`, `BR-5.2-01`, `AC-5.2-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-5.2-02: Implement `GeminiInfiniteProvider` with silent deterministic fallback**
  * **Commit unit:** Single commit after `T-5.2-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/ai/GeminiInfiniteProviderTest.kt` verifying:
      * Valid BYOK + online invokes `GeminiPlaylistClient.suggestContinuation`, validates IDs via `GeminiResponseValidator`, and returns non-duplicate tracks.
      * Missing BYOK key, offline state, `401`, `429`, or empty result falls back silently to `DeterministicInfiniteProvider` (`AC-5.2-02`).
  * **Implementation:**
    * Create `GeminiInfiniteProvider.kt` in `commonMain/data/ai/` and update Koin `InfiniteTrackProvider` binding to use it with `DeterministicInfiniteProvider` fallback.
  * **Acceptance Criteria Covered:** `FR-5.2-03`, `AC-5.2-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-5.2-03: Implement `DefaultPlaylistExtensionUseCase` and "Extend Playlist" UI on local playlists**
  * **Commit unit:** Single commit after `T-5.2-02`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/ai/DefaultPlaylistExtensionUseCaseTest.kt` verifying up to 10 non-duplicate tracks append via `LocalPlaylistRepository.addTracks` and errors return `AiUnavailable` without mutating playlist.
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/detail/ExtendLocalPlaylistUiTest.kt` verifying **"Extend Playlist"** shows on `LOCAL`/`LOCAL_AI` playlists when BYOK is configured (hidden on `SERVER` playlists) and renders a non-blocking banner on failure.
  * **Implementation:**
    * Create `DefaultPlaylistExtensionUseCase.kt` and update `PlaylistDetailViewModel.kt` + `PlaylistDetailScreen.kt`.
  * **Acceptance Criteria Covered:** `FR-5.2-02`, `BR-5.2-02`, `AC-5.2-02`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-5.2-01` through `T-5.2-03` completed with one commit per task.
- [ ] Confirmed deterministic `<= 300` pre-filtering and zero playback stalls on Gemini `401`/`429`/offline errors.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
