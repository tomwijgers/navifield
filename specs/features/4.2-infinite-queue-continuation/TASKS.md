# Tasks: Infinite Queue Continuation (Deterministic & Similar Songs)

**Feature ID:** `4.2`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-4.2-01: Implement `/rest/getSimilarSongs2` API client and pure-Kotlin `DeterministicInfiniteScorer`**
  * **Commit unit:** Single commit on branch `feat/4.2-infinite-queue-continuation` (chained from `4.1`).
  * **Tests First:**
    * Add saved JSON fixture `shared/src/commonTest/resources/fixtures/get_similar_songs2.json`.
    * Create `shared/src/commonTest/kotlin/com/navifield/data/network/KtorNavidromeSimilarSongsApiTest.kt` (`MockEngine`) verifying `getSimilarSongIds` parsing and error mapping.
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/queue/DeterministicInfiniteScorerTest.kt` testing genre/artist/telemetry scoring, `excludedTrackIds` filtering, and offline verified-first preference.
  * **Implementation:**
    * Create `NavidromeSimilarSongsApi.kt`, `InfiniteTrackProvider.kt`, `InfiniteQueueCoordinator.kt`, and `DeterministicInfiniteScorer.kt` in `commonMain/domain/queue/`.
    * Create `SubsonicSimilarSongsDto.kt` and `KtorNavidromeSimilarSongsApi.kt` in `commonMain/data/network/`.
  * **Acceptance Criteria Covered:** `FR-4.2-02`, `FR-4.2-03`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-4.2-02: Implement `DeterministicInfiniteProvider` (online + offline modes)**
  * **Commit unit:** Single commit after `T-4.2-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/queue/DeterministicInfiniteProviderTest.kt` verifying:
      * Online mode queries `NavidromeSimilarSongsApi` for seed tracks and resolves matching local Room tracks (falling back cleanly if API fails).
      * Offline mode makes zero network calls and selects compatible verified local tracks first (`AC-4.2-02`).
      * Small-catalog case (`12` tracks, `8` queued) returns `4` non-duplicate tracks without crashing.
  * **Implementation:**
    * Create `DeterministicInfiniteProvider.kt` in `commonMain/data/queue/` and bind as `InfiniteTrackProvider` in Koin.
  * **Acceptance Criteria Covered:** `FR-4.2-02`, `FR-4.2-03`, `BR-4.2-03`, `AC-4.2-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-4.2-03: Implement `DefaultInfiniteQueueCoordinator` with `<= 3` trigger, debounce, and repeat guard**
  * **Commit unit:** Single commit after `T-4.2-02`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/queue/DefaultInfiniteQueueCoordinatorTest.kt` verifying:
      * 6-track queue at index 2 (`3` remaining) triggers once and appends up to 10 `AUTO_INFINITE` tracks (`AC-4.2-01`).
      * Rapid queue updates while in-flight do not trigger duplicate batches (`BR-4.2-01`).
      * `RepeatMode.ALL` / `RepeatMode.ONE` or `infinitePlayEnabled = false` suppresses auto-extension (`BR-4.2-02`).
  * **Implementation:**
    * Create `DefaultInfiniteQueueCoordinator.kt` in `commonMain/data/queue/` and register in Koin (started alongside `LookaheadCacheCoordinator`).
  * **Acceptance Criteria Covered:** `FR-4.2-01`, `BR-4.2-01`, `BR-4.2-02`, `BR-4.2-03`, `AC-4.2-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-4.2-04: Wire Infinite Play toggle and Auto-Queued section (`AccentSecondary`) into `QueueBottomSheet`**
  * **Commit unit:** Single commit after `T-4.2-03`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/player/InfiniteQueueUiTest.kt` verifying **Infinite Play** switch (`>= 48.dp`), **Auto-Queued** section separation, `AccentSecondary` badge + `"Auto-queued track"` `contentDescription`, and swipe-to-remove on auto-queued tracks.
  * **Implementation:**
    * Update `QueueSheetViewModel.kt` and `QueueBottomSheet.kt`.
  * **Acceptance Criteria Covered:** `FR-4.2-04`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-4.2-01` through `T-4.2-04` completed with one commit per task.
- [ ] Confirmed zero Navidrome playlist write calls and seamless handoff to `LookaheadCacheCoordinator`.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
