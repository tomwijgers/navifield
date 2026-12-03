# Implementation Plan: Playback Domain Contracts & Stream Quality Settings

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.1`  
**Dependencies:** `1.3`, `1.4`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.2)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   ├── StreamQualityConfig.kt        # AudioCodec, StreamQualityConfig, RepeatMode, StorageTier
│   │   │   ├── ResolvedMediaSource.kt
│   │   │   ├── PlaybackSnapshot.kt           # PlaybackStatus, PlaybackSnapshot
│   │   │   └── PlaybackEvent.kt
│   │   ├── playback/
│   │   │   ├── StreamUrlBuilder.kt
│   │   │   ├── PlaybackSourceResolver.kt
│   │   │   └── PlaybackController.kt
│   │   └── repository/
│   │       └── PlaybackSettingsRepository.kt
│   ├── data/
│   │   ├── playback/
│   │   │   ├── DefaultStreamUrlBuilder.kt
│   │   │   └── RemoteOnlyPlaybackSourceResolver.kt
│   │   └── preferences/
│   │       └── DataStorePlaybackSettingsRepository.kt
│   ├── di/
│   │   └── SharedModule.kt                   # Binds PlaybackSettingsRepository, StreamUrlBuilder, PlaybackSourceResolver
│   └── ui/settings/
│       ├── PlaybackQualitySettingsSection.kt # Wi-Fi & Cellular quality selectors (FlowRow, >= 48.dp)
│       ├── SettingsViewModel.kt              # Observes & updates Wi-Fi / Cellular presets
│       └── SettingsScreen.kt                 # Makes SettingsSectionCard internal & wires default playbackQualitySlot
├── commonTest/kotlin/com/navifield/
│   ├── data/playback/
│   │   ├── DefaultStreamUrlBuilderTest.kt
│   │   └── RemoteOnlyPlaybackSourceResolverTest.kt
│   └── data/preferences/PlaybackSettingsMappingTest.kt
└── androidHostTest/kotlin/com/navifield/
    └── ui/settings/PlaybackQualitySettingsUiTest.kt
```

---

## 2. Key Technical Decisions

* **Domain Layer Isolation (`BR-2.1-01`):**
  * All domain types (`StreamQualityConfig`, `ResolvedMediaSource`, `PlaybackSnapshot`, `PlaybackEvent`, `StreamUrlBuilder`, `PlaybackSourceResolver`, `PlaybackController`, `PlaybackSettingsRepository`) live under `commonMain/domain/` with zero `android.*`, `androidx.*`, `ktor.*`, or `java.*` references so `DomainLayerIsolationTest` passes cleanly.
* **Just-In-Time Stream URL Signing (`BR-2.1-02`, `BR-2.1-03`):**
  * `DefaultStreamUrlBuilder` reads `AppPreferencesRepository.observeServerConfig().firstOrNull()` and `SecretStore.getNavidromePassword()`, signs fresh salted parameters via `SubsonicAuthSigner`, and constructs URLs with `io.ktor.http.URLBuilder` (matching `DefaultCoverArtUrlBuilder`).
  * For `ORIGINAL_RAW`: appends `id=<trackId>` and `format=raw` (omits `maxBitRate` and `estimateContentLength`).
  * For `TRANSCODED`: appends `id=<trackId>`, `format=${config.codec.apiValue}`, `maxBitRate=${config.maxBitrateKbps}`, and `estimateContentLength=true`.
  * If `config.mode == ORIGINAL_RAW` and `config.codec != AudioCodec.RAW` (or vice-versa), `mode` governs the wire parameter (`ORIGINAL_RAW` -> `format=raw`).
* **Transport-Aware Resolution (`FR-2.1-02`):**
  * `RemoteOnlyPlaybackSourceResolver` checks `if (!isOnline) return ResolvedMediaSource.UnavailableOffline`.
  * Calls `ConnectivityObserver.currentTransport()`:
    * `NetworkTransport.NONE` -> `UnavailableOffline`
    * `NetworkTransport.CELLULAR` -> reads `playbackSettingsRepository.observeCellularStreamQuality().first()`
    * `NetworkTransport.WIFI`, `NetworkTransport.OTHER` -> reads `playbackSettingsRepository.observeWifiStreamQuality().first()`
  * Calls `streamUrlBuilder.buildStreamUrl(track.id, quality)` and maps `Success` -> `RemoteStream(url, formatQualityLabel(quality, track))`, `Failure` -> `UnavailableOffline`.
* **DataStore Resilience & Settings Integration (`FR-2.1-01`):**
  * `DataStorePlaybackSettingsRepository` shares `PREFERENCES_DATASTORE_QUALIFIER` (`navifield_preferences.preferences_pb`), adds `.catch { if (it is IOException) emit(emptyPreferences()) else throw it }` matching `DataStoreAppPreferencesRepository`, and defaults to `Wi-Fi = ORIGINAL_RAW` and `Cellular = TRANSCODED(OPUS, 192)`.
  * `SettingsSectionCard` in `SettingsScreen.kt` changes from `private` to `internal` so `PlaybackQualitySettingsSection` reuses the exact card styling.
  * `SettingsViewModel` accepts `playbackSettingsRepository: PlaybackSettingsRepository` (with optional nullable/default test support or updated `SettingsViewModelTest` and `KoinGraphTest`), exposing `wifiStreamQuality` and `cellularStreamQuality` in `SettingsUiState` and wiring `PlaybackQualitySettingsSection` into `SettingsScreen`'s default `playbackQualitySlot` (while keeping `playbackQualitySlot` overridable for existing tests).

---

## 3. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
./gradlew :androidApp:assembleDebug
```
