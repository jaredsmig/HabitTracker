package com.breakingbadhabits.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Opening a quest's link. Two forms are stored:
 *
 *  - a web address: `https://darebee.com`
 *  - an app: `app:com.duolingo`, optionally with a web fallback after a bar:
 *    `app:com.cronometer.android|https://cronometer.com`
 *
 * An app link launches the app itself (a web link to Duolingo opens the website, which is not
 * what you want). If the app isn't installed, the fallback opens; with no fallback, its Play
 * Store page does.
 */
object Links {
    data class Parsed(val packageName: String?, val url: String?)

    fun parse(link: String): Parsed {
        val l = link.trim()
        if (!l.startsWith("app:")) return Parsed(null, l.ifBlank { null })
        val body = l.removePrefix("app:")
        return Parsed(body.substringBefore('|').trim().ifBlank { null }, body.substringAfter('|', "").trim().ifBlank { null })
    }

    fun appLink(packageName: String) = "app:$packageName"

    /** @return null on success, or a short reason it couldn't open. */
    fun open(context: Context, link: String): String? {
        val p = parse(link)
        p.packageName?.let { pkg ->
            context.packageManager.getLaunchIntentForPackage(pkg)?.let { launch ->
                return start(context, launch)
            }
            p.url?.let { return view(context, it) }
            return view(context, "market://details?id=$pkg")
                ?.let { view(context, "https://play.google.com/store/apps/details?id=$pkg") }
        }
        return p.url?.let { view(context, it) } ?: "No link set"
    }

    /** A friendly name for the edit screen: the app's label, or the URL. */
    fun describe(context: Context, link: String): String {
        val p = parse(link)
        val pkg = p.packageName ?: return link
        return runCatching {
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }

    private fun view(context: Context, url: String): String? =
        start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))

    private fun start(context: Context, intent: Intent): String? = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    }.getOrElse { "Couldn't open it (${it.javaClass.simpleName})" }

    /** Installed apps that have a launcher icon, for the picker. */
    fun launchableApps(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        return pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != context.packageName }
            .sortedBy { it.second.lowercase() }
    }
}
