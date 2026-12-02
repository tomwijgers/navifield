# Implementation Plan: AI Candidate Pre-Filtering & Infinite Extension

**Project:** Navifield  
**Milestone:** 5 — Gemini BYOK AI Curation (Lowest Priority)  
**Feature ID:** `5.2`  
**Dependencies:** `2.4`, `4.1`, `4.2`, `5.1`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/ai/
│   │   ├── CatalogCandidateSelector.kt
│   │   ├── PlaylistExtensionUseCase.kt
│   │   └── CandidateScoringEngine.kt         # Pure-Kotlin deterministic scorer (<= 300, tie-broken)
│   ├── data/ai/
│   │   ├── RoomCatalogCandidateSelector.kt
│   │   ├── GeminiInfiniteProvider.kt         # Wraps DeterministicInfiniteProvider with silent fallback
│   │   └── DefaultPlaylistExtensionUseCase.kt
│   └── ui/detail/
│       └── PlaylistDetailScreen.kt           # Adds "Extend Playlist" button on LOCAL / LOCAL_AI playlists
├── commonTest/kotlin/com/navifield/
│   ├── domain/ai/CandidateScoringEngineTest.kt     # 1,500+ synthetic tracks determinism & skip penalty
│   └── data/ai/
│       ├── GeminiInfiniteProviderTest.kt
│       └── DefaultPlaylistExtensionUseCaseTest.kt
└── androidUnitTest/kotlin/com/navifield/ui/detail/
    └── ExtendLocalPlaylistUiTest.kt
```

---

## 2. Deterministic Scoring & Silent Fallback Architecture

* **`CandidateScoringEngine` (Pure Kotlin, `BR-5.2-01`):**
  * Tokenizes `prompt` (keywords, genre tokens, decade/era tokens like `90s` -> `1990..1999`).
  * Scores each track:
    * Prompt match (`+50` title/artist match, `+30` genre match, `+20` decade/year match).
    * Telemetry boost (`+min(20, completedPlays * 2)`).
    * Skip-to-play penalty: if `skips >= 3 && skips > completedPlays * 2` and NOT explicitly matched by prompt artist/title, apply `-40` penalty (or exclude when candidate pool already exceeds `maxCandidates`).
  * Sorts strictly with deterministic comparator: `compareByDescending<ScoredCandidate> { it.score }.thenByDescending { it.summary.completedPlays }.thenBy { it.summary.id }` and takes `maxCandidates` (`300`).
  * Derives `ListeningTasteSummary` from top genres/artists by `completedPlays` and `frequentlySkippedArtists` by skip ratio.
* **`GeminiInfiniteProvider` (`FR-5.2-03`):**
  * Checks `isOnline && secretStore.getGeminiApiKey() != null`.
  * If false -> immediately delegates to `DeterministicInfiniteProvider` (`4.2`).
  * If true -> selects `<= 300` candidates via `CatalogCandidateSelector.selectForExtension`, invokes `GeminiPlaylistClient.suggestContinuation`, validates IDs via `GeminiResponseValidator`, and resolves `Track` objects from Room. On any `AppResult.Failure` or empty result -> silently delegates to `DeterministicInfiniteProvider` with zero playback interruption.
  * Bound as `InfiniteTrackProvider` in Koin (`DeterministicInfiniteProvider` injected as fallback delegate).
* **`DefaultPlaylistExtensionUseCase` (`FR-5.2-02`):**
  * Loads playlist entries, checks online + BYOK configured, passes last 5 tracks + `excludedIds` (`existingTrackIds`), validates returned track IDs, calls `LocalPlaylistRepository.addTracks(playlistId, validIds)`, and returns `AppResult.Success(appendedTracks)` or `AppResult.Failure(DomainError.AiUnavailable(...))` for non-blocking UI banner.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
