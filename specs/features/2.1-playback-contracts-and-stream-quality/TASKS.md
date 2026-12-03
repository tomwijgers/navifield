# Tasks: Playback Domain Contracts & Stream Quality Settings

**Feature ID:** `2.1`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.2)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-2.1-01: Implement pure-Kotlin playback domain contracts, `DefaultStreamUrlBuilder`, and `RemoteOnlyPlaybackSourceResolver`**
  * **Commit unit:** Single commit on branch `feat/2.1-playback-contracts-and-stream-quality` (chained from Milestone 1).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/playback/DefaultStreamUrlBuilderTest.kt` verifying:
      * `/rest/stream` URL construction for `ORIGINAL_RAW` (`format=raw`, no `maxBitRate`) vs `TRANSCODED` (`format=opus&maxBitRate=192&estimateContentLength=true`).
      * Fresh salted auth query parameters (`u`, `t`, `s`, `v`, `c`, `f`).
      * Missing server config or missing password returns `AppResult.Failure(DomainError.Unauthorized)`.
      * `formatQualityLabel` formats raw (`"FLAC 980 kbps"`, `"MP3"`, `"Original"`) and transcoded (`"OPUS 192 kbps"`, `"AAC 256 kbps"`).
    * Create `shared/src/commonTest/kotlin/com/navifield/data/playback/RemoteOnlyPlaybackSourceResolverTest.kt` verifying:
      * `WIFI` and `OTHER` transports select the Wi-Fi preset; `CELLULAR` selects the Cellular preset.
      * `!isOnline` or `NetworkTransport.NONE` returns `ResolvedMediaSource.UnavailableOffline`.
  * **Implementation:**
    * Create `StreamQualityConfig.kt`, `ResolvedMediaSource.kt`, `PlaybackSnapshot.kt`, `PlaybackEvent.kt` in `commonMain/domain/model/`.
    * Create `StreamUrlBuilder.kt`, `PlaybackSourceResolver.kt`, `PlaybackController.kt` in `commonMain/domain/playback/`.
    * Create `PlaybackSettingsRepository.kt` in `commonMain/domain/repository/`.
    * Create `DefaultStreamUrlBuilder.kt` and `RemoteOnlyPlaybackSourceResolver.kt` in `commonMain/data/playback/`.
  * **Acceptance Criteria Covered:** `FR-2.1-02`, `FR-2.1-03`, `BR-2.1-01`, `BR-2.1-02`, `BR-2.1-03`, `AC-2.1-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [ ] **T-2.1-02: Implement `DataStorePlaybackSettingsRepository`, `PlaybackQualitySettingsSection`, and Settings/Koin wiring**
  * **Commit unit:** Single commit after `T-2.1-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/data/preferences/PlaybackSettingsMappingTest.kt` testing default presets (`Wi-Fi = ORIGINAL_RAW`, `Cellular = TRANSCODED opus 192 kbps`), round-trip persistence, invalid/unknown stored enum fallback, and `IOException` DataStore corruption recovery.
    * Update `SettingsViewModelTest` and create `shared/src/androidHostTest/kotlin/com/navifield/ui/settings/PlaybackQualitySettingsUiTest.kt` verifying Wi-Fi & Cellular quality mode/codec/bitrate selectors, `>= 48.dp` touch bounds, and 200% font-scale `FlowRow` wrapping in `SettingsScreen`.
  * **Implementation:**
    * Create `DataStorePlaybackSettingsRepository.kt` in `commonMain/data/preferences/`.
    * Make `SettingsSectionCard` `internal` in `SettingsScreen.kt`, create `PlaybackQualitySettingsSection.kt` in `commonMain/ui/settings/`, update `SettingsViewModel.kt` and `SettingsScreen.kt`, and bind `PlaybackSettingsRepository`, `StreamUrlBuilder`, and `PlaybackSourceResolver` in `SharedModule.kt`.
  * **Acceptance Criteria Covered:** `FR-2.1-01`, `AC-2.1-02`.
  * **Verification Gate:**
    ```bash
    ./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
    ./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
    ./gradlew :androidApp:assembleDebug
    ```

---

## Feature Completion Checklist
- [ ] All tasks `T-2.1-01` through `T-2.1-02` completed with one commit per task.
- [ ] Confirmed `DomainLayerIsolationTest` passes with zero framework imports in `commonMain/domain`.
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest`, `./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest`, `./gradlew :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
