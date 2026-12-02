# Feature Specification: Design System & App Shell

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.2`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.1  
**Dependencies:** `1.1`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Implement `NavifieldTheme` (Dark & Light tokens, spacing, shapes, typography), reusable UI components (status badges, offline banner, loading/empty/error states), and the 3-tab Compose navigation shell with Onboarding and Settings routes.
* **In Scope:**
  * `NavifieldTheme` implementing all Dark (default) and Light semantic color tokens (`SurfacePrimary`, `SurfaceElevated`, `SurfaceInteractive`, `TextPrimary`, `TextSecondary`, `AccentPrimary`, `AccentSecondary`, `StatusError`) and both Dark and Light pairs (fill + foreground) for all 4 domain verification status tokens (`StatusOfflineVerified`, `StatusLookaheadCached`, `StatusDownloading`, `StatusVerificationFailed`) per `DESIGN_SYSTEM.md` v1.2.
  * `4.dp` spacing scale (`SpaceXS`..`SpaceXL`), shape tokens (`8.dp`/`12.dp` cover art, `CircleShape`), and `FontFamily.SansSerif` typography scale with mandatory `fontFeatureSettings = "tnum"` on `LabelMono` and adaptive `TitleTrack` line clamping (1 line at standard scale, up to 2 lines above `1.3x` font scale).
  * Reusable UI primitives: verification status badges (paired icon + color + `contentDescription`), global non-intrusive Offline Banner, Sync Progress Bar, Loading skeleton/spinner, Empty State, Retryable Error State, and `DomainError.toUserMessage()` user-facing copy mapper.
  * 3-tab bottom navigation shell (**Home**, **Search**, **Your Library**) powered by `navigation-compose` (`NavHost` + `rememberNavController()`) with type-safe `@Serializable` `AppRoute` destinations, reserved overlay slot above the bottom bar for the persistent Mini-Player, top-bar Settings navigation action, and Onboarding gate/edit route.
* **Out of Scope:**
  * Navidrome auth/Settings screen logic (`1.3`), catalog sync (`1.4`), Library/Search/Detail screen content (`1.5`, `1.6`), and Mini-Player UI (`2.3`).

## 2. User Flows & Functional Requirements

* **FR-1.2-01 (Theme & Token System):** The UI renders using `NavifieldTheme` with Dark Mode as the default presentation and seamless switching for `ThemeMode` (`DARK`, `LIGHT`, `SYSTEM`).
* **FR-1.2-02 (3-Tab Navigation Shell & Mini-Player Slot):** The root scaffold hosts **Home**, **Search**, and **Your Library** destinations in the bottom navigation bar, reserves an overlay slot above it for the Mini-Player, and routes unconfigured users directly to `AppRoute.Onboarding` (`1.3`).
* **FR-1.2-03 (Reusable State & Status Chrome):** Shared components provide consistent Offline Banner, Sync Progress indicator, Empty/Retryable Error views, `DomainError.toUserMessage()` mapping, and color-independent verification status badges across all screens.
* **FR-1.2-04 (WCAG AA+ Accessibility Baseline):** All interactive icon buttons, chips, and badges enforce minimum `48.dp x 48.dp` touch bounds, descriptive `contentDescription` strings, and clean layout up to 200% system font scale.

## 3. Domain Rules & Business Logic

* **BR-1.2-01 (No Raw Color or Spacing Literals):** Feature screens and shared components must reference `NavifieldTheme.colors`, `NavifieldTheme.spacing`, `NavifieldTheme.shapes`, and `NavifieldTheme.typography` exclusively.
* **BR-1.2-02 (Tabular Monospace Numerals):** `LabelMono` must apply `fontFeatureSettings = "tnum"` so durations and progress timestamps do not shift horizontally during playback.
* **BR-1.2-03 (Color Independence):** Every status badge (`StatusOfflineVerified`, `StatusLookaheadCached`, `StatusDownloading`, `StatusVerificationFailed`) must pair a distinct icon and `contentDescription` with its Dark/Light theme color token pair.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.ui.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable data class Onboarding(val isEditMode: Boolean = false) : AppRoute
    @Serializable data object Home : AppRoute
    @Serializable data object Search : AppRoute
    @Serializable data object Library : AppRoute
    @Serializable data object Settings : AppRoute
    @Serializable data class AlbumDetail(val albumId: String) : AppRoute
    @Serializable data class ArtistDetail(val artistId: String) : AppRoute
    @Serializable data class PlaylistDetail(val playlistId: String) : AppRoute
}

enum class VerificationBadgeState {
    NONE, DOWNLOADING, OFFLINE_VERIFIED, LOOKAHEAD_CACHED, VERIFICATION_FAILED
}
```

```kotlin
package com.navifield.ui.components

fun DomainError.toUserMessage(): String
```

```kotlin
package com.navifield.ui

@Composable
fun NavifieldApp(
    isServerConfigured: Boolean,
    themeMode: ThemeMode = ThemeMode.DARK,
    isOffline: Boolean = false,
    syncProgress: Float? = null,
    isSyncing: Boolean = false,
    miniPlayerSlot: (@Composable () -> Unit)? = null,
    onboardingContent: @Composable (isEditMode: Boolean, onConnected: () -> Unit, onNavigateBack: (() -> Unit)?) -> Unit = { _, _, _ -> ... },
    homeContent: @Composable (onOpenSettings: () -> Unit, onOpenAlbum: (String) -> Unit, onOpenPlaylist: (String) -> Unit) -> Unit = { _, _, _ -> ... },
    searchContent: @Composable (onOpenAlbum: (String) -> Unit, onOpenArtist: (String) -> Unit, onOpenPlaylist: (String) -> Unit) -> Unit = { _, _, _ -> ... },
    libraryContent: @Composable (onOpenAlbum: (String) -> Unit, onOpenArtist: (String) -> Unit, onOpenPlaylist: (String) -> Unit) -> Unit = { _, _, _ -> ... },
    settingsContent: @Composable (onNavigateBack: () -> Unit, onEditServer: () -> Unit, onDisconnected: () -> Unit) -> Unit = { _, _, _ -> ... },
    albumDetailContent: @Composable (albumId: String, onNavigateBack: () -> Unit, onOpenArtist: (String) -> Unit) -> Unit = { _, _, _ -> ... },
    artistDetailContent: @Composable (artistId: String, onNavigateBack: () -> Unit, onOpenAlbum: (String) -> Unit) -> Unit = { _, _, _ -> ... },
    playlistDetailContent: @Composable (playlistId: String, onNavigateBack: () -> Unit) -> Unit = { _, _ -> ... },
)
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Unconfigured App Launch** | App starts with `isServerConfigured = false`. | Root navigation routes directly to `AppRoute.Onboarding` without flashing empty library tabs first. |
| **System Font Scale at 200%** | User increases Android accessibility font scale to 200%. | `TitleTrack` allows up to 2 lines above `1.3x` scale; bottom nav labels and reusable banners wrap or ellipsize cleanly without overlapping adjacent controls. |
| **Error State Rendered** | Screen receives any `DomainError` variant. | Reusable `ErrorState` displays `error.toUserMessage()` (never raw exceptions) and a `48.dp+` Retry button. |

## 6. Acceptance Criteria

1. **AC-1.2-01 (Maps to FR-1.2-01, BR-1.2-01, BR-1.2-02):** Given `NavifieldTheme`, when inspected in Dark and Light modes, then all semantic and status tokens match `DESIGN_SYSTEM.md` v1.2 hex values and `LabelMono` specifies `tnum`.
2. **AC-1.2-02 (Maps to FR-1.2-02, FR-1.2-04):** Given the main shell is displayed, when switching between Home, Search, Library, and Settings, then navigation state updates cleanly, unconfigured launches start at Onboarding, and all interactive controls satisfy `48.dp x 48.dp` touch bounds.
3. **AC-1.2-03 (Maps to FR-1.2-03, BR-1.2-03):** Given each `VerificationBadgeState` and `DomainError`, when rendered in UI/unit tests, then each badge pairs distinct iconography, Dark/Light color tokens, and `contentDescription`, and every `DomainError` maps to a friendly non-empty message.
