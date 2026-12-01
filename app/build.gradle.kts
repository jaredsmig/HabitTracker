plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// CI stamps these; a local build keeps 1 / "1.0". versionCode is the commit count, so every
// merge climbs. See docs/RELEASE_PROCESS.md.
val ciVersionCode = providers.environmentVariable("VERSION_CODE").orNull?.toIntOrNull() ?: 1
val ciVersionName = providers.environmentVariable("VERSION_NAME").orNull ?: "1.0"

// Which PR (and which feature) a Lab build is. Digits only for the number.
val previewPr = providers.environmentVariable("PREVIEW_PR").orNull
    ?.filter(Char::isDigit)?.takeIf { it.isNotEmpty() }
val previewTitle = providers.environmentVariable("PREVIEW_TITLE").orNull.orEmpty()
val previewBranch = providers.environmentVariable("PREVIEW_BRANCH").orNull.orEmpty()
// The repo the app reads its builds and its coffee inbox from.
val appRepo = providers.environmentVariable("BLOOM_REPO").orNull?.takeIf { it.isNotBlank() } ?: "jaredsmig/bloom-brew"

/** A Kotlin string literal for buildConfigField, safe for any PR title. */
fun literal(value: String): String = "\"" + value
    .replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
    .replace("\n", " ").replace("\r", " ") + "\""

val productionId = "com.bloombrew.app"
val labId = "$productionId.lab"

android {
    namespace = "com.bloombrew.app"
    compileSdk = 35

    defaultConfig {
        applicationId = productionId
        minSdk = 26
        targetSdk = 35
        versionCode = ciVersionCode
        versionName = ciVersionName

        buildConfigField("String", "APP_REPO", literal(appRepo))
        // production -> update banner; lab -> the testing app; none -> local builds.
        buildConfigField("String", "UPDATE_CHANNEL", literal("none"))
        buildConfigField("String", "PREVIEW_PR", literal(previewPr.orEmpty()))
        buildConfigField("String", "PREVIEW_TITLE", literal(previewTitle))
        buildConfigField("String", "PREVIEW_BRANCH", literal(previewBranch))
        buildConfigField("String", "PRODUCTION_PACKAGE", literal(productionId))
        buildConfigField("String", "LAB_PACKAGE", literal(labId))
        resValue("string", "app_name", "Bloom")
    }

    signingConfigs {
        // One stable key signs every CI build, production and Lab, so updates install in place.
        // It is committed only ENCRYPTED (signing/bloom.jks.enc); CI decrypts it with the
        // BLOOM_SIGNING_PASSWORD secret. Without it, builds fall back to Android's debug key.
        val keystore = file("signing/bloom.jks")
        val password = providers.environmentVariable("BLOOM_SIGNING_PASSWORD").orNull
        if (keystore.exists() && !password.isNullOrBlank()) {
            create("shared") {
                storeFile = keystore
                storePassword = password
                keyAlias = "bloom"
                keyPassword = password
            }
        }
    }
    val signing = signingConfigs.findByName("shared") ?: signingConfigs.getByName("debug")

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            buildConfigField("String", "UPDATE_CHANNEL", literal("production"))
            signingConfig = signing
        }
        debug {
            signingConfig = signing
        }
        // Bloom Lab: every PR's build, one shared app beside the real one. Debuggable so an older
        // PR build can install over a newer one (see docs/RELEASE_PROCESS.md).
        create("lab") {
            initWith(getByName("release"))
            applicationIdSuffix = ".lab"
            versionNameSuffix = previewPr?.let { "-pr$it" } ?: "-lab"
            resValue("string", "app_name", "Bloom Lab")
            buildConfigField("String", "UPDATE_CHANNEL", literal("lab"))
            isDebuggable = true
            signingConfig = signing
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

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

    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
