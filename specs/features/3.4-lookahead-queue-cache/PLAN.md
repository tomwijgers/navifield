# Implementation Plan: Temporary 5-Track Lookahead Queue Cache

**Project:** Navifield  
**Milestone:** 3 — Integrity-Verified Offline Downloads & 5-Track Lookahead Cache  
**Feature ID:** `3.4`  
**Dependencies:** `2.3`, `2.4`, `2.5`, `3.1`, `3.3`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/storage/
│   │   ├── LookaheadWindowCalculator.kt      # Pure-Kotlin window & eviction set calculator
│   │   └── LookaheadCacheCoordinator.kt
│   └── data/storage/
│       └── DefaultLookaheadCacheCoordinator.kt
├── commonTest/kotlin/com/navifield/
│   ├── domain/storage/LookaheadWindowCalculatorTest.kt
│   └── data/storage/DefaultLookaheadCacheCoordinatorTest.kt
└── androidUnitTest/kotlin/com/navifield/ui/
    └── LookaheadBadgeAndSettingsUiTest.kt
```

---

## 2. Window Calculation & Eviction Architecture

* **Pure-Kotlin `LookaheadWindowCalculator` (`BR-3.4-01`, `BR-3.4-03`):**
  * Given `queue: List<QueueItem>`, `currentIndex: Int`, `repeatMode: RepeatMode`, and `permanentlyDownloadedIds: Set<String>`:
    * Computes `retainedTrackIds`: active track + up to 5 distinct upcoming indices (`RepeatMode.ALL` wraps modulo `queue.size` excluding `currentIndex` duplicates).
    * Computes `fetchTargets`: ordered upcoming tracks in the window not in `permanentlyDownloadedIds` and not already in `existingLookaheadIds`.
    * Computes `evictTrackIds`: `existingLookaheadIds - retainedTrackIds`.
* **`DefaultLookaheadCacheCoordinator`:**
  * Uses a single-writer serial coroutine queue (`Mutex` / conflated channel) so rapid skips cancel stale in-flight reconciliations cleanly without orphan `.part` leaks.
  * Checks `ConnectivityObserver.currentTransport()`:
    * `NONE` -> skip pre-fetch (still run eviction of out-of-window tracks!).
    * `CELLULAR` + `wifiOnlyLookahead == true` -> skip pre-fetch without evicting existing lookahead tracks (`FR-3.4-04`).
    * `CELLULAR` + `wifiOnlyLookahead == false` -> pass `cellularStreamQuality` to `VerifiedStorageEngine.downloadAndVerify(track, StorageTier.LOOKAHEAD, quality)`.
    * `WIFI` / `OTHER` -> pass `offlineDownloadQuality`.
  * Defers file deletion if `evictTrackId == currentPlayingTrackId` until `PlaybackController.state` moves away (`BR-3.4-01`).
  * Binds as both `LookaheadCacheCoordinator` and `LookaheadCacheCleaner` in Koin (replacing `NoOpLookaheadCacheCleaner` from `3.3`).
* **UI Integration:**
  * `VerificationBadgeState` resolution priority across `TrackRow`, `MiniPlayerBar`, and `QueueBottomSheet`: `OFFLINE_VERIFIED` / `DOWNLOADING` / `FAILED` take precedence over `LOOKAHEAD_CACHED`.
  * Settings **Playback & Quality** adds **"Wi-Fi only lookahead caching"** switch (`default = false`), and **Storage & Cache** **"Clear Lookahead Cache"** invokes `LookaheadCacheCleaner.clearLookaheadCache()`.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
