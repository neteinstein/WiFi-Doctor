plugins {
    alias(libs.plugins.wifidoctor.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.play.publisher)
}

android {
    namespace = "org.neteinstein.wifidoctor"

    defaultConfig {
        applicationId = "org.neteinstein.wifidoctor"
        // .github/workflows/release.yml sets these from the run number, so every release has a
        // unique, increasing versionCode without editing this file. Local builds use the defaults.
        versionCode = System.getenv("APP_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("APP_VERSION_NAME") ?: "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
    }

    // Filled by release.yml from Action secrets (KEYSTORE_BASE64 decoded to KEYSTORE_FILE, plus
    // KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD). Unset locally: see the release fallback below.
    signingConfigs {
        create("release") {
            val keystoreFile = System.getenv("KEYSTORE_FILE")
            if (keystoreFile != null) {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // R8 (full mode, see gradle.properties) shrinks, optimises and obfuscates, and drops
            // unused resources. Keep rules live in proguard-rules.pro; scripts/verify-obfuscation.sh
            // checks the result on every PR and release.
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Real release key on CI; debug signing otherwise, so `./gradlew assembleRelease`
            // still works on a machine without the secrets.
            signingConfig = if (System.getenv("KEYSTORE_FILE") != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.version",
                "/META-INF/*.kotlin_module",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
            )
        }
    }
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.domain)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(projects.core.ui)
    implementation(projects.feature.dashboard)
    implementation(projects.feature.networks)
    implementation(projects.feature.mynetworks)
    implementation(projects.feature.settings)
    implementation(projects.feature.tracker)
    implementation(projects.feature.devices)
    implementation(projects.feature.signal)
    implementation(projects.feature.survey)
    implementation(projects.feature.router)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.compose.material3.navigation.suite)
    implementation(libs.kotlinx.serialization.core)

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)

    testImplementation(projects.core.testing)
    testImplementation(platform(libs.koin.bom))
    testImplementation(libs.koin.test)
    testImplementation(libs.koin.test.junit4)
}

// Uploads the release App Bundle to the Play Console (`publishReleaseBundle`, run by release.yml
// only when the ANDROID_PUBLISHER_CREDENTIALS secret exists). Goes to the "internal" track unless
// PLAY_TRACK says otherwise, so nothing reaches production without a promotion in the console.
// release.yml validates the secret's JSON and writes it to PLAY_SERVICE_ACCOUNT_FILE
// (scripts/play-credentials.py); without that variable the plugin reads ANDROID_PUBLISHER_CREDENTIALS.
play {
    System.getenv("PLAY_SERVICE_ACCOUNT_FILE")?.takeIf { it.isNotBlank() }?.let { serviceAccountCredentials.set(file(it)) }
    track.set(System.getenv("PLAY_TRACK")?.takeIf { it.isNotBlank() } ?: "internal")
    defaultToAppBundles.set(true)
}
