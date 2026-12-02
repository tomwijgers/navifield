# Tasks: Navidrome Auth & Settings

**Feature ID:** `1.3`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-1.3-01: Implement pure-Kotlin `ServerUrlValidator`, MD5 `SubsonicAuthSigner`, and JSON DTOs**
  * **Commit unit:** Single commit on branch `feat/1.3-navidrome-auth-and-settings` (chained from `1.2`).
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/auth/ServerUrlValidatorTest.kt` testing `https://`, LAN/Tailscale `http://`, custom ports, base paths, trailing slash trimming, and rejection of missing schemes (`192.168.1.10:4533`) or malformed URLs with `DomainError.InvalidUrl`.
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/auth/SubsonicAuthSignerTest.kt` with deterministic `SaltGenerator` verifying exact RFC 1321 MD5 (`t = md5(password + salt)`), parameter keys (`u`, `t`, `s`, `v=1.16.1`, `c=Navifield`, `f=json`), and `>= 8` char salt generation.
  * **Implementation:**
    * Create `ServerConfig.kt`, `ConnectionTestResult.kt`, `ServerUrlValidator.kt`, `Md5Digest.kt`, `SaltGenerator.kt`, `SubsonicAuthSigner.kt` in `commonMain/domain`, and `SecureSaltGenerator.kt` (`expect`/`actual`) + `DefaultSubsonicAuthSigner.kt` in `data/auth`.
  * **Acceptance Criteria Covered:** `FR-1.3-01`, `BR-1.3-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.3-02: Implement Ktor `/rest/ping` client, log redaction, and Subsonic/TLS error mapping**
  * **Commit unit:** Single commit after `T-1.3-01`.
  * **Tests First:**
    * Add saved JSON fixtures `ping_success.json`, `ping_error_40.json`, `ping_error_50.json` under `shared/src/commonTest/resources/fixtures/`.
    * Create `shared/src/commonTest/kotlin/com/navifield/data/network/NavidromeAuthApiTest.kt` (Ktor `MockEngine`) verifying `/rest/ping` parsing (`serverVersion`, `serverType`, `openSubsonic`, `latencyMs`), `code=40`/`50` -> `DomainError.Unauthorized`, generic Subsonic error -> `DomainError.ServerError`, TLS failure -> `DomainError.TlsError`, and timeout/connect failure -> `DomainError.NetworkUnavailable`.
    * Create `shared/src/commonTest/kotlin/com/navifield/data/network/LogRedactionTest.kt` asserting `t`, `s`, and `p` query params are redacted in logged HTTP strings.
  * **Implementation:**
    * Create `SubsonicResponseEnvelope.kt`, `SubsonicErrorMapper.kt`, `HttpClientFactory.kt`, `NavidromeAuthApi.kt`, and `androidMain` `HttpEngineFactory.android.kt`.
  * **Acceptance Criteria Covered:** `FR-1.3-02`, `BR-1.3-02`, `BR-1.3-04`, `AC-1.3-01`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.3-03: Implement `SecretStore` (AES-256-GCM + DataStore), `AppPreferencesRepository`, `AndroidDisconnectCleaner`, and `AuthRepository`**
  * **Commit unit:** Single commit after `T-1.3-02`.
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/data/security/DataStoreSecretStoreTest.kt` verifying round-trip encrypted save/read/clear for Navidrome password and Gemini key, ciphertext differs from plaintext in DataStore, and corrupted ciphertext / Keystore invalidation recovers by returning `null` and clearing entry without throwing.
    * Create `shared/src/androidHostTest/kotlin/com/navifield/data/repository/AndroidDisconnectCleanerTest.kt` verifying `NavifieldDatabase.clearAllTables()` and deletion of `files/offline_verified/`, `cache/lookahead_verified/`, and `cache/cover_art/`.
    * Create `shared/src/commonTest/kotlin/com/navifield/data/repository/DefaultAuthRepositoryTest.kt` testing `saveConnection`, `observeServerConfig`, `disconnect(clearAllSecrets = false)` (preserves Gemini key, clears Navidrome password + invokes `DisconnectCleaner`s), and `disconnect(clearAllSecrets = true)`.
  * **Implementation:**
    * Create `SecretStore.kt`, `AppPreferencesRepository.kt`, `AuthRepository.kt`, `DisconnectCleaner.kt`, `PostAuthSyncTrigger.kt` in `commonMain/domain/repository/`.
    * Create `AndroidKeystoreAead.kt`, `DataStoreSecretStore.kt`, `PreferencesDataStore.android.kt`, `AndroidDisconnectCleaner.kt` in `androidMain`.
    * Create `DataStoreAppPreferencesRepository.kt`, `DefaultAuthRepository.kt`, `NoOpPostAuthSyncTrigger.kt` in `commonMain/data` and wire Koin modules (`sharedCoreModule` + `platformModule()`).
  * **Acceptance Criteria Covered:** `FR-1.3-03`, `FR-1.3-05`, `BR-1.3-03`, `AC-1.3-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.3-04: Build Onboarding & Settings ViewModels, screens, and wire into `NavifieldApp` + `MainActivity`**
  * **Commit unit:** Single commit after `T-1.3-03`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/ui/onboarding/OnboardingViewModelTest.kt` and `SettingsViewModelTest.kt` (using `Turbine` + fakes) testing validation hints, `isEditMode` pre-fill, Test Connection inline latency/version display, Save & Sync (`PostAuthSyncTrigger` + navigation event), ThemeMode switch, and Disconnect confirmation (`clearAllSecrets` toggle).
    * Create `shared/src/androidHostTest/kotlin/com/navifield/ui/onboarding/OnboardingScreenUiTest.kt` and `SettingsScreenUiTest.kt` (Robolectric Compose UI) verifying `>= 48.dp` touch bounds on password toggle / buttons, edit-mode Back action, inline Test Connection feedback, Server & Sync manual sync slot, and Disconnect dialog checkbox flow.
  * **Implementation:**
    * Create `OnboardingViewModel.kt`, `OnboardingScreen.kt`, `SettingsViewModel.kt`, `SettingsScreen.kt` under `commonMain/ui/`.
    * Register ViewModels in Koin and wire `NavifieldApp` + `MainActivity` to observe `ServerConfig` & `ThemeMode`.
  * **Acceptance Criteria Covered:** `FR-1.3-01`, `FR-1.3-02`, `FR-1.3-03`, `FR-1.3-04`, `FR-1.3-05`, `AC-1.3-03`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [x] All tasks `T-1.3-01` through `T-1.3-04` completed with one commit per task.
- [x] Confirmed zero `EncryptedSharedPreferences` usage and zero secret/salt/token logging.
- [x] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`.
- [x] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
