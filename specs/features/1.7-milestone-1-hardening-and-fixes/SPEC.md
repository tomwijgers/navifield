# Feature Specification: Milestone 1 Hardening & Adversarial Review Fixes

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.7`  
**Est. PR Size:** M/L  
**Priority:** P0  
**Status:** Ready v1.0  
**Dependencies:** `1.1`, `1.2`, `1.3`, `1.4`, `1.5`, `1.6`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Resolve all Critical, High, and Medium correctness, lifecycle, offline-reliability, security, and accessibility defects identified during the adversarial review of Milestone 1 (`1.1`–`1.6`) so the full Milestone 1 exit criteria hold reliably end-to-end.
* **In Scope:**
  * **Sync & Lifecycle Integrity:** Prevent mid-sync failures from stranding trackless albums across incremental syncs; launch manual syncs in an app-scoped coroutine and reset `SyncStatus.Syncing` on cancellation; cancel/join active syncs on Disconnect; clear `SyncStatus.Offline` automatically when connectivity returns; enable `coerceInputValues = true` and `SubsonicGenreDto.value` default for Go-server `null` JSON fields; map local sync storage errors accurately instead of misreporting `NetworkUnavailable`.
  * **Auth, Disconnect & Secret Resilience:** Order `DisconnectCleaner`s before `clearServerConfig()` inside `withContext(NonCancellable)`; clear stale server data when Edit Server switches `baseUrl` or `username`; synchronize `AndroidKeystoreAead` key generation with broken-alias recovery and `ProviderException` handling; add `ReplaceFileCorruptionHandler` to DataStore; verify stored password availability at startup so Keystore invalidation surfaces re-authentication; classify HTTP `401`/`403`, HTML `200 OK`, and `CertPathValidatorException` accurately; tighten `ServerUrlValidator` and ViewModel exception handling.
  * **Disk-First Cover Art & Connectivity:** Replace `CoverArtInterceptor`'s synthetic offline URL rewrite with a Coil 3 `Keyer<CoverArtRequest>` + disk-first `Fetcher.Factory<CoverArtRequest>` so cache hits execute zero Keystore/DataStore I/O and offline cache misses never fire HTTP/DNS requests; remove live `cache/cover_art/` directory deletion from `AndroidDisconnectCleaner`; overhaul `AndroidConnectivityObserver` with `registerDefaultNetworkCallback`, shared hot flow, and race-free `onLost`.
  * **Design System, Edge-to-Edge & Navigation Guard:** Remove hardcoded text colors from `NavifieldTheme`'s Material 3 `Typography`, map all M3 surface container and outline tokens, add dark-first `Theme.Navifield` window theme and dynamic `enableEdgeToEdge` bar styles, fix `NavifieldNavHost`'s `isEditMode` disconnect guard and `popUpTo(graph.id)`, eliminate double `safeDrawingPadding()`, and harden `VerificationBadge`, `DomainErrorMapper`, `SyncProgressBar`, `OfflineBanner`, `LoadingState`, and `OriginPill`.
  * **Screen & Accessibility Polish:** Fix `SearchViewModel` 150ms debounce `"No results"` flash and `onClearFilters()` race, migrate `SearchScreen` to `LazyColumn`, surface sync loading/error states on `HomeScreen` and `"Sync Now"` on empty `LibraryScreen`, fix `SettingsScreen` 200% font-scale chip wrapping and checkbox semantics, add `DisplayHeader` 2-line ellipsis clamping, fix `AlbumDetailScreen` `max(discNumber) > 1` grouping, and add visible color-independent `"Unavailable offline"` cue + merged semantics on `TrackRow`.
* **Out of Scope:**
  * Milestone 2+ features (Media3 playback, queue persistence, telemetry, scrobbling, offline audio downloads, local/AI playlists).
  * Room database schema migrations (database remains at version `2`).

## 2. User Flows & Functional Requirements

* **FR-1.7-01 (Resilient Incremental & Manual Sync):** Mid-sync failures never commit new/changed album `(songCount, createdAt)` summaries without their tracks; navigating away from Settings during manual sync allows background completion and cancellation never deadlocks `SyncStatus.Syncing`; reconnecting clears `SyncStatus.Offline`.
* **FR-1.7-02 (Safe Auth, Edit Server & Disconnect Lifecycle):** Disconnect runs all `DisconnectCleaner`s (including cancelling active syncs) before clearing `ServerConfig`; initial onboarding sync triggers reliably under `NonCancellable`; switching server URL/username in Edit Server clears prior server data; Keystore or DataStore corruption recovers safely and prompts re-authentication on startup.
* **FR-1.7-03 (Zero-Network Offline Cover Art & Reliable Connectivity):** Offline cover-art cache misses fail locally with zero network requests; memory/disk cache hits perform zero Keystore decryption; `AndroidConnectivityObserver` reflects Wi-Fi, Cellular, VPN/Tailscale (`OTHER`), and Airplane Mode transitions accurately via a single shared default-network callback.
* **FR-1.7-04 (Accurate Theme, Edge-to-Edge & Navigation):** Selected bottom-navigation labels tint with `AccentPrimary`, system status/navigation bars match the active dark/light `NavifieldTheme`, M3 surface containers follow Navifield surfaces, and disconnecting from `Onboarding(isEditMode = true)` clears the back stack cleanly.
* **FR-1.7-05 (Responsive Search, Home, Library & Settings UX):** Search does not flash `"No results"` while debouncing or fire stale queries after clearing filters; Home displays syncing progress and retryable sync errors when empty; Settings Theme chips wrap cleanly at 200% font scale.
* **FR-1.7-06 (Spec-Aligned Detail Screens & Accessible `TrackRow`):** `DisplayHeader` clamps to 2 lines with ellipsis, `AlbumDetailScreen` shows disc headers whenever `max(discNumber) > 1`, and offline-unavailable `TrackRow`s display a visible icon + `"Unavailable offline"` cue with merged TalkBack semantics and disabled click handling.

## 3. Domain Rules & Business Logic

* **BR-1.7-01 (Transactional Album-Track Atomicity):** `CatalogSyncRepository` must never persist `(songCount, createdAt)` for an un-fetched or modified album before its `getAlbum` tracks are saved transactionally, and `AlbumSyncSnapshot` must cross-check `actualTrackCount`.
* **BR-1.7-02 (Non-Cancellable Lifecycle Boundaries):** Auth persistence + initial sync trigger and disconnect cleanup + config clearing must complete atomically under `NonCancellable` without being aborted by `NavHost` popping `Onboarding` or `Settings`.
* **BR-1.7-03 (Zero I/O on Memory Cache Hits & Zero Network on Offline Art Misses):** `CoverArtRequest` keys resolve synchronously via Coil `Keyer`; disk-first `Fetcher` only invokes `CoverArtUrlBuilder` and HTTP when disk cache misses and connectivity is online.
* **BR-1.7-04 (Color-Independent Status & M3 `LocalContentColor` Preservation):** `NavifieldTheme` Material 3 `Typography` styles must keep `color = Color.Unspecified`; status cards and offline-unavailable rows must pair iconography/text with semantic colors.
* **BR-1.7-05 (Strict Contract & Layer Preservation):** `commonMain/domain` remains pure Kotlin with zero framework imports; `SecretStore` interface and Room v2 entity schemas remain unchanged.

## 4. Data Contracts & Interfaces

* **`AlbumSyncSnapshot` extension (`commonMain/data/local/dao/CatalogDao.kt`):**
  * Adds `actualTrackCount: Int = 0` populated via `LEFT JOIN tracks` `COUNT(t.id)` in `selectAlbumSyncSnapshots()`.
* **`DisconnectCleaner` ordering contract (`commonMain/domain/repository/DisconnectCleaner.kt`):**
  * Exposes `val priority: Int` (default `PRIORITY_STORAGE = 100`, `PRIORITY_CANCEL_WORK = 0`) so cleaner execution order is deterministic regardless of Koin `getAll()` iteration order.
* **UI Contracts Preserved / Extended Backwards-Compatibly:**
  * `NavifieldRoot(..., onDarkThemeChanged: (Boolean) -> Unit = {})`
  * `VerificationBadge(..., onClick: (() -> Unit)? = null)`
  * `TrackSearchRow(..., onClick: (() -> Unit)? = null)`
  * `LibraryScreenContent(..., onSyncNow: (() -> Unit)? = null)`
  * `LibraryUiState(..., val isSyncing: Boolean = false)`
  * `SearchUiState(..., val isSearching: Boolean = false)`
  * `SettingsUiState(..., val error: DomainError? = null)`
  * `OnboardingViewModel.events: Flow<OnboardingEvent>` and `SettingsViewModel.events: Flow<SettingsEvent>` backed by `Channel(Channel.BUFFERED).receiveAsFlow()` so one-off navigation events are not lost across configuration changes.
  * `SettingsViewModel`, `HomeViewModel`, `LibraryViewModel` accept optional `syncScope: CoroutineScope? = null` defaulting to `viewModelScope` when omitted in unit tests.

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Mid-Sync Network Drop** | `/rest/getAlbum` fails on album 41 of 100. | Albums 41–100 are not pre-committed as synced; next incremental sync fetches them cleanly. |
| **Back Pressed During Manual Sync** | User taps Sync Now in Settings then navigates back. | Sync continues in app-scoped coroutine (or if cancelled externally, resets `SyncStatus.Idle`). |
| **Offline Cover Art Miss** | User scrolls to uncached album art in Airplane Mode. | Coil `CoverArtFetcher` checks disk cache, sees offline, and returns error immediately with zero HTTP/DNS calls. |
| **Keystore Master Key Invalidated** | Biometric/lockscreen reset invalidates Keystore entry while `ServerConfig` exists. | Startup check clears unreadable secret, `isServerConfigured` evaluates `false`, and user lands on Onboarding to re-auth without crashing; next save regenerates key. |
| **Go Server Emits JSON `null`** | Navidrome/Gonic returns `"song": null` or `"entry": null`. | `coerceInputValues = true` falls back to Kotlin defaults cleanly without `JsonDecodingException`. |
| **Single-Disc-2 Partial Album** | Album only contains tracks with `discNumber = 2`. | `max(discNumber) > 1` triggers `"Disc 2"` section header. |

## 6. Acceptance Criteria

1. **AC-1.7-01 (Maps to FR-1.7-01, BR-1.7-01):** Mid-sync failure followed by incremental sync fetches all remaining albums' tracks; cancelling an active sync resets `SyncStatus.Idle`; reconnecting clears `SyncStatus.Offline`; Go `null` JSON fields decode cleanly.
2. **AC-1.7-02 (Maps to FR-1.7-02, BR-1.7-02):** Disconnect executes all cleaners (and cancels active syncs) before clearing `ServerConfig`; Edit Server URL/user change cleans prior catalog/cache; Keystore `ProviderException` and DataStore corruption recover safely; HTTP `401`/`403`, HTML `200`, and `CertPathValidatorException` map to `Unauthorized`, `ServerError`, and sanitized `TlsError`.
3. **AC-1.7-03 (Maps to FR-1.7-03, BR-1.7-03):** Coil `CoverArtKeyer` + `CoverArtFetcher` executes zero `buildUrl` calls on memory/disk hits and zero HTTP calls on offline misses; `AndroidConnectivityObserver` uses shared `registerDefaultNetworkCallback` handling Wi-Fi, Cellular, VPN (`OTHER`), and loss.
4. **AC-1.7-04 (Maps to FR-1.7-04, BR-1.7-04):** `NavifieldTheme` M3 typography preserves `LocalContentColor` (`Color.Unspecified`); `MainActivity` updates system bar styles to match dark/light theme; `NavifieldNavHost` handles `isEditMode` disconnect; `VerificationBadge` supports `48.dp` click bounds; `ManifestAndNetworkSecurityTest` parses real XML and checks `minSdk == 28`.
5. **AC-1.7-05 (Maps to FR-1.7-05):** `SearchViewModel` does not flash `"No results"` during the 150ms debounce window or race on `onClearFilters()`; `HomeScreen` surfaces sync loading/error states; `SettingsScreen` wraps Theme chips cleanly at 200% font scale.
6. **AC-1.7-06 (Maps to FR-1.7-06, BR-1.7-04):** Detail headers clamp to 2 lines with ellipsis, multi-disc check uses `max(discNumber) > 1`, `TrackRow` displays an accessible visible `"Unavailable offline"` cue with merged semantics, and full Milestone 1 verification gates pass cleanly.
