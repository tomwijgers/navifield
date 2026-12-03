# Feature Specification: Scrobbling Sync & Settings

**Project:** Navifield  
**Milestone:** 2 — Streaming Playback, Player UI & Telemetry  
**Feature ID:** `2.7`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.2  
**Dependencies:** `1.4`, `2.6`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Implement Navidrome scrobbling (`/rest/scrobble`), shared Room v5 offline feedback queues (`pending_scrobbles` + `pending_star_mutations`), automatic reconnect flushing, and Settings Scrobbling controls.
* **In Scope:**
  * Room v5 entities & DAO (`MIGRATION_4_5`, exported `5.json`) for both `PendingScrobble` (`pending_scrobbles`) and `PendingStarMutation` (`pending_star_mutations`, consumed by `2.8` so Milestone 2 terminates cleanly at Room `v5`).
  * `NavidromeFeedbackApi` (`/rest/scrobble`, `/rest/star`, `/rest/unstar`) reusing `SubsonicErrorMapper` and `SubsonicPingEnvelope` (or shared `SubsonicBasicEnvelope`).
  * `ScrobbleRepository` & `DefaultScrobbleRepository`:
    * Settings toggle persisted in DataStore (enabled by default).
    * `submitNowPlaying(trackId)`: best-effort `/rest/scrobble?id=<id>&submission=false` when online (never persisted to `PendingScrobble` when offline).
    * `submitCompletedScrobble(trackId, timestamp)`: sends `/rest/scrobble?id=<id>&submission=true&time=<epochMs>` when online, or persists `PendingScrobble` in Room on offline/transient failure (including transient `SecretStore` password unavailability when `ServerConfig != null`).
    * `flushPendingScrobbles()`: drains rows chronologically (`ORDER BY played_at_ms ASC, id ASC`), deleting each row upon `AppResult.Success` (or dropping unrecoverable Subsonic error code `70` "Data not found" rows, and dropping server-rejected rows after `retryCount >= 5` retries) and stopping cleanly on transient network/auth errors.
  * `ScrobbleTelemetryHook` (`PlaybackTelemetryHook` from `2.6`) forwarding 5s play start (`submitNowPlaying`) and single-session completion (`submitCompletedScrobble`).
  * `ReconnectSyncFlusher` observing `ConnectivityObserver.observeIsOnline()` (app-scoped in `APP_BACKGROUND_SCOPE_QUALIFIER`, started idempotently in `NavifieldApplication.onCreate()`) over an extensible `OfflineQueueFlusher` list (`DisconnectCleaner` `PRIORITY_CANCEL_WORK`).
  * `ScrobblingSettingsSection` integrated into `SettingsViewModel` / `SettingsScreen` (toggle switch, pending count in `LabelMono`, and manual **Flush Now** action).
* **Out of Scope:**
  * Local telemetry tracking (`2.6`), Favorites `/rest/star` repository & Heart UI (`2.8`), and client-local playlists (`4.1`).

## 2. User Flows & Functional Requirements

* **FR-2.7-01 (Scrobbling with Offline Retry Queue):** When scrobbling is enabled in Settings, play starts send best-effort `/rest/scrobble?submission=false` and completed plays submit `/rest/scrobble?submission=true&time=<epochMs>`; if offline or failing with a transient error, the completed scrobble persists in `PendingScrobble` (Settings displays pending count) and flushes in chronological order on reconnect.
* **FR-2.7-02 (Settings Scrobbling Toggle & Manual Flush):** Users can enable/disable Navidrome scrobbling in Settings, view the pending offline scrobble count, and manually trigger **Flush Now**.

## 3. Domain Rules & Business Logic

* **BR-2.7-01 (Single Scrobble Per Play Session):** Consistent with `BR-2.6-02`, a single continuous track play session must enqueue at most one `PendingScrobble` submission.
* **BR-2.7-02 (Best-Effort Now Playing Only):** `"Now playing"` notifications (`submission=false`) must never accumulate inside `pending_scrobbles` when offline; only completed scrobbles (`submission=true`) queue for retry.
* **BR-2.7-03 (Scrobbling Toggle Isolation):** Disabling Navidrome scrobbling in Settings skips `/rest/scrobble` calls and `PendingScrobble` queueing while local listening telemetry (`2.6`) continues recording normally.
* **BR-2.7-04 (Poison-Row Protection):** If `/rest/scrobble` returns Subsonic error code `70` (`Data not found`, e.g., track deleted on server), `flushPendingScrobbles()` deletes that row and continues draining subsequent queued scrobbles rather than wedging the queue permanently.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

import kotlinx.datetime.Instant

enum class StarItemType { TRACK, ALBUM }

data class PendingScrobble(
    val id: Long,
    val trackId: String,
    val playedAt: Instant,
    val retryCount: Int = 0
)

data class PendingStarMutation(
    val itemType: StarItemType,
    val itemId: String,
    val desiredStarred: Boolean,
    val updatedAt: Instant
)
```

```kotlin
package com.navifield.domain.repository

import com.navifield.domain.model.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

interface ScrobbleRepository {
    fun observePendingScrobbleCount(): Flow<Int>
    fun observeScrobblingEnabled(): Flow<Boolean>
    suspend fun setScrobblingEnabled(enabled: Boolean)
    suspend fun submitNowPlaying(trackId: String)
    suspend fun submitCompletedScrobble(trackId: String, timestamp: Instant)
    suspend fun flushPendingScrobbles(): AppResult<Int>
}
```

* **Navidrome Endpoint:** `GET <baseUrl>/rest/scrobble?id=<trackId>&submission=<true|false>[&time=<epochMs>]` (plus `/rest/star` and `/rest/unstar` methods in `NavidromeFeedbackApi` for `2.8`).

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Scrobbling Disabled in Settings** | User turns off Navidrome scrobbling toggle. | Local telemetry (`2.6`) continues recording normally, while `/rest/scrobble` calls and `PendingScrobble` queueing are skipped (`BR-2.7-03`). |
| **Mid-Flush Network Drop** | App flushes 2 of 5 queued scrobbles, then loses connectivity on #3. | Rows 1–2 are deleted; rows 3–5 remain intact in chronological order and `flushPendingScrobbles()` returns `Failure(NetworkUnavailable)`. |
| **Deleted Track in `pending_scrobbles`** | Server returns Subsonic code `70` (`Data not found`). | Row is deleted as unrecoverable so remaining valid scrobbles continue flushing (`BR-2.7-04`). |
| **Disconnect While Pending Scrobbles Exist** | User disconnects from server. | `ReconnectSyncFlusher` cancels active flushes (`PRIORITY_CANCEL_WORK`) and `OfflineSyncQueueDao.clearAll()` wipes queued rows. |

## 6. Acceptance Criteria

1. **AC-2.7-01 (Maps to FR-2.7-01, BR-2.7-01, BR-2.7-02, BR-2.7-03, BR-2.7-04):** Given scrobbling enabled while offline, when a track completes, then a single `PendingScrobble` row persists in Room (zero rows for `submitNowPlaying`) and flushes chronologically via `/rest/scrobble` on `flushPendingScrobbles()` or reconnect; when disabled, zero requests or Room rows occur.
2. **AC-2.7-02 (Maps to FR-2.7-02):** Given Settings **Scrobbling** section UI tests, when toggling scrobbling or viewing pending scrobble count, then controls maintain `>= 48.dp` bounds, `LabelMono` (`tnum`) count, and working **Flush Now** trigger.
