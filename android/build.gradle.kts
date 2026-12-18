import org.gradle.api.tasks.bundling.AbstractArchiveTask

plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
}

android {
    namespace = "org.masvs.fintrust"
    compileSdk = 36
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "org.masvs.fintrust"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("boolean", "DEFAULT_SECURE", "false")
    }
    signingConfigs {
        create("labDebug") {
            storeFile = file("tools/sign/lab-debug.p12")
            storePassword = "test-only-fintrust"
            keyAlias = "lab-debug"
            keyPassword = "test-only-fintrust"
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("labDebug")
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core:1.15.0")
}

// Gradle archives are deterministic; APK entry normalization happens before final signing.
tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
