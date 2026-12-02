# Tasks: Client-Local Playlists

**Feature ID:** `4.1`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-4.1-01: Upgrade `NavifieldDatabase` to v8 (`MIGRATION_7_8`) and implement `RoomLocalPlaylistRepository`**
  * **Commit unit:** Single commit on branch `feat/4.1-local-playlists` (chained from Milestone 3).
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/data/local/LocalPlaylistMigrationAndRepoTest.kt` (Robolectric + Room) verifying:
      * `MIGRATION_7_8` creates `local_playlists` and `local_playlist_tracks`.
      * Create, rename, addTracks, reorderTrack, removeTrack, `saveQueueAsLocalPlaylist`, and deletePlaylist persist accurately with zero Navidrome network dependencies (`BR-4.1-01`).
      * Deleting 1 of 5 tracks from `tracks` causes `observeLocalPlaylistEntries` to emit the 4 surviving tracks cleanly in order (`BR-4.1-02`).
      * Blank playlist names are rejected (`BR-4.1-03`).
  * **Implementation:**
    * Create `LocalPlaylistModels.kt`, `LocalPlaylistRepository.kt` in `commonMain/domain/`.
    * Create `LocalPlaylistEntity.kt`, `LocalPlaylistTrackEntity.kt`, `LocalPlaylistDao.kt`, `RoomLocalPlaylistRepository.kt`, update `NavifieldDatabase.kt` (`version = 8`, `MIGRATION_7_8`), and wire Koin + `DisconnectCleaner`.
  * **Acceptance Criteria Covered:** `FR-4.1-01`, `FR-4.1-02`, `BR-4.1-01`, `BR-4.1-02`, `BR-4.1-03`, `AC-4.1-01`, `AC-4.1-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-4.1-02: Unify `CatalogQueryRepository`, `CatalogDetailRepository`, and `PlaylistTrackIdResolver` for local playlists**
  * **Commit unit:** Single commit after `T-4.1-01`.
  * **Tests First:**
    * Update `RoomCatalogQueryRepositoryTest` and `RoomCatalogDetailRepositoryTest` to verify `LOCAL` and `LOCAL_AI` playlists appear in `LibraryFilter.PLAYLISTS`, `Search`, `observePlaylistDetail`, and `UnifiedPlaylistTrackIdResolver`.
    * Verify `deletePlaylist` unpins `DownloadPin`s cleanly without deleting shared tracks pinned by other albums/playlists (`AC-4.1-02`).
  * **Implementation:**
    * Update `RoomCatalogQueryRepository.kt`, `RoomCatalogDetailRepository.kt`, and replace `ServerPlaylistTrackIdResolver` with `UnifiedPlaylistTrackIdResolver.kt` in Koin.
  * **Acceptance Criteria Covered:** `FR-4.1-03`, `AC-4.1-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-4.1-03: Build Create/Rename/Add-to-Playlist dialogs, Library `+` CTA, and Queue "Save as Local Playlist"**
  * **Commit unit:** Single commit after `T-4.1-02`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/library/LocalPlaylistDialogsAndValidationTest.kt` testing blank-name guard (`BR-4.1-03`).
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/ui/LocalPlaylistUiTest.kt` verifying `+` create dialog in `LibraryScreen`, `"Add to Local Playlist"` in `TrackOverflowMenu`, and **"Save Queue as Local Playlist"** in `QueueBottomSheet`.
  * **Implementation:**
    * Create `LocalPlaylistDialogs.kt` and wire into `LibraryScreen`, `TrackOverflowMenu`, and `QueueBottomSheet`.
  * **Acceptance Criteria Covered:** `FR-4.1-01`, `FR-4.1-02`, `BR-4.1-03`, `AC-4.1-01`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-4.1-04: Add Local origin pill and edit/reorder/remove/download controls to `PlaylistDetailScreen`**
  * **Commit unit:** Single commit after `T-4.1-03`.
  * **Tests First:**
    * Extend `LocalPlaylistUiTest.kt` verifying `PlaylistDetailScreen` renders **Server** vs **Local** `OriginPill`, drag-reorder/remove/rename/delete on `LOCAL` playlists (hidden on `SERVER` playlists), and **Download Offline** works on `LOCAL` playlists.
  * **Implementation:**
    * Update `PlaylistDetailViewModel.kt` and `PlaylistDetailScreen.kt`.
  * **Acceptance Criteria Covered:** `FR-4.1-01`, `FR-4.1-03`, `AC-4.1-02`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-4.1-01` through `T-4.1-04` completed with one commit per task.
- [ ] Confirmed zero Navidrome server playlist mutation calls (`createPlaylist` / `updatePlaylist`) exist anywhere in the codebase.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
