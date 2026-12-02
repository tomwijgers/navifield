# Tasks: Album, Artist & Playlist Detail Screens

**Feature ID:** `1.6`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-1.6-01: Implement `CatalogDetailDao` and `RoomCatalogDetailRepository`**
  * **Commit unit:** Single commit on branch `feat/1.6-detail-screens-ui` (chained from `1.5`).
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/data/repository/RoomCatalogDetailRepositoryTest.kt` (Robolectric + in-memory Room) verifying:
      * `observeAlbumDetail` sorts multi-disc tracks strictly by `(discNumber, trackNumber)`, computes `totalDurationSec`, and emits `null` when the album is deleted.
      * `observeArtistDetail` returns all albums and tracks for the artist and emits `null` when absent.
      * `observePlaylistDetail` preserves `ServerPlaylistTrack.position` ordering, sets `PlaylistOrigin.SERVER`, and derives up to 4 distinct `collageCoverArtIds` when playlist `coverArtId` is `null`.
  * **Implementation:**
    * Create `AlbumDetail.kt`, `ArtistDetail.kt`, `PlaylistDetail.kt`, `CatalogDetailRepository.kt` in `commonMain/domain/`.
    * Create `CatalogDetailDao.kt` (registered on `NavifieldDatabase`) and `RoomCatalogDetailRepository.kt` in `commonMain/data/`, and bind in Koin.
  * **Acceptance Criteria Covered:** `FR-1.6-01`, `FR-1.6-02`, `FR-1.6-03`, `BR-1.6-01`, `AC-1.6-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-1.6-02: Implement `DurationFormatter`, `TrackRow`, and `PlaylistCollageArt` with accessibility & 200% font scale tests**
  * **Commit unit:** Single commit after `T-1.6-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/components/DurationFormatterTest.kt` testing `0:00`, `3:45`, and `1:02:09` formatting.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/components/TrackRowUiTest.kt` (Robolectric Compose UI) verifying:
      * Heart and `⋮` overflow touch bounds are `>= 48.dp x 48.dp` and disabled cleanly when callbacks are `null` (`BR-1.6-03`).
      * Active track uses `AccentPrimary` title tint; offline uncached track renders dimmed with `"Unavailable offline"` semantics (`BR-1.6-02`).
      * At `fontScale = 2.0f`, title and duration/action controls do not overlap.
  * **Implementation:**
    * Create `DurationFormatter.kt`, `TrackRow.kt`, and `PlaylistCollageArt.kt` in `commonMain/ui/components/`.
  * **Acceptance Criteria Covered:** `FR-1.6-04`, `BR-1.6-02`, `BR-1.6-03`, `AC-1.6-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-1.6-03: Implement Detail ViewModels, Album/Artist/Playlist Detail screens, and wire routes in `NavifieldApp`**
  * **Commit unit:** Single commit after `T-1.6-02`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/detail/DetailViewModelsTest.kt` testing `AlbumDetailViewModel`, `ArtistDetailViewModel`, and `PlaylistDetailViewModel` loading, live updates, `isOffline` propagation, and `NotFound` state on `null` emission.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/detail/DetailScreensUiTest.kt` verifying:
      * Multi-disc `AlbumDetailScreen` renders `Disc 1` / `Disc 2` headers, clickable Artist link, and disabled Milestone 1 Play/Shuffle/Download slots.
      * `ArtistDetailScreen` navigates to `AlbumDetail` and renders tracks.
      * `PlaylistDetailScreen` renders **Server** `OriginPill`, collage fallback, and ordered tracks, plus `"Item no longer in library"` Back state when deleted.
  * **Implementation:**
    * Create `AlbumDetailViewModel.kt`, `AlbumDetailScreen.kt`, `ArtistDetailViewModel.kt`, `ArtistDetailScreen.kt`, `PlaylistDetailViewModel.kt`, `PlaylistDetailScreen.kt` under `commonMain/ui/detail/`.
    * Register ViewModels in Koin and wire `albumDetailContent`, `artistDetailContent`, and `playlistDetailContent` in `NavifieldApp`.
  * **Acceptance Criteria Covered:** `FR-1.6-01`, `FR-1.6-02`, `FR-1.6-03`, `AC-1.6-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-1.6-01` through `T-1.6-03` completed with one commit per task.
- [ ] Verified Milestone 1 exit criteria in Airplane Mode (`Room` + `coverArtId` disk cache browsing/search/detail navigation).
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
