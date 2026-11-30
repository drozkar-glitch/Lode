import java.io.FileInputStream
import java.util.Properties

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    androidTarget {
        compilations.all {
            kotlinOptions {
                jvmTarget = "17"
            }
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
        }
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.9.3")
            implementation("androidx.credentials:credentials:1.3.0")
            implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
        }
    }
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        FileInputStream(keystorePropsFile).use { load(it) }
    }
}

val resolvedVersionCode: Int = (
    System.getenv("APP_VERSION_CODE")
        ?: System.getenv("CM_BUILD_NUMBER")
        ?: System.getenv("BUILD_NUM")
        ?: System.getenv("GITHUB_RUN_NUMBER")
)?.toIntOrNull()?.coerceAtLeast(1) ?: 1

val resolvedVersionName: String = (
    System.getenv("APP_VERSION_NAME")
        ?: System.getenv("VERSION_NAME")
        ?: System.getenv("CM_BUILD_VERSION")
)?.takeIf { it.isNotBlank() } ?: "1.0.0"

android {
    namespace = "cz.mares.lode"
    compileSdk = 36

    defaultConfig {
        applicationId = "cz.mares.lode"
        minSdk = 24
        targetSdk = 36
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName
    }

    signingConfigs {
        val ksPath = System.getenv("CM_KEYSTORE_PATH")
            ?: System.getenv("ANDROID_KEYSTORE_PATH")
            ?: keystoreProps.getProperty("storeFile")
        val ksPass = System.getenv("CM_KEYSTORE_PASSWORD")
            ?: System.getenv("ANDROID_KEYSTORE_PASSWORD")
            ?: keystoreProps.getProperty("storePassword")
        val kAlias = System.getenv("CM_KEY_ALIAS")
            ?: System.getenv("ANDROID_KEY_ALIAS")
            ?: keystoreProps.getProperty("keyAlias")
        val kPass = System.getenv("CM_KEY_PASSWORD")
            ?: System.getenv("ANDROID_KEY_PASSWORD")
            ?: keystoreProps.getProperty("keyPassword")

        if (!ksPath.isNullOrBlank() && file(ksPath).exists() && !ksPass.isNullOrBlank() && !kAlias.isNullOrBlank()) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = ksPass
                keyAlias = kAlias
                keyPassword = if (!kPass.isNullOrBlank()) kPass else ksPass
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}
