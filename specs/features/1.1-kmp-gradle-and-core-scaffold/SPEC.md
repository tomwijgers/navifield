# Feature Specification: KMP Gradle Setup & Core Scaffold

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.1`  
**Est. PR Size:** M  
**Priority:** P0  
**Status:** Ready v1.1  
**Dependencies:** None  
**Governed By:** `CONSTITUTION`, `DESIGN_SYSTEM`

## 1. Overview & Scope

* **Goal:** Bootstrap the two-module Kotlin Multiplatform Gradle workspace (`:shared` + `:androidApp`), version catalog, baseline Android permissions & cleartext HTTP network security config, Koin DI graph, Room KMP database base, and pure-Kotlin domain primitives.
* **In Scope:**
  * Gradle project configuration with root package `com.navifield`:
    * `:shared` (`com.android.kotlin.multiplatform.library` + Kotlin Multiplatform `androidLibrary` target, Android namespace `com.navifield.shared`, source sets `commonMain`, `androidMain`, `commonTest`, `androidHostTest`).
    * `:androidApp` (`com.android.application` with AGP 9 built-in Kotlin, Android namespace & `applicationId` `com.navifield.app`, `minSdk = 28`, `targetSdk = 35`, `compileSdk = 35`).
  * `AndroidManifest` baseline permissions (`INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`) and `network_security_config.xml` allowing cleartext HTTP for self-hosted LAN/Tailscale Navidrome servers.
  * Koin DI graph wiring `domain` interfaces (`AppDispatchers`) to `data`/`androidMain` implementations, initialized cleanly in `NavifieldApplication`.
  * Room KMP database shell (`NavifieldDatabase`) with an initial `SchemaMetaEntity` (`schema_meta` table) and `SchemaMetaDao` so KSP compiles a valid v1 schema and migration/startup tests can run in `1.1`.
  * Pure-Kotlin `DomainError` sealed hierarchy (including `TlsError`), `AppResult<out T>` sealed interface + helpers, `AppDispatchers` abstraction, and `ThemeMode` enum in `commonMain/domain`.
  * Build, lint, and unit-test verification gates (`./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`).
* **Out of Scope:**
  * `NavifieldTheme` UI tokens and 3-tab Compose scaffold (`1.2`), `SecretStore` interface & Android Keystore implementation (`1.3`), Navidrome API login logic (`1.3`), catalog syncing (`1.4`), Media3 playback (`2.1`), or download workers (`3.1`/`3.2`).

## 2. User Flows & Functional Requirements

* **FR-1.1-01 (KMP Module & Build Gates):** The repository builds cleanly with `:shared` and `:androidApp` separated; `commonMain/domain` compiles with zero Android, Ktor, Media3, Coil, or Room imports.
* **FR-1.1-02 (Network Security & SDK Baseline):** The Android app targets SDK 35 with `minSdk = 28` and includes a `network_security_config.xml` permitting cleartext HTTP traffic so local/LAN/Tailscale Navidrome instances can connect alongside HTTPS servers.
* **FR-1.1-03 (DI & Database Scaffolding):** Koin initializes cleanly in `NavifieldApplication` and wires `AppDispatchers` and `NavifieldDatabase` (`SchemaMetaEntity` / `SchemaMetaDao`) without runtime crashes.
* **FR-1.1-04 (Typed Domain Errors & Fallible Results):** All repository and service boundaries return `AppResult<T>` with typed `DomainError` variants rather than leaking raw exceptions or `kotlin.Result`.

## 3. Domain Rules & Business Logic

* **BR-1.1-01 (Strict Layer Isolation):** `commonMain/domain` must contain pure Kotlin only; any platform-specific clock, filesystem, or dispatcher behavior must sit behind domain interfaces injected via Koin.
* **BR-1.1-02 (No Raw Exceptions in UI):** Domain/data layers must map platform/network/storage failures into `DomainError` (wrapped in `AppResult.Failure`) before reaching ViewModels or UI.

## 4. Data Contracts & Interfaces

```kotlin
package com.navifield.domain.model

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

sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: DomainError) : AppResult<Nothing>
}

enum class ThemeMode { DARK, LIGHT, SYSTEM }
```

```kotlin
package com.navifield.domain.dispatchers

import kotlinx.coroutines.CoroutineDispatcher

interface AppDispatchers {
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
    val main: CoroutineDispatcher
}
```

* Helper extensions on `AppResult<T>` in `com.navifield.domain.model`: `getOrNull()`, `errorOrNull()`, `map(...)`, `flatMap(...)`, and `fold(...)`.
* Room KMP base entity (`com.navifield.data.local.entity.SchemaMetaEntity`):
  * Table `schema_meta`: `key: String` (PrimaryKey), `value: String`.
  * `NavifieldDatabase(entities = [SchemaMetaEntity::class], version = 1)` with `SchemaMetaDao` supporting `@Upsert` and `getByKey(key: String): SchemaMetaEntity?`.

## 5. Edge Cases & Error States

| Scenario | Trigger Condition | Expected Behavior |
| :--- | :--- | :--- |
| **Missing Cleartext Config on LAN URL** | App attempts HTTP connection on Android 9+ (`minSdk 28`). | `network_security_config.xml` permits cleartext HTTP so local Navidrome servers do not fail with `CLEARTEXT communication not permitted`. |
| **Unhandled Domain Failure** | Any data/repository operation throws an unexpected exception. | Failure maps to a typed `DomainError` variant inside `AppResult.Failure`; raw exceptions/stack traces never reach the UI. |
| **Empty Room `@Database` Compilation** | Room KSP processes a database without entities. | `SchemaMetaEntity` anchors v1 schema so Room KSP compiles and exports schema cleanly from Feature `1.1`. |

## 6. Acceptance Criteria

1. **AC-1.1-01 (Maps to FR-1.1-01, BR-1.1-01):** Given the Gradle workspace, when running `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`, then all tasks pass and `commonMain/domain` contains zero framework imports.
2. **AC-1.1-02 (Maps to FR-1.1-02, FR-1.1-03):** Given the `:androidApp` manifest and Koin startup, when launching or testing the app on Android 9+ (`minSdk 28`), then `NavifieldDatabase` (`SchemaMetaDao`) and Koin initialize cleanly and cleartext HTTP is permitted by `network_security_config.xml`.
3. **AC-1.1-03 (Maps to FR-1.1-04, BR-1.1-02):** Given `commonTest` unit tests for `AppResult` and `DomainError`, all `DomainError` variants (including `TlsError`) and `AppResult` combinators behave deterministically.
