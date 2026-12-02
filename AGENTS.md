# AGENTS.md — Mandatory Agent Instructions for Navifield

This repository uses **Spec-Driven Development (SDD)**. Every AI agent and contributor **MUST** follow the reading checklist, workflow gates, and architectural guardrails below before writing or modifying any code, plans, or tasks.

---

## 1. Mandatory Pre-Work Reading Checklist

Before planning, generating tasks, or writing application code, you **MUST** read:

1. [`specs/CONSTITUTION.md`](specs/CONSTITUTION.md) — Immutable architecture, module structure, technology stack, security rules, and hard negative constraints.
2. [`specs/DESIGN_SYSTEM.md`](specs/DESIGN_SYSTEM.md) — Semantic color tokens, spacing scale, typography, screen anatomies, and accessibility guardrails.
3. [`specs/ROADMAP.md`](specs/ROADMAP.md) — Milestone order, feature dependencies, PR scoping, and exit criteria.
4. **The active feature directory** under `specs/features/<milestone>.<number>-<feature-name>/`:
   * Always read its `SPEC.md`, plus `PLAN.md` and `TASKS.md` if present.
   * Also read any upstream dependency `SPEC.md` files listed in the active feature's `Dependencies:` header so data contracts, IDs, and boundaries align with zero drift.

If you have not read these documents in the current session, **stop and read them first**.

---

## 2. SDD Gate & Execution Protocol

* **No Code Without SDD Artifacts:** Never write application code for a feature until `specs/CONSTITUTION.md`, `specs/DESIGN_SYSTEM.md`, `specs/ROADMAP.md`, and that feature's `SPEC.md`, `PLAN.md`, and `TASKS.md` exist and align with zero terminology drift.
* **Keep Features PR-Sized:** Respect the 20-feature split in [`specs/ROADMAP.md`](specs/ROADMAP.md). Do not bundle multiple features or unrequested milestones into a single change.
* **One-Task Execution:** Execute one incomplete task per implementation turn and run the verification gate before marking it complete.
* **Specs Are the Source of Truth:** If implementation uncovers a missing edge case or required contract change, update the relevant `SPEC.md` / `PLAN.md` / `CONSTITUTION.md` first (or ask the user if it changes scope) rather than silently diverging.
* **Formatting Convention:** Keep all Markdown spec and documentation files in LF (`\n`) line endings with a trailing newline.

---

## 3. Non-Negotiable Architectural & Safety Guardrails

These rules summarize [`specs/CONSTITUTION.md`](specs/CONSTITUTION.md) and [`specs/DESIGN_SYSTEM.md`](specs/DESIGN_SYSTEM.md), which remain the authoritative reference:

1. **Strict Layer Separation (`:shared` + `:androidApp`):**
   * **Never** import `androidx.media3`, `android.*`, `ktor.*`, `coil3.*`, or `androidx.room.*` inside `commonMain/domain`.
   * **Never** perform network calls, file I/O, or SQL queries inside `@Composable` functions.
2. **Zero Unverified Offline Persistence:**
   * **Never** expose or register any downloaded or lookahead-cached audio file as playable offline until it writes to a same-mount `.staging/<trackId>.part` file, passes integrity verification (`actualBytes == expectedBytes > 0` for raw; HTTP 200/206 complete + non-empty + valid audio header + decoded duration within ±2s via Media3 `MetadataRetriever` for transcoded streams), and completes an atomic rename.
3. **Cache & Storage Isolation:**
   * Keep `files/offline_verified/`, `cache/lookahead_verified/`, and `cache/cover_art/` strictly isolated. Lookahead or cover-art eviction must never delete permanent offline downloads. Enforce disk-space reserves (`>= 250 MB` for lookahead; `>= 100 MB + fileSize` for explicit downloads).
4. **Cover Art Cache Keying:**
   * Coil 3 cover-art `memoryCacheKey` and `diskCacheKey` must derive strictly from `coverArtId` + size bucket (`cover_${coverArtId}_${sizeBucket}`), never from the signed URL (salted `t`/`s` parameters change on every request).
5. **Secrets & Privacy:**
   * Store Navidrome passwords and optional Gemini BYOK keys exclusively via `SecretStore` (Android Keystore AES-256-GCM over Jetpack DataStore). **Never** use `EncryptedSharedPreferences` and **never** log passwords, auth salts/tokens, or API keys.
6. **Client-Local Playlists Only:**
   * Local playlists (`4.1`) and Gemini AI playlists/extensions (`5.2`, `5.3`) are strictly client-local in Room and **never** write back to the Navidrome server.
7. **Test-First & Typed Errors:**
   * Write `commonTest` unit tests (against saved JSON fixtures) before implementation for domain logic, verification rules, queue/lookahead state, candidate pre-filtering, and OpenSubsonic/Gemini mappers. Map all failures to typed `DomainError` variants.
8. **Design System Compliance:**
   * Never hardcode raw hex colors or arbitrary spacing in UI components—always use `NavifieldTheme`. Use `fontFeatureSettings = "tnum"` on `LabelMono`, maintain `>= 48.dp x 48.dp` touch bounds, and pair icons + `contentDescription` labels with status colors.

---

## 4. Verification Gates

Run the verification suite after changes (available once Feature `1.1` scaffolds the Gradle project):

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest
./gradlew :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest
./gradlew :androidApp:assembleDebug
```
