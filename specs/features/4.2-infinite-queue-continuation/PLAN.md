# Implementation Plan: Infinite Queue Continuation (Deterministic & Similar Songs)

**Project:** Navifield  
**Milestone:** 4 — Client-Local Playlists & Infinite Queue Continuation  
**Feature ID:** `4.2`  
**Dependencies:** `2.3`, `2.5`, `2.6`, `3.4`, `4.1`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/queue/
│   │   ├── NavidromeSimilarSongsApi.kt
│   │   ├── InfiniteTrackProvider.kt
│   │   ├── InfiniteQueueCoordinator.kt
│   │   └── DeterministicInfiniteScorer.kt    # Pure-Kotlin scoring & offline verified-first filter
│   ├── data/
│   │   ├── network/
│   │   │   ├── SubsonicSimilarSongsDto.kt
│   │   │   └── KtorNavidromeSimilarSongsApi.kt
│   │   └── queue/
│   │       ├── DeterministicInfiniteProvider.kt
│   │       └── DefaultInfiniteQueueCoordinator.kt
│   └── ui/player/
│       └── QueueBottomSheet.kt               # Infinite Play toggle + Auto-Queued section (AccentSecondary)
├── commonTest/
│   ├── resources/fixtures/
│   │   └── get_similar_songs2.json
│   └── kotlin/com/navifield/
│       ├── data/network/KtorNavidromeSimilarSongsApiTest.kt
│       └── data/queue/
│           ├── DeterministicInfiniteProviderTest.kt
│           └── DefaultInfiniteQueueCoordinatorTest.kt
└── androidUnitTest/kotlin/com/navifield/ui/player/
    └── InfiniteQueueUiTest.kt
```

---

## 2. Continuation Engine & Coordinator Design

* **`DeterministicInfiniteScorer` (Pure Kotlin):**
  * Anchors on `seedTracks.takeLast(5)`.
  * Excludes all `excludedTrackIds`.
  * Scores candidate catalog tracks using:
    * `+40` if `track.id in similarSongIds` (online enrichment)
    * `+25` if `track.genre` matches any seed genre
    * `+20` if `track.artistId` matches any seed artist (capped per artist to avoid single-artist loops)
    * `+min(15, telemetry.completedPlayCount * 2)` - `telemetry.skipCount * 5`
  * When `!isOnline`: partitions candidates so locally available (`PERMANENT` / `LOOKAHEAD`) tracks are prioritized strictly ahead of uncached tracks (or filters strictly to locally available tracks when any exist so offline playback never stalls on uncached suggestions).
* **`DefaultInfiniteQueueCoordinator`:**
  * Observes `QueueRepository.observeQueue()` + `infinitePlayEnabled` (`StateFlow`, default `true` for container starts).
  * Triggers only when `items.isNotEmpty()`, `repeatMode == RepeatMode.OFF`, `infinitePlayEnabled`, and `(items.lastIndex - currentIndex) <= 3`.
  * Uses an atomic/mutex-guarded `inFlightTailKey` (`"${items.size}:${items.last().queueEntryId}"`) so rapid state ticks do not dispatch duplicate fetches (`BR-4.2-01`).
  * Appends returned tracks via `QueueRepository.appendTracks(tracks, QueueItemSource.AUTO_INFINITE)`, which automatically triggers `LookaheadCacheCoordinator` (`3.4`).
* **Queue UI (`QueueBottomSheet`):**
  * Adds **Infinite Play** switch (`>= 48.dp`) and separates `QueueItemSource.AUTO_INFINITE` items under **Auto-Queued** with `NavifieldTheme.colors.accentSecondary` badge and `"Auto-queued track"` `contentDescription`.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
