# Implementation Plan: Local Listening Telemetry & Home Shelves

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.6`  
**Dependencies:** `1.4`, `1.5`, `2.2`, `2.3`, `2.4`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.2)

---

## 1. Architecture & File Map

```text
shared/
├── schemas/com.navifield.data.local.NavifieldDatabase/
│   └── 4.json                                # Exported Room v4 schema
└── src/
    ├── commonMain/kotlin/com/navifield/
    │   ├── domain/
    │   │   ├── model/
    │   │   │   └── TelemetryModels.kt        # QuickResumeType, PlaybackContainerContext, QuickResumeItem, TrackTelemetry
    │   │   └── repository/
    │   │       └── TelemetryRepository.kt
    │   ├── data/
    │   │   ├── telemetry/
    │   │   │   ├── TelemetrySessionTracker.kt    # Pure-Kotlin 5s play / >=80% or 240s completion / <20s skip tracker
    │   │   │   ├── PlaybackTelemetryHook.kt      # Extensible callback interface for 2.7 scrobbling
    │   │   │   ├── PlaybackTelemetryObserver.kt  # Bridges PlaybackController -> TelemetryRepository + hooks
    │   │   │   └── RoomTelemetryRepository.kt
    │   │   └── local/
    │   │       ├── NavifieldDatabase.kt          # version = 4, MIGRATION_3_4, updated ALL_NAVIFIELD_MIGRATIONS
    │   │       ├── entity/
    │   │       │   ├── TrackTelemetryEntity.kt
    │   │       │   └── ContainerRecencyEntity.kt
    │   │       └── dao/
    │   │           ├── TelemetryDao.kt
    │   │           └── CatalogQueryDao.kt        # Upgrades observeAlbumsByRecents & observePlaylistsByRecents via container_recency
    │   ├── di/
    │   │   └── SharedModule.kt                   # Binds TelemetryRepository, PlaybackTelemetryObserver (+ DisconnectCleaner)
    │   └── ui/
    │       ├── components/
    │       │   └── MediaCards.kt                 # Adds QuickResumeTile & TrackCard
    │       ├── player/
    │       │   └── PlayerViewModel.kt            # Accepts optional PlaybackContainerContext on playTracks
    │       ├── home/
    │       │   ├── HomeViewModel.kt              # Adds Quick-Resume, Most Played, Recently Played (+ Favorites/AI slots)
    │       │   └── HomeScreen.kt                 # 2-col Quick-Resume row pairs + horizontal discovery carousels
    │       └── NavifieldRoot.kt                  # Passes PlaybackContainerContext from Detail screens & onPlayTrack to Home
    ├── androidMain/kotlin/com/navifield/di/
    │   └── PlatformModule.android.kt             # Exposes TelemetryDao
    ├── commonTest/kotlin/com/navifield/
    │   ├── data/telemetry/TelemetrySessionTrackerTest.kt
    │   └── ui/home/HomeViewModelTest.kt          # Updated for Quick-Resume, Most Played, Recently Played
    └── androidHostTest/kotlin/com/navifield/
        ├── data/local/TelemetryMigrationAndDaoTest.kt
        └── ui/home/HomeDiscoveryShelvesUiTest.kt
androidApp/src/main/kotlin/com/navifield/app/
└── NavifieldApplication.kt                       # Starts PlaybackTelemetryObserver.start() idempotently
```

---

## 2. Telemetry State Machine, Room v4 (`MIGRATION_3_4`), & Home Shelves

* **Pure-Kotlin `TelemetrySessionTracker`:**
  * Tracks active `(sessionTrackId, playRecorded, completionRecorded)` for the current playback session.
  * When `positionMs >= 5_000L` while `Playing` and `!playRecorded`: marks `playRecorded = true` and emits `PlayStarted`.
  * When `durationMs > 0 && (positionMs >= (durationMs * 0.80) || positionMs >= 240_000L)` (or `PlaybackEvent.TrackCompleted`) and `!completionRecorded`: marks `completionRecorded = true` and emits `TrackCompleted` once per session (`BR-2.6-02`).
  * On `PlaybackEvent.EarlySkip(trackId, elapsedMs)` where `elapsedMs < 20_000L`: emits `EarlySkip(trackId, elapsedMs)`.
  * Resets session flags only when `currentTrack.id` changes or a new `TrackStarted` begins.
* **Room v4 (`MIGRATION_3_4`):**
  * `track_telemetry`: `track_id` (PK), `play_count`, `completed_play_count`, `skip_count`, `last_played_at_ms`.
  * `container_recency`: `(container_id, container_type)` composite PK, `last_played_at_ms`.
  * `RoomTelemetryRepository.observeQuickResume(limit = 6)` joins `container_recency` with `albums` / `server_playlists` (extended with `local_playlists` in `4.1`) so deleted server containers never appear.
  * `CatalogQueryDao.observeAlbumsByRecents()` & `observePlaylistsByRecents()` use `LEFT JOIN container_recency` + `ORDER BY COALESCE(cr.last_played_at_ms, al.created_at_ms) DESC` so `LibrarySort.RECENTS` prioritizes recently played containers while preserving existing fallback sorting when unplayed.
  * Register `TelemetryDao.clearAll()` inside `AndroidDisconnectCleaner` (via `database.clearAllTables()`) and bind `PlaybackTelemetryObserver` as `DisconnectCleaner` (`PRIORITY_CANCEL_WORK`).
* **Container Context & `PlaybackTelemetryObserver`:**
  * `PlayerViewModel.playTracks(tracks, startIndex, shuffle, containerContext: PlaybackContainerContext? = null)` forwards `containerContext` to `PlaybackTelemetryObserver.setActiveContainer(context)`. When `PlayStarted` fires at 5s, `PlaybackTelemetryObserver` records container recency using `activeContainer` (if set, e.g., `SERVER_PLAYLIST` or `ALBUM`), otherwise falling back to `QuickResumeType.ALBUM` with `currentTrack.albumId`.
  * Started idempotently once from `NavifieldApplication.onCreate()`.
* **Home Discovery Shelves (`HomeScreen`):**
  * **Quick-Resume 2-column grid:** Rendered using `state.quickResumeItems.chunked(2)` inside `HomeScreen`'s `verticalScroll` `Column` (each pair in a `Row(horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM))` with `weight(1f)` `QuickResumeTile`s and a `Spacer(weight(1f))` for odd item counts) — avoiding `LazyVerticalGrid` inside `verticalScroll` which fails Compose height measurement.
  * Horizontal `LazyRow` carousels for **Recently Added**, **Most Played** (`TrackCard`), **Recently Played** (`TrackCard`), and **Server Playlists** (plus optional slots for **Favorites** `2.8` and **AI Mixes** `5.3`). Shelves with 0 items hide cleanly.
  * `HomeViewModel` injects `telemetryRepository: TelemetryRepository` (and keeps backwards-compatible test coverage in `HomeViewModelTest`).

---

## 3. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
./gradlew :androidApp:assembleDebug
```
