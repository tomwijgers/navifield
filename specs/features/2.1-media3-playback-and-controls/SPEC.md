# Feature Specification: Media3 Playback & System Controls

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.1`  
**Est. PR Size:** M/L  
**Priority:** P0  
**Status:** Draft v1.0  
**Dependencies:** `1.3`, `1.4`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Implement gapless, background-capable audio streaming via Android Media3 `ExoPlayer` and `MediaSessionService`, exposing lock-screen, notification, and Bluetooth/Android Auto transport controls alongside independent Wi-Fi vs Cellular streaming quality selection.
* **In Scope:**
  * `NavifieldPlaybackService` (`MediaSessionService` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK`) with `ExoPlayer` configured for audio (`AudioAttributes` music playback, `handleAudioFocus = true`, `setHandleAudioBecomingNoisy(true)`).
  * Android 13+ (`POST_NOTIFICATIONS`) runtime permission prompt triggered gracefully on first playback start without blocking playback if denied.
  * System media controls: lock screen, notification shade, Bluetooth headset AVRCP buttons, and Android Auto media session metadata (title, artist, album, cached cover art URI/bitmap, duration, position, play/pause, skip next/prev, seek).
  * Gapless track transitions across consecutive `MediaItem`s in ExoPlayer's playlist.
  * Streaming URL builder resolving `/rest/stream` with fresh salted auth parameters and user-configured **Wi-Fi streaming quality** vs **Cellular streaming quality** (`Original/Raw` vs `Transcoded` codec `opus`/`mp3`/`aac` + max bitrate `128`/`192`/`256`/`320` kbps).
  * `PlaybackController` interface in `commonMain/domain` decoupling UI/ViewModels from `androidx.media3`.
* **Out of Scope:**
  * Queue engine/persistence (`2.2`), Floating Mini-Player / Full-Screen Now Playing UI / Queue sheet (`2.3`), listening telemetry/scrobbling (`2.4`, `2.5`), and offline file priority resolution (`3.1`, though `PlaybackController` defines a `PlaybackSourceResolver` hook defaulted to live streaming in this feature).

## 2. User Flows & Functional Requirements

* **FR-2.1-01 (Background & Lock-Screen Playback):** Starting any track, album, or playlist plays audio through `NavifieldPlaybackService`, continuing uninterrupted when the app is backgrounded or the screen is locked.
* **FR-2.1-02 (System Media Transport Controls):** Android notification shade, lock screen, and Bluetooth devices display current track metadata and cover art and accurately control Play, Pause, Seek, Skip Next, and Skip Previous.
* **FR-2.1-03 (Audio Focus & Becoming Noisy Handling):** Incoming calls or navigation prompts duck/pause playback cleanly according to Android audio focus rules; disconnecting headphones (`AUDIO_BECOMING_NOISY`) pauses playback immediately.
* **FR-2.1-04 (Gapless Playback):** Advancing naturally from track N to track N+1 in the ExoPlayer queue uses gapless playback without audible silence gaps when supported by the stream format.
* **FR-2.1-05 (Wi-Fi vs Cellular Streaming Quality Settings):** Users can configure separate streaming quality presets in Settings for **Wi-Fi** (default `Original / Raw`) and **Cellular** (default `Opus 192 kbps`), dynamically selecting `/rest/stream?format=raw` vs `/rest/stream?format=<codec>&maxBitRate=<kbps>` based on current network transport.

## 3. Domain Rules & Business Logic

* **BR-2.1-01 (Media3 Boundary Isolation):** `androidx.media3.*` classes must never appear in `commonMain/domain` or `commonMain/ui`; all playback commands and state (`PlaybackController.state: StateFlow<PlaybackSnapshot>`) pass through the pure-Kotlin `PlaybackController` interface.
* **BR-2.1-02 (Stream URL Signing & Quality Resolution):** Stream URLs must be resolved just-in-time via `PlaybackSourceResolver` (live `/rest/stream` in Milestone 2; extended with verified offline/lookahead checks in Milestone 3) using fresh salted auth tokens and current network type (`WIFI` vs `CELLULAR`).
* **BR-2.1-03 (Notification Permission Degradation):** Denying `POST_NOTIFICATIONS` on Android 13+ must never crash or prevent audio playback inside the foreground service.

## 4. Data Contracts & Interfaces

```kotlin
enum class AudioCodec(val apiValue: String) {
    RAW("raw"), OPUS("opus"), MP3("mp3"), AAC("aac")
}

data class StreamQualityConfig(
    val mode: Mode,
    val codec: AudioCodec = AudioCodec.OPUS,
    val maxBitrateKbps: Int = 192
) {
    enum class Mode { ORIGINAL_RAW, TRANSCODED }
}

sealed interface PlaybackStatus {
    data object Idle : PlaybackStatus
    data object Buffering : PlaybackStatus
    data object Playing : PlaybackStatus
    data object Paused : PlaybackStatus
    data class Error(val error: DomainError) : PlaybackStatus
}

interface PlaybackSourceResolver {
    suspend fun resolve(track: Track, isOnline: Boolean): ResolvedMediaSource
}

interface PlaybackController {
    val state: StateFlow<PlaybackSnapshot>
    suspend fun playTracks(tracks: List<Track>, startIndex: Int = 0)
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun skipNext()
    fun skipPrevious()
}
```

* **Navidrome Endpoint:** `GET <baseUrl>/rest/stream?id=<trackId>&format=<raw|codec>&maxBitRate=<kbps>&estimateContentLength=true`

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Network Drops While Streaming** | Device loses connectivity mid-song when no offline file exists. | ExoPlayer finishes buffered audio, emits `DomainError.NetworkUnavailable` if next buffer fails, and transitions cleanly to paused/error state without crashing service. |
| **Network Switches Wi-Fi -> Cellular** | User leaves home mid-queue. | Currently playing track finishes cleanly without jarring mid-song restart; subsequent tracks resolve with Cellular streaming quality. |
| **Skip Previous Near Track Start** | User taps Skip Previous when playback position > 3 seconds. | Restarts current track from `00:00`; if position <= 3 seconds, jumps to previous track in queue. |
| **Bluetooth Disconnects** | Headphones disconnect or power off. | `AUDIO_BECOMING_NOISY` pauses playback immediately and updates notification/UI state to `Paused`. |

## 6. Acceptance Criteria

1. **AC-2.1-01 (Maps to FR-2.1-01, FR-2.1-02, BR-2.1-01):** Given a queued album, when playback starts and the app is backgrounded, then `NavifieldPlaybackService` continues audio playback and responds to lock-screen play/pause/next/seek actions.
2. **AC-2.1-02 (Maps to FR-2.1-03):** Given active playback, when `AUDIO_BECOMING_NOISY` or transient audio focus loss occurs, then playback pauses or ducks cleanly and resumes/stays paused per standard Android media behavior.
3. **AC-2.1-03 (Maps to FR-2.1-05, BR-2.1-02):** Given Wi-Fi set to `Original/Raw` and Cellular set to `Opus 192 kbps`, when unit tests invoke the stream URL builder under simulated Wi-Fi vs Cellular transports, then generated `/rest/stream` URLs contain the matching `format` and `maxBitRate` parameters.
