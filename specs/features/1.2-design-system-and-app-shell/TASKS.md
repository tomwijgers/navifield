# Tasks: Design System & App Shell

**Feature ID:** `1.2`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-1.2-01: Implement `NavifieldTheme` color, spacing, shape, and `tnum` typography tokens**
  * **Commit unit:** Single commit on branch `feat/1.2-design-system-and-app-shell` (chained from `1.1`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/theme/NavifieldThemeTokensTest.kt` asserting:
      * Exact ARGB hex values for all Dark and Light semantic tokens (`SurfacePrimary`, `SurfaceElevated`, `SurfaceInteractive`, `TextPrimary`, `TextSecondary`, `AccentPrimary`, `AccentSecondary`, `StatusError`).
      * Exact Dark and Light fill + foreground pairs for `StatusOfflineVerified`, `StatusLookaheadCached`, `StatusDownloading`, and `StatusVerificationFailed`.
      * Spacing scale values (`4.dp`, `8.dp`, `12.dp`, `16.dp`, `24.dp`), `LabelMono.fontFeatureSettings == "tnum"`, and `titleTrackMaxLines(1.0f) == 1` vs `titleTrackMaxLines(2.0f) == 2`.
  * **Implementation:**
    * Create `NavifieldColors.kt`, `NavifieldSpacing.kt`, `NavifieldShapes.kt`, `NavifieldTypography.kt`, and `NavifieldTheme.kt` under `shared/src/commonMain/kotlin/com/navifield/ui/theme/`.
  * **Acceptance Criteria Covered:** `FR-1.2-01`, `BR-1.2-01`, `BR-1.2-02`, `AC-1.2-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.2-02: Implement `DomainError.toUserMessage()`, `VerificationBadge`, banners, and state views**
  * **Commit unit:** Single commit after `T-1.2-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/components/DomainErrorMapperTest.kt` verifying every `DomainError` variant maps to a clear, non-empty user message with zero raw exception/stack-trace tokens.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/components/VerificationBadgeUiTest.kt` and `StateViewsAccessibilityTest.kt` (Robolectric + Compose UI Test) verifying:
      * Each `VerificationBadgeState` renders its expected `contentDescription` and distinct icon/color in Dark & Light modes (`NONE` renders nothing).
      * `ErrorState` Retry button and `EmptyState` action button satisfy `>= 48.dp x 48.dp` touch bounds and render cleanly at `fontScale = 2.0f`.
  * **Implementation:**
    * Create `DomainErrorMapper.kt`, `VerificationBadge.kt`, `OfflineBanner.kt`, `SyncProgressBar.kt`, and `StateViews.kt` under `shared/src/commonMain/kotlin/com/navifield/ui/components/`.
  * **Acceptance Criteria Covered:** `FR-1.2-03`, `FR-1.2-04`, `BR-1.2-03`, `AC-1.2-03`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.2-03: Implement `@Serializable` `AppRoute`, `navigation-compose` `NavifieldNavHost`, and 3-tab `NavifieldApp` shell**
  * **Commit unit:** Single commit after `T-1.2-02`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/navigation/AppRouteConfigTest.kt` testing `startDestination` selection, `Onboarding(isEditMode)` serialization/config, bottom-bar visibility rules per route, and top-level tab definitions.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/NavifieldAppShellUiTest.kt` verifying:
      * Launching with `isServerConfigured = false` renders Onboarding directly without bottom nav bar.
      * Launching with `isServerConfigured = true` renders Home, switches to Search and Library via bottom nav (`>= 48.dp` bounds), opens Settings, supports `Edit Server` -> `Onboarding(isEditMode = true)` back navigation, renders `OfflineBanner` when `isOffline = true`, and displays the reserved `miniPlayerSlot` above the bottom bar.
  * **Implementation:**
    * Create `AppRoute.kt` and `NavifieldNavHost.kt` (using `navigation-compose` `NavHost` + `rememberNavController()`) in `shared/src/commonMain/kotlin/com/navifield/ui/navigation/`.
    * Create `NavifieldScaffoldChrome.kt` and `NavifieldApp.kt` in `shared/src/commonMain/kotlin/com/navifield/ui/`.
    * Update `androidApp/src/main/kotlin/com/navifield/app/MainActivity.kt` to render `NavifieldApp(...)`.
  * **Acceptance Criteria Covered:** `FR-1.2-02`, `FR-1.2-04`, `AC-1.2-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [x] All tasks `T-1.2-01` through `T-1.2-03` completed with one commit per task.
- [x] Confirmed zero raw hex colors or arbitrary `.dp` literals in `commonMain/ui` outside theme token definitions.
- [x] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`.
- [x] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
