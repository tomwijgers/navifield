# Navifield SDD Roadmap & Feature Index

**Project:** Navifield  
**Version:** 1.3  
**Governed By:** [CONSTITUTION.md](./CONSTITUTION.md), [DESIGN_SYSTEM.md](./DESIGN_SYSTEM.md)

This roadmap defines the delivery milestones and PR-sized feature specifications for Navifield. Each feature lives under `specs/features/<milestone>.<number>-<feature-name>/` with its own `SPEC.md` (followed by `PLAN.md` and `TASKS.md` before implementation) and is scoped to fit inside a single focused PR (~350–850 LOC + tests).

> **Traceability Note:** The original monolithic specification (`specs/core-mvp/SPEC.md`) was decomposed into PR-sized feature specs across 5 milestones (plus Feature `1.7` hardening Milestone 1 from adversarial review, and Milestone 2 refined into 8 focused PRs `2.1`–`2.8`) to align with incremental SDD execution, clean code review boundaries, and confirmed architectural decisions.

---

## Milestone 1 — Foundation, Auth & Offline Catalog (Priority: P0)

**Milestone Goal:** Establish the KMP `:shared` + `:androidApp` build, design system, secure Navidrome connection onboarding, and full offline-capable local library browsing with `coverArtId`-keyed art caching.

| Feature ID | Feature Directory | Est. PR Size | Priority | Dependencies | Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `1.1` | [`1.1-kmp-gradle-and-core-scaffold`](./features/1.1-kmp-gradle-and-core-scaffold/SPEC.md) | M | P0 | None | `:shared` + `:androidApp` Gradle/KMP setup (`minSdk 28`, `targetSdk 35`), cleartext HTTP config, Koin, Room KMP base, `DomainError`, `AppDispatchers`, `ThemeMode` |
| `1.2` | [`1.2-design-system-and-app-shell`](./features/1.2-design-system-and-app-shell/SPEC.md) | M | P0 | `1.1` | `NavifieldTheme` (dark/light tokens, spacing, `tnum` typography), reusable badges/banners/error states, 3-tab app shell & route graph |
| `1.3` | [`1.3-navidrome-auth-and-settings`](./features/1.3-navidrome-auth-and-settings/SPEC.md) | M | P0 | `1.1`, `1.2` | Server onboarding, salted MD5 auth signer, `/rest/ping`, Keystore AES-256-GCM `SecretStore`, Settings shell & `ThemeMode` / Disconnect |
| `1.4` | [`1.4-catalog-sync-and-cover-art`](./features/1.4-catalog-sync-and-cover-art/SPEC.md) | M/L | P0 | `1.1`, `1.3` | Subsonic DTOs/client, Room catalog schema, full & incremental sync engine, Coil 3 `coverArtId` 250 MB disk cache, connectivity observer |
| `1.5` | [`1.5-library-and-search-ui`](./features/1.5-library-and-search-ui/SPEC.md) | M | P0 | `1.2`, `1.4` | **Your Library** filters/sorts, **Search** + genre chips, base **Home** screen, global **Offline Banner** & **Sync Progress Bar** |
| `1.6` | [`1.6-detail-screens-ui`](./features/1.6-detail-screens-ui/SPEC.md) | M | P0 | `1.2`, `1.4`, `1.5` | **Album Detail**, **Artist Detail**, and **Playlist Detail** screens, reusable `TrackRow` with accessible slots & offline dimming |
| `1.7` | [`1.7-milestone-1-hardening-and-fixes`](./features/1.7-milestone-1-hardening-and-fixes/SPEC.md) | M/L | P0 | `1.1`–`1.6` | Milestone 1 hardening: sync/disconnect lifecycle safety, disk-first Coil cover art fetcher, Keystore/DataStore resilience, HTTP/TLS error mapping, connectivity reliability, theme/edge-to-edge & UI accessibility fixes |

**Milestone 1 Exit Criteria:** User can connect to a Navidrome server (HTTPS or LAN HTTP), sync their full library and cover art, and browse/search/filter albums, artists, tracks, playlists, and starred items in Airplane Mode.

---

## Milestone 2 — Streaming Playback, Player UI & Telemetry (Priority: P0)

**Milestone Goal:** Deliver Spotify-inspired background audio streaming, system media controls, full queue manipulation/persistence, local listening telemetry, scrobbling, and Favorites sync.

| Feature ID | Feature Directory | Est. PR Size | Priority | Dependencies | Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `2.1` | [`2.1-playback-contracts-and-stream-quality`](./features/2.1-playback-contracts-and-stream-quality/SPEC.md) | M | P0 | `1.3`, `1.4` | Pure-Kotlin playback contracts, `StreamUrlBuilder`, `RemoteOnlyPlaybackSourceResolver`, DataStore Wi-Fi/Cellular quality presets & Settings UI |
| `2.2` | [`2.2-media3-playback-service-and-controls`](./features/2.2-media3-playback-service-and-controls/SPEC.md) | M | P0 | `1.3`, `1.4`, `2.1` | Media3 `ExoPlayer` + `MediaSessionService`, `ResolvingPlaybackDataSource`, `CoilMedia3BitmapLoader`, notification permissions, `AndroidMedia3PlaybackController` |
| `2.3` | [`2.3-queue-engine-and-persistence`](./features/2.3-queue-engine-and-persistence/SPEC.md) | M | P0 | `1.4`, `2.1`, `2.2` | Pure-Kotlin `QueueRepository` (playNext, addToQueue, move, remove, reversible shuffle, repeat), Room v3 queue & debounced position persistence |
| `2.4` | [`2.4-mini-player-and-now-playing-ui`](./features/2.4-mini-player-and-now-playing-ui/SPEC.md) | M | P0 | `1.2`, `1.6`, `2.1`, `2.2`, `2.3` | `PlayerViewModel`, floating `MiniPlayerBar`, Full-Screen `NowPlayingSheet`, cold-start restore, Play/Shuffle/indexed Track-tap wiring |
| `2.5` | [`2.5-queue-sheet-and-track-overflow-ui`](./features/2.5-queue-sheet-and-track-overflow-ui/SPEC.md) | M | P0 | `1.2`, `1.6`, `2.3`, `2.4` | `QueueSheetViewModel`, interactive `QueueBottomSheet` (drag/customActions reorder & swipe-remove), `TrackOverflowMenu` (`Play Next`, `Add to Queue`) |
| `2.6` | [`2.6-telemetry-and-home-shelves`](./features/2.6-telemetry-and-home-shelves/SPEC.md) | M | P0 | `1.4`, `1.5`, `2.2`, `2.3`, `2.4` | Room v4 `TrackTelemetry` & `ContainerRecency`, `RECENTS` sort upgrade, Home 2-col Quick-Resume grid & Most/Recently Played carousels |
| `2.7` | [`2.7-scrobbling-sync-and-settings`](./features/2.7-scrobbling-sync-and-settings/SPEC.md) | M | P0 | `1.4`, `2.6` | Room v5 offline feedback queues, `/rest/scrobble` + `PendingScrobble`, `ReconnectSyncFlusher`, Settings Scrobbling section |
| `2.8` | [`2.8-favorites-sync-and-heart-ui`](./features/2.8-favorites-sync-and-heart-ui/SPEC.md) | M | P0 | `1.4`, `2.4`, `2.6`, `2.7` | Favorites (`/rest/star`/`unstar`) + coalesced `PendingStarMutation`, `FavoritesPreSyncHook`, `FavoriteHeartButton` across all views & Home Favorites |

**Milestone 2 Exit Criteria:** Streaming playback runs smoothly in background and lock screen with gapless transitions, persistent queue state, Home discovery shelves, and queued offline scrobbles/favorites that flush automatically on reconnect.

---

## Milestone 3 — Integrity-Verified Offline Downloads & 5-Track Lookahead Cache (Priority: P1)

**Milestone Goal:** Guarantee zero corrupt offline persistence across both raw and transcoded audio files, provide user-managed offline downloads, and cache the next 5 queue tracks automatically.

| Feature ID | Feature Directory | Est. PR Size | Priority | Dependencies | Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `3.1` | [`3.1-verified-download-engine`](./features/3.1-verified-download-engine/SPEC.md) | M/L | P1 | `1.3`, `1.4`, `2.1`, `2.2` | Isolated `files/offline_verified/` & `cache/lookahead_verified/` with same-mount `.staging/` `.part` files, raw/transcoded verification, disk-space reserves, `PlaybackSourceResolver` |
| `3.2` | [`3.2-offline-download-worker-and-ui`](./features/3.2-offline-download-worker-and-ui/SPEC.md) | M/L | P1 | `1.6`, `2.4`, `2.5`, `3.1` | Reference-counted `DownloadPin`s, `WorkManager` `OfflineDownloadWorker` + Wi-Fi-only toggle, track/album/playlist triggers, status badges & Retry |
| `3.3` | [`3.3-stale-download-sync-and-storage-ui`](./features/3.3-stale-download-sync-and-storage-ui/SPEC.md) | S/M | P1 | `1.4`, `3.1`, `3.2` | Stale track detection on sync with zero-downtime replacement, Settings Storage & Cache usage breakdown & bulk cleanup actions |
| `3.4` | [`3.4-lookahead-queue-cache`](./features/3.4-lookahead-queue-cache/SPEC.md) | M | P1 | `2.3`, `2.4`, `2.5`, `3.1`, `3.3` | Automatic pre-fetching of next 5 queue tracks in `cache/lookahead_verified/`, sliding window eviction, Wi-Fi & Cellular default with Wi-Fi-only toggle |

**Milestone 3 Exit Criteria:** Both explicit downloads and automatic 5-track lookahead files pass strict verification before promotion, survive Airplane Mode, never delete permanent downloads during cache eviction, and reject/discard truncated transfers cleanly.

---

## Milestone 4 — Client-Local Playlists & Infinite Queue Continuation (Priority: P2)

**Milestone Goal:** Support client-local playlists and seamless infinite playback continuation without mutating Navidrome server playlists.

| Feature ID | Feature Directory | Est. PR Size | Priority | Dependencies | Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `4.1` | [`4.1-local-playlists`](./features/4.1-local-playlists/SPEC.md) | M | P2 | `1.5`, `1.6`, `2.3`, `2.5`, `3.2` | Room `LocalPlaylist` CRUD, "Save Current Queue as Local Playlist", Local vs Server origin pill, offline downloads on local playlists, zero server writes |
| `4.2` | [`4.2-infinite-queue-continuation`](./features/4.2-infinite-queue-continuation/SPEC.md) | M | P2 | `2.3`, `2.5`, `2.6`, `3.4`, `4.1` | Infinite Play toggle, auto-extension at <=3 remaining (+10 tracks), deterministic local + `/rest/getSimilarSongs2` engine, Auto-Queued Queue UI & lookahead handoff |

**Milestone 4 Exit Criteria:** Users can create/edit local playlists and save queues locally, and Infinite Play appends compatible tracks seamlessly online or offline without touching Navidrome server playlists.

---

## Milestone 5 — Gemini BYOK AI Curation (Priority: P3 — Lowest Priority)

**Milestone Goal:** Add optional Bring-Your-Own-Key Gemini playlist generation and AI-assisted infinite continuation with strict catalog grounding and zero dependency from core playback.

| Feature ID | Feature Directory | Est. PR Size | Priority | Dependencies | Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `5.1` | [`5.1-gemini-byok-settings-and-client`](./features/5.1-gemini-byok-settings-and-client/SPEC.md) | M | P3 | `1.3`, `1.4` | Optional BYOK API key & model config in Settings (`SecretStore`) with privacy notice, Ktor Gemini REST client (`responseSchema`), catalog validation & deduplication |
| `5.2` | [`5.2-ai-candidate-selector-and-infinite-extension`](./features/5.2-ai-candidate-selector-and-infinite-extension/SPEC.md) | M | P3 | `2.6`, `4.1`, `4.2`, `5.1` | Single-shot deterministic candidate pre-filtering (`<= 300` tracks for >1,000-track libraries), `GeminiInfiniteProvider` with silent deterministic fallback, manual "Extend Playlist" |
| `5.3` | [`5.3-ai-playlist-generator-ui`](./features/5.3-ai-playlist-generator-ui/SPEC.md) | M | P3 | `1.2`, `1.5`, `4.1`, `5.1`, `5.2` | Natural-language AI Playlist Prompt Sheet (duration/count shaping, preview, non-blocking error banner, Save/Play) & conditional Home "AI Mixes" shelf |

**Milestone 5 Exit Criteria:** Users with a valid BYOK key can generate and extend local playlists grounded strictly in verified catalog track IDs, while invalid keys, quotas, or offline state fall back gracefully without affecting playback.
