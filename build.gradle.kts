// Root build file — plugins declared here, applied in :app.
buildscript {
    dependencies {
        // Hilt 2.61 ships kotlin-metadata-jvm supporting only up to Kotlin 2.4
        // metadata; force the 2.5.0 library so Hilt can read Kotlin 2.5 classes.
        classpath("org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}