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
    // Phase 6: Firebase Crashlytics. google-services.json is a documented
    // PLACEHOLDER (app/google-services.json) — swap in the real file from a
    // Firebase console project to activate crash reporting; then flip the
    // mapping/symbol upload flags below to true.
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

android {
    namespace = "st.ppvs.android"
    // okhttp 5.5.1 / compose 1.13 / coil 3.7 require API 37.1+; targetSdk stays 36 per task list
    compileSdk = 37
    compileSdkMinor = 2

    // Optional GitHub token for the in-app update check. The release repo is
    // public so none is required; set PPVS_GITHUB_TOKEN (env or the gitignored
    // keystore.properties) if the repo ever goes private. Exposed as
    // BuildConfig.GITHUB_TOKEN and attached to the GitHub client when present.
    val githubToken = System.getenv("PPVS_GITHUB_TOKEN")
        ?: rootProject.file("keystore.properties").takeIf { it.exists() }
            ?.readLines()
            ?.mapNotNull { line ->
                val i = line.indexOf('=')
                if (i > 0) line.substring(0, i).trim() to line.substring(i + 1).trim() else null
            }?.toMap()?.get("PPVS_GITHUB_TOKEN")
        ?: ""

    defaultConfig {
        applicationId = "st.ppvs.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"

        // In-app update check reads this (see di/UpdateModule). Empty by default.
        buildConfigField("String", "GITHUB_TOKEN", "\"$githubToken\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release signing — reads PPVS_* from the environment or from a gitignored
    // keystore.properties at the repo root. When neither is present the release
    // build stays unsigned, so fresh clones and CI never break.
    val keystoreProps: Map<String, String> = rootProject.file("keystore.properties")
        .takeIf { it.exists() }
        ?.readLines()
        ?.mapNotNull { line ->
            val i = line.indexOf('=')
            if (i > 0) line.substring(0, i).trim() to line.substring(i + 1).trim() else null
        }?.toMap().orEmpty()
    fun ppvProp(key: String): String? = System.getenv(key) ?: keystoreProps[key]
    val ppvStoreFile = ppvProp("PPVS_STORE_FILE")
    if (ppvStoreFile != null) {
        signingConfigs {
            create("release") {
                storeFile = rootProject.file(ppvStoreFile)
                storePassword = ppvProp("PPVS_STORE_PASSWORD")
                keyAlias = ppvProp("PPVS_KEY_ALIAS")
                keyPassword = ppvProp("PPVS_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfigs.findByName("release")?.let { signingConfig = it }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Placeholder Firebase project in v1: keep the R8 mapping local
            // (no upload attempts against the fake project id). Flip both to
            // true once a real google-services.json is in place. Note: with
            // crashlytics-gradle 3.x on the new AGP variant API the
            // `firebaseCrashlytics` DSL lives on the build types, not at the
            // top level of the build script.
            configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> {
                mappingFileUploadEnabled = false
                nativeSymbolUploadEnabled = false
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // BuildConfig.GITHUB_TOKEN for the update check (di/UpdateModule).
        buildConfig = true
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
    // MediaSessionService + MediaController — background-audio session service.
    implementation(libs.media3.session)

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

    // Phase 6 — polish & extras
    // Firebase Crashlytics (free tier). BOM-managed; placeholder
    // google-services.json ships in v1 (see tasklist Phase 6 notes).
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    // Splash screen (API 26+ via the core-splashscreen compat layer).
    implementation(libs.androidx.core.splashscreen)
    // Custom Tabs — stream-request fallback opens ppv.st/request on-site.
    implementation(libs.androidx.browser)

    // Phase 7 — auth.
    // Cloudflare Turnstile: the task list names `de.citexnode:turnstile:1.0.0`
    // (CitexNode/Turnstile-SDK-Kotlin, MIT). The artifact is not published to
    // Maven Central and JitPack's build of the repo fails (plugin resolution),
    // so the library's two source files are vendored verbatim under
    // `de/citexnode/turnstile/` (package + API identical to the README).
    // fragment-ktx is its only dependency beyond coroutines (already present).
    implementation(libs.androidx.fragment.ktx)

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
    // Worker unit tests (TestListenableWorkerBuilder) — stream reminders.
    testImplementation(libs.androidx.work.testing)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    androidTestImplementation(libs.mockk.android)
    androidTestImplementation(libs.room.testing)
    // Instrumented tests (Phase 4): the real adblock-client native core only
    // loads on a device ABI — AdFilterNativeTest mirrors the JVM integration
    // tests there (run with connectedDebugAndroidTest).
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // Phase 6 — E2E smoke test (launch → pick category → open stream → chat
    // sends). Drives the real app (real DI/network/chat) via compose rules;
    // run with connectedDebugAndroidTest on a device/emulator.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.rules)
}