package com.breakingbadhabits.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.breakingbadhabits.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads an APK from a release (with the token) and hands it to Android's installer. Android
 * always asks you to confirm; nothing installs silently. If the clever path fails, it falls back
 * to the release's web page, which works in a browser that's signed in to GitHub.
 *
 * The same code installs a production update over this app, or a Lab build into BBH Lab — which
 * app an APK lands in is decided by the package id inside it, not by who installs it.
 */
@Singleton
class ApkInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
) {
    /** Android 8+ requires "install unknown apps" per app; this says whether we have it. */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    suspend fun install(apkAssetUrl: String, releaseUrl: String): Boolean {
        val apk = download(apkAssetUrl)
        if (apk != null && launchInstaller(apk)) return true
        return openUrl(releaseUrl)
    }

    private suspend fun download(assetUrl: String): File? = withContext(Dispatchers.IO) {
        if (assetUrl.isBlank() || BuildConfig.UPDATE_TOKEN.isBlank()) return@withContext null
        runCatching {
            val request = Request.Builder().url(assetUrl)
                .header("Accept", "application/octet-stream")
                .header("Authorization", "Bearer ${BuildConfig.UPDATE_TOKEN}")
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful || body == null) return@use null
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                File(dir, "update.apk").also { file ->
                    file.outputStream().use { out -> body.byteStream().copyTo(out) }
                }
            }
        }.getOrNull()
    }

    private fun launchInstaller(apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)

    fun openUrl(url: String): Boolean = runCatching {
        if (url.isBlank()) return false
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
