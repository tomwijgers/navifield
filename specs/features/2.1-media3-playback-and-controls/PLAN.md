# Implementation Plan: Media3 Playback & System Controls

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.1`  
**Dependencies:** `1.3`, `1.4`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.2), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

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
│   └── ui/settings/
│       └── PlaybackQualitySettingsSection.kt  # Integrated into SettingsScreen
├── androidMain/kotlin/com/navifield/
│   └── playback/
│       ├── NavifieldPlaybackService.kt       # MediaSessionService + ExoPlayer + AudioFocus + BecomingNoisy
│       ├── Media3MetadataMapper.kt           # Track -> MediaItem + MediaMetadata (cover art URI/key)
│       ├── AndroidMedia3PlaybackController.kt
│       └── NotificationPermissionHelper.kt   # Android 13+ POST_NOTIFICATIONS non-blocking requester
├── commonTest/kotlin/com/navifield/
│   ├── data/playback/
│   │   ├── DefaultStreamUrlBuilderTest.kt
│   │   └── RemoteOnlyPlaybackSourceResolverTest.kt
│   └── data/preferences/PlaybackSettingsMappingTest.kt
└── androidUnitTest/kotlin/com/navifield/
    └── playback/
        ├── Media3MetadataMapperTest.kt
        └── AndroidMedia3PlaybackControllerTest.kt
androidApp/src/main/AndroidManifest.xml        # Declares NavifieldPlaybackService (mediaPlayback foregroundServiceType)
```

---

## 2. Key Technical Decisions

* **Media3 Boundary Isolation (`BR-2.1-01`):**
  * `androidx.media3.*` (`media3-exoplayer`, `media3-session`, `media3-common`, `media3-datasource-okhttp`) is added exclusively to `androidMain` dependencies in `shared/build.gradle.kts` (plus `androidApp` if needed for manifest/service checks). `commonMain` never imports `androidx.media3`.
* **Just-In-Time Stream URL Signing & Quality Resolution (`BR-2.1-02`):**
  * `DefaultStreamUrlBuilder` reads `ServerConfig` + password (`SecretStore`), signs fresh salted parameters via `SubsonicAuthSigner`, and builds `<baseUrl>/rest/stream?id=<trackId>&format=raw` (for `ORIGINAL_RAW`) or `format=<codec>&maxBitRate=<kbps>&estimateContentLength=true` (for `TRANSCODED`).
  * `RemoteOnlyPlaybackSourceResolver` inspects `ConnectivityObserver.currentTransport()`: uses `wifiStreamQuality` for `WIFI`/`OTHER`, `cellularStreamQuality` for `CELLULAR`, and returns `ResolvedMediaSource.UnavailableOffline` when `!isOnline`.
* **ExoPlayer & MediaSessionService (`NavifieldPlaybackService`):**
  * `ExoPlayer.Builder(context)` configured with `AudioAttributes(USAGE_MEDIA, CONTENT_TYPE_MUSIC)`, `handleAudioFocus = true`, and `setHandleAudioBecomingNoisy(true)`.
  * Custom `MediaSession.Callback` resolves `MediaItem` stream URIs lazily via `PlaybackSourceResolver` on queue item load so salted tokens stay fresh and network transitions (`WIFI` -> `CELLULAR`) apply to upcoming tracks without restarting the active track.
  * Position ticker coroutine emits `PlaybackSnapshot` updates every `250ms` while `Playing`, and emits `PlaybackEvent.TrackStarted`, `TrackCompleted`, and `EarlySkip` (`positionMs < 20_000L` on user skip).
  * Skip-previous logic: if `positionMs > 3_000L`, `seekTo(0L)`; else jump to `previousMediaItemIndex`.
* **Notification Permission (`BR-2.1-03`):**
  * On Android 13+ (`API >= 33`), `MainActivity` requests `POST_NOTIFICATIONS` once on first user-initiated play without blocking `PlaybackController.playTracks(...)` if denied.

---

## 3. Verification Gate

```bash
./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug
```
