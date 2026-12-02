# Project Constitution: Navifield

**Version:** 1.3  
**Last Updated:** 2026-12-02

This document defines the immutable architectural rules, technology stack, coding standards, and operational guardrails for **Navifield**. All AI agents and developers must strictly adhere to these rules when generating specifications, plans, tasks, and code.

## 1. Project Overview & Domain Boundaries

* **Product Name:** Navifield
* **Core Purpose:** A Spotify-inspired personal music streaming and offline audio player built with Kotlin Multiplatform and Compose Multiplatform that connects exclusively to a user's self-hosted Navidrome (OpenSubsonic/Subsonic) server, indexes library metadata locally, verifies offline downloads and temporary lookahead caches before persistence, supports Navidrome-synced Favorites and scrobbling with offline retry queues, and provides client-local playlists and optional infinite playlist generation/extension powered by Gemini.
* **Geographic / Domain Scope:** Personal self-hosted music streaming with full offline playback support for explicitly downloaded items and temporary 5-track lookahead caching. Google Drive integration is explicitly excluded. Local and AI-generated playlists remain strictly client-local and never sync back to Navidrome.
* **Primary Surfaces:**
  1. Android Mobile App (Primary Target — Compose Multiplatform UI + Android Media3 Foreground Playback Service)
  2. Android System Media Controls (Lock screen, notification shade, Bluetooth/Android Auto metadata & transport controls via Media3 MediaSession)

## 2. Technology Stack & Module Architecture

* **Language & Targets:** Kotlin 2.2+ (K2 compiler) on Gradle 9.1+ / AGP 9.x, targeting Android in a KMP module layout (`commonMain`, `androidMain`, `commonTest`, `androidHostTest`) so domain, networking, persistence, and Compose UI remain KMP-clean without premature iOS/Web build overhead.
* **Android SDK & Platform Baselines:**
  * `minSdk = 28` (Android 9.0+), `targetSdk = 35`, `compileSdk = 35`.
  * Required Android permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` (Android 14+), and `POST_NOTIFICATIONS` (Android 13+ runtime permission for playback/download notifications).
  * Cleartext HTTP traffic for self-hosted LAN/Tailscale Navidrome servers is explicitly permitted via Android `network_security_config.xml` (HTTPS is still preferred and encouraged whenever configured).
* **Workspace / Module Structure:** Two-module Gradle KMP architecture (`:shared` + `:androidApp`):
  * **Canonical Package & Android Identifiers:**
    * Root Kotlin package: `com.navifield` (`com.navifield.domain`, `com.navifield.data`, `com.navifield.ui`)
    * `:shared` Android namespace: `com.navifield.shared` (configured with `com.android.kotlin.multiplatform.library` + Kotlin Multiplatform `androidLibrary` target, AGP 9.x + Kotlin 2.2+)
    * `:androidApp` Android namespace & `applicationId`: `com.navifield.app` (configured with `com.android.application` using AGP 9 built-in Kotlin)
  * `:shared` (KMP library module):
    * `commonMain/domain` — Pure Kotlin models, repository/service interfaces (including `SecretStore`), use cases, verification rules, and typed `DomainError` definitions. Zero framework imports.
    * `commonMain/data` — Navidrome (OpenSubsonic) Ktor client, Gemini REST Ktor client, Room KMP database/DAOs, atomic file/cache storage managers, offline retry queues (scrobbles/favorites), and playback telemetry recorders.
    * `commonMain/ui` — Compose Multiplatform screens, ViewModels (`androidx.lifecycle:lifecycle-viewmodel`), navigation (`navigation-compose`), Coil 3 image integration, and `NavifieldTheme` design tokens.
    * `androidMain` — Android Media3 `ExoPlayer` + `MediaSessionService`, Android Keystore AES-256-GCM-encrypted `SecretStore` backed by Jetpack DataStore, `WorkManager` background download/sync workers, `network_security_config` / OkHttp engine configuration, and Media3 `MetadataRetriever` audio header/duration validator (with platform `MediaMetadataRetriever` as fallback only).
  * `:androidApp` (thin Android application module) — `Application` entry point (Koin & Coil initialization), `MainActivity`, AndroidManifest permissions/service declarations, and `network_security_config.xml`.
* **Dependency Injection:** Koin (`koin-core`, `koin-compose-viewmodel`) with interface-first bindings (`domain` interfaces bound to `data` / `androidMain` implementations).
* **Networking & Serialization:** Ktor Client (`ktor-client-core`, `ktor-client-okhttp` on Android) + `kotlinx.serialization` JSON (`ignoreUnknownKeys = true`).
* **Image Loading & Cover Art Caching:** Coil 3 (`coil-compose`, `coil-network-ktor3`) with custom cache keys (`memoryCacheKey` and `diskCacheKey`) derived strictly from `coverArtId` + canonical size bucket (`cover_${coverArtId}_${sizeBucket}`, never the full request URL, because per-request salted auth parameters `t`/`s` change on every call and would cause 100% cache misses and break offline album art). Disk cache is isolated in `cache/cover_art/` with a 250 MB LRU cap.
* **Concurrency & Time:** Kotlin Coroutines + `Flow` (`StateFlow` for UI state, `SharedFlow` for one-off events) and `kotlinx-datetime` (`Instant` in UTC for all persisted timestamps).
* **Local Persistence & Encrypted Secret Storage:**
  * Room KMP (`androidx.room`) for catalog metadata, server & local playlists, listening telemetry, offline scrobble/favorite retry queues, persisted playback queue, and verified download/cache registry records.
  * `SecretStore` interface in `domain` implemented in `androidMain` via Jetpack DataStore (`datastore-preferences-core`) with Android Keystore AES-256-GCM encryption for Navidrome credentials/password/token and the optional Gemini BYOK API key. Deprecated `EncryptedSharedPreferences` is **forbidden**.
  * Separated app-private storage directories with **same-mount staging subdirectories** so atomic renames never cross filesystems:
    * Permanent offline downloads: `files/offline_verified/` (staging in `files/offline_verified/.staging/`)
    * Temporary 5-track queue lookahead cache: `cache/lookahead_verified/` (staging in `cache/lookahead_verified/.staging/`)
  * **Disk-Space Reserve Guardrails:** Abort temporary lookahead caching when free app storage drops below **250 MB**; abort explicit offline downloads with `DomainError.InsufficientStorage` when free app storage is below **100 MB + expected file size**.

## 3. Data Sourcing & External Integrations

* **Primary Data Source (Navidrome / OpenSubsonic API):**
  * Uses Subsonic REST API v1.16.1+ / OpenSubsonic extensions: `/rest/ping`, `/rest/getScanStatus`, `/rest/getArtists`, `/rest/getArtist`, `/rest/getAlbumList2`, `/rest/getAlbum`, `/rest/getSong`, `/rest/getGenres`, `/rest/getPlaylists`, `/rest/getPlaylist`, `/rest/getCoverArt`, `/rest/stream`, `/rest/download`, `/rest/scrobble`, `/rest/star`, `/rest/unstar`, `/rest/getStarred2`, and `/rest/getSimilarSongs2`.
  * Authenticates via salted MD5 token (`t` + `s` parameters) or OpenSubsonic token auth over HTTPS or cleartext HTTP (for LAN/Tailscale servers).
  * Incremental sync checks `/rest/getScanStatus` (`lastScan` / `count`) and diffs paged `getAlbumList2` / `getPlaylists` / `getStarred2` metadata against Room so unchanged albums skip redundant track fetches.
  * Supports both untouched original downloads (`/rest/download` or `/rest/stream?format=raw`) and server-side transcoded streams (`/rest/stream?format=<codec>&maxBitRate=<kbps>`).
* **Secondary Optional Integration (Gemini REST API — Lowest Priority, P3):**
  * Direct Ktor POST requests to `generativelanguage.googleapis.com/v1beta/models/<model>:generateContent` (defaulting to `gemini-flash-latest`, configurable in Settings) using a user-supplied Bring-Your-Own-Key (BYOK) header (`x-goog-api-key`) and strict `responseSchema` Structured Outputs.
  * For large libraries (> 1,000 tracks), uses **single-shot deterministic local pre-filtering**: Room queries build a bounded candidate subset scored by prompt keywords and local listening telemetry before sending one `generateContent` request.
  * Strictly one-way read/generate: AI-generated playlists and infinite queue extensions remain local to Navifield and are **never** written back to the Navidrome server.
* **Fallback Policy:**
  * If Gemini is unconfigured (no BYOK key), offline, or returns an error, infinite playlist continuation must fall back deterministically to local catalog similarity (matching genre, artist, or Navidrome `/rest/getSimilarSongs2` when online) without blocking playback.

## 4. Coding Standards & Hard Guardrails (Negative Constraints)

* **Strict Layer Separation:**
  * **Do NOT** import `androidx.media3`, `android.*`, `ktor.*`, `coil3.*`, or `androidx.room.*` inside `domain`.
  * **Do NOT** execute network calls, file I/O, or SQL queries directly inside `@Composable` functions.
* **Verified Storage Guardrail (Zero Unverified Persistence):**
  * **Do NOT** expose or register any downloaded or cached audio file as playable offline until it writes to a same-mount `.part` staging file, passes integrity verification (exact byte-size match `actualBytes == expectedBytes > 0` against `song.size` / `Content-Length` for raw downloads; HTTP 200/206 complete + non-empty + valid audio container header + decoded duration match within ±2 seconds via Media3 `MetadataRetriever` for transcoded streams), and completes an atomic rename from `.part` to its final filename.
* **Cache Isolation Guardrail:**
  * **Do NOT** mix permanent offline downloads with temporary 5-track lookahead cache files or cover art cache; eviction of temporary lookahead or cover art files must never delete user-pinned offline downloads.
* **Error Handling:**
  * **Do NOT** swallow exceptions silently or expose raw stack traces in the UI. Map all failures into typed `DomainError` variants.
* **Testing Mandate (Test-First):**
  * Domain logic, verification rules, queue lookahead triggers, candidate pre-filtering, and OpenSubsonic/Gemini JSON mappers must have unit tests in `commonTest` written before implementation code, tested against saved JSON fixture payloads.

## 5. Canonical Patterns (Few-Shot Anchors)

```kotlin
sealed interface DomainError {
    data object NetworkUnavailable : DomainError
    data class TlsError(val message: String) : DomainError
    data object Unauthorized : DomainError
    data class InvalidUrl(val rawUrl: String) : DomainError
    data class InsufficientStorage(val requiredBytes: Long, val availableBytes: Long) : DomainError
    data class VerificationFailed(val trackId: String, val reason: String) : DomainError
    data class ServerError(val code: Int, val message: String) : DomainError
    data class AiUnavailable(val reason: String) : DomainError
}

/**
 * Canonical fallible return type for repository and service operations.
 * All fallible domain operations MUST return AppResult<T> rather than kotlin.Result<T>
 * because DomainError is a typed sealed interface, not a Throwable.
 */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: DomainError) : AppResult<Nothing>
}

sealed interface DownloadVerificationMode {
    data class ExactByteSize(val expectedBytes: Long) : DownloadVerificationMode
    data class TranscodedStream(val expectedDurationSec: Int, val toleranceSec: Int = 2) : DownloadVerificationMode
}

interface SecretStore {
    suspend fun getNavidromePassword(): String?
    suspend fun saveNavidromePassword(password: String)
    suspend fun clearNavidromePassword()
    suspend fun getGeminiApiKey(): String?
    suspend fun saveGeminiApiKey(apiKey: String)
    suspend fun clearGeminiApiKey()
    suspend fun clearAll()
}
```

## 6. Commands & Verification Gates

* **Unit Tests (Common & Android):** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest` (runs `:shared` KMP common/host tests and `:androidApp` unit tests)
* **Static Analysis / Lint:** `./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest` (with `lint.checkDependencies = true` in `:androidApp` covering `:shared`)
* **Build Verification:** `./gradlew :androidApp:assembleDebug`

## 7. Security, Privacy & Agent Workflow Rules

* **Privacy & Secrets:** Never log Navidrome passwords, auth salts/tokens, or Gemini BYOK API keys in Logcat or crash diagnostics. Before enabling Gemini BYOK, display a clear privacy notice explaining what catalog/telemetry metadata is sent to Google's Gemini API.
* **Priority Order:** Core Navidrome catalog sync, Spotify-style playback UI, verified offline downloads, and verified 5-track temporary lookahead caching take strict precedence over local infinite playlists (P2) and Gemini BYOK playlist features (P3).
* **SDD Gate Rule:** Before writing application code for a feature, verify `specs/CONSTITUTION.md`, `specs/DESIGN_SYSTEM.md`, `specs/ROADMAP.md`, and the feature's `SPEC.md`, `PLAN.md`, and `TASKS.md` exist under `specs/features/<milestone>.<number>-<feature-name>/` and align with zero terminology drift.
* **One-Task Execution:** Execute one incomplete task per implementation turn and run the verification gate before marking it complete.
