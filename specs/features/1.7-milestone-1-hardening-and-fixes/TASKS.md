# Tasks: Milestone 1 Hardening & Adversarial Review Fixes

**Feature ID:** `1.7`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.0)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-1.7-01: Harden catalog sync integrity, cancellation recovery, app-scoped manual sync, and JSON null decoding**
  * **Commit unit:** Single commit on branch `feat/1.7-milestone-1-hardening-and-fixes` (after `docs(1.7)` spec commit).
  * **Tests First:**
    * Update `DefaultCatalogSyncRepositoryTest.kt`: verify mid-sync failure followed by incremental sync fetches unfetched albums' tracks, cancellation resets `SyncStatus.Syncing` to `SyncStatus.Idle`, `clearLocalData()` cancels in-flight syncs, `SyncStatus.Offline` clears on reconnect, and local exceptions map to `DomainError.ServerError`.
    * Update `SubsonicCatalogMappersTest.kt`: verify `HttpClientFactory.defaultJson` decodes Go `null` arrays/fields and `toDomainTracks()` falls back to parent album `coverArt` and `artist`.
    * Update `SettingsViewModelTest.kt` and `HomeViewModelTest.kt`: verify external `syncScope` survives `viewModelScope` cancellation.
  * **Implementation:**
    * Update `CatalogDao.kt` (`AlbumSyncSnapshot.actualTrackCount`), `DefaultCatalogSyncRepository.kt`, `CatalogPostAuthSyncTrigger.kt`, `SharedModule.kt`, `SettingsViewModel.kt`, `HomeViewModel.kt`, `NavifieldRoot.kt`, `HttpClientFactory.kt`, `SubsonicCatalogDtos.kt`, and `SubsonicCatalogMappers.kt`.
  * **Acceptance Criteria Covered:** `FR-1.7-01`, `BR-1.7-01`, `AC-1.7-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.7-02: Harden auth/disconnect lifecycle, Keystore/DataStore recovery, URL validation, and HTTP/TLS error mapping**
  * **Commit unit:** Single commit after `T-1.7-01`.
  * **Tests First:**
    * Update `DefaultAuthRepositoryTest.kt`, `AndroidDisconnectCleanerTest.kt`, `DataStoreSecretStoreTest.kt`, `OnboardingViewModelTest.kt`, `NavidromeAuthApiTest.kt`, `SubsonicTlsErrorMappingTest.kt`, and `ServerUrlValidatorTest.kt` covering cleaner-before-clear ordering, server-switch cleanup, Keystore `ProviderException` & DataStore file corruption recovery, HTTP `401`/`403` & HTML `200` mapping, `CertPathValidatorException` sanitization, and strict URL validation.
  * **Implementation:**
    * Update `DefaultAuthRepository.kt`, `AndroidDisconnectCleaner.kt`, `OnboardingViewModel.kt`, `SettingsViewModel.kt`, `AndroidKeystoreAead.kt`, `DataStoreSecretStore.kt`, `PreferencesDataStore.android.kt`, `NavifieldRoot.kt`, `SubsonicErrorMapper.kt`, `NavidromeAuthApi.kt`, `NavidromeCatalogApi.kt`, `HttpEngineFactory.android.kt`, and `ServerUrlValidator.kt`.
  * **Acceptance Criteria Covered:** `FR-1.7-02`, `BR-1.7-02`, `AC-1.7-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.7-03: Replace `CoverArtInterceptor` with disk-first Coil `Keyer`/`Fetcher` and overhaul `AndroidConnectivityObserver`**
  * **Commit unit:** Single commit after `T-1.7-02`.
  * **Tests First:**
    * Update `CoverArtCacheKeyTest.kt`: verify `buildUrl` is called zero times on memory/disk hits and offline cache misses return `ErrorResult` with zero HTTP/network calls.
    * Create `AndroidConnectivityObserverTest.kt`: verify Wi-Fi, Cellular, VPN (`OTHER`), and loss transitions plus shared single callback registration.
  * **Implementation:**
    * Create `CoverArtFetcher.kt` (`CoverArtKeyer` + disk-first `CoverArtFetcher.Factory`), remove `CoverArtInterceptor.kt`, update `CoilImageLoaderFactory.android.kt`, `PlatformModule.android.kt`, `CoverArtImage.kt`, and `AndroidConnectivityObserver.kt`.
  * **Acceptance Criteria Covered:** `FR-1.7-03`, `BR-1.7-03`, `AC-1.7-03`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.7-04: Fix M3 typography tinting, dark-first edge-to-edge, nav disconnect guard, core components, and manifest/isolation tests**
  * **Commit unit:** Single commit after `T-1.7-03`.
  * **Tests First:**
    * Update `NavifieldThemeTokensTest.kt`, `DomainErrorMapperTest.kt`, `VerificationBadgeUiTest.kt`, `NavifieldAppShellUiTest.kt`, `ManifestAndNetworkSecurityTest.kt`, and `DomainLayerIsolationTest.kt`.
  * **Implementation:**
    * Update `NavifieldTheme.kt`, `themes.xml`, `AndroidManifest.xml`, `MainActivity.kt`, `NavifieldRoot.kt`, `NavifieldNavHost.kt`, `NavifieldScaffoldChrome.kt`, `OnboardingScreen.kt`, `SettingsScreen.kt`, `VerificationBadge.kt`, `DomainErrorMapper.kt`, `SyncProgressBar.kt`, `OfflineBanner.kt`, `StateViews.kt`, and `OriginPill.kt`.
  * **Acceptance Criteria Covered:** `FR-1.7-04`, `BR-1.7-04`, `AC-1.7-04`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest`

- [x] **T-1.7-05: Eliminate Search debounce flash, surface Home/Library sync states, and harden Onboarding/Settings accessibility**
  * **Commit unit:** Single commit after `T-1.7-04`.
  * **Tests First:**
    * Update `SearchViewModelTest.kt`, `SearchScreenUiTest.kt`, `HomeScreenUiTest.kt`, and `SettingsScreenUiTest.kt`.
  * **Implementation:**
    * Update `SearchViewModel.kt`, `SearchScreen.kt`, `HomeViewModel.kt`, `HomeScreen.kt`, `LibraryViewModel.kt`, `LibraryScreen.kt`, `SharedModule.kt`, `NavifieldRoot.kt`, `SettingsScreen.kt`, and `OnboardingScreen.kt`.
  * **Acceptance Criteria Covered:** `FR-1.7-05`, `BR-1.7-04`, `AC-1.7-05`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.7-06: Fix Detail screen header clamping, `max(discNumber) > 1` grouping, `TrackRow` offline cue, and run full Milestone 1 gate**
  * **Commit unit:** Single commit after `T-1.7-05`.
  * **Tests First:**
    * Update `DetailScreensUiTest.kt`, `TrackRowUiTest.kt`, and `RoomCatalogDetailRepositoryTest.kt`.
  * **Implementation:**
    * Update `AlbumDetailScreen.kt`, `ArtistDetailScreen.kt`, `PlaylistDetailScreen.kt`, and `TrackRow.kt`.
  * **Acceptance Criteria Covered:** `FR-1.7-06`, `BR-1.7-04`, `AC-1.7-06`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`

- [x] **T-1.7-07: Harden disconnect cleaner ordering, Keystore/DataStore recovery, sync races, connectivity observer, and URL/error mapping**
  * **Commit unit:** Single commit after `docs(1.7)` follow-up spec/tasks commit.
  * **Tests First:**
    * Update `DefaultAuthRepositoryTest.kt`, `KoinGraphTest.kt`, `DefaultCatalogSyncRepositoryTest.kt`, `RoomCatalogLocalStoreTest.kt`, `DataStoreSecretStoreTest.kt`, `AndroidConnectivityObserverTest.kt`, `ServerUrlValidatorTest.kt`, and `SubsonicTlsErrorMappingTest.kt`.
  * **Implementation:**
    * Update `DisconnectCleaner.kt`, `AndroidDisconnectCleaner.kt`, `DefaultAuthRepository.kt`, `NavifieldRoot.kt`, `AndroidKeystoreAead.kt`, `DataStoreSecretStore.kt`, `DataStoreAppPreferencesRepository.kt`, `DefaultCatalogSyncRepository.kt`, `CatalogDao.kt`, `RoomCatalogLocalStore.kt`, `AndroidConnectivityObserver.kt`, `ServerUrlValidator.kt`, and `SubsonicErrorMapper.kt`.
  * **Acceptance Criteria Covered:** `FR-1.7-01`, `FR-1.7-02`, `FR-1.7-03`, `AC-1.7-01`, `AC-1.7-02`, `AC-1.7-03`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.7-08: Prevent cover art disk-cache poisoning on non-image HTTP 200 bodies, add disk-full fallback, and clean Coil pipeline**
  * **Commit unit:** Single commit after `T-1.7-07`.
  * **Tests First:**
    * Update `CoverArtCacheKeyTest.kt` to cover `200 OK` JSON/HTML poisoning protection, max-size guard, and disk-full fallback.
  * **Implementation:**
    * Update `CoverArtFetcher.kt`, `CoilImageLoaderFactory.android.kt`, and `PlatformModule.android.kt`.
  * **Acceptance Criteria Covered:** `FR-1.7-03`, `BR-1.7-03`, `AC-1.7-03`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-1.7-09: Fix SearchViewModel spinner lockup, TrackRow/LoadingState/VerificationBadge accessibility, WCAG contrast, and UI/test nits**
  * **Commit unit:** Single commit after `T-1.7-08`.
  * **Tests First:**
    * Update `SearchViewModelTest.kt`, `SearchScreenUiTest.kt`, `TrackRowUiTest.kt`, `StateViewsAccessibilityTest.kt`, `LibraryViewModelTest.kt`, `DomainErrorMapperTest.kt`, and `SettingsViewModelTest.kt`.
  * **Implementation:**
    * Update `SearchViewModel.kt`, `TrackRow.kt`, `VerificationBadge.kt`, `StateViews.kt`, `LibraryViewModel.kt`, `LibraryScreen.kt`, `MediaCards.kt`, `SearchScreen.kt`, `DomainErrorMapper.kt`, `HomeScreen.kt`, `SettingsViewModel.kt`, `SettingsScreen.kt`, `OnboardingScreen.kt`, `MainActivity.kt`, `DomainLayerIsolationTest.kt`, and `HomeScreenUiTest.kt`.
  * **Acceptance Criteria Covered:** `FR-1.7-04`, `FR-1.7-05`, `FR-1.7-06`, `BR-1.7-04`, `AC-1.7-04`, `AC-1.7-05`, `AC-1.7-06`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [x] All tasks `T-1.7-01` through `T-1.7-06` completed with one commit per task.
- [ ] All follow-up hardening tasks `T-1.7-07` through `T-1.7-09` completed with one commit per task.
- [x] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`.
- [x] PR created for `feat/1.7-milestone-1-hardening-and-fixes` against `feat/1.6-detail-screens-ui`.
