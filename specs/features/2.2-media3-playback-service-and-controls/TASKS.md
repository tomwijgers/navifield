# Tasks: Media3 Playback Service & System Controls

**Feature ID:** `2.2`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.2)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-2.2-01: Add Media3 dependencies (`androidMain` only) and implement `Media3MetadataMapper`, `CoilMedia3BitmapLoader`, and `ResolvingPlaybackDataSource`**
  * **Commit unit:** Single commit on branch `feat/2.2-media3-playback-service-and-controls` (chained from `2.1`).
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/playback/Media3MetadataMapperTest.kt` verifying `Track` maps to `MediaItem` with `mediaId = track.id`, `navifield://track/<id>` URI, title/artist/album metadata, and `navifield://cover/<coverArtId>?size=512` artwork URI (or `null` when `coverArtId == null`), with zero auth tokens.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/playback/ResolvingPlaybackDataSourceTest.kt` verifying just-in-time resolution for `RemoteStream`, `LocalFile`, and `UnavailableOffline` (`OfflineTrackUnavailableException`), plus `ResolvedTrackInfo` capture.
  * **Implementation:**
    * Add `media3` (`1.5.1`) entries to `gradle/libs.versions.toml` and `shared/build.gradle.kts` (`androidMain.dependencies` only).
    * Create `Media3MetadataMapper.kt`, `CoilMedia3BitmapLoader.kt`, and `ResolvingPlaybackDataSource.kt` in `shared/src/androidMain/kotlin/com/navifield/playback/`.
  * **Acceptance Criteria Covered:** `FR-2.2-02`, `FR-2.2-04`, `BR-2.2-01`, `BR-2.2-02`, `AC-2.2-01`, `AC-2.2-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-2.2-02: Implement `NavifieldPlaybackService`, `NotificationPermissionHelper`, and Manifest registration**
  * **Commit unit:** Single commit after `T-2.2-01`.
  * **Tests First:**
    * Update `androidApp/src/test/kotlin/com/navifield/app/ManifestAndNetworkSecurityTest.kt` to verify `<service android:name="com.navifield.playback.NavifieldPlaybackService" android:foregroundServiceType="mediaPlayback" android:exported="true">` and its `androidx.media3.session.MediaSessionService` intent filter.
  * **Implementation:**
    * Create `NavifieldPlaybackService.kt` (`AudioAttributes`, `handleAudioFocus = true`, `setHandleAudioBecomingNoisy(true)`, `DefaultMediaSourceFactory`, `CoilMedia3BitmapLoader`, safe `onTaskRemoved`) and `NotificationPermissionHelper.kt` in `androidMain/playback/`.
    * Register `NavifieldPlaybackService` in `androidApp/src/main/AndroidManifest.xml` and wire the one-time non-blocking `POST_NOTIFICATIONS` launcher in `MainActivity.kt`.
  * **Acceptance Criteria Covered:** `FR-2.2-01`, `FR-2.2-02`, `FR-2.2-03`, `BR-2.2-03`, `AC-2.2-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest`

- [ ] **T-2.2-03: Implement `AndroidMedia3PlaybackController`, seamless `syncQueue`, error mapping, and Koin wiring**
  * **Commit unit:** Single commit after `T-2.2-02`.
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/playback/AndroidMedia3PlaybackControllerTest.kt` (Robolectric + test `Player` / `MediaController` harness) verifying:
      * `skipPrevious()` restarts current track when `positionMs > 3_000L` and skips backward when `<= 3_000L` (`BR-2.2-04`).
      * `syncQueue(startPositionMs = null)` mutates surrounding items without interrupting the active track.
      * `PlaybackEvent.TrackStarted`, `TrackCompleted`, `EarlySkip` (`< 20_000ms`), `TrackIndexChanged`, and `OfflineTrackUnavailable` emit accurately.
      * `PlaybackException` network/HTTP/TLS failures map to typed `PlaybackStatus.Error(DomainError)`.
      * `DisconnectCleaner.clearLocalData()` stops player, clears queue, and resets state to `Idle` (`BR-2.2-05`).
    * Update `shared/src/androidHostTest/kotlin/com/navifield/di/KoinGraphTest.kt` to resolve `PlaybackController` and assert cancel-work vs storage `DisconnectCleaner` ordering cleanly.
  * **Implementation:**
    * Create `AndroidMedia3PlaybackController.kt` in `androidMain/playback/` and bind `TrackLookupRegistry`, `ResolvingPlaybackDataSource.Factory`, `CoilMedia3BitmapLoader`, and `PlaybackController` (`DisconnectCleaner`) in `PlatformModule.android.kt`.
  * **Acceptance Criteria Covered:** `FR-2.2-01`, `FR-2.2-02`, `FR-2.2-03`, `FR-2.2-04`, `BR-2.2-04`, `BR-2.2-05`, `AC-2.2-02`.
  * **Verification Gate:**
    ```bash
    ./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
    ./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
    ./gradlew :androidApp:assembleDebug
    ```

---

## Feature Completion Checklist
- [ ] All tasks `T-2.2-01` through `T-2.2-03` completed with one commit per task.
- [ ] Confirmed zero `androidx.media3` imports inside `commonMain/domain` and `commonMain/ui`, and zero auth tokens in `MediaMetadata`.
- [ ] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest`, `./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest`, `./gradlew :androidApp:assembleDebug`.
- [ ] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
