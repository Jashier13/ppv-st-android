buildscript {
    dependencies {
        // See root build.gradle.kts — force Kotlin 2.5 metadata support for Hilt.
        classpath("org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0")
    }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "st.ppvs.android"
    // okhttp 5.5.1 / compose 1.13 / coil 3.7 require API 37.1+; targetSdk stays 36 per task list
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "st.ppvs.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        // JUnit 5 (Jupiter) for unit tests per task list
        unitTests.all { it.useJUnitPlatform() }
        // Robolectric needs merged Android resources/assets (Phase 4 ad-filter tests)
        unitTests.isIncludeAndroidResources = true
        // Plain-JVM tests touch android.os.Looper via LiveData.setValue (e.g.
        // EdsunsAdFilterEngineTest's master-switch check); stubs must return
        // defaults instead of throwing "Stub!".
        unitTests.isReturnDefaultValues = true
    }
}

configurations.configureEach {
    resolutionStrategy {
        // Hilt 2.61 pulls kotlin-metadata-jvm 2.3.x (max metadata 2.4.0);
        // force 2.5.0 so the Hilt processor can read Kotlin 2.5 classes.
        force("org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.activity.compose)

    // Compose (BOM-managed) + Material 3
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    // Hilt (KSP codegen)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // Networking
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.kotlinx.serialization.json)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // Media3 (native playback — Phase 8)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)

    // Image loading
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Coroutines
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Preferences (dark/light/system theme mode)
    implementation(libs.androidx.datastore.preferences)

    // Ad blocking (Phase 4): Edsuns/AdblockAndroid via JitPack (LGPL-2.1).
    // Version 0.9.1 = the repo's latest tag (research doc said "1.0"; no such
    // tag exists — JitPack only has v0.9.0/v0.9.1).
    implementation(libs.adblock.ad.filter) {
        // anko 0.10.4 was jcenter-only and jcenter is EOL; verified the AAR's
        // bytecode never references org.jetbrains.anko — dead transitive dep.
        exclude(group = "org.jetbrains.anko", module = "anko-commons")
        exclude(group = "org.jetbrains.anko", module = "anko-design")
    }
    // Runtime-scope transitive of ad-filter; declared for compile visibility
    // (defensive WorkManager init in PpvsApplication + Robolectric tests).
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.junit.jupiter.params)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(libs.mockwebserver3)
    testImplementation(libs.kotlinx.coroutines.test)
    // Native core of the ad-filter lib. Runtime-scope transitive of ad-filter,
    // but declared explicitly: EdsunsAdFilterEngine's shouldIntercept call uses
    // a default parameter of type adblock-client's ResourceType (compile
    // visibility), and the integration tests reference AdBlockClient directly.
    implementation(libs.adblock.client)
    // Robolectric on the JUnit Platform (experimental JUnit 5 support, 4.19+)
    testImplementation(libs.robolectric.junit.platform)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    androidTestImplementation(libs.mockk.android)
    androidTestImplementation(libs.room.testing)
    // Instrumented tests (Phase 4): the real adblock-client native core only
    // loads on a device ABI — AdFilterNativeTest mirrors the JVM integration
    // tests there (run with connectedDebugAndroidTest).
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}