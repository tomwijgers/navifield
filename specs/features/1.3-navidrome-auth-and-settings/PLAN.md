# Implementation Plan: Navidrome Auth & Settings

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.3`  
**Dependencies:** `1.1`, `1.2`  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & File Map

```text
shared/src/
├── commonMain/kotlin/com/navifield/
│   ├── domain/
│   │   ├── model/
│   │   │   ├── ServerConfig.kt
│   │   │   └── ConnectionTestResult.kt
│   │   ├── auth/
│   │   │   ├── ServerUrlValidator.kt         # pure Kotlin URL normalization & validation
│   │   │   ├── Md5Digest.kt                  # pure Kotlin RFC 1321 MD5 for KMP commonMain
│   │   │   ├── SaltGenerator.kt
│   │   │   └── SubsonicAuthSigner.kt
│   │   └── repository/
│   │       ├── SecretStore.kt
│   │       ├── AppPreferencesRepository.kt
│   │       ├── AuthRepository.kt
│   │       ├── DisconnectCleaner.kt
│   │       └── PostAuthSyncTrigger.kt
│   ├── data/
│   │   ├── auth/
│   │   │   ├── SecureSaltGenerator.kt        # expect/actual CSPRNG alphanumeric salt (>= 8 chars)
│   │   │   └── DefaultSubsonicAuthSigner.kt
│   │   ├── network/
│   │   │   ├── SubsonicResponseEnvelope.kt   # kotlinx.serialization DTOs for ping & error
│   │   │   ├── SubsonicErrorMapper.kt        # maps HTTP/TLS/Subsonic codes -> DomainError
│   │   │   ├── HttpClientFactory.kt          # Ktor client with query redaction on logger
│   │   │   └── NavidromeAuthApi.kt           # GET <baseUrl>/rest/ping + latency measurement
│   │   ├── preferences/
│   │   │   └── DataStoreAppPreferencesRepository.kt
│   │   └── repository/
│   │       ├── DefaultAuthRepository.kt
│   │       └── NoOpPostAuthSyncTrigger.kt    # replaced in Feature 1.4
│   └── ui/
│       ├── onboarding/
│       │   ├── OnboardingViewModel.kt
│       │   └── OnboardingScreen.kt
│       └── settings/
│           ├── SettingsViewModel.kt
│           └── SettingsScreen.kt
├── androidMain/kotlin/com/navifield/
│   ├── data/
│   │   ├── auth/SecureSaltGenerator.android.kt
│   │   ├── network/HttpEngineFactory.android.kt     # Ktor OkHttp engine
│   │   ├── preferences/PreferencesDataStore.android.kt
│   │   ├── repository/AndroidDisconnectCleaner.kt   # clears NavifieldDatabase.clearAllTables() + offline/cache dirs
│   │   └── security/
│   │       ├── AndroidKeystoreAead.kt               # AES-256-GCM Cipher wrapper (AndroidKeyStore)
│   │       └── DataStoreSecretStore.kt              # SecretStore over DataStore (zero EncryptedSharedPreferences)
├── commonTest/
│   ├── resources/fixtures/
│   │   ├── ping_success.json
│   │   ├── ping_error_40.json
│   │   └── ping_error_50.json
│   └── kotlin/com/navifield/
│       ├── domain/auth/
│       │   ├── ServerUrlValidatorTest.kt
│       │   └── SubsonicAuthSignerTest.kt
│       ├── data/network/
│       │   ├── NavidromeAuthApiTest.kt              # Ktor MockEngine against JSON fixtures
│       │   └── LogRedactionTest.kt
│       └── ui/
│           ├── onboarding/OnboardingViewModelTest.kt
│           └── settings/SettingsViewModelTest.kt
└── androidHostTest/kotlin/com/navifield/
    ├── data/
    │   ├── repository/AndroidDisconnectCleanerTest.kt
    │   └── security/DataStoreSecretStoreTest.kt    # Robolectric + fake/in-process AEAD key handling
    └── ui/
        ├── onboarding/OnboardingScreenUiTest.kt
        └── settings/SettingsScreenUiTest.kt
```

---

## 2. Key Technical Decisions

* **Pure-Kotlin Salted MD5 Auth (`commonMain`):**
  * `Md5Digest.kt` implements RFC 1321 MD5 in pure Kotlin (`commonMain`), ensuring `SubsonicAuthSigner` compiles and tests identically on every KMP target without `java.security.MessageDigest`.
  * `DefaultSubsonicAuthSigner` generates a salt via `SaltGenerator` (`>= 8` chars `[A-Za-z0-9]`), computes `t = md5Hex(password + salt)`, and returns `u`, `t`, `s`, `v = "1.16.1"`, `c = "Navifield"`, `f = "json"`.
* **URL Validation & Normalization (`ServerUrlValidator`):**
  * Trims leading/trailing whitespace and trailing `/`.
  * Rejects empty input, missing `http`/`https` scheme, missing host, embedded userinfo, or whitespace inside URL with `AppResult.Failure(DomainError.InvalidUrl(rawUrl))`.
  * Preserves custom ports (`:4533`) and optional reverse-proxy base paths (`/music`).
* **Ktor Client & Log Redaction:**
  * `HttpClientFactory` installs `ContentNegotiation(Json { ignoreUnknownKeys = true })`, `HttpTimeout`, and `Logging` with a custom `Logger` / sanitizer that masks query parameters `t`, `s`, `p`, and header `x-goog-api-key` as `***REDACTED***`.
  * `SubsonicErrorMapper` distinguishes `SSLException` / `SSLHandshakeException` / cert path errors (`DomainError.TlsError`) from DNS/timeout/connect errors (`DomainError.NetworkUnavailable`), and Subsonic error codes `40`/`50` (`DomainError.Unauthorized`) from other Subsonic error codes (`DomainError.ServerError`).
* **Android Keystore AES-256-GCM `SecretStore` (`androidMain`):**
  * `AndroidKeystoreAead` generates/loads an AES-256-GCM `SecretKey` in `"AndroidKeyStore"` under alias `"navifield_secret_master_key"` (`KeyProperties.PURPOSE_ENCRYPT or PURPOSE_DECRYPT`, `BLOCK_MODE_GCM`, `ENCRYPTION_PADDING_NONE`, `keySize = 256`).
  * `DataStoreSecretStore` stores base64-encoded `[12-byte IV || ciphertext+tag]` inside a dedicated Jetpack DataStore (`navifield_secrets.preferences_pb`), never touching `EncryptedSharedPreferences`.
  * **Keystore Invalidation Recovery:** On `AEADBadTagException` or `GeneralSecurityException` during decrypt, `DataStoreSecretStore` clears the unreadable key entry cleanly and returns `null` rather than crashing startup.
* **Disconnect Coordination:**
  * `AuthRepository.disconnect(clearAllSecrets)`: clears Navidrome password (or `clearAll()` when `clearAllSecrets == true`), clears `ServerConfig` in `AppPreferencesRepository`, and runs `List<DisconnectCleaner>` injected via Koin (`AndroidDisconnectCleaner` in `androidMain` calls `NavifieldDatabase.clearAllTables()` and deletes `files/offline_verified/`, `cache/lookahead_verified/`, `cache/cover_art/`).

---

## 3. UI & Accessibility Design

* **OnboardingScreen:**
  * Accepts `isEditMode: Boolean` and `onNavigateBack: (() -> Unit)?`: in edit mode, pre-fills existing `ServerConfig.baseUrl` and `username` and displays a top-bar Back action so the user can cancel without disconnecting.
  * Server URL field (supporting `http://` LAN/Tailscale and `https://`, inline validation hint if scheme omitted), Username field, Password field (obscured with `>= 48.dp` visibility toggle), **"Test Connection"** button, inline status card showing latency (`"${latencyMs} ms"`) + server version / OpenSubsonic badge or `DomainError.toUserMessage()`, and **"Save & Sync"** primary CTA (`AccentPrimary`).
* **SettingsScreen:**
  * **Server & Sync** section: active server URL, username, server version, manual **"Sync Now"** / sync status slot (`onSyncNow: (() -> Unit)? = null`, wired in `1.4`), **"Edit Server"** (navigates to `AppRoute.Onboarding(isEditMode = true)`), **"Disconnect"** (`StatusError`) opening confirmation `AlertDialog` with optional unchecked checkbox `"Also clear Gemini API key and all saved secrets"`.
  * **Appearance** section: `ThemeMode` selector (`Dark`, `Light`, `System`) immediately updating `NavifieldTheme`.
  * Extension slot composable parameters / placeholder sections clearly reserved for Milestones 2–5 (Playback & Quality, Scrobbling, Storage & Cache, Gemini AI).

---

## 4. Verification Gate

```bash
./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug
```
