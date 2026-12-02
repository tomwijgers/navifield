# Tasks: Media3 Playback & System Controls

**Feature ID:** `2.1`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [ ] **T-2.1-01: Implement pure-Kotlin playback contracts, `DefaultStreamUrlBuilder`, and `RemoteOnlyPlaybackSourceResolver`**
  * **Commit unit:** Single commit on branch `feat/2.1-media3-playback-and-controls` (chained from Milestone 1).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/playback/DefaultStreamUrlBuilderTest.kt` verifying `/rest/stream` URL construction for `ORIGINAL_RAW` (`format=raw`) vs `TRANSCODED` (`format=opus&maxBitRate=192&estimateContentLength=true`), salted auth params, and missing server config failure (`DomainError.Unauthorized`).
    * Create `shared/src/commonTest/kotlin/com/navifield/data/playback/RemoteOnlyPlaybackSourceResolverTest.kt` verifying `WIFI` vs `CELLULAR` preset selection and `UnavailableOffline` when `!isOnline`.
  * **Implementation:**
    * Create `StreamQualityConfig.kt`, `ResolvedMediaSource.kt`, `PlaybackSnapshot.kt`, `PlaybackEvent.kt`, `StreamUrlBuilder.kt`, `PlaybackSourceResolver.kt`, `PlaybackController.kt`, and `PlaybackSettingsRepository.kt` in `commonMain/domain/`.
    * Create `DefaultStreamUrlBuilder.kt` and `RemoteOnlyPlaybackSourceResolver.kt` in `commonMain/data/playback/`.
  * **Acceptance Criteria Covered:** `FR-2.1-05`, `BR-2.1-01`, `BR-2.1-02`, `AC-2.1-03`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.1-02: Implement `DataStorePlaybackSettingsRepository` and Settings Playback & Quality UI**
  * **Commit unit:** Single commit after `T-2.1-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/preferences/PlaybackSettingsMappingTest.kt` testing default presets (`Wi-Fi = ORIGINAL_RAW`, `Cellular = TRANSCODED opus 192 kbps`), round-trip persistence, and quality label formatting.
    * Add Robolectric Compose UI test verifying Wi-Fi & Cellular quality selectors in `SettingsScreen`.
  * **Implementation:**
    * Create `DataStorePlaybackSettingsRepository.kt` in `commonMain/data/preferences/`.
    * Create `PlaybackQualitySettingsSection.kt` and integrate into `SettingsViewModel` / `SettingsScreen`.
  * **Acceptance Criteria Covered:** `FR-2.1-05`, `AC-2.1-03`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest`

- [ ] **T-2.1-03: Implement `NavifieldPlaybackService` (`MediaSessionService` + `ExoPlayer`) and Manifest registration**
  * **Commit unit:** Single commit after `T-2.1-02`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/playback/Media3MetadataMapperTest.kt` verifying `Track` maps to `MediaItem` with title, artist, album, and `cover_${coverArtId}_512` artwork URI/extras.
    * Update `ManifestAndNetworkSecurityTest` to verify `<service android:name="...NavifieldPlaybackService" android:foregroundServiceType="mediaPlayback">` and `MediaSessionService` intent filter.
  * **Implementation:**
    * Add Media3 dependencies (`media3-exoplayer`, `media3-session`, `media3-common`) to `libs.versions.toml` and `shared/build.gradle.kts` (`androidMain` only).
    * Create `Media3MetadataMapper.kt`, `NavifieldPlaybackService.kt` (`AudioAttributes`, `handleAudioFocus = true`, `setHandleAudioBecomingNoisy(true)`), and `NotificationPermissionHelper.kt` in `androidMain/playback/`.
    * Register `NavifieldPlaybackService` in `androidApp/src/main/AndroidManifest.xml`.
  * **Acceptance Criteria Covered:** `FR-2.1-01`, `FR-2.1-02`, `FR-2.1-03`, `FR-2.1-04`, `BR-2.1-03`, `AC-2.1-01`, `AC-2.1-02`.
  * **Verification Gate:** `./gradlew :shared:testDebugUnitTest :androidApp:testDebugUnitTest`

- [ ] **T-2.1-04: Implement `AndroidMedia3PlaybackController`, skip-previous rule, error mapping, and Koin wiring**
  * **Commit unit:** Single commit after `T-2.1-03`.
  * **Tests First:**
    * Create `shared/src/androidUnitTest/kotlin/com/navifield/playback/AndroidMedia3PlaybackControllerTest.kt` (Robolectric + test player/controller harness) verifying:
      * `skipPrevious()` restarts track when `positionMs > 3_000L` and skips backward when `<= 3_000L`.
      * Playback network failure maps to `PlaybackStatus.Error(DomainError.NetworkUnavailable)`.
      * `PlaybackEvent.TrackStarted`, `TrackCompleted`, and `EarlySkip` (`< 20_000ms`) emit accurately.
  * **Implementation:**
    * Create `AndroidMedia3PlaybackController.kt` in `androidMain/playback/`, bind in `PlatformModule.android.kt`, and wire `POST_NOTIFICATIONS` non-blocking trigger in `MainActivity.kt`.
  * **Acceptance Criteria Covered:** `FR-2.1-01`, `FR-2.1-02`, `FR-2.1-03`, `BR-2.1-01`, `AC-2.1-01`, `AC-2.1-02`.
  * **Verification Gate:** `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [ ] All tasks `T-2.1-01` through `T-2.1-04` completed with one commit per task.
- [ ] Confirmed zero `androidx.media3` imports inside `commonMain/domain` and `commonMain/ui`.
- [ ] Full verification gate passes: `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
