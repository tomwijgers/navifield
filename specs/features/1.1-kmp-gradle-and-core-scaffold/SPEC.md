# Feature Specification: KMP Gradle Setup & Core Scaffold

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.1`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Draft v1.0  
**Dependencies:** None  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Bootstrap the two-module Kotlin Multiplatform Gradle workspace (`:shared` + `:androidApp`), version catalog, baseline Android permissions & cleartext HTTP network security config, Koin DI graph, Room KMP database base, and pure-Kotlin domain primitives.
* **In Scope:**
  * Gradle project configuration with `:shared` (KMP `androidTarget` with `commonMain`, `androidMain`, `commonTest`, `androidUnitTest`) and `:androidApp` (`minSdk = 28`, `targetSdk = 35`, `compileSdk = 35`).
  * `AndroidManifest` baseline permissions (`INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`) and `network_security_config.xml` allowing cleartext HTTP for self-hosted LAN/Tailscale Navidrome servers.
  * Koin DI graph wiring `domain` interfaces to `data` and `androidMain` implementations.
  * Room KMP database shell (`NavifieldDatabase`) with initial schema setup and migration scaffolding.
  * Pure-Kotlin `DomainError` sealed hierarchy, `AppDispatchers` abstraction, and `ThemeMode` enum in `commonMain/domain`.
  * Build, lint, and unit-test verification gates (`./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`).
* **Out of Scope:**
  * `NavifieldTheme` UI tokens and 3-tab Compose scaffold (`1.2`), Navidrome API login logic (`1.3`), catalog syncing (`1.4`), Media3 playback (`2.1`), or download workers (`3.1`/`3.2`).

## 2. User Flows & Functional Requirements

* **FR-1.1-01 (KMP Module & Build Gates):** The repository builds cleanly with `:shared` and `:androidApp` separated; `commonMain/domain` compiles with zero Android, Ktor, Media3, Coil, or Room imports.
* **FR-1.1-02 (Network Security & SDK Baseline):** The Android app targets SDK 35 with `minSdk = 28` and includes a `network_security_config.xml` permitting cleartext HTTP traffic so local/LAN/Tailscale Navidrome instances can connect alongside HTTPS servers.
* **FR-1.1-03 (DI & Database Scaffolding):** Koin initializes cleanly in `Application` and wires `AppDispatchers` and `NavifieldDatabase` without runtime crashes.
* **FR-1.1-04 (Typed Domain Errors):** All repository and service boundaries return typed `DomainError` variants rather than leaking raw exceptions.

## 3. Domain Rules & Business Logic

* **BR-1.1-01 (Strict Layer Isolation):** `commonMain/domain` must contain pure Kotlin only; any platform-specific clock, filesystem, or dispatcher behavior must sit behind domain interfaces injected via Koin.
* **BR-1.1-02 (No Raw Exceptions in UI):** Domain/data layers must map platform/network/storage failures into `DomainError` before reaching ViewModels or UI.

## 4. Data Contracts & Interfaces

```kotlin
sealed interface DomainError {
    data object NetworkUnavailable : DomainError
    data object Unauthorized : DomainError
    data class InvalidUrl(val rawUrl: String) : DomainError
    data class InsufficientStorage(val requiredBytes: Long, val availableBytes: Long) : DomainError
    data class VerificationFailed(val trackId: String, val reason: String) : DomainError
    data class ServerError(val code: Int, val message: String) : DomainError
    data class AiUnavailable(val reason: String) : DomainError
}

enum class ThemeMode { DARK, LIGHT, SYSTEM }

interface AppDispatchers {
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
    val main: CoroutineDispatcher
}
```

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Missing Cleartext Config on LAN URL** | App attempts HTTP connection on Android 9+ (`minSdk 28`). | `network_security_config.xml` permits cleartext HTTP so local Navidrome servers do not fail with `CLEARTEXT communication not permitted`. |
| **Unhandled Domain Failure** | Any data/repository operation throws an unexpected exception. | Failure maps to a typed `DomainError` variant; raw exceptions/stack traces never reach the UI. |

## 6. Acceptance Criteria

1. **AC-1.1-01 (Maps to FR-1.1-01, BR-1.1-01):** Given the Gradle workspace, when running `./gradlew testDebugUnitTest :androidApp:lintDebug :shared:lintDebug :androidApp:assembleDebug`, then all tasks pass and `domain` contains zero framework imports.
2. **AC-1.1-02 (Maps to FR-1.1-02, FR-1.1-03):** Given the `:androidApp` manifest and Koin startup, when launching the app on Android 9+ (`minSdk 28`), then `NavifieldDatabase` and Koin initialize cleanly and cleartext HTTP is permitted by `network_security_config.xml`.
