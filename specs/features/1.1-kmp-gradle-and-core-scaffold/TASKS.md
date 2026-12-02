# Tasks: KMP Gradle Setup & Core Scaffold

**Feature ID:** `1.1`  
**Spec:** [`SPEC.md`](./SPEC.md) (Ready v1.1)  
**Plan:** [`PLAN.md`](./PLAN.md)

> **Execution Rule:** Execute one incomplete task per turn, write tests before implementation, run the task verification gate until green, and create one atomic commit per task.

---

- [x] **T-1.1-01: Bootstrap Gradle KMP workspace, version catalog & module build scripts**
  * **Commit unit:** Single commit on branch `feat/1.1-kmp-gradle-and-core-scaffold`.
  * **Tests First:**
    * Add `shared/src/commonTest/kotlin/com/navifield/SmokeTest.kt` verifying Kotlin 2.2 KMP test execution in `commonTest`.
    * Add `androidApp/src/test/kotlin/com/navifield/app/AndroidBuildSmokeTest.kt` asserting `BuildConfig.APPLICATION_ID == "com.navifield.app"`.
  * **Implementation:**
    * Create `gradle/wrapper/gradle-wrapper.properties` + `gradlew` / `gradlew.bat`, `settings.gradle.kts`, root `build.gradle.kts`, `gradle.properties` (with `org.gradle.jvmargs`, `android.useAndroidX=true`, `kotlin.code.style=official`).
    * Create `gradle/libs.versions.toml` with pinned versions from `PLAN.md`.
    * Create `shared/build.gradle.kts` (`com.android.kotlin.multiplatform.library`, `kotlin("multiplatform")`, `composeMultiplatform`, `ksp`, Room schema directory) and `androidApp/build.gradle.kts` (`com.android.application` with AGP 9 built-in Kotlin, `namespace = "com.navifield.app"`, `applicationId = "com.navifield.app"`, `minSdk = 28`, `targetSdk = 35`, `compileSdk = 35`).
  * **Acceptance Criteria Covered:** `FR-1.1-01`, `AC-1.1-01` (build structure).
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:assembleDebug`

- [x] **T-1.1-02: Implement pure-Kotlin `DomainError`, `AppResult`, `ThemeMode`, and `AppDispatchers`**
  * **Commit unit:** Single commit after `T-1.1-01`.
  * **Tests First:**
    * Create `shared/src/commonTest/kotlin/com/navifield/domain/model/AppResultTest.kt` testing:
      * All 8 `DomainError` variants (`NetworkUnavailable`, `TlsError`, `Unauthorized`, `InvalidUrl`, `InsufficientStorage`, `VerificationFailed`, `ServerError`, `AiUnavailable`).
      * `AppResult.Success` and `AppResult.Failure` combinators (`getOrNull`, `errorOrNull`, `map`, `flatMap`, `fold`), verifying failures short-circuit `map`/`flatMap`.
      * `ThemeMode` enum values (`DARK`, `LIGHT`, `SYSTEM`).
    * Create `shared/src/androidHostTest/kotlin/com/navifield/architecture/DomainLayerIsolationTest.kt` verifying zero `android.`, `androidx.`, `io.ktor.`, or `coil3.` imports in `shared/src/commonMain/kotlin/com/navifield/domain`.
  * **Implementation:**
    * Create `shared/src/commonMain/kotlin/com/navifield/domain/model/DomainError.kt`.
    * Create `shared/src/commonMain/kotlin/com/navifield/domain/model/AppResult.kt`.
    * Create `shared/src/commonMain/kotlin/com/navifield/domain/model/ThemeMode.kt`.
    * Create `shared/src/commonMain/kotlin/com/navifield/domain/dispatchers/AppDispatchers.kt`.
    * Create `shared/src/commonMain/kotlin/com/navifield/data/dispatchers/DefaultAppDispatchers.kt`.
    * Remove placeholder `SmokeTest.kt` if superseded, or keep test suite clean.
  * **Acceptance Criteria Covered:** `FR-1.1-04`, `BR-1.1-01`, `BR-1.1-02`, `AC-1.1-03`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.1-03: Scaffold Room KMP `NavifieldDatabase` with `SchemaMetaEntity` & `SchemaMetaDao`**
  * **Commit unit:** Single commit after `T-1.1-02`.
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/data/local/NavifieldDatabaseTest.kt` (Robolectric + in-memory `Room.inMemoryDatabaseBuilder`) verifying:
      * Database opens cleanly at version 1 using `BundledSQLiteDriver`.
      * `SchemaMetaDao.upsert` inserts and updates `SchemaMetaEntity` rows.
      * `SchemaMetaDao.getByKey` returns expected values and `null` for missing keys.
  * **Implementation:**
    * Create `shared/src/commonMain/kotlin/com/navifield/data/local/entity/SchemaMetaEntity.kt`.
    * Create `shared/src/commonMain/kotlin/com/navifield/data/local/dao/SchemaMetaDao.kt`.
    * Create `shared/src/commonMain/kotlin/com/navifield/data/local/NavifieldDatabase.kt` (`@Database(entities = [SchemaMetaEntity::class], version = 1, exportSchema = true)` + `@ConstructedBy`).
    * Create `shared/src/androidMain/kotlin/com/navifield/data/local/DatabaseFactory.android.kt`.
  * **Acceptance Criteria Covered:** `FR-1.1-03`, `AC-1.1-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest`

- [x] **T-1.1-04: Wire Koin DI, `NavifieldApplication`, `AndroidManifest.xml`, and `network_security_config.xml`**
  * **Commit unit:** Single commit after `T-1.1-03`.
  * **Tests First:**
    * Create `shared/src/androidHostTest/kotlin/com/navifield/di/KoinGraphTest.kt` verifying `sharedCoreModule` + `platformModule()` resolve `AppDispatchers`, `NavifieldDatabase`, and `SchemaMetaDao` cleanly without missing bindings.
    * Create `androidApp/src/test/kotlin/com/navifield/app/ManifestAndNetworkSecurityTest.kt` (Robolectric) asserting all 5 manifest permissions (`INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`), `minSdk >= 28`, `targetSdk == 35`, and `NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted`.
  * **Implementation:**
    * Create `shared/src/commonMain/kotlin/com/navifield/di/SharedModule.kt` and `shared/src/androidMain/kotlin/com/navifield/di/PlatformModule.android.kt`.
    * Create `androidApp/src/main/res/xml/network_security_config.xml`.
    * Create `androidApp/src/main/AndroidManifest.xml`.
    * Create `androidApp/src/main/kotlin/com/navifield/app/NavifieldApplication.kt` and `androidApp/src/main/kotlin/com/navifield/app/MainActivity.kt` (minimal placeholder `setContent` shell).
  * **Acceptance Criteria Covered:** `FR-1.1-02`, `FR-1.1-03`, `AC-1.1-01`, `AC-1.1-02`.
  * **Verification Gate:** `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`

---

## Feature Completion Checklist
- [x] All tasks `T-1.1-01` through `T-1.1-04` completed with one commit per task.
- [x] Confirmed zero framework imports (`android.*`, `androidx.*`, `ktor.*`, `coil3.*`, `room.*`) inside `shared/src/commonMain/kotlin/com/navifield/domain`.
- [x] Full verification gate passes: `./gradlew :shared:testAndroidHostTest :androidApp:testDebugUnitTest :androidApp:lintDebug :shared:lintAnalyzeAndroidHostTest :androidApp:assembleDebug`.
- [x] Adversarial code review completed (obvious issues fixed & committed; design decisions noted for PR comment).
