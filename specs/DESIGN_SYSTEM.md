# Design System & UI Guidelines: Navifield

**Version:** 1.2  
**Governed By:** `CONSTITUTION`

This document defines the visual tokens, spacing scale, typography, layout structure, component states, and accessibility standards for **Navifield**. Navifield adopts a dark-first, high-contrast, Spotify-inspired media interface optimized for one-handed browsing, persistent playback control, and clear offline/verification status indicators.

## 1. Semantic Color Tokens (Dark-First & Light Mode)

* **Rule:** Never hardcode raw hex color literals inside feature screens or reusable components. Always reference `NavifieldTheme.colors`. **Dark mode is the default presentation**, with a `Dark` / `Light` / `System` theme mode selector exposed in Settings.

| Semantic Token | Purpose | Dark Mode Hex (Default) | Light Mode Hex | Min Contrast Ratio |
| :--- | :--- | :--- | :--- | :--- |
| `SurfacePrimary` | Main screen canvas background | `#121212` | `#FFFFFF` | >= 4.5:1 |
| `SurfaceElevated` | Cards, album tiles, bottom sheets | `#1E1E1E` | `#F4F4F5` | >= 4.5:1 |
| `SurfaceInteractive` | Pressed states, mini-player bar, search pills | `#282828` | `#E4E4E7` | >= 4.5:1 |
| `TextPrimary` | Track titles, screen headings, active items | `#FFFFFF` | `#111827` | >= 7.0:1 |
| `TextSecondary` | Artist names, album metadata, timestamps | `#B3B3B3` | `#4B5563` | >= 4.5:1 |
| `AccentPrimary` | Play FAB, active shuffle/repeat, progress scrubbers | `#1DB954` | `#15803D` | >= 4.5:1 |
| `AccentSecondary` | AI / Infinite Queue badge & Gemini prompt highlights | `#38BDF8` | `#0284C7` | >= 4.5:1 |
| `StatusError` | Verification failure, connection error, auth failure | `#F87171` | `#DC2626` | >= 4.5:1 |

### Domain Status & Offline Verification Palette

| Semantic Token | Domain State | Dark Mode (Fill / Foreground) | Light Mode (Fill / Foreground) | Iconography |
| :--- | :--- | :--- | :--- | :--- |
| `StatusOfflineVerified` | Permanently downloaded & integrity-verified | `#1DB954` / `#121212` | `#15803D` / `#FFFFFF` | Checkmark badge |
| `StatusLookaheadCached` | Temporarily cached in 5-track lookahead buffer | `#38BDF8` / `#121212` | `#0284C7` / `#FFFFFF` | Bolt / cache dot |
| `StatusDownloading` | Download or verification in progress | `#FBBF24` / `#121212` | `#B45309` / `#FFFFFF` | Circular progress |
| `StatusVerificationFailed` | Corrupt or incomplete download rejected | `#F87171` / `#121212` | `#DC2626` / `#FFFFFF` | Warning icon |

## 2. Spacing & Layout Scale

* **Grid Unit:** `4.dp` base unit. Only use defined scale steps:
  * `SpaceXS = 4.dp` (inline icon-to-label gaps, track subtitle spacing)
  * `SpaceSM = 8.dp` (compact row spacing, chip gaps)
  * `SpaceMD = 12.dp` (album art to metadata gap, list item vertical padding)
  * `SpaceLG = 16.dp` (standard screen horizontal margins, card padding)
  * `SpaceXL = 24.dp` (section headers, hero artwork margins)
* **Shapes & Elevation:**
  * Album & Playlist Cover Art: `8.dp` rounded corners (lists/grids), `12.dp` rounded corners (Now Playing hero artwork).
  * Mini-Player Bar: `8.dp` rounded floating bar anchored directly above the bottom navigation bar with a `2.dp` top edge progress indicator.
  * Primary Play/Shuffle Buttons & Filter Chips: `CircleShape` (pill/full radius).

## 3. Typography Scale

All text styles default to `FontFamily.SansSerif` for consistent cross-device legibility without bundled font overhead:

* `DisplayHeader`: Screen and playlist hero titles (`Bold`, `24.sp`–`28.sp`, max 2 lines with ellipsis).
* `TitleSection`: Home shelf headers such as "Recently Played" or "Made For You" (`Bold`, `18.sp`).
* `TitleTrack`: Track row primary title (`Medium`, `15.sp`, single line ellipsis at standard font scale `<= 1.3x`, expanding up to 2 lines with ellipsis when system font scale exceeds `1.3x` up to 200% so track titles remain legible without overlapping duration or overflow controls; turns `AccentPrimary` when actively playing).
* `BodySubtitle`: Artist name, album subtitle, and queue source label (`Normal`, `13.sp`, `TextSecondary`).
* `LabelMono`: Track durations, elapsed/remaining scrubber times, and bitrate/codec badges (`Medium`, `12.sp`, `fontFeatureSettings = "tnum"` mandatory so tabular figures never jitter during playback).

## 4. Spotify-Inspired Navigation & Screen Anatomy

1. **Bottom Navigation Bar (3 Destinations):**
   * **Home:** Top bar with greeting/sync status & Settings gear icon, quick-resume 2-column compact grid (top 6 recent albums/playlists), and horizontal carousels (Recently Added, Most Played, Recently Played, Favorites, and **AI Mixes** — shown only when AI playlists exist or Gemini BYOK is configured).
   * **Search:** Full-width search pill filtering synced local catalog (Tracks, Albums, Artists, Playlists) plus genre quick-filter chips.
   * **Your Library:** Header with "+" create-local-playlist action and filter chips (`Playlists`, `Albums`, `Artists`, `Downloaded`, `Favorites`), sort toggle (`Recents`, `Alphabetical`), and offline-only filter switch. Playlists display a subtle source pill distinguishing **Server** vs **Local** / **AI** playlists.
2. **Persistent Floating Mini-Player:**
   * Displays `40.dp` cover art, scrolling/ellipsized track title + artist, offline/cached badge, **Heart/Favorite toggle** (syncs with Navidrome `/rest/star`), and Play/Pause button. Tapping expands the full-screen **Now Playing** sheet.
3. **Full-Screen Now Playing View:**
   * Large square album artwork, track title/artist, Heart/Favorite toggle, seekable scrub bar with `LabelMono` (`tnum`) timestamps, primary transport controls (Shuffle, Previous, Play/Pause FAB, Next, Repeat), lossless/transcoded stream quality pill, and bottom actions for **Queue** and **Download Offline**.
4. **Album, Artist & Playlist Detail Views:**
   * Hero cover art + title + metadata summary, primary **Play** FAB + **Shuffle** toggle + **Download Offline** / **Extend Playlist** actions, and track list showing track number, title (`AccentPrimary` when active), subtitle, verification status badge, Heart/overflow (`⋮`) actions, and dimmed styling with an inline offline notice for uncached tracks when offline.
5. **Queue Bottom Sheet:**
   * Displays **Now Playing**, **Manual Up Next** (supporting drag-handle reordering and swipe-to-remove), an **Infinite Play** toggle, an **Auto-Queued** section (distinct `AccentSecondary` badge for appended infinite tracks), and a **"Save Queue as Local Playlist"** action.
6. **Server Setup & Settings Screens:**
   * **Server Setup / Onboarding:** Server URL (HTTPS or LAN/Tailscale HTTP), username, password, **"Test Connection"** button with inline latency/server-version feedback, and **"Save & Sync"**.
   * **Settings:** Grouped into **Server & Sync** (connection info, manual sync, disconnect), **Appearance** (Theme: Dark / Light / System), **Playback & Quality** (independent Wi-Fi streaming, Cellular streaming, Offline download quality, plus "Wi-Fi only lookahead caching" and "Wi-Fi only explicit downloads" toggles), **Scrobbling** (enable/disable + pending offline queue count), **Storage & Cache** (byte usage breakdown for Permanent Offline, Lookahead Cache, and Cover Art Cache with clear actions), and **Gemini AI (BYOK)** (privacy disclosure, API key test/save/clear, model selector).
7. **AI Playlist Prompt Sheet:**
   * Natural-language prompt input, optional target duration/track-count chips, generate button with progress indicator, preview list of validated local tracks with a non-blocking `StatusError` / `AccentSecondary` banner if Gemini is unavailable, and **"Save Local Playlist"** / **"Play Now"**.
8. **Global States (Offline, Syncing, Loading, Empty, Error):**
   * **Offline Banner:** Compact non-intrusive status strip (`SurfaceElevated` + `TextSecondary` icon) indicating offline mode without blocking local browsing or offline playback.
   * **Sync Progress:** Determinate/indeterminate subtle progress bar under the top bar during catalog indexing.
   * **Empty & Error States:** Centered icon, concise explanation, and single primary action button (e.g., **Sync Now**, **Retry**, **Open Settings**).

## 5. Accessibility Guardrails (WCAG AA+)

1. **Color Independence:** Offline verified status, temporary lookahead cache status, download errors, and auto-queued tracks must always pair distinct iconography (check circle, bolt/cache icon, alert icon, sparkle/infinity icon) and `contentDescription` labels with color tokens.
2. **Touch Targets:** All transport buttons, Heart/Favorite toggles, track overflow menus (`⋮`), filter chips, queue drag handles, and download toggles must maintain at least `48.dp x 48.dp` touch bounds.
3. **Dynamic Font Scaling:** Track rows and mini-player containers must accommodate up to 200% system font scale without overlapping controls or clipping essential text.
4. **Screen Readers:** Provide descriptive `contentDescription` values for playback state ("Play", "Pause"), favorite state ("Add to favorites", "Remove from favorites"), offline badge state ("Downloaded and verified", "Temporarily cached for lookahead"), queue reordering ("Reorder track"), and infinite queue items ("Auto-queued track").
