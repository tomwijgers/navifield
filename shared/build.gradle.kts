import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidxRoom)
}

kotlin {
    androidLibrary {
        namespace = "com.navifield.shared"
        compileSdk = 35
        minSdk = 28

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            freeCompilerArgs.add("-Xexpect-actual-classes")
        }

        withHostTest {
            isIncludeAndroidResources = true
        }

        lint {
            abortOnError = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.material.icons.extended)
            implementation(libs.compose.ui)
            implementation(libs.compose.navigation)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.androidx.room.runtime)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.ktor.client.logging)
            implementation(libs.androidx.datastore.preferences.core)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
        }

        androidMain.dependencies {
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.koin.android)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.androidx.media3.exoplayer)
            implementation(libs.androidx.media3.session)
            implementation(libs.androidx.media3.common)
            implementation(libs.androidx.media3.datasource.okhttp)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
            implementation(libs.koin.test)
            implementation(libs.ktor.client.mock)
        }

        val androidHostTest by getting {
            dependencies {
                implementation(libs.junit)
                implementation(libs.robolectric)
                implementation(libs.androidx.test.core.ktx)
                implementation(libs.compose.ui.test)
                implementation(libs.androidx.compose.ui.test.junit4)
                implementation(libs.androidx.compose.ui.test.manifest)
            }
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

val sqliteJniHost: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

val sqliteJniDir = layout.buildDirectory.dir("sqlite-jni")

val extractSqliteJniHost by tasks.registering(Sync::class) {
    from(
        sqliteJniHost.elements.map { files ->
            files.filter { it.asFile.name.startsWith("sqlite-bundled-jvm") && it.asFile.name.endsWith(".jar") }
                .map { zipTree(it) }
        },
    )
    include("**/*sqliteJni*")
    into(sqliteJniDir)
}

dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    sqliteJniHost(libs.androidx.sqlite.bundled.jvm)
}

val osName = System.getProperty("os.name").lowercase()
val osArch = System.getProperty("os.arch").lowercase()
val hostArch = if (osArch.contains("aarch64") || osArch.contains("arm64")) "arm64" else "x64"
val (hostSqliteFolder, hostSqliteLibName) =
    when {
        osName.contains("mac") || osName.contains("darwin") -> "osx_$hostArch" to "libsqliteJni.dylib"
        osName.contains("win") -> "windows_x64" to "sqliteJni.dll"
        else -> "linux_$hostArch" to "libsqliteJni.so"
    }

tasks.withType<Test>().configureEach {
    javaLauncher.set(
        javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(17))
        },
    )
    dependsOn(extractSqliteJniHost)
    val nativeDir = sqliteJniDir.map { it.dir("natives/$hostSqliteFolder").asFile.absolutePath }
    systemProperty("androidx.sqlite.driver.bundled.path", nativeDir.get())
    systemProperty("androidx.sqlite.driver.bundled.name", hostSqliteLibName)
}
