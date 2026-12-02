# Tasks: AI Playlist Generator UI & Home AI Mixes

**Feature ID:** `5.3`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-5.3-01: Implement `DefaultPlaylistDurationShaper` and `DefaultAiPlaylistGeneratorUseCase`**
  * **Commit unit:** Single commit on branch `feat/5.3-ai-playlist-generator-ui` (chained from `5.2`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/ai/DefaultPlaylistDurationShaperTest.kt` testing `targetDurationMin = 60` (`+10 min` cap when `>= 5` tracks), `targetTrackCount`, and fewer-returned-tracks without padding (`BR-5.3-01`).
    * Create `shared/src/commonTest/kotlin/com/navifield/data/ai/DefaultAiPlaylistGeneratorUseCaseTest.kt` testing offline rejection (`"Offline — Gemini playlist generation requires internet"`), candidate selection -> Gemini -> catalog validation -> shaping -> `GeneratedPlaylistPreview`.
  * **Implementation:**
    * Create `GeneratedPlaylistPreview.kt`, `PlaylistDurationShaper.kt`, `AiPlaylistGeneratorUseCase.kt` in `commonMain/domain/`.
    * Create `DefaultPlaylistDurationShaper.kt` and `DefaultAiPlaylistGeneratorUseCase.kt` in `commonMain/data/ai/` and bind in Koin.
  * **Acceptance Criteria Covered:** `FR-5.3-01`, `FR-5.3-02`, `BR-5.3-01`, `AC-5.3-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-5.3-02: Implement `AiPlaylistGeneratorViewModel` and `AiPlaylistPromptSheet` UI**
  * **Commit unit:** Single commit after `T-5.3-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/ai/AiPlaylistGeneratorViewModelTest.kt` (`Turbine`) verifying prompt preservation on `401`/`429`/offline error, preview state, `saveAsLocalPlaylist` (`PlaylistOrigin.LOCAL_AI`), and `playNow`.
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/ai/AiPlaylistPromptSheetUiTest.kt` verifying target chips, non-blocking error banner preserving prompt input (`FR-5.3-03`), and **"Save Local Playlist"** / **"Play Now"** actions (`>= 48.dp`).
  * **Implementation:**
    * Create `AiPlaylistGeneratorViewModel.kt` and `AiPlaylistPromptSheet.kt` in `commonMain/ui/ai/` and register ViewModel in Koin.
  * **Acceptance Criteria Covered:** `FR-5.3-01`, `FR-5.3-02`, `FR-5.3-03`, `BR-5.3-02`, `AC-5.3-01`, `AC-5.3-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-5.3-03: Wire conditional Home "AI Mixes" shelf and Your Library `+` AI generator entry**
  * **Commit unit:** Single commit after `T-5.3-02`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/home/HomeAiMixesShelfUiTest.kt` verifying:
      * When `hasGeminiKey == false` and `LOCAL_AI` playlists empty -> Home hides **AI Mixes** (`AC-5.3-02`).
      * When `LOCAL_AI` playlists exist (even offline) or BYOK key is configured -> Home displays **AI Mixes** shelf.
  * **Implementation:**
    * Update `HomeViewModel.kt`, `HomeScreen.kt`, `LibraryViewModel.kt`, and `LibraryScreen.kt` (`+` menu option when BYOK key configured).
  * **Acceptance Criteria Covered:** `FR-5.3-04`, `AC-5.3-02`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-5.3-01` through `T-5.3-03` completed with one commit per task.
- [ ] Confirmed zero Navidrome server playlist mutation calls and Home AI Mixes stays hidden without BYOK or saved mixes.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
