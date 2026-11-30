plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// CI stamps these; a local build keeps 1 / "1.0". versionCode is the commit count, so every
// merge climbs. See docs/RELEASE_PROCESS.md.
val ciVersionCode = providers.environmentVariable("VERSION_CODE").orNull?.toIntOrNull() ?: 1
val ciVersionName = providers.environmentVariable("VERSION_NAME").orNull ?: "1.0"

// Optional GitHub token. The repo is public, so release reads work without one; a token only
// raises the API rate limit. See docs/IN_APP_UPDATES.md.
val updateToken = providers.environmentVariable("UPDATE_TOKEN").orNull.orEmpty()

// Which PR (and which feature) a Lab build is. Digits only for the number.
val previewPr = providers.environmentVariable("PREVIEW_PR").orNull
    ?.filter(Char::isDigit)?.takeIf { it.isNotEmpty() }
val previewTitle = providers.environmentVariable("PREVIEW_TITLE").orNull.orEmpty()
val previewBranch = providers.environmentVariable("PREVIEW_BRANCH").orNull.orEmpty()

/** A Kotlin/Java string literal for buildConfigField, safe for any title a PR might have. */
fun literal(value: String): String = "\"" + value
    .replace("\\", "\\\\").replace("\"", "\\\"")
    .replace("\n", " ").replace("\r", " ") + "\""

// Iteration mode switch (gradle.properties): R8 on or off for release and lab builds.
val minify = providers.gradleProperty("bbh.minify").orNull?.toBoolean() ?: true

val productionId = "com.breakingbadhabits.app"
val labId = "$productionId.lab"

android {
    namespace = "com.breakingbadhabits.app"
    compileSdk = 36

    defaultConfig {
        applicationId = productionId
        minSdk = 26
        targetSdk = 35
        versionCode = ciVersionCode
        versionName = ciVersionName
        vectorDrawables { useSupportLibrary = true }

        buildConfigField("String", "UPDATE_TOKEN", literal(updateToken))
        buildConfigField("String", "UPDATE_REPO", literal("jaredsmig/HabitTracker"))
        // production -> update banner on open; lab -> the testing app; none -> local builds.
        buildConfigField("String", "UPDATE_CHANNEL", literal("none"))
        buildConfigField("String", "PREVIEW_PR", literal(previewPr.orEmpty()))
        buildConfigField("String", "PREVIEW_TITLE", literal(previewTitle))
        buildConfigField("String", "PREVIEW_BRANCH", literal(previewBranch))
        buildConfigField("String", "PRODUCTION_PACKAGE", literal(productionId))
        buildConfigField("String", "LAB_PACKAGE", literal(labId))
        manifestPlaceholders["productionPackage"] = productionId
        manifestPlaceholders["labPackage"] = labId
    }

    signingConfigs {
        // One stable key signs every CI build — production and Lab — which is what lets an update
        // install over the last one and lets BBH Lab read the real app's progress (the snapshot
        // permission is signature-level).
        //
        // The repo is public, so the key is committed only ENCRYPTED (signing/bbh.jks.enc). CI
        // decrypts it with the BBH_SIGNING_PASSWORD secret before building; the same password
        // unlocks the keystore. See docs/RELEASE_PROCESS.md. Without it (a local build), builds
        // fall back to Android's debug key: they run fine, but won't install over CI builds.
        val keystore = file("signing/bbh.jks")
        val password = providers.environmentVariable("BBH_SIGNING_PASSWORD").orNull
        if (keystore.exists() && !password.isNullOrBlank()) {
            create("shared") {
                storeFile = keystore
                storePassword = password
                keyAlias = "bbh"
                keyPassword = password
            }
        }
    }
    val signing = signingConfigs.findByName("shared") ?: signingConfigs.getByName("debug")

    buildTypes {
        release {
            isMinifyEnabled = minify
            isShrinkResources = minify
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("String", "UPDATE_CHANNEL", literal("production"))
            signingConfig = signing
        }
        debug {
            signingConfig = signing
        }

        // BBH Lab: every PR's build, one shared app beside the real one. Minified like release.
        // Debuggable so an OLDER PR build can install over a newer one (see RELEASE_PROCESS.md).
        create("lab") {
            initWith(getByName("release"))
            applicationIdSuffix = ".lab"
            versionNameSuffix = previewPr?.let { "-pr$it" } ?: "-lab"
            resValue("string", "app_name", "BBH Lab")
            buildConfigField("String", "UPDATE_CHANNEL", literal("lab"))
            isDebuggable = true
            signingConfig = signing
        }
        // The same Lab app without R8 — about a third of the build time. The default for a PR;
        // the `full-preview` label (or a risky diff) builds `lab` instead.
        create("labFast") {
            applicationIdSuffix = ".lab"
            versionNameSuffix = (previewPr?.let { "-pr$it" } ?: "-lab") + "-fast"
            resValue("string", "app_name", "BBH Lab")
            buildConfigField("String", "UPDATE_CHANNEL", literal("lab"))
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signing
        }
    }

    sourceSets {
        getByName("labFast") { res.srcDir("src/lab/res") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // Health Connect's feature-availability check (is background reading supported?) has been
        // an opt-in API. Opting in here keeps the build working whether or not this version of
        // the library still marks it experimental: an unknown marker is only a warning.
        freeCompilerArgs = freeCompilerArgs + "-opt-in=androidx.health.connect.client.feature.ExperimentalFeatureAvailabilityApi"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.health.connect)
    implementation(libs.reorderable)
    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
}
