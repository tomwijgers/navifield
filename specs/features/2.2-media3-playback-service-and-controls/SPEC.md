# Feature Specification: Media3 Playback Service & System Controls

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.2`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.2  
**Dependencies:** `1.3`, `1.4`, `2.1`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Implement gapless, background-capable audio streaming via Android Media3 `ExoPlayer` and `MediaSessionService`, exposing lock-screen, notification, and Bluetooth/Android Auto transport controls with truly just-in-time stream resolution and offline-capable cover art loading.
* **In Scope:**
  * `NavifieldPlaybackService` (`MediaSessionService` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK`) with `ExoPlayer` configured for audio (`AudioAttributes` music playback, `handleAudioFocus = true`, `setHandleAudioBecomingNoisy(true)`).
  * `ResolvingPlaybackDataSource` (`ResolvingDataSource.Resolver` backed by `OkHttpDataSource` + `DefaultDataSource`) calling `PlaybackSourceResolver.resolve(track, isOnline)` just-in-time when ExoPlayer opens each `MediaItem` (supporting gapless next-track preparation and mid-queue `WIFI -> CELLULAR` transitions).
  * `CoilMedia3BitmapLoader` implementing Media3 `BitmapLoader` backed by Coil 3's disk-first `ImageLoader` (`cache/cover_art/`), paired with stable `navifield://cover/<coverArtId>?size=512` `artworkUri`s in `Media3MetadataMapper` so salted auth URLs never leak to system media surfaces and lock-screen/Bluetooth artwork works offline.
  * Android 13+ (`POST_NOTIFICATIONS`) non-blocking runtime permission prompt triggered once on first user-initiated playback start (`MainActivity.kt` + `NotificationPermissionHelper`).
  * `AndroidMedia3PlaybackController` implementing `PlaybackController` (`2.1`) and `DisconnectCleaner` (`PRIORITY_CANCEL_WORK`), supporting seamless queue diffing (`syncQueue`), 3-second skip-previous rule, `skipToIndex`, `250ms` position ticker, `PlaybackEvent` emission (`TrackStarted`, `TrackCompleted`, `EarlySkip`, `TrackIndexChanged`, `OfflineTrackUnavailable`), and `DomainError` mapping.
* **Out of Scope:**
  * Stream domain contracts & quality settings UI (`2.1`), queue engine/persistence (`2.3`), Mini-Player/Now Playing/Queue UI (`2.4`, `2.5`), telemetry/scrobbling (`2.6`, `2.7`), and verified offline download storage (`3.1`).

## 2. User Flows & Functional Requirements

* **FR-2.2-01 (Background & Lock-Screen Playback):** Starting playback plays audio through `NavifieldPlaybackService`, continuing uninterrupted when the app is backgrounded or the screen is locked.
* **FR-2.2-02 (System Media Transport Controls & Offline Cover Art):** Android notification shade, lock screen, Bluetooth AVRCP, and Android Auto display current track title, artist, album, and Coil-cached cover art and accurately handle Play, Pause, Seek, Skip Next, and Skip Previous.
* **FR-2.2-03 (Audio Focus & Becoming Noisy Handling):** Incoming calls or navigation prompts duck/pause playback cleanly via Media3 audio focus handling; disconnecting headphones (`AUDIO_BECOMING_NOISY`) pauses playback immediately.
* **FR-2.2-04 (Gapless Playback & Just-In-Time Stream Resolution):** Advancing naturally from track N to track N+1 in ExoPlayer's playlist uses gapless transitions and resolves each track's URI via `PlaybackSourceResolver` only when ExoPlayer opens that track's data source.

## 3. Domain Rules & Business Logic

* **BR-2.2-01 (Media3 Boundary Isolation):** `androidx.media3.*` dependencies may exist only in `shared/build.gradle.kts` `androidMain` (and `:androidApp` if needed for tests) and must never appear in `commonMain/domain` or `commonMain/ui`.
* **BR-2.2-02 (Zero Secret Leakage in MediaMetadata):** `Media3MetadataMapper` must use placeholder URIs (`navifield://track/<trackId>` and `navifield://cover/<coverArtId>?size=512`) instead of signed `/rest/stream` or `/rest/getCoverArt` URLs containing salted `t`/`s` auth tokens.
* **BR-2.2-03 (Notification Permission Degradation):** Denying `POST_NOTIFICATIONS` on Android 13+ must never crash or prevent audio playback inside `NavifieldPlaybackService`.
* **BR-2.2-04 (Skip Previous 3-Second Rule & Early Skip Telemetry):** Calling `skipPrevious()` (or receiving a hardware/notification previous command while `positionMs > 3_000L`) restarts the current track at `00:00`; when `positionMs <= 3_000L`, it skips to the previous queue item. Explicit skips away from a track whose elapsed position is `< 20_000L` emit `PlaybackEvent.EarlySkip`.
* **BR-2.2-05 (Clean Disconnect Teardown):** `AndroidMedia3PlaybackController` implements `DisconnectCleaner` (`PRIORITY_CANCEL_WORK`), stopping playback, clearing all `MediaItem`s, and resetting `PlaybackSnapshot` to `Idle` when Disconnect or server switch runs.

## 4. Data Contracts & Interfaces

Implements `PlaybackController` (`2.1`) and `DisconnectCleaner` (`1.3`) in `androidMain`:

* **Service URI Conventions (internal to `androidMain/playback/`):**
  * Track media URI: `navifield://track/<trackId>`
  * Cover art URI: `navifield://cover/<coverArtId>?size=512`

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Network Drops While Streaming** | Device loses connectivity mid-song when no offline file exists. | ExoPlayer finishes buffered audio; if next read/track fails, emits `PlaybackStatus.Error(DomainError.NetworkUnavailable)` without crashing service. |
| **Network Switches Wi-Fi -> Cellular** | User leaves home mid-queue. | Active track finishes cleanly without mid-song restart; upcoming track N+1 resolves with Cellular quality inside `ResolvingPlaybackDataSource`. |
| **Skip Previous Near Track Start** | User taps Skip Previous at `positionMs > 3_000L` vs `<= 3_000L`. | Restarts current track at `00:00` when `> 3_000L`; jumps to previous track when `<= 3_000L`. |
| **Bluetooth Disconnects** | Headphones disconnect or power off. | `AUDIO_BECOMING_NOISY` pauses playback immediately and updates `PlaybackSnapshot.status` to `Paused`. |
| **Hardware Next/Previous From Lock Screen** | User skips via Bluetooth headset or notification shade. | `Player.Listener` emits `TrackIndexChanged` and `EarlySkip` (`< 20_000ms`) / `TrackCompleted` (`STATE_ENDED` or auto-advance) identically to in-app controls. |
| **Disconnect While Playing** | User confirms Disconnect in Settings during active playback. | `AndroidMedia3PlaybackController.clearLocalData()` stops player, clears queue, cancels ticker, and resets snapshot to `Idle`. |

## 6. Acceptance Criteria

1. **AC-2.2-01 (Maps to FR-2.2-01, FR-2.2-02, BR-2.2-01, BR-2.2-02):** Given `NavifieldPlaybackService` registered in `AndroidManifest.xml` (`foregroundServiceType="mediaPlayback"`), when mapping `Track`s and loading artwork, then `MediaItem`s contain non-secret `navifield://` URIs, `CoilMedia3BitmapLoader` resolves artwork from Coil's disk-first `ImageLoader`, and zero `androidx.media3` imports exist in `commonMain`.
2. **AC-2.2-02 (Maps to FR-2.2-04, BR-2.2-04, BR-2.2-05):** Given `ResolvingPlaybackDataSource` and `AndroidMedia3PlaybackController` tests in `androidHostTest`, when ExoPlayer opens a track, skips previous (`> 3s` vs `<= 3s`), encounters network failure, or receives `clearLocalData()`, then stream resolution happens just-in-time, events (`TrackStarted`, `TrackCompleted`, `EarlySkip`) emit accurately, errors map to `DomainError`, and disconnect clears playback cleanly.
