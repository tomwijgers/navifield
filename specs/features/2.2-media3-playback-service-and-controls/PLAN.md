# Implementation Plan: Media3 Playback Service & System Controls

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.2`  
**Dependencies:** `1.3`, `1.4`, `2.1`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.2)

---

## 1. Architecture & File Map

```text
gradle/libs.versions.toml                     # Pin media3 = "1.5.1" (exoplayer, session, common, datasource-okhttp)
shared/build.gradle.kts                       # Add Media3 libraries ONLY to androidMain.dependencies
shared/src/
├── androidMain/kotlin/com/navifield/
│   ├── di/
│   │   └── PlatformModule.android.kt         # Binds TrackLookupRegistry, ResolvingPlaybackDataSource, CoilMedia3BitmapLoader, PlaybackController (+ DisconnectCleaner)
│   └── playback/
│       ├── Media3MetadataMapper.kt           # Track <-> MediaItem + MediaMetadata (navifield:// URIs, zero secrets)
│       ├── CoilMedia3BitmapLoader.kt         # Media3 BitmapLoader backed by Coil 3 ImageLoader
│       ├── ResolvingPlaybackDataSource.kt    # ResolvingDataSource.Resolver calling PlaybackSourceResolver JIT
│       ├── NavifieldPlaybackService.kt       # MediaSessionService + ExoPlayer + AudioAttributes + BecomingNoisy
│       ├── AndroidMedia3PlaybackController.kt # PlaybackController + DisconnectCleaner + 250ms ticker + events
│       └── NotificationPermissionHelper.kt   # Android 13+ POST_NOTIFICATIONS one-time non-blocking requester
└── androidHostTest/kotlin/com/navifield/
    ├── di/KoinGraphTest.kt                   # Updated DisconnectCleaner priority check for multiple PRIORITY_CANCEL_WORK cleaners
    └── playback/
        ├── Media3MetadataMapperTest.kt
        ├── ResolvingPlaybackDataSourceTest.kt
        └── AndroidMedia3PlaybackControllerTest.kt
androidApp/src/
├── main/
│   ├── AndroidManifest.xml                   # Declares NavifieldPlaybackService (mediaPlayback foregroundServiceType)
│   └── kotlin/com/navifield/app/
│       └── MainActivity.kt                   # Wires non-blocking POST_NOTIFICATIONS launcher on first user play
└── test/kotlin/com/navifield/app/
    └── ManifestAndNetworkSecurityTest.kt     # Verifies NavifieldPlaybackService manifest declaration & intent filter
```

---

## 2. Key Technical Decisions

* **Media3 Dependencies (`BR-2.2-01`):**
  * Pin `media3 = "1.5.1"` in `gradle/libs.versions.toml`: `androidx-media3-exoplayer`, `androidx-media3-session`, `androidx-media3-common`, `androidx-media3-datasource-okhttp`.
  * Add exclusively to `androidMain.dependencies` in `shared/build.gradle.kts` (and `testImplementation` in `androidApp` only if needed for manifest/service tests).
* **Just-In-Time Stream Resolution & Metadata (`BR-2.2-02`, `FR-2.2-04`):**
  * `Media3MetadataMapper` encodes `mediaId = track.id`, `uri = "navifield://track/${track.id}"`, and `MediaMetadata.artworkUri = "navifield://cover/${coverArtId}?size=512"` (when `coverArtId != null`).
  * `ResolvingPlaybackDataSource` holds a thread-safe `TrackLookupRegistry` (`ConcurrentHashMap<String, Track>` populated by `AndroidMedia3PlaybackController` before pushing items to ExoPlayer) and a resolved-metadata map (`ConcurrentHashMap<String, ResolvedTrackInfo>`). When ExoPlayer opens `navifield://track/<trackId>`, the resolver looks up `Track`, runs `runBlocking { playbackSourceResolver.resolve(track, connectivityObserver.isCurrentlyOnline()) }` on Media3's loader thread:
    * `RemoteStream(url, label)` -> records `(label, sourceTier = null)` and returns `dataSpec.withUri(Uri.parse(url))`.
    * `LocalFile(path, tier, label)` -> records `(label, sourceTier = tier)` and returns `dataSpec.withUri(Uri.fromFile(File(path)))` (ready for `3.1`).
    * `UnavailableOffline` -> throws `OfflineTrackUnavailableException(track.id)` (subclass of `IOException`) so `Player.Listener.onPlayerError` emits `PlaybackEvent.OfflineTrackUnavailable(trackId)` and `PlaybackStatus.Error(DomainError.NetworkUnavailable)`.
  * Upstream `DataSource.Factory` uses `DefaultDataSource.Factory(context, OkHttpDataSource.Factory(okHttpCallFactory))` so both HTTP/HTTPS streams and `file://` URIs play seamlessly.
* **Offline-Capable System Cover Art (`CoilMedia3BitmapLoader`):**
  * Implements `androidx.media3.common.util.BitmapLoader`: `decodeBitmap(ByteArray)` decodes bytes via `BitmapFactory`, and `loadBitmap(Uri)` parses `navifield://cover/<coverArtId>?size=512` into `CoverArtRequest(coverArtId, CoverArtSizeBucket.CARD)` and executes `imageLoader.execute(ImageRequest.Builder(context).data(request).allowHardware(false).build())` (converting the resulting Coil `Image` to `Bitmap`), ensuring lock-screen and Bluetooth cover art works offline with zero auth leakage.
* **`NavifieldPlaybackService`:**
  * Extends `MediaSessionService`. Retrieves Koin dependencies (`ResolvingPlaybackDataSource.Factory`, `CoilMedia3BitmapLoader`) safely on `onCreate()`, builds `ExoPlayer` with `AudioAttributes(C.USAGE_MEDIA, C.AUDIO_CONTENT_TYPE_MUSIC)`, `handleAudioFocus = true`, `setHandleAudioBecomingNoisy(true)`, and `DefaultMediaSourceFactory(resolvingDataSourceFactory)`, then wraps it in `MediaSession.Builder(this, player).setBitmapLoader(coilBitmapLoader).build()`.
  * Note: Override `onTaskRemoved(rootIntent: Intent?)` to stop the service cleanly when `!player.playWhenReady || player.mediaItemCount == 0`.
* **`AndroidMedia3PlaybackController` & Seamless `syncQueue`:**
  * Connects to `NavifieldPlaybackService` lazily on first playback/sync command via `MediaController.Builder(context, SessionToken(context, ComponentName(context, NavifieldPlaybackService::class.java))).buildAsync()`, awaited via a pure-Kotlin `suspendCancellableCoroutine` `ListenableFuture` extension (no extra Guava coroutines dependency).
  * `syncQueue(tracks, currentIndex, startPositionMs, autoPlay)`:
    * Registers `tracks` in `TrackLookupRegistry`.
    * If `tracks.isEmpty()`: calls `clearPlayback()`.
    * If `startPositionMs == null` and `player.mediaItemCount > 0` and `player.currentMediaItem?.mediaId == tracks[currentIndex].id`: updates items around `currentMediaItemIndex` (`removeMediaItems` / `addMediaItems` / `moveMediaItem`) so currently playing audio continues with zero glitch.
    * Otherwise: calls `player.setMediaItems(mediaItems, currentIndex, startPositionMs ?: 0L)`, `player.prepare()`, and sets `player.playWhenReady = autoPlay ?: player.playWhenReady`.
  * `Player.Listener`:
    * Tracks `(activeTrackId, lastKnownPositionMs)` to emit `TrackStarted`, `TrackCompleted` (on `MEDIA_ITEM_TRANSITION_REASON_AUTO` or `STATE_ENDED`), `EarlySkip` (on `MEDIA_ITEM_TRANSITION_REASON_SEEK` when `previousPositionMs < 20_000L` and track changed, or on explicit `skipNext()` / `skipToIndex()`), and `TrackIndexChanged` (when Media3 advances/changes index externally, e.g., auto-advance or Bluetooth button).
    * Maps `PlaybackException` causes (`OfflineTrackUnavailableException`, `HttpDataSource.InvalidResponseCodeException` `401`/`403` -> `Unauthorized`, `SSLHandshakeException` -> `TlsError`, `IOException` -> `NetworkUnavailable`) into `PlaybackStatus.Error(...)`.
  * **Important `KoinGraphTest.kt` Note:** Existing `KoinGraphTest.kt` checks `storageCleaners.all { syncCleaner.priority < it.priority }`. Because `AndroidMedia3PlaybackController` also uses `PRIORITY_CANCEL_WORK (0)`, update `KoinGraphTest.kt` to partition cleaners into cancel-work cleaners (`priority < PRIORITY_STORAGE`) vs storage cleaners (`priority >= PRIORITY_STORAGE`) and assert all cancel-work cleaners run before all storage cleaners.

---

## 3. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
./gradlew :androidApp:assembleDebug
```
