plugins {
    // No version here on purpose: in the full build the root project puts the Kotlin plugin on
    // the classpath; when :core is built alone (tools/core-only/settings.gradle.kts) that
    // file's pluginManagement supplies it.
    id("org.jetbrains.kotlin.jvm")
}

// The game rules. Plain Kotlin with no Android dependency, so the tests run on any JDK —
// including a cloud session with no Android SDK. Keep it that way: anything that needs a Context
// belongs in :app.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit)
}
