# Feature Specification: Playback Domain Contracts & Stream Quality Settings

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.1`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.2  
**Dependencies:** `1.3`, `1.4`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Define the pure-Kotlin playback domain contracts, just-in-time `/rest/stream` URL builder, network-transport-aware `PlaybackSourceResolver`, and DataStore-backed Wi-Fi vs Cellular streaming quality settings so Media3 playback (`2.2`) and UI layers remain strictly decoupled.
* **In Scope:**
  * Pure-Kotlin domain models in `commonMain/domain/model/`:
    * `AudioCodec`, `StreamQualityConfig` (`ORIGINAL_RAW` vs `TRANSCODED`), `RepeatMode`, `StorageTier`
    * `ResolvedMediaSource` (`LocalFile`, `RemoteStream`, `UnavailableOffline`)
    * `PlaybackStatus`, `PlaybackSnapshot`
    * `PlaybackEvent` (`TrackStarted`, `TrackCompleted`, `EarlySkip`, `TrackIndexChanged`, `OfflineTrackUnavailable`)
  * Pure-Kotlin domain interfaces in `commonMain/domain/`:
    * `StreamUrlBuilder` (builds signed `/rest/stream` URLs and canonical quality labels)
    * `PlaybackSourceResolver` (resolves `Track` + online state to `ResolvedMediaSource`, implemented by `RemoteOnlyPlaybackSourceResolver` here and extended by `OfflineFirstPlaybackSourceResolver` in `3.1`)
    * `PlaybackController` (`state: StateFlow<PlaybackSnapshot>`, `events: SharedFlow<PlaybackEvent>`, `playTracks`, `syncQueue`, `setRepeatMode`, `togglePlayPause`, `seekTo`, `skipNext`, `skipPrevious`, `skipToIndex`, `clearPlayback`)
    * `PlaybackSettingsRepository` (DataStore-backed Wi-Fi & Cellular streaming quality presets, with clean extension points for `3.1`/`3.2`/`3.4`)
  * `DefaultStreamUrlBuilder` & `RemoteOnlyPlaybackSourceResolver` in `commonMain/data/playback/`
  * `DataStorePlaybackSettingsRepository` in `commonMain/data/preferences/`
  * `PlaybackQualitySettingsSection` integrated into `SettingsViewModel` / `SettingsScreen` (`1.3`)
* **Out of Scope:**
  * Android Media3 `ExoPlayer` + `MediaSessionService` (`2.2`), queue engine/persistence (`2.3`), player UI (`2.4`, `2.5`), telemetry/scrobbling (`2.6`, `2.7`, `2.8`), and offline/lookahead file priority (`3.1`).

## 2. User Flows & Functional Requirements

* **FR-2.1-01 (Wi-Fi vs Cellular Streaming Quality Settings):** Users can configure separate streaming quality presets in Settings for **Wi-Fi** (default `Original / Raw`) and **Cellular** (default `Opus 192 kbps`), choosing between `Original / Raw` and `Transcoded` (`opus` / `mp3` / `aac` at `128` / `192` / `256` / `320` kbps).
* **FR-2.1-02 (Transport-Aware Stream Resolution):** When resolving a track for online playback, `RemoteOnlyPlaybackSourceResolver` selects the Wi-Fi preset for `NetworkTransport.WIFI` or `NetworkTransport.OTHER` (e.g., VPN/Ethernet/Tailscale) and the Cellular preset for `NetworkTransport.CELLULAR`, returning `ResolvedMediaSource.UnavailableOffline` when `!isOnline` or `NetworkTransport.NONE`.
* **FR-2.1-03 (Salted Stream URL Signing & Quality Labeling):** `StreamUrlBuilder` generates fresh salted auth parameters via `SubsonicAuthSigner` on every stream resolution (`/rest/stream?id=<trackId>&format=raw` for raw, or `format=<codec>&maxBitRate=<kbps>&estimateContentLength=true` for transcoded) and produces consistent `LabelMono` quality labels.

## 3. Domain Rules & Business Logic

* **BR-2.1-01 (Strict Domain & UI Isolation):** `commonMain/domain` must contain zero framework imports or inline references (`android.*`, `androidx.*`, `io.ktor.*`, `coil3.*`, `org.koin.*`, `java.*`, `javax.*`, etc., enforced by `DomainLayerIsolationTest`). `androidx.media3.*` must never appear in `commonMain/domain` or `commonMain/ui`.
* **BR-2.1-02 (Just-In-Time Stream URL Signing):** Stream URLs must never be pre-signed or stored long-term; `StreamUrlBuilder` resolves `ServerConfig` + password (`SecretStore`) on demand and returns `AppResult.Failure(DomainError.Unauthorized)` if either is absent.
* **BR-2.1-03 (Canonical Quality Label Formatting):**
  * `StreamQualityConfig.Mode.ORIGINAL_RAW`: if `track?.suffix` is non-blank and `track.bitRateKbps != null && track.bitRateKbps > 0`, format `"${track.suffix.uppercase()} ${track.bitRateKbps} kbps"`; else if `track?.suffix` is non-blank, format `track.suffix.uppercase()`; else `"Original"`.
  * `StreamQualityConfig.Mode.TRANSCODED`: format `"${quality.codec.name} ${quality.maxBitrateKbps} kbps"` (e.g., `"OPUS 192 kbps"`).
* **BR-2.1-04 (Seamless vs Reset Queue Sync Semantics):** `PlaybackController.syncQueue(tracks, currentIndex, startPositionMs, autoPlay)` treats `startPositionMs == null` as a non-disruptive queue update (preserving current playback position and play/pause state when the active track is unchanged) and non-null `startPositionMs` / `autoPlay` as an explicit seek/play-state command (used for `setQueue` and cold-start restoration).

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

import kotlinx.datetime.Instant

enum class AudioCodec(val apiValue: String) {
    RAW("raw"), OPUS("opus"), MP3("mp3"), AAC("aac")
}

enum class RepeatMode { OFF, ALL, ONE }

enum class StorageTier { PERMANENT, LOOKAHEAD }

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

sealed interface ResolvedMediaSource {
    data class LocalFile(val filePath: String, val tier: StorageTier, val qualityLabel: String) : ResolvedMediaSource
    data class RemoteStream(val url: String, val qualityLabel: String) : ResolvedMediaSource
    data class Error(val error: DomainError) : ResolvedMediaSource
    data object UnavailableOffline : ResolvedMediaSource
}

data class PlaybackSnapshot(
    val currentTrack: Track?,
    val status: PlaybackStatus,
    val positionMs: Long,
    val durationMs: Long,
    val qualityLabel: String?,
    val sourceTier: StorageTier? = null,
    val playWhenReady: Boolean = false
)

sealed interface PlaybackEvent {
    data class TrackStarted(val trackId: String, val timestamp: Instant) : PlaybackEvent
    data class TrackCompleted(val trackId: String, val timestamp: Instant) : PlaybackEvent
    data class EarlySkip(val trackId: String, val elapsedMs: Long) : PlaybackEvent
    data class TrackIndexChanged(val newIndex: Int) : PlaybackEvent
    data class OfflineTrackUnavailable(val trackId: String) : PlaybackEvent
}
```

```kotlin
package com.navifield.domain.playback

import com.navifield.domain.model.AppResult
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackSnapshot
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.ResolvedMediaSource
import com.navifield.domain.model.StreamQualityConfig
import com.navifield.domain.model.Track
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface StreamUrlBuilder {
    suspend fun buildStreamUrl(trackId: String, quality: StreamQualityConfig): AppResult<String>
    fun formatQualityLabel(quality: StreamQualityConfig, track: Track? = null): String
}

interface PlaybackSourceResolver {
    suspend fun resolve(track: Track, isOnline: Boolean): ResolvedMediaSource
}

interface PlaybackController {
    val state: StateFlow<PlaybackSnapshot>
    val events: SharedFlow<PlaybackEvent>
    suspend fun playTracks(tracks: List<Track>, startIndex: Int = 0)
    suspend fun syncQueue(
        tracks: List<Track>,
        currentIndex: Int,
        startPositionMs: Long? = null,
        autoPlay: Boolean? = null
    )
    fun setRepeatMode(repeatMode: RepeatMode)
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun skipNext()
    fun skipPrevious()
    fun skipToIndex(index: Int)
    suspend fun clearPlayback()
}
```

```kotlin
package com.navifield.domain.repository

import com.navifield.domain.model.StreamQualityConfig
import kotlinx.coroutines.flow.Flow

interface PlaybackSettingsRepository {
    fun observeWifiStreamQuality(): Flow<StreamQualityConfig>
    suspend fun setWifiStreamQuality(config: StreamQualityConfig)
    suspend fun updateWifiStreamQuality(transform: (StreamQualityConfig) -> StreamQualityConfig)
    fun observeCellularStreamQuality(): Flow<StreamQualityConfig>
    suspend fun setCellularStreamQuality(config: StreamQualityConfig)
    suspend fun updateCellularStreamQuality(transform: (StreamQualityConfig) -> StreamQualityConfig)
}
```

* **Navidrome Endpoint:** `GET <baseUrl>/rest/stream?id=<trackId>&format=<raw|codec>[&maxBitRate=<kbps>&estimateContentLength=true]` (+ salted `SubsonicAuthSigner` params `u`, `t`, `s`, `v`, `c`, `f`).

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Missing Server Config or Password** | `buildStreamUrl` called after Disconnect or Keystore invalidation. | Returns `AppResult.Failure(DomainError.Unauthorized)`; `RemoteOnlyPlaybackSourceResolver` returns `UnavailableOffline`. |
| **Offline or `NetworkTransport.NONE`** | `resolve(track, isOnline = false)` or `currentTransport() == NONE`. | Returns `ResolvedMediaSource.UnavailableOffline` without issuing network calls or URL signing. |
| **Corrupt DataStore Preferences** | Disk I/O corruption while reading streaming quality preferences. | `DataStorePlaybackSettingsRepository` catches `IOException`, emits `emptyPreferences()`, and falls back to defaults (`Wi-Fi = ORIGINAL_RAW`, `Cellular = OPUS 192 kbps`). |
| **200% Font Scale in Settings Quality Chips** | User increases system font scale to 2.0x. | Quality mode, codec, and bitrate `FilterChip`s wrap cleanly via `FlowRow` with `>= 48.dp` touch bounds. |

## 6. Acceptance Criteria

1. **AC-2.1-01 (Maps to FR-2.1-02, FR-2.1-03, BR-2.1-01, BR-2.1-02, BR-2.1-03):** Given `commonTest` unit tests for `DefaultStreamUrlBuilder` and `RemoteOnlyPlaybackSourceResolver`, when resolving under `WIFI`/`OTHER` vs `CELLULAR` vs offline, then generated `/rest/stream` URLs contain matching `format`, `maxBitRate`, `estimateContentLength`, and salted auth params, quality labels follow `BR-2.1-03`, and `DomainLayerIsolationTest` passes with zero framework imports in `commonMain/domain`.
2. **AC-2.1-02 (Maps to FR-2.1-01):** Given `DataStorePlaybackSettingsRepository` and Settings **Playback & Quality** UI tests, when toggling Wi-Fi and Cellular presets (mode, codec, bitrate), then defaults (`Wi-Fi = ORIGINAL_RAW`, `Cellular = OPUS 192 kbps`) and updated values persist across reads and render with accessible `>= 48.dp` controls.
