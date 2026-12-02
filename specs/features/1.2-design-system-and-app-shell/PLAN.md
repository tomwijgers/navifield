# Implementation Plan: Design System & App Shell

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.2`  
**Dependencies:** `1.1`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

All design tokens, reusable components, navigation routes, and shell composables live inside `:shared` (`commonMain/ui`), with `:androidApp` hosting `NavifieldApp(...)` inside `MainActivity`.

```text
shared/src/
├── commonMain/kotlin/com/navifield/ui/
│   ├── theme/
│   │   ├── NavifieldColors.kt        # Dark & Light color schemes + verification badge pairs
│   │   ├── NavifieldSpacing.kt       # SpaceXS (4.dp) .. SpaceXL (24.dp)
│   │   ├── NavifieldShapes.kt        # CoverArt (8.dp), HeroCoverArt (12.dp), MiniPlayer (8.dp), Pill (CircleShape)
│   │   ├── NavifieldTypography.kt    # DisplayHeader, TitleSection, TitleTrack, BodySubtitle, LabelMono (tnum)
│   │   └── NavifieldTheme.kt         # CompositionLocals + NavifieldTheme object & composable
│   ├── components/
│   │   ├── DomainErrorMapper.kt      # DomainError.toUserMessage(): String
│   │   ├── VerificationBadge.kt      # VerificationBadgeState -> icon + Dark/Light color pair + contentDescription
│   │   ├── OfflineBanner.kt          # Non-intrusive offline mode strip
│   │   ├── SyncProgressBar.kt        # Subtle determinate/indeterminate progress bar
│   │   ├── StateViews.kt             # LoadingState, EmptyState, ErrorState (48.dp+ Retry)
│   │   └── NavifieldScaffoldChrome.kt # Top bar + bottom nav (Home, Search, Library) + Mini-Player slot
│   ├── navigation/
│   │   ├── AppRoute.kt               # @Serializable type-safe route hierarchy + route metadata helpers
│   │   └── NavifieldNavHost.kt       # navigation-compose NavHost + 3-tab/detail/onboarding/settings wiring
│   └── NavifieldApp.kt               # Root app shell composable managing NavHostController & theme resolution
├── commonTest/kotlin/com/navifield/ui/
│   ├── theme/NavifieldThemeTokensTest.kt
│   ├── components/DomainErrorMapperTest.kt
│   └── navigation/AppRouteConfigTest.kt
└── androidHostTest/kotlin/com/navifield/ui/
    ├── components/VerificationBadgeUiTest.kt
    ├── components/StateViewsAccessibilityTest.kt
    └── NavifieldAppShellUiTest.kt
androidApp/src/main/kotlin/com/navifield/app/
└── MainActivity.kt                   # Wires edge-to-edge and NavifieldApp(...)
```

---

## 2. Design Token Specifications

* **Color Tokens (`NavifieldColors`):**
  * Exact Dark & Light hex values matching `DESIGN_SYSTEM.md` v1.2:
    * `SurfacePrimary`: Dark `#121212` / Light `#FFFFFF`
    * `SurfaceElevated`: Dark `#1E1E1E` / Light `#F4F4F5`
    * `SurfaceInteractive`: Dark `#282828` / Light `#E4E4E7`
    * `TextPrimary`: Dark `#FFFFFF` / Light `#111827`
    * `TextSecondary`: Dark `#B3B3B3` / Light `#4B5563`
    * `AccentPrimary`: Dark `#1DB954` / Light `#15803D`
    * `AccentSecondary`: Dark `#38BDF8` / Light `#0284C7`
    * `StatusError`: Dark `#F87171` / Light `#DC2626`
  * Verification status fill/foreground pairs (`VerificationColorPair(fill: Color, foreground: Color)`):
    * `StatusOfflineVerified`: Dark `(#1DB954, #121212)` / Light `(#15803D, #FFFFFF)`
    * `StatusLookaheadCached`: Dark `(#38BDF8, #121212)` / Light `(#0284C7, #FFFFFF)`
    * `StatusDownloading`: Dark `(#FBBF24, #121212)` / Light `(#B45309, #FFFFFF)`
    * `StatusVerificationFailed`: Dark `(#F87171, #121212)` / Light `(#DC2626, #FFFFFF)`
  * `NavifieldTheme(themeMode: ThemeMode, ...)` uses `isSystemInDarkTheme()` only when `themeMode == ThemeMode.SYSTEM`, defaulting to Dark (`ThemeMode.DARK`).
* **Typography (`NavifieldTypography`):**
  * `FontFamily.SansSerif` across all 5 styles.
  * `LabelMono`: `12.sp`, `FontWeight.Medium`, `fontFeatureSettings = "tnum"`.
  * `TitleTrack`: `15.sp`, `FontWeight.Medium`; helper `titleTrackMaxLines(fontScale: Float): Int` returns `1` when `fontScale <= 1.3f` and `2` when `fontScale > 1.3f`.
* **Spacing & Shapes:**
  * `SpaceXS = 4.dp`, `SpaceSM = 8.dp`, `SpaceMD = 12.dp`, `SpaceLG = 16.dp`, `SpaceXL = 24.dp`.
  * `coverArt = RoundedCornerShape(8.dp)`, `heroCoverArt = RoundedCornerShape(12.dp)`, `miniPlayer = RoundedCornerShape(8.dp)`, `pill = CircleShape`.

---

## 3. Navigation & Shell Slot Architecture

* `AppRoute` `@Serializable` sealed hierarchy (`Onboarding(isEditMode)`, `Home`, `Search`, `Library`, `Settings`, `AlbumDetail`, `ArtistDetail`, `PlaylistDetail`).
* `navigation-compose` (`NavHost` + `rememberNavController()`):
  * `startDestination` is `AppRoute.Onboarding(isEditMode = false)` when `isServerConfigured == false`, or `AppRoute.Home` when `true`.
  * Updates navigation back stack via `LaunchedEffect(isServerConfigured)` if `isServerConfigured` flips to `false` (clearing back stack to `AppRoute.Onboarding(isEditMode = false)` after Disconnect in `1.3`).
  * Top-level 3 tabs (`Home`, `Search`, `Library`) navigate with `launchSingleTop = true`, `restoreState = true`, and `popUpTo<AppRoute.Home> { saveState = true }` so tab state is preserved without duplicating stack entries.
  * Navigating from Settings `"Edit Server"` pushes `AppRoute.Onboarding(isEditMode = true)`, passing `onNavigateBack = { navController.popBackStack() }` so the user can cancel editing without disconnecting.
  * Bottom navigation bar + reserved Mini-Player overlay slot above the bottom bar render on top-level tabs and detail routes (hidden on `Onboarding` and `Settings`, derived via `NavDestination.hasRoute` / `AppRoute` helper).
  * `OfflineBanner` and `SyncProgressBar` sit cleanly below the top chrome without hiding navigation or content.

---

## 4. Accessibility & Testing Strategy

* Every interactive control (`NavigationBarItem`, Retry button, Settings icon button, badge touch wrapper if interactive) uses `minimumInteractiveComponentSize` / `sizeIn(minWidth = 48.dp, minHeight = 48.dp)`.
* Compose UI tests run in `androidHostTest` via Robolectric + `compose.uiTestJUnit4` (`createComposeRule()`), verifying:
  * All `VerificationBadgeState` variants render distinct icons, Dark/Light colors, and non-empty `contentDescription`s.
  * `ErrorState` and `OfflineBanner` scale cleanly at `fontScale = 2.0f` with `48.dp+` Retry button touch bounds.
  * `NavifieldApp` routes unconfigured launches to `Onboarding` and switches cleanly across `Home`, `Search`, `Library`, and `Settings` (including `Edit Server` -> `Onboarding(isEditMode = true)` back navigation).
* Verification Gate:
  ```bash
  ./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug
  ```
