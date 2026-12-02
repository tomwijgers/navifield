# Implementation Plan: Local Listening Telemetry & Home Shelves

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.4`  
**Dependencies:** `1.4`, `1.5`, `2.1`, `2.2`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   └── TelemetryModels.kt            # QuickResumeType, QuickResumeItem, TrackTelemetry
│   │   └── repository/
│   │       └── TelemetryRepository.kt
│   ├── data/
│   │   ├── telemetry/
│   │   │   ├── TelemetrySessionTracker.kt    # Pure-Kotlin 5s play / >=80% or 240s completion / <20s skip tracker
│   │   │   ├── PlaybackTelemetryObserver.kt  # Bridges PlaybackController -> TelemetryRepository
│   │   │   └── RoomTelemetryRepository.kt
│   │   └── local/
│   │       ├── NavifieldDatabase.kt          # version = 4 with MIGRATION_3_4
│   │       ├── entity/
│   │       │   ├── TrackTelemetryEntity.kt
│   │       │   └── ContainerRecencyEntity.kt
│   │       └── dao/
│   │           └── TelemetryDao.kt
│   └── ui/home/
│       ├── HomeViewModel.kt                  # Adds Quick-Resume, Most Played, Recently Played (+ Favorites/AI slots)
│       └── HomeScreen.kt                     # 2-col Quick-Resume grid + horizontal discovery carousels
├── commonTest/kotlin/com/navifield/data/telemetry/
│   └── TelemetrySessionTrackerTest.kt
└── androidUnitTest/kotlin/com/navifield/
    ├── data/local/TelemetryMigrationAndDaoTest.kt
    └── ui/home/HomeDiscoveryShelvesUiTest.kt
```

---

## 2. Telemetry State Machine & Room v4 (`MIGRATION_3_4`)

* **Pure-Kotlin `TelemetrySessionTracker`:**
  * Tracks active `(sessionTrackId, playRecorded, completionRecorded)` for the current playback session.
  * When `positionMs >= 5_000L` while `Playing` and `!playRecorded`: marks `playRecorded = true` and emits `PlayStarted`.
  * When `durationMs > 0 && (positionMs >= (durationMs * 0.80) || positionMs >= 240_000L)` (or `PlaybackEvent.TrackCompleted`) and `!completionRecorded`: marks `completionRecorded = true` and emits `TrackCompleted` once per session (`BR-2.4-02`).
  * On `PlaybackEvent.EarlySkip(trackId, elapsedMs)` where `elapsedMs < 20_000L`: emits `EarlySkip(trackId, elapsedMs)`.
  * Resets session flags only when `currentTrack.id` changes or a new `TrackStarted` begins.
* **Room v4 (`MIGRATION_3_4`):**
  * `track_telemetry`: `track_id` (PK), `play_count`, `completed_play_count`, `skip_count`, `last_played_at_ms`.
  * `container_recency`: `(container_id, container_type)` composite PK, `last_played_at_ms`.
  * `RoomTelemetryRepository.observeQuickResume(limit = 6)` joins `container_recency` with `albums` / `server_playlists` (and later `local_playlists` in `4.1`) so deleted server containers never appear.
  * Register `TelemetryDao.clearAll()` inside `DisconnectCleaner` (`1.3`).
* **Home Discovery Shelves (`HomeScreen`):**
  * 2-column compact Quick-Resume grid (up to 6 items, `CoverArtImage(THUMB)`, title, tappable -> opens detail or plays).
  * Horizontal carousels for **Recently Added**, **Most Played**, **Recently Played**, and **Server Playlists** (plus extension slots for **Favorites** `2.5` and **AI Mixes** `5.3`). Shelves with 0 items hide cleanly.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
