# Implementation Plan: Album, Artist & Playlist Detail Screens

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.6`  
**Dependencies:** `1.2`, `1.4`, `1.5`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   ├── AlbumDetail.kt
│   │   │   ├── ArtistDetail.kt
│   │   │   └── PlaylistDetail.kt
│   │   └── repository/
│   │       └── CatalogDetailRepository.kt
│   ├── data/
│   │   ├── local/dao/
│   │   │   └── CatalogDetailDao.kt           # Room Flow queries for Album, Artist, Playlist + ordered tracks
│   │   └── repository/
│   │       └── RoomCatalogDetailRepository.kt
│   └── ui/
│       ├── components/
│       │   ├── DurationFormatter.kt          # pure-Kotlin mm:ss / h:mm:ss formatter for LabelMono (tnum)
│       │   ├── TrackRow.kt                   # reusable track row with accessible 48.dp+ slots & offline dimming
│       │   └── PlaylistCollageArt.kt         # single coverArtId or 2x2 collage fallback
│       └── detail/
│           ├── AlbumDetailViewModel.kt
│           ├── AlbumDetailScreen.kt
│           ├── ArtistDetailViewModel.kt
│           ├── ArtistDetailScreen.kt
│           ├── PlaylistDetailViewModel.kt
│           └── PlaylistDetailScreen.kt
├── commonTest/kotlin/com/navifield/ui/
│   ├── components/DurationFormatterTest.kt
│   └── detail/DetailViewModelsTest.kt
└── androidHostTest/kotlin/com/navifield/
    ├── data/repository/RoomCatalogDetailRepositoryTest.kt
    └── ui/
        ├── components/TrackRowUiTest.kt       # 200% font scale + 48.dp touch bounds + offline dimming
        └── detail/DetailScreensUiTest.kt
```

---

## 2. Data & Reactive Query Design

* **`RoomCatalogDetailRepository`:**
  * `observeAlbumDetail(albumId)`: combines `observeAlbumById(albumId)` and `observeTracksByAlbum(albumId)` (`ORDER BY disc_number ASC, track_number ASC, title COLLATE NOCASE ASC`); emits `null` if album is deleted during background sync.
  * `observeArtistDetail(artistId)`: combines `observeArtistById(artistId)`, `observeAlbumsByArtist(artistId)` (`ORDER BY year DESC, title COLLATE NOCASE ASC`), and `observeTracksByArtist(artistId)`; emits `null` if artist is missing.
  * `observePlaylistDetail(playlistId)`: combines `observePlaylistById(playlistId)` and `observeTracksForPlaylist(playlistId)` (`INNER JOIN server_playlist_tracks ... ORDER BY position ASC`); computes `collageCoverArtIds` as up to 4 distinct non-null `track.coverArtId` values when `playlist.coverArtId == null`.

---

## 3. UI Component Design (`TrackRow` & Detail Screens)

* **`TrackRow` (`commonMain/ui/components/TrackRow.kt`):**
  * Parameters: `track: Track`, `trackNumberLabel: String?`, `isActive: Boolean`, `isOffline: Boolean`, `isLocallyAvailable: Boolean`, `verificationState: VerificationBadgeState`, `onClick: (() -> Unit)? = null`, `onToggleFavorite: (() -> Unit)? = null`, `onOverflowClick: (() -> Unit)? = null`.
  * Offline visual cue (`BR-1.6-02`): when `isOffline && !isLocallyAvailable`, applies subtle dimmed alpha (`0.45f`) on title/subtitle and renders an accessible `"Unavailable offline"` semantics state description.
  * Typography: `TitleTrack` uses `NavifieldTheme.typography.titleTrack` (`AccentPrimary` when `isActive == true`, `maxLines = titleTrackMaxLines(LocalDensity.current.fontScale)`, `TextOverflow.Ellipsis`), `BodySubtitle`, and `LabelMono` (`tnum`) formatted duration.
  * Unwired Milestone 1 action slots (`BR-1.6-03`): Heart (`IconButton` with `"Add to favorites"` / `"Remove from favorites"`) and Overflow (`IconButton` with `"Track options"`) always occupy `sizeIn(minWidth = 48.dp, minHeight = 48.dp)` and set `enabled = (callback != null)`.
* **Detail Screens:**
  * **AlbumDetailScreen:** Hero `CoverArtImage` (`HERO` bucket, `8.dp` rounded via `NavifieldTheme.shapes.coverArt`), `DisplayHeader` (max 2 lines ellipsis), clickable Artist link (`>= 48.dp` min height) navigating to `ArtistDetail(album.artistId)`, metadata summary (`year • genre • N songs • totalDuration`), action row (**Play** FAB, **Shuffle**, **Download Offline** disabled when unwired in M1), and track list grouped by `Disc X` headers whenever `tracks.maxOfOrNull { it.discNumber } ?: 1 > 1`.
  * **ArtistDetailScreen:** Artist header + `CoverArtImage`, Albums section (navigating to `AlbumDetail(album.id)`), and Tracks section using `TrackRow`.
  * **PlaylistDetailScreen:** Hero `PlaylistCollageArt`, `DisplayHeader`, **Server** `OriginPill`, track count + total duration, action row (Play/Shuffle/Download slots), and ordered `TrackRow` list.
  * **Missing Item State:** When `DetailViewModel` observes `null` after loading, displays `EmptyState("Item no longer in library", actionLabel = "Go Back", onAction = onNavigateBack)`.

---

## 4. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug
```
