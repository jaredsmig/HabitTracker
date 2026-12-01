plugins {
    // No version here: the root build or tools/core-only/settings.gradle.kts supplies it.
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// The brewing rules and data formats. Plain Kotlin, no Android, so the tests run on any JDK,
// including a cloud session with no Android SDK. Anything that needs a Context belongs in :app.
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
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
