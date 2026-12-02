# Implementation Plan: AI Playlist Generator UI & Home AI Mixes

**Project:** Navifield  
**Milestone:** 5 — Gemini BYOK AI Curation (Lowest Priority)  
**Feature ID:** `5.3`  
**Dependencies:** `1.2`, `1.5`, `4.1`, `5.1`, `5.2`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   └── GeneratedPlaylistPreview.kt
│   │   └── ai/
│   │       ├── PlaylistDurationShaper.kt
│   │       └── AiPlaylistGeneratorUseCase.kt
│   ├── data/ai/
│   │   ├── DefaultPlaylistDurationShaper.kt
│   │   └── DefaultAiPlaylistGeneratorUseCase.kt
│   └── ui/
│       ├── ai/
│       │   ├── AiPlaylistGeneratorViewModel.kt
│       │   └── AiPlaylistPromptSheet.kt
│       ├── home/
│       │   ├── HomeViewModel.kt              # Observes LOCAL_AI playlists + GeminiConfig.hasApiKey
│       │   └── HomeScreen.kt                 # Conditional "AI Mixes" horizontal shelf
│       └── library/
│           └── LibraryScreen.kt              # "+" menu adds "Create AI Playlist" when BYOK configured
├── commonTest/kotlin/com/navifield/
│   ├── data/ai/
│   │   ├── DefaultPlaylistDurationShaperTest.kt
│   │   └── DefaultAiPlaylistGeneratorUseCaseTest.kt
│   └── ui/ai/
│       └── AiPlaylistGeneratorViewModelTest.kt
└── androidUnitTest/kotlin/com/navifield/ui/
    ├── ai/AiPlaylistPromptSheetUiTest.kt
    └── home/HomeAiMixesShelfUiTest.kt
```

---

## 2. Duration Shaping, Sheet UX & Conditional Home Shelf

* **`DefaultPlaylistDurationShaper` (`BR-5.3-01`):**
  * If `targetTrackCount != null`: takes `tracks.take(targetTrackCount)`.
  * If `targetDurationMin != null`: accumulates tracks while `cumulativeSec <= (targetDurationMin + 10) * 60` (keeping at least 5 tracks if `tracks.size >= 5` and adding the 5th crosses the cap, choosing whichever prefix near the boundary minimizes `abs(totalSec - targetDurationMin * 60)` without violating the `>= 5` floor). Never pads with unrequested tracks if fewer were returned.
* **`DefaultAiPlaylistGeneratorUseCase`:**
  * Checks `ConnectivityObserver.isCurrentlyOnline()` -> if false, returns `AppResult.Failure(DomainError.AiUnavailable("Offline — Gemini playlist generation requires internet"))`.
  * Calls `CatalogCandidateSelector.selectForPrompt(prompt)` -> `GeminiPlaylistClient.generatePlaylist(...)` -> `GeminiResponseValidator.validate(...)` -> maps IDs to Room `Track`s -> shapes via `PlaylistDurationShaper` -> returns `GeneratedPlaylistPreview`.
* **`AiPlaylistPromptSheet`:**
  * Prompt text field, target chips (`30m`, `60m`, `90m` / `15 tracks`, `25 tracks`), Generate button (`AccentSecondary`), loading state, non-blocking error banner preserving prompt text (`FR-5.3-03`), preview track list (`LabelMono` total duration), **"Save Local Playlist"** (`PlaylistOrigin.LOCAL_AI`), and **"Play Now"** (`QueueRepository.setQueue(preview.tracks, 0)`).
* **Conditional Home "AI Mixes" Shelf (`FR-5.3-04`):**
  * `HomeViewModel` combines `LocalPlaylistRepository.observeLocalPlaylists().map { it.filter { p -> p.origin == PlaylistOrigin.LOCAL_AI } }` and `GeminiConfigRepository.observeConfig().map { it.hasApiKey }`.
  * `HomeScreen` renders **AI Mixes** only when `aiMixes.isNotEmpty() || hasGeminiKey`, remaining completely hidden otherwise.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
