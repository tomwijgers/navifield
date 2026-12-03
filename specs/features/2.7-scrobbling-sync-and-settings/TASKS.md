# Tasks: Scrobbling Sync & Settings

**Feature ID:** `2.7`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.2)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-2.7-01: Upgrade `NavifieldDatabase` to v5 (`MIGRATION_4_5`) and implement `NavidromeFeedbackApi`**
  * **Commit unit:** Single commit on branch `feat/2.7-scrobbling-sync-and-settings` (chained from `2.6`).
  * **Tests First:**
    * Add saved JSON fixtures `scrobble_ok.json` and `star_ok.json` under `shared/src/commonTest/resources/fixtures/`.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/data/local/OfflineSyncQueueMigrationTest.kt` verifying `MIGRATION_4_5` creates `pending_scrobbles` and `pending_star_mutations`, `@Upsert` coalesces `(itemType, itemId)`, compare-and-delete (`deleteMutationIfTimestampMatches`) works, and `PendingScrobble` queries preserve chronological order.
    * Create `shared/src/commonTest/kotlin/com/navifield/data/network/NavidromeFeedbackApiTest.kt` (`MockEngine`) verifying `/rest/scrobble`, `/rest/star`, and `/rest/unstar` query parameters (`submission`, `time`, `id`, `albumId`) and `SubsonicErrorMapper` error mapping.
  * **Implementation:**
    * Create `SyncQueueModels.kt` in `commonMain/domain/model/`.
    * Create `PendingScrobbleEntity.kt`, `PendingStarMutationEntity.kt`, `OfflineSyncQueueDao.kt`, `NavidromeFeedbackApi.kt`, update `NavifieldDatabase.kt` (`CURRENT_VERSION = 5`, `MIGRATION_4_5`, `ALL_NAVIFIELD_MIGRATIONS`), expose `OfflineSyncQueueDao` in `PlatformModule.android.kt`, and commit exported `5.json`.
  * **Acceptance Criteria Covered:** `FR-2.7-01`, `AC-2.7-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-2.7-02: Implement `DefaultScrobbleRepository`, `ScrobbleTelemetryHook`, and `ReconnectSyncFlusher`**
  * **Commit unit:** Single commit after `T-2.7-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/repository/DefaultScrobbleRepositoryTest.kt` verifying:
      * Offline completion queues 1 `PendingScrobble` row (`BR-2.7-01`) while `submitNowPlaying` queues 0 rows (`BR-2.7-02`).
      * `flushPendingScrobbles()` sends rows chronologically, drops poison code `70` rows (`BR-2.7-04`), and stops cleanly on network failure without deleting unsent rows.
      * When `scrobblingEnabled == false`, neither API calls nor `PendingScrobble` rows occur (`BR-2.7-03`).
    * Create `shared/src/commonTest/kotlin/com/navifield/data/repository/ReconnectSyncFlusherTest.kt` verifying online transition triggers flushers and `DisconnectCleaner` cancels in-flight flushes.
  * **Implementation:**
    * Create `ScrobbleRepository.kt` in `commonMain/domain/repository/`.
    * Create `OfflineQueueFlusher.kt`, `DefaultScrobbleRepository.kt`, `ScrobbleTelemetryHook.kt`, and `ReconnectSyncFlusher.kt`.
    * Bind in `SharedModule.kt` (passing `PlaybackTelemetryHook` list to `PlaybackTelemetryObserver`) and start `ReconnectSyncFlusher.start()` idempotently in `NavifieldApplication.kt`.
  * **Acceptance Criteria Covered:** `FR-2.7-01`, `BR-2.7-01`, `BR-2.7-02`, `BR-2.7-03`, `BR-2.7-04`, `AC-2.7-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-2.7-03: Implement `ScrobblingSettingsSection` and Settings integration**
  * **Commit unit:** Single commit after `T-2.7-02`.
  * **Tests First:**
    * Update `SettingsViewModelTest.kt` and `KoinGraphTest.kt` for `ScrobbleRepository` integration.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/settings/ScrobblingSettingsUiTest.kt` verifying `Switch` (`>= 48.dp`), `LabelMono` (`tnum`) pending scrobble count, and **Flush Now** action button.
  * **Implementation:**
    * Create `ScrobblingSettingsSection.kt` (reusing `internal SettingsSectionCard`), update `SettingsViewModel.kt` and `SettingsScreen.kt`.
  * **Acceptance Criteria Covered:** `FR-2.7-02`, `AC-2.7-02`.
  * **Verification Gate:**
    ```bash
    ./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
    ./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
    ./gradlew :androidApp:assembleDebug
    ```

---

## Feature Completion Checklist
- [ ] All tasks `T-2.7-01` through `T-2.7-03` completed with one commit per task.
- [ ] Confirmed Room v5 schema (`5.json`) is exported/committed and `OfflineSyncQueueDao.clearAll()` runs on Disconnect.
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest`, `./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest`, `./gradlew :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
