// Builds ONLY :core — the brewing rules — without the Android Gradle Plugin:
//
//     ./gradlew -p tools/core-only :core:test
//
// For machines that can't reach Google's Maven (like a Claude cloud session): AGP can't resolve
// there, which would otherwise block testing the part of the app that has nothing to do with
// Android. The normal root build ignores this directory entirely.
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("org.jetbrains.kotlin.jvm") version "2.1.0"
        id("org.jetbrains.kotlin.plugin.serialization") version "2.1.0"
    }
}

dependencyResolutionManagement {
    repositories { mavenCentral() }
    versionCatalogs {
        create("libs") { from(files("../../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "core-only"
include(":core")
project(":core").projectDir = file("../../core")
