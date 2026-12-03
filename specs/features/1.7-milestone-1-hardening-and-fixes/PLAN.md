# Implementation Plan: Milestone 1 Hardening & Adversarial Review Fixes

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.7`  
**Dependencies:** `1.1`, `1.2`, `1.3`, `1.4`, `1.5`, `1.6`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.0)

---

## 1. Architecture & File Map

```text
androidApp/src/
├── main/
│   ├── AndroidManifest.xml                                    # Reference @style/Theme.Navifield
│   ├── kotlin/com/navifield/app/MainActivity.kt               # Theme-aware SystemBarStyle edge-to-edge
│   └── res/values/themes.xml                                  # Dark #121212 NoActionBar window theme
└── test/kotlin/com/navifield/app/
    └── ManifestAndNetworkSecurityTest.kt                      # Real XML config check, minSdk == 28, stopKoin()

shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/auth/ServerUrlValidator.kt                      # Strict host, port, and path validation
│   ├── data/
│   │   ├── local/dao/CatalogDao.kt                            # AlbumSyncSnapshot actualTrackCount join
│   │   ├── network/
│   │   │   ├── HttpClientFactory.kt                           # coerceInputValues = true
│   │   │   ├── NavidromeAuthApi.kt                            # Shared HTTP 401/403 status mapping
│   │   │   ├── NavidromeCatalogApi.kt                         # Shared HTTP 401/403 status mapping
│   │   │   ├── SubsonicErrorMapper.kt                         # mapHttpStatus, HTML 200, sanitized TlsError
│   │   │   ├── dto/SubsonicCatalogDtos.kt                     # SubsonicGenreDto.value default
│   │   │   └── mapper/SubsonicCatalogMappers.kt               # Album artist/coverArt track fallbacks
│   │   ├── repository/DefaultAuthRepository.kt                # NonCancellable cleaner-first disconnect & server-switch reset
│   │   └── sync/
│   │       ├── CatalogPostAuthSyncTrigger.kt                  # Shared app background scope
│   │       └── DefaultCatalogSyncRepository.kt                # Atomic album+track sync, cancel reset, offline clear
│   ├── di/SharedModule.kt                                     # APP_BACKGROUND_SCOPE_QUALIFIER wiring
│   └── ui/
│       ├── NavifieldRoot.kt                                   # Password presence check, isOffline = !isOnline, theme callback
│       ├── components/
│       │   ├── CoverArtImage.kt                               # Remembered ImageRequest + conditional placeholder
│       │   ├── DomainErrorMapper.kt                           # Blank VerificationFailed + ceiling MB
│       │   ├── NavifieldScaffoldChrome.kt                     # consumeWindowInsets(innerPadding)
│       │   ├── OfflineBanner.kt                               # Merged semantics
│       │   ├── OriginPill.kt                                  # AccentSecondary for LOCAL_AI
│       │   ├── StateViews.kt                                  # LoadingState contentDescription
│       │   ├── SyncProgressBar.kt                             # isFinite() guard
│       │   ├── TrackRow.kt                                    # Visible offline cue, merged semantics, enabled=!unavailableOffline
│       │   └── VerificationBadge.kt                           # Optional 48.dp interactive click wrapper
│       ├── detail/
│       │   ├── AlbumDetailScreen.kt                           # DisplayHeader clamp, max(discNumber)>1, disabled artist tint
│       │   ├── ArtistDetailScreen.kt                          # DisplayHeader 2-line ellipsis
│       │   └── PlaylistDetailScreen.kt                        # DisplayHeader 2-line ellipsis
│       ├── home/{HomeViewModel,HomeScreen}.kt                 # App-scoped sync, sync loading/error UI, header weight/clamp
│       ├── library/{LibraryViewModel,LibraryScreen}.kt        # Empty Sync Now, blank albumId guard, header clamp
│       ├── navigation/NavifieldNavHost.kt                     # isEditMode disconnect check & popUpTo(graph.id)
│       ├── onboarding/{OnboardingViewModel,OnboardingScreen}.kt # NonCancellable, Channel events, icons, sanitized error
│       ├── search/{SearchViewModel,SearchScreen}.kt           # Zero-flash debounce, LazyColumn, blank albumId guard
│       ├── settings/{SettingsViewModel,SettingsScreen}.kt     # App-scoped sync, safe catches, FlowRow chips, toggleable row
│       └── theme/NavifieldTheme.kt                            # Unspecified M3 text colors, container/outline tokens
└── androidMain/kotlin/com/navifield/
    ├── data/
    │   ├── network/
    │   │   ├── AndroidConnectivityObserver.kt                 # Shared registerDefaultNetworkCallback + race-free onLost
    │   │   └── HttpEngineFactory.android.kt                   # CertPathValidator/Builder detection + cycle guard
    │   ├── preferences/PreferencesDataStore.android.kt        # ReplaceFileCorruptionHandler
    │   ├── repository/AndroidDisconnectCleaner.kt             # Remove direct cover_art dir delete
    │   └── security/
    │       ├── AndroidKeystoreAead.kt                         # Synchronized key lookup & broken-alias regeneration
    │       └── DataStoreSecretStore.kt                        # ProviderException catch & TOCTOU-safe remove
    ├── di/PlatformModule.android.kt                           # Wire CoverArtKeyer + CoverArtFetcher.Factory
    └── ui/art/
        ├── CoilImageLoaderFactory.android.kt                  # Register Keyer + disk-first Fetcher
        └── CoverArtFetcher.kt                                 # Replaces CoverArtInterceptor
```

---

## 2. Workstream Design

1. **`T-1.7-01` (Sync Integrity & Cancellation):** `DefaultCatalogSyncRepository` deduplicates `getAlbumList2(type = "alphabeticalByName")`, defers persisting new/changed albums until `upsertAlbumWithTracks(...)`, checks `actualTrackCount` from `CatalogDao`, tracks `activeSyncJob` so `clearLocalData()` cancels & joins before Room wipe, resets `SyncStatus.Idle` on cancellation, clears `SyncStatus.Offline` when online, and maps local `Exception`s to `DomainError.ServerError`. `HomeViewModel`, `SettingsViewModel`, and `CatalogPostAuthSyncTrigger` share `APP_BACKGROUND_SCOPE_QUALIFIER`.
2. **`T-1.7-02` (Auth, Keystore & HTTP/TLS):** `DefaultAuthRepository` runs `disconnectCleaners` before `clearServerConfig()` (and on `baseUrl`/`username` change in `saveConnection()`) inside `withContext(NonCancellable)`. `AndroidKeystoreAead` synchronizes key access and regenerates invalidated aliases; `DataStoreSecretStore` catches `ProviderException`; `PreferencesDataStore` installs `ReplaceFileCorruptionHandler`; `NavifieldRoot` validates stored password availability on startup. `SubsonicErrorMapper` handles HTTP `401`/`403`, non-JSON `200`, and sanitized `CertPathValidatorException`s.
3. **`T-1.7-03` (Coil Cover Art & Connectivity):** `CoverArtKeyer` provides synchronous memory cache keys; `CoverArtFetcher` opens `diskCache.openSnapshot(cacheKey)` first, aborts immediately offline without network calls, and fetches/commits on online miss. `AndroidConnectivityObserver` shares a single `registerDefaultNetworkCallback` flow tracking `activeNetwork` without `cm.activeNetwork` `onLost()` races.
4. **`T-1.7-04` (Theme, Edge-to-Edge & Navigation):** `NavifieldTheme` removes baked colors from `Typography`, sets `FontFamily.SansSerif`, and maps `surfaceContainer*` / `outline*`. `MainActivity` + `themes.xml` drive dark-first edge-to-edge bars. `NavifieldNavHost` distinguishes `Onboarding(isEditMode = true)` on disconnect and uses `popUpTo(navController.graph.id)`.
5. **`T-1.7-05` & `T-1.7-06` (Feature Screens & Detail Polish):** Eliminate Search debounce `"No results"` flash, switch Search to `LazyColumn`, surface Home sync loading/error states, wrap Settings Theme chips in `FlowRow`, clamp all `DisplayHeader`s to 2 lines with ellipsis, use `max(discNumber) > 1` in `AlbumDetailScreen`, and add visible icon/text `"Unavailable offline"` cue with merged semantics to `TrackRow`.

---

## 3. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug
```
