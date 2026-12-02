# Implementation Plan: KMP Gradle Setup & Core Scaffold

**Project:** Navifield  
**Milestone:** 1 — Foundation, Auth & Offline Catalog  
**Feature ID:** `1.1`  
**Dependencies:** None  
**Governed By:** [`CONSTITUTION.md`](../../CONSTITUTION.md) (v1.3), [`DESIGN_SYSTEM.md`](../../DESIGN_SYSTEM.md) (v1.2), [`SPEC.md`](./SPEC.md) (Ready v1.1)

---

## 1. Architecture & Module Layout

Two-module Gradle KMP workspace (`:shared` + `:androidApp`) with root Kotlin package `com.navifield`:

```text
navifield/
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── shared/
│   ├── build.gradle.kts                  # com.android.kotlin.multiplatform.library + kotlin("multiplatform") + compose + ksp + room
│   ├── schemas/                          # Room exported JSON schemas
│   └── src/
│       ├── commonMain/kotlin/com/navifield/
│       │   ├── domain/
│       │   │   ├── model/
│       │   │   │   ├── DomainError.kt
│       │   │   │   ├── AppResult.kt
│       │   │   │   └── ThemeMode.kt
│       │   │   └── dispatchers/
│       │   │       └── AppDispatchers.kt
│       │   ├── data/
│       │   │   ├── dispatchers/
│       │   │   │   └── DefaultAppDispatchers.kt
│       │   │   └── local/
│       │   │       ├── NavifieldDatabase.kt
│       │   │       ├── dao/SchemaMetaDao.kt
│       │   │       └── entity/SchemaMetaEntity.kt
│       │   └── di/
│       │       └── SharedModule.kt       # common Koin modules (sharedCoreModule, platformModule)
│       ├── androidMain/kotlin/com/navifield/
│       │   ├── data/local/DatabaseFactory.android.kt
│       │   └── di/PlatformModule.android.kt
│       ├── commonTest/kotlin/com/navifield/
│       │   └── domain/model/AppResultTest.kt
│       └── androidHostTest/kotlin/com/navifield/
│           ├── architecture/DomainLayerIsolationTest.kt
│           ├── data/local/NavifieldDatabaseTest.kt
│           └── di/KoinGraphTest.kt
└── androidApp/
    ├── build.gradle.kts                  # com.android.application (AGP 9 built-in Kotlin; namespace & applicationId: com.navifield.app)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── res/xml/network_security_config.xml
        │   └── kotlin/com/navifield/app/
        │       ├── NavifieldApplication.kt
        │       └── MainActivity.kt
        └── test/kotlin/com/navifield/app/
            └── ManifestAndNetworkSecurityTest.kt
```

---

## 2. Technology & Version Catalog Decisions

Define all versions centrally in `gradle/libs.versions.toml`:

* **Gradle & Build Toolchain:**
  * Gradle Wrapper: `9.3.1` (full Java 25 daemon support + AGP 9.x compatibility, compiling Java/Kotlin bytecode targeting JVM 17 via `JvmTarget.JVM_17` / `JavaVersion.VERSION_17`).
  * Android Gradle Plugin (`agp`): `9.0.1` (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 28`; `:shared` uses `com.android.kotlin.multiplatform.library` and `:androidApp` uses `com.android.application` with built-in Kotlin).
  * Kotlin (`kotlin`): `2.3.0` (or `2.2.21` — K2 compiler; verify clean resolution across KSP, Compose Multiplatform, and Room during `T-1.1-01`).
  * KSP (`ksp`): `2.3.6` (decoupled KSP2 supporting AGP 9 + KMP).
* **Compose Multiplatform, Navigation & Lifecycle:**
  * Compose Multiplatform plugin (`composeMultiplatform`): `1.10.3` (with `org.jetbrains.kotlin.plugin.compose`).
  * `org.jetbrains.androidx.navigation:navigation-compose`: `2.9.2` (declared in catalog for `1.2` type-safe `@Serializable` routes).
  * `androidx.activity:activity-compose`: `1.10.1`.
  * `org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose`: `2.9.0`.
* **Core KMP Libraries:**
  * `kotlinx-coroutines`: `1.10.2` (`kotlinx-coroutines-core`, `kotlinx-coroutines-android`, `kotlinx-coroutines-test`).
  * `kotlinx-serialization-json`: `1.8.1`.
  * `kotlinx-datetime`: `0.6.2`.
  * `koin`: `4.0.4` (`koin-core`, `koin-android`, `koin-compose`, `koin-compose-viewmodel`, `koin-test`).
  * `androidx.room`: `2.8.0` (or `2.7.2`, `room-runtime`, `room-compiler`) + `androidx.sqlite:sqlite-bundled`: `2.5.1` (`BundledSQLiteDriver`).
  * `ktor`: `3.1.3` (declared in catalog for `1.3`/`1.4` readiness).
  * `coil3`: `3.1.0` (declared in catalog for `1.4` readiness).
  * `androidx.datastore:datastore-preferences-core`: `1.1.4` (declared in catalog for `1.3` readiness).
* **Testing Dependencies:**
  * `kotlin-test`, `kotlinx-coroutines-test`, `app.cash.turbine:turbine` (`1.2.0`), `org.robolectric:robolectric` (`4.14.1`), `androidx.test:core-ktx` (`1.6.1`).

---

## 3. Room KMP Schema & DI Strategy

* **Room KMP Base (`NavifieldDatabase`):**
  * Annotated with `@Database(entities = [SchemaMetaEntity::class], version = 1, exportSchema = true)` and `@ConstructedBy(NavifieldDatabaseConstructor::class)`.
  * `SchemaMetaEntity` (`tableName = "schema_meta"`, `key: String` primary key, `value: String`) anchors v1 schema compilation and records schema initialization metadata (`schema_version`, `created_at`) without premature catalog tables.
  * `DatabaseFactory` uses `Room.databaseBuilder<NavifieldDatabase>(context, dbFile.absolutePath)` with `BundledSQLiteDriver()` and `setQueryCoroutineContext(appDispatchers.io)` on Android; in-memory `Room.inMemoryDatabaseBuilder<NavifieldDatabase>` is available for `androidHostTest`.
* **Koin DI Graph:**
  * `sharedCoreModule`: binds `AppDispatchers` -> `DefaultAppDispatchers` (`Dispatchers.IO`, `Dispatchers.Default`, `Dispatchers.Main.immediate`).
  * `platformModule()` (`expect`/`actual`): `androidMain` registers `NavifieldDatabase` (singleton) and `SchemaMetaDao` (via `get<NavifieldDatabase>().schemaMetaDao()`).
  * `NavifieldApplication.onCreate()` calls `startKoin { androidContext(this@NavifieldApplication); modules(sharedCoreModule, platformModule()) }`.

---

## 4. Android Manifest & Network Security Config

* **Permissions in `androidApp/src/main/AndroidManifest.xml`:**
  * `android.permission.INTERNET`
  * `android.permission.ACCESS_NETWORK_STATE`
  * `android.permission.FOREGROUND_SERVICE`
  * `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK`
  * `android.permission.POST_NOTIFICATIONS`
* **Cleartext HTTP (`res/xml/network_security_config.xml`):**
  * Referenced via `android:networkSecurityConfig="@xml/network_security_config"`.
  * `<base-config cleartextTrafficPermitted="true">` with system trust anchors so self-hosted LAN and Tailscale Navidrome HTTP servers work seamlessly alongside HTTPS servers.

---

## 5. Guardrails & Verification Strategy

* **Strict Layer Isolation (`BR-1.1-01`):**
  * `commonMain/domain` imports only `kotlin.*` and `kotlinx.coroutines.CoroutineDispatcher` (plus `kotlinx.datetime` in later features). Zero `android.*`, `androidx.*`, `ktor.*`, `coil3.*`, or `room.*` imports.
* **Test-First Execution:**
  * `AppResultTest` (`commonTest`) verifies `Success`/`Failure`, `map`, `flatMap`, `getOrNull`, `errorOrNull`, `fold`, and all 8 `DomainError` variants (including `TlsError`).
  * `DomainLayerIsolationTest` (`androidHostTest`) scans Kotlin sources under `shared/src/commonMain/kotlin/com/navifield/domain` to assert zero `android.`, `androidx.`, `io.ktor.`, or `coil3.` imports.
  * `NavifieldDatabaseTest` (`androidHostTest`, Robolectric) verifies `NavifieldDatabase` opens in memory, upserts and queries `SchemaMetaEntity`, and handles schema v1 cleanly.
  * `KoinGraphTest` (`androidHostTest`, Robolectric) verifies `sharedCoreModule` + `platformModule()` resolve `AppDispatchers`, `NavifieldDatabase`, and `SchemaMetaDao` cleanly.
  * `ManifestAndNetworkSecurityTest` (`test` in `:androidApp`) verifies `minSdk = 28`, `targetSdk = 35`, all 5 required permissions, and `network_security_config` cleartext permission.
* **Verification Gate:**
  ```bash
  ./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAndroidMain :androidApp:assembleDebug
  ```
