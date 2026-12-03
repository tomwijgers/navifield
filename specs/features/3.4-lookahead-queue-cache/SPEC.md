# Feature Specification: Temporary 5-Track Lookahead Queue Cache

**Project:** Navifield  
**Milestone:** 3 — Integrity-Verified Offline Downloads & 5-Track Lookahead Cache  
**Feature ID:** `3.4`  
**Est. PR Size:** M  
**Priority:** P1  
**Status:** Ready v1.1  
**Dependencies:** `2.3`, `2.4`, `2.5`, `3.1`, `3.3`  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Automatically pre-fetch, integrity-verify, and temporarily cache up to the next **5 upcoming tracks** in the active playback queue inside an isolated cache directory so playback survives transient dead zones.
* **In Scope:**
  * `LookaheadCacheCoordinator` observing `PlaybackQueueState` (`currentIndex` and upcoming `QueueItem`s) and implementing `LookaheadCacheCleaner` (`3.3`).
  * Pre-fetching up to the next 5 tracks (`currentIndex + 1 .. currentIndex + 5`) into `cache/lookahead_verified/` through `VerifiedStorageEngine` (`3.1`).
  * Sliding-window eviction removing any lookahead files outside `[currentIndex .. currentIndex + 5]` whenever the queue advances, is reordered, or is replaced.
  * Transport policy via `ConnectivityObserver.observeTransport()` (`1.4`): runs on **both Wi-Fi and Cellular by default** (using **Cellular streaming quality** when on cellular and **Offline quality** when on Wi-Fi), with a Settings toggle **"Wi-Fi only lookahead caching"** in `PlaybackSettingsRepository`.
  * Visual indicator (`VerificationBadgeState.LOOKAHEAD_CACHED` using `NavifieldTheme.colors.statusLookaheadCached` + bolt/cache icon) in Queue, Mini-Player, and track rows when cached solely in lookahead storage.
  * Wiring Settings **"Clear Lookahead Cache"** action (`3.3`) via `LookaheadCacheCleaner`.
* **Out of Scope:**
  * Permanent offline downloads (`3.2`) and Infinite Play track generation (`4.2`, though newly appended infinite tracks immediately enter the lookahead window as the queue advances).

## 2. User Flows & Functional Requirements

* **FR-3.4-01 (Automatic 5-Track Lookahead Pre-Fetch):** Whenever active playback is loaded and online (and allowed by the Wi-Fi-only toggle), the coordinator sequentially/boundedly downloads and verifies tracks in `(currentIndex + 1) .. min(queue.lastIndex, currentIndex + 5)` that are neither permanently downloaded nor already lookahead-cached.
* **FR-3.4-02 (Sliding Window Eviction):** Whenever `currentIndex` advances, items are reordered/removed, or the queue is replaced, any files in `cache/lookahead_verified/` whose `trackId` is no longer in the active `[currentIndex .. currentIndex + 5]` window (or active track) are evicted automatically.
* **FR-3.4-03 (Permanent Download De-duplication & Protection):** Lookahead caching skips any track already verified in `files/offline_verified/`, and lookahead eviction never deletes or modifies files in `files/offline_verified/`.
* **FR-3.4-04 (Cellular vs Wi-Fi Policy):** By default, lookahead runs on both Wi-Fi and Cellular (selecting the user's Cellular transcode quality preset when on cellular to avoid excessive mobile data usage); enabling **"Wi-Fi only lookahead caching"** in Settings suspends new lookahead downloads on cellular without evicting already-cached tracks.
* **FR-3.4-05 (Visual Indicator & Manual Clear):** Tracks present in `cache/lookahead_verified/` (and not permanently downloaded) display `StatusLookaheadCached` (bolt icon with `"Temporarily cached for lookahead"` `contentDescription`); users can clear the entire lookahead cache from Settings.

## 3. Domain Rules & Business Logic

* **BR-3.4-01 (Window Boundary Formula):** Given queue `Q` (`List<QueueItem>`) and active index `i`, the retained lookahead set is `W = { Q[k].track.id | i <= k <= min(i + 5, Q.lastIndex) }`. Any `LOOKAHEAD` record with `trackId !in W` must be evicted (deferring file deletion for an outgoing replaced active track until ExoPlayer detaches from its file descriptor).
* **BR-3.4-02 (Mandatory Pre-Cache Verification):** Lookahead files must pass the exact same `VerifiedStorageEngine` checks (`BR-3.1-01` / `BR-3.1-02`) and disk-space reserve (`>= 250 MB` free) as permanent downloads; failed lookahead transfers delete `.part`, silently skip the track, and never crash playback or display intrusive error popups.
* **BR-3.4-03 (Repeat-All Wraparound Awareness):** When `RepeatMode == ALL` and `queue.size > 1`, the lookahead window wraps modulo `queue.size` up to 5 distinct upcoming tracks ahead of `currentIndex`.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.storage

interface LookaheadCacheCoordinator : LookaheadCacheCleaner {
    fun startObserving()
    suspend fun reconcileWindow(queue: List<QueueItem>, currentIndex: Int, repeatMode: RepeatMode)
    fun observeLookaheadTrackIds(): Flow<Set<String>>
}
```

* Extend `PlaybackSettingsRepository` with:
  * `fun observeWifiOnlyLookahead(): Flow<Boolean>`
  * `suspend fun setWifiOnlyLookahead(enabled: Boolean)`

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **User Enters Subway Tunnel After Track 1 Starts** | Tracks 2–6 were pre-fetched and verified on Wi-Fi/Cellular before losing signal. | Playback seamlessly plays tracks 2 through 6 offline from `cache/lookahead_verified/` via `PlaybackSourceResolver` (`3.1`). |
| **User Replaces Queue With New Album** | User taps Play on a completely different album while old tracks were cached. | Old lookahead files outside the new `[0 .. 5]` window are evicted immediately (except any permanently downloaded tracks) and pre-fetch begins for the new album's tracks 1–5. |
| **Duplicate Track Appears Twice in Queue** | Same `trackId` appears at index 1 and index 4. | Downloaded once into `cache/lookahead_verified/`; retained until the last occurrence leaves the `[currentIndex .. currentIndex + 5]` window. |
| **Low Disk Space (< 250 MB Free)** | Device storage falls below lookahead reserve. | Lookahead pre-fetcher aborts cleanly without impacting playback or permanent offline downloads. |

## 6. Acceptance Criteria

1. **AC-3.4-01 (Maps to FR-3.4-01, FR-3.4-02, BR-3.4-01):** Given a 10-track online queue starting at index 0 (`track 1`), when lookahead reconciles, then tracks 2–6 are cached and verified in `cache/lookahead_verified/`; advancing to index 1 (`track 2`) evicts track 1 (if lookahead-only) and caches track 7.
2. **AC-3.4-02 (Maps to FR-3.4-03):** Given track 3 is permanently downloaded in `files/offline_verified/`, when lookahead runs and later advances past track 3, then lookahead skips downloading track 3 and eviction never deletes track 3's permanent file.
3. **AC-3.4-03 (Maps to FR-3.4-04, BR-3.4-02):** Given Cellular transport with default settings, when lookahead fetches upcoming tracks, then it uses the user's Cellular quality config; when "Wi-Fi only lookahead caching" is toggled on, no new lookahead downloads start on cellular.
