package com.bloombrew.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.bloombrew.app.BuildConfig
import com.bloombrew.core.PreviewBuild
import com.bloombrew.core.PreviewBuilds
import com.bloombrew.core.ReleaseAssets
import com.bloombrew.core.UpdateAvailability
import com.bloombrew.core.UpdateCheck
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class LatestManifest(val versionCode: Int = 0, val versionName: String = "", val apkName: String = "", val releaseUrl: String = "")

data class UpdateOffer(val versionCode: Int, val versionName: String, val apkUrl: String, val releaseUrl: String)

private val metaJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class MetaDto(
    val pr: Int = 0, val title: String = "", val branch: String = "", val commit: String = "",
    val versionName: String = "", val speed: String = "", val builtAt: String = "",
)

/**
 * Production updates and Lab builds, same loop as Habit Tracker: merging a PR publishes a new
 * production release (offered here as an update); every open PR has a Lab build you can install
 * into Bloom Lab. The repo is private, so every call carries your GitHub token.
 */
class Updates(private val context: Context, private val github: GitHub) {
    val channel: String = BuildConfig.UPDATE_CHANNEL
    val isLab: Boolean get() = channel == "lab"
    val labPr: Int? = BuildConfig.PREVIEW_PR.toIntOrNull()

    fun installedVersionCode(): Int = runCatching {
        androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(packageInfo(context.packageName)).toInt()
    }.getOrDefault(0)

    /** A newer production build, if there is one. */
    suspend fun check(): UpdateOffer? {
        if (!github.configured || channel != "production") return null
        val release = github.latestRelease()
        val manifestAsset = release.assets.firstOrNull { it.name == "latest.json" } ?: return null
        val manifest = metaJson.decodeFromString(LatestManifest.serializer(), github.assetText(manifestAsset.url))
        val apkName = ReleaseAssets.pickApkName(release.assets.map { it.name }, manifest.apkName) ?: return null
        val apk = release.assets.first { it.name == apkName }
        val offer = UpdateOffer(manifest.versionCode, manifest.versionName, apk.url, release.htmlUrl)
        return offer.takeIf {
            UpdateCheck.evaluate(installedVersionCode(), it.versionCode) == UpdateAvailability.AVAILABLE
        }
    }

    /** Every open PR's build. */
    suspend fun labBuilds(): List<PreviewBuild> {
        if (!github.configured) return emptyList()
        return PreviewBuilds.from(
            releases = github.releases().map { r ->
                PreviewBuilds.ReleaseSummary(r.tagName, r.body.orEmpty(), r.htmlUrl, r.assets.map { PreviewBuilds.Asset(it.name, it.url) })
            },
            parseMeta = { raw ->
                metaJson.decodeFromString(MetaDto.serializer(), raw).let {
                    PreviewBuilds.Meta(it.pr, it.title, it.branch, it.commit, it.versionName, it.speed, it.builtAt)
                }
            },
            currentPr = labPr,
        )
    }

    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission() = open(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))

    /** Downloads the APK and hands it to Android's installer (which always asks you first). */
    suspend fun install(apkApiUrl: String, releaseUrl: String): Boolean {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(dir, "bloom.apk")
        if (github.download(apkApiUrl, file)) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            if (open(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))) return true
        }
        return openUrl(releaseUrl)
    }

    fun openUrl(url: String): Boolean = url.isNotBlank() && open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun open(intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    }.getOrDefault(false)

    // ---------------------------------------------------------------- switching apps

    fun otherAppPackage(): String = if (isLab) BuildConfig.PRODUCTION_PACKAGE else BuildConfig.LAB_PACKAGE

    fun labInstalledVersion(): String? = runCatching { packageInfo(BuildConfig.LAB_PACKAGE).versionName }.getOrNull()

    fun openOtherApp(): Boolean = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(otherAppPackage()) ?: return false
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)); true
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun packageInfo(pkg: String): android.content.pm.PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        else context.packageManager.getPackageInfo(pkg, 0)
}
