# Navifield

A Spotify-inspired personal music streaming and offline audio player built with **Kotlin Multiplatform** and **Compose Multiplatform**, connecting exclusively to your self-hosted **Navidrome** (OpenSubsonic / Subsonic) server.

---

## Core Capabilities

* **Offline-First Catalog & Cover Art:** Full and incremental Navidrome catalog indexing into Room KMP, plus a 250 MB Coil 3 cover-art disk cache keyed strictly by `coverArtId` so browsing, searching, and album artwork work seamlessly in Airplane Mode.
* **Background Playback & System Media Controls:** Gapless audio streaming via Android Media3 `ExoPlayer` and `MediaSessionService` with lock-screen, notification shade, and Bluetooth/Android Auto transport controls, audio focus handling, and independent Wi-Fi vs Cellular streaming quality presets.
* **Integrity-Verified Offline Downloads & 5-Track Lookahead Cache:** Zero unverified persistence—both explicit permanent downloads (`files/offline_verified/`) and automatic 5-track queue lookahead caches (`cache/lookahead_verified/`) stream to same-mount `.staging/*.part` files and pass exact byte-size (raw) or Media3 `MetadataRetriever` header + ±2s duration verification (transcoded) before atomic promotion.
* **Favorites & Offline-Queued Scrobbling:** Local play/completion/early-skip telemetry powering Home discovery shelves, Navidrome-synced Favorites (`/rest/star`, `/rest/unstar`), and `/rest/scrobble` submissions backed by Room offline retry queues.
* **Client-Local Playlists & Infinite Play:** Create and edit local playlists (or save the active queue locally) and automatically extend queues with compatible tracks without ever mutating playlists on your Navidrome server.
* **Optional Gemini BYOK AI Curation (Lowest Priority):** Bring-Your-Own-Key Google AI Studio integration using single-shot deterministic local candidate pre-filtering and strict `responseSchema` grounding—100% optional, with seamless deterministic fallback when unconfigured or offline.

---

## Architecture & Tech Stack

* **Target Platform:** Android (`minSdk = 28`, `targetSdk = 35`, `compileSdk = 35`), supporting both HTTPS and self-hosted LAN/Tailscale HTTP (`network_security_config.xml`).
* **Gradle KMP Structure:**
  * `:shared` (`commonMain`, `androidMain`, `commonTest`, `androidUnitTest`):
    * `commonMain/domain` — Pure Kotlin models, repository/service interfaces (including `SecretStore`), use cases, verification rules, and typed `DomainError` definitions (zero framework imports).
    * `commonMain/data` — Navidrome OpenSubsonic Ktor client, Gemini REST Ktor client, Room KMP database/DAOs, atomic storage/cache engines, offline retry queues, and telemetry recorders.
    * `commonMain/ui` — Compose Multiplatform screens, ViewModels, navigation, Coil 3 cover-art integration, and `NavifieldTheme` design tokens.
    * `androidMain` — Media3 `ExoPlayer` + `MediaSessionService`, Android Keystore AES-256-GCM `SecretStore` over Jetpack DataStore, `WorkManager` download workers, and Media3 `MetadataRetriever` verifier.
  * `:androidApp` — Thin Android application shell (`Application`, `MainActivity`, `AndroidManifest.xml`, `network_security_config.xml`).
* **Key Libraries:** Kotlin 2.2+ (K2), Koin, Ktor Client (OkHttp on Android), `kotlinx.serialization`, `kotlinx.coroutines`, `kotlinx-datetime`, Room KMP, Jetpack DataStore, Coil 3, Android Media3, and WorkManager.

---

## Spec-Driven Development (SDD)

All design and implementation work is governed by the specification suite in `specs/`:

* **[Project Constitution](specs/CONSTITUTION.md)** — Immutable architecture, module boundaries, API endpoints, verified-storage rules, and negative constraints.
* **[Design System](specs/DESIGN_SYSTEM.md)** — Semantic dark/light color tokens, `4.dp` spacing scale, typography (`tnum` numerals), screen anatomies, and WCAG AA+ accessibility guardrails.
* **[SDD Roadmap & Feature Index](specs/ROADMAP.md)** — Delivery order, PR-sized feature breakdown, dependencies, and exit criteria.
* **Feature Specs (`specs/features/<milestone>.<number>-<feature-name>/`)** — Each feature has `SPEC.md` (and `PLAN.md` + `TASKS.md` before coding begins).

### Milestones (20 PR-Sized Features)

| Milestone | Scope | Features | Priority |
| :--- | :--- | :--- | :--- |
| **1. Foundation, Auth & Offline Catalog** | KMP scaffold, `NavifieldTheme`, Navidrome auth/settings, catalog sync, Library/Search/Detail UI | `1.1` – `1.6` | P0 |
| **2. Streaming Playback, Player UI & Telemetry** | Media3 service/controls, queue engine & persistence, Mini-Player/Now Playing UI, telemetry, scrobbling & Favorites | `2.1` – `2.5` | P0 |
| **3. Verified Offline & 5-Track Lookahead** | Verified download engine, WorkManager explicit downloads, stale replacement & storage UI, 5-track lookahead cache | `3.1` – `3.4` | P1 |
| **4. Local Playlists & Infinite Queue** | Client-local playlist CRUD + Save Queue, deterministic/similar-songs Infinite Play continuation | `4.1` – `4.2` | P2 |
| **5. Gemini BYOK AI Curation** | Optional BYOK key settings + structured output client, deterministic candidate pre-filtering, AI playlist prompt & Home shelf | `5.1` – `5.3` | P3 |

---

## Verification Gates

> **Note:** Gradle project scaffolding and build tasks are introduced in **Feature `1.1`** ([`1.1-kmp-gradle-and-core-scaffold`](specs/features/1.1-kmp-gradle-and-core-scaffold/SPEC.md)).

```bash
# Unit tests (commonTest & Android unit tests)
./gradlew testDebugUnitTest

# Static analysis / Android Lint
./gradlew :androidApp:lintDebug :shared:lintDebug

# Debug APK build verification
./gradlew :androidApp:assembleDebug
```
