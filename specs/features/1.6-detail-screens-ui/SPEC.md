# Feature Specification: Album, Artist & Playlist Detail Screens

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.6`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.1  
**Dependencies:** `1.2`, `1.4`, `1.5`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Implement the **Album Detail**, **Artist Detail**, and **Playlist Detail** screens backed by reactive Room `Flow` queries, ready for playback, favorite, and offline download integrations in subsequent milestones.
* **In Scope:**
  * **Album Detail** screen: hero cover art (`8.dp` rounded), album title (`DisplayHeader`), artist link (navigates to Artist Detail), release year/genre/track-count/duration metadata, primary **Play** FAB & **Shuffle** toggle slots, **Download Offline** slot, and ordered track list (grouped by `discNumber` when multi-disc).
  * **Artist Detail** screen: artist header, album grid/list (navigates to Album Detail), and top/all tracks list.
  * **Playlist Detail** screen: hero art (single `coverArtId` or 2x2 collage fallback from `collageCoverArtIds`), playlist title, origin pill (**Server** via `PlaylistOrigin.SERVER` in Milestone 1; extended with **Local** / **AI** & **Extend Playlist** in Milestones 4–5), Play/Shuffle/Download slots, and ordered track rows.
  * Reusable `TrackRow` component supporting track number, `TitleTrack` (`AccentPrimary` when active), `BodySubtitle`, `LabelMono` (`tnum`) duration, verification badge slot, Heart slot, `⋮` overflow menu slot (`>= 48.dp` touch target), and dimmed unavailable-offline styling hook.
  * `CatalogDetailRepository` reading Album, Artist, and Playlist detail views from Room.
* **Out of Scope:**
  * Wiring Play/Shuffle/Queue actions (`2.1`–`2.3`), Heart mutation (`2.5`), offline file download actions (`3.2`), and local playlist editing (`4.1`).

## 2. User Flows & Functional Requirements

* **FR-1.6-01 (Album Detail Navigation & Multi-Disc Grouping):** Tapping any album on Home, Search, Library, or Artist Detail opens `AlbumDetail` showing cover art, metadata, and tracks sorted by `(discNumber, trackNumber)` with disc headers when `max(discNumber) > 1`.
* **FR-1.6-02 (Artist Detail Navigation):** Tapping any artist opens `ArtistDetail` listing all synced albums and tracks by that artist offline.
* **FR-1.6-03 (Playlist Detail View):** Tapping any server playlist opens `PlaylistDetail` showing its **Server** origin pill, hero cover art or collage, track count, total duration, and ordered track rows.
* **FR-1.6-04 (Reusable Accessible Track Row):** Track rows display title, artist/album subtitle, `LabelMono` duration, and `48.dp x 48.dp` touch targets for overflow (`⋮`) and Heart actions, scaling cleanly up to 200% font size.

## 3. Domain Rules & Business Logic

* **BR-1.6-01 (Reactive Detail Observation):** Detail screens must observe Room `Flow`s so updates from sync (`1.4`), favorites (`2.5`), or downloads (`3.2`) reflect live without manual screen reload.
* **BR-1.6-02 (Offline Availability Visual Cue):** When `isOffline == true` and a track lacks a verified local/lookahead file, the track row renders dimmed with an accessible inline state rather than looking silently clickable like an available offline track.
* **BR-1.6-03 (Milestone 1 Unwired Action Slot Semantics):** Action callbacks for Play FAB, Shuffle, Download Offline, Heart, and `⋮` overflow are nullable (`(() -> Unit)? = null`). When `null` in Milestone 1, the controls remain rendered as disabled (`enabled = false`) with full `>= 48.dp x 48.dp` bounds and descriptive `contentDescription` labels so layout and accessibility are verified immediately without dead/misleading taps.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

data class AlbumDetail(
    val album: Album,
    val tracks: List<Track>,
    val totalDurationSec: Int
)

data class ArtistDetail(
    val artist: Artist,
    val albums: List<Album>,
    val tracks: List<Track>
)

data class PlaylistDetail(
    val id: String,
    val name: String,
    val coverArtId: String?,
    val collageCoverArtIds: List<String>,
    val origin: PlaylistOrigin,
    val tracks: List<Track>,
    val totalDurationSec: Int
)
```

```kotlin
package com.navifield.domain.repository

interface CatalogDetailRepository {
    fun observeAlbumDetail(albumId: String): Flow<AlbumDetail?>
    fun observeArtistDetail(artistId: String): Flow<ArtistDetail?>
    fun observePlaylistDetail(playlistId: String): Flow<PlaylistDetail?>
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Item Deleted During Background Sync** | User is viewing an Album, Artist, or Playlist Detail screen when sync removes that item. | `observe*Detail` emits `null`; screen shows concise "Item no longer in library" Empty/Error state with a back action instead of crashing. |
| **Very Long Track / Album Titles** | Track or album title is long at up to 200% font scale. | `DisplayHeader` clamps to 2 lines with ellipsis; `TitleTrack` uses 1 line at standard scale (`<= 1.3x`) and expands up to 2 lines with ellipsis above `1.3x` without overlapping duration or `⋮` button. |

## 6. Acceptance Criteria

1. **AC-1.6-01 (Maps to FR-1.6-01, FR-1.6-02, FR-1.6-03):** Given synced multi-disc albums, artists, and playlists in Room, when navigating to Album, Artist, and Playlist Detail screens in Airplane Mode, then all metadata, artwork/collage, origin pill, and ordered tracks render accurately.
2. **AC-1.6-02 (Maps to FR-1.6-04, BR-1.6-02, BR-1.6-03):** Given `TrackRow` tested at 200% font scale and offline-dimmed state, then touch targets remain `>= 48.dp x 48.dp`, unwired Milestone 1 slots are disabled cleanly, and no text overlaps action icons.
