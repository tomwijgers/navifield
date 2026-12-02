# Tasks: Scrobbling & Favorites Sync

**Feature ID:** `2.5`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-2.5-01: Upgrade `NavifieldDatabase` to v5 (`MIGRATION_4_5`) and implement `NavidromeFeedbackApi`**
  * **Commit unit:** Single commit on branch `feat/2.5-scrobbling-and-favorites-sync` (chained from `2.4`).
  * **Tests First:**
    * Add saved JSON fixtures `scrobble_ok.json` and `star_ok.json` under `shared/src/commonTest/resources/fixtures/`.
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/local/OfflineSyncQueueMigrationTest.kt` verifying `MIGRATION_4_5` creates `pending_scrobbles` and `pending_star_mutations`, `@Upsert` coalesces `(itemType, itemId)`, and `PendingScrobble` queries preserve chronological order.
    * Add `MockEngine` API test verifying `/rest/scrobble`, `/rest/star`, and `/rest/unstar` query parameters (`submission`, `time`, `id`, `albumId`) and error mapping.
  * **Implementation:**
    * Create `SyncQueueModels.kt`, `ScrobbleRepository.kt`, `FavoritesRepository.kt` in `commonMain/domain/`.
    * Create `PendingScrobbleEntity.kt`, `PendingStarMutationEntity.kt`, `OfflineSyncQueueDao.kt`, `NavidromeFeedbackApi.kt`, and update `NavifieldDatabase.kt` (`version = 5`, `MIGRATION_4_5`).
  * **Acceptance Criteria Covered:** `FR-2.5-01`, `FR-2.5-02`, `BR-2.5-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.5-02: Implement `DefaultScrobbleRepository` and `ReconnectSyncFlusher`**
  * **Commit unit:** Single commit after `T-2.5-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/repository/DefaultScrobbleRepositoryTest.kt` verifying:
      * Offline completion queues 1 `PendingScrobble` row (`BR-2.5-01`).
      * `flushPendingScrobbles()` sends rows chronologically and stops cleanly on network failure without deleting unsent rows.
      * When `scrobblingEnabled == false`, neither API calls nor `PendingScrobble` rows occur.
  * **Implementation:**
    * Create `DefaultScrobbleRepository.kt` (DataStore-persisted toggle, default `true`), `ReconnectSyncFlusher.kt`, hook into `PlaybackTelemetryObserver`, and register in Koin (plus `DisconnectCleaner`).
  * **Acceptance Criteria Covered:** `FR-2.5-01`, `FR-2.5-03`, `BR-2.5-01`, `AC-2.5-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.5-03: Implement `DefaultFavoritesRepository` and `FavoritesPreSyncHook`**
  * **Commit unit:** Single commit after `T-2.5-02`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/repository/DefaultFavoritesRepositoryTest.kt` verifying:
      * Optimistic `isStarred` Room toggle updates immediately while offline.
      * Rapid toggle star -> unstar -> star offline coalesces to a single `PendingStarMutation` (`BR-2.5-02`).
      * `FavoritesPreSyncHook` flushes pending mutations prior to `getStarred2` sync.
  * **Implementation:**
    * Create `DefaultFavoritesRepository.kt` and `FavoritesPreSyncHook.kt`, replacing the no-op `PreSyncFavoritesHook` in Koin.
  * **Acceptance Criteria Covered:** `FR-2.5-02`, `BR-2.5-02`, `AC-2.5-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.5-04: Wire Heart/Favorite toggles, Home Favorites carousel, and Settings Scrobbling section**
  * **Commit unit:** Single commit after `T-2.5-03`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/FavoritesAndScrobblingUiTest.kt` verifying:
      * `FavoriteHeartButton` maintains `>= 48.dp x 48.dp` touch bounds and `"Add to favorites"` / `"Remove from favorites"` `contentDescription` on Mini-Player, Now Playing, and `TrackRow`.
      * Home **Favorites** carousel renders starred albums/tracks.
      * Settings **Scrobbling** section displays toggle, pending count, and manual Flush button.
  * **Implementation:**
    * Create `FavoriteHeartButton.kt` and `ScrobblingSettingsSection.kt`.
    * Wire Heart handlers into `MiniPlayerBar`, `NowPlayingSheet`, `AlbumDetailScreen`, `ArtistDetailScreen`, `PlaylistDetailScreen`, `HomeScreen` (**Favorites** carousel), and `SettingsScreen`.
  * **Acceptance Criteria Covered:** `FR-2.5-02`, `FR-2.5-03`, `AC-2.5-01`, `AC-2.5-02`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-2.5-01` through `T-2.5-04` completed with one commit per task.
- [ ] Confirmed `PendingStarMutation` coalesces per `(itemType, itemId)` and Heart buttons meet `>= 48.dp` WCAG bounds.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
