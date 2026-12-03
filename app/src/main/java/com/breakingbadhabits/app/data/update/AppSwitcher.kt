package com.breakingbadhabits.app.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.breakingbadhabits.app.BuildConfig
import com.breakingbadhabits.core.PreviewBuilds
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** What's installed in the other slot, as far as this app can see. */
data class OtherApp(val installed: Boolean, val versionName: String?, val labPr: Int?)

/** Jumps between the real app and BBH Lab, and reports what the other one is running. */
@Singleton
class AppSwitcher @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun lab(): OtherApp = describe(BuildConfig.LAB_PACKAGE)
    fun production(): OtherApp = describe(BuildConfig.PRODUCTION_PACKAGE)

    private fun describe(pkg: String): OtherApp = runCatching {
        val info = packageInfo(pkg)
        OtherApp(true, info.versionName, PreviewBuilds.prInVersionName(info.versionName))
    }.getOrDefault(OtherApp(false, null, null))

    private fun packageInfo(pkg: String) =
        if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(pkg, 0)
        }

    /** Open BBH Lab; with [toBuilds], straight onto its list of feature builds. */
    fun openLab(toBuilds: Boolean = false): Boolean = launch(BuildConfig.LAB_PACKAGE, toBuilds)
    fun openProduction(): Boolean = launch(BuildConfig.PRODUCTION_PACKAGE)

    private fun launch(pkg: String, toBuilds: Boolean = false): Boolean = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        if (toBuilds) intent.putExtra(EXTRA_OPEN_BUILDS, true)
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        true
    }.getOrDefault(false)

    companion object {
        /** On the intent that opens BBH Lab: go to its feature builds list. */
        const val EXTRA_OPEN_BUILDS = "com.breakingbadhabits.extra.OPEN_LAB_BUILDS"
    }
}
