# Implementation Plan: Scrobbling Sync & Settings

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.7`  
**Dependencies:** `1.4`, `2.6`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.2)

---

## 1. Architecture & File Map

```text
shared/
├── schemas/com.navifield.data.local.NavifieldDatabase/
│   └── 5.json                                # Exported Room v5 schema (final Milestone 2 DB version)
└── src/
    ├── commonMain/kotlin/com/navifield/
    │   ├── domain/
    │   │   ├── model/
    │   │   │   └── SyncQueueModels.kt        # StarItemType, PendingScrobble, PendingStarMutation
    │   │   └── repository/
    │   │       └── ScrobbleRepository.kt
    │   ├── data/
    │   │   ├── local/
    │   │   │   ├── NavifieldDatabase.kt      # version = 5, MIGRATION_4_5, updated ALL_NAVIFIELD_MIGRATIONS
    │   │   │   ├── entity/
    │   │   │   │   ├── PendingScrobbleEntity.kt
    │   │   │   │   └── PendingStarMutationEntity.kt
    │   │   │   └── dao/
    │   │   │       └── OfflineSyncQueueDao.kt
    │   │   ├── network/
    │   │   │   └── NavidromeFeedbackApi.kt   # /rest/scrobble, /rest/star, /rest/unstar
    │   │   ├── telemetry/
    │   │   │   └── ScrobbleTelemetryHook.kt  # PlaybackTelemetryHook forwarding 5s & completion scrobbles
    │   │   └── repository/
    │   │       ├── OfflineQueueFlusher.kt    # Extensible flusher interface for ReconnectSyncFlusher
    │   │       ├── DefaultScrobbleRepository.kt
    │   │       └── ReconnectSyncFlusher.kt   # App-scoped online-transition flusher + DisconnectCleaner
    │   ├── di/
    │   │   └── SharedModule.kt               # Binds NavidromeFeedbackApi, ScrobbleRepository, ScrobbleTelemetryHook, ReconnectSyncFlusher
    │   └── ui/settings/
    │       ├── ScrobblingSettingsSection.kt  # Reuses internal SettingsSectionCard: Switch + pending count + Flush Now
    │       ├── SettingsViewModel.kt          # Observes scrobblingEnabled & pendingScrobbleCount + flushNow()
    │       └── SettingsScreen.kt             # Wires default scrobblingSlot (still overridable in tests)
    ├── androidMain/kotlin/com/navifield/di/
    │   └── PlatformModule.android.kt         # Exposes OfflineSyncQueueDao
    ├── commonTest/
    │   ├── resources/fixtures/
    │   │   ├── scrobble_ok.json
    │   │   └── star_ok.json
    │   └── kotlin/com/navifield/data/
    │       ├── network/NavidromeFeedbackApiTest.kt
    │       └── repository/
    │           ├── DefaultScrobbleRepositoryTest.kt
    │           └── ReconnectSyncFlusherTest.kt
    └── androidHostTest/kotlin/com/navifield/
        ├── data/local/OfflineSyncQueueMigrationTest.kt
        └── ui/settings/ScrobblingSettingsUiTest.kt
androidApp/src/main/kotlin/com/navifield/app/
└── NavifieldApplication.kt                   # Starts ReconnectSyncFlusher.start() idempotently
```

---

## 2. Room v5 (`MIGRATION_4_5`) & Offline Scrobble Queue Design

* **Schema (`version = 5`):**
  * `pending_scrobbles`: `id` (`Long`, `@PrimaryKey(autoGenerate = true)`), `track_id` (`String`), `played_at_ms` (`Long`). Queries ordered `ORDER BY played_at_ms ASC, id ASC`.
  * `pending_star_mutations`: composite PK `(item_type, item_id)` (`TRACK` / `ALBUM`), `desired_starred` (`Boolean`), `updated_at_ms` (`Long`). Includes `deleteMutationIfTimestampMatches(itemType, itemId, updatedAtMs)` so `2.8` avoids optimistic toggle races.
  * Update `ALL_NAVIFIELD_MIGRATIONS` to include `MIGRATION_4_5` and export `5.json` so Milestone 3 (`3.1`) starts cleanly from `v5` with `MIGRATION_5_6`.
* **`NavidromeFeedbackApi`:**
  * Uses `HttpClient`, `SubsonicAuthSigner`, and `SubsonicErrorMapper` (mapping HTTP `401`/`403`, TLS errors, and Subsonic error codes cleanly into `DomainError`).
  * `scrobble(config, password, trackId, submission, timeEpochMs)`: `GET /rest/scrobble` with `id = trackId`, `submission = submission.toString()`, and optional `time = timeEpochMs.toString()`.
  * `star` / `unstar`: `GET /rest/star` or `/rest/unstar` with `id = itemId` (for `TRACK`) or `albumId = itemId` (for `ALBUM`).
* **`DefaultScrobbleRepository`:**
  * Persists `scrobbling_enabled` in `PREFERENCES_DATASTORE_QUALIFIER` (default `true`, `IOException -> emptyPreferences()` catch).
  * `flushPendingScrobbles()` runs under a `Mutex`, iterates chronological rows, deletes each row on `AppResult.Success` or `DomainError.ServerError(code = 70, ...)`, and aborts on first transient `NetworkUnavailable`/`TlsError`/`Unauthorized`/other `ServerError`.
* **`ReconnectSyncFlusher`:**
  * Observes `ConnectivityObserver.observeIsOnline()` inside `APP_BACKGROUND_SCOPE_QUALIFIER`; triggers `getAll<OfflineQueueFlusher>()` on `false -> true` transitions and on initial `true` if pending work exists.
  * Implements `DisconnectCleaner` (`PRIORITY_CANCEL_WORK`) to cancel any active flush job on Disconnect.

---

## 3. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
./gradlew :androidApp:assembleDebug
```
