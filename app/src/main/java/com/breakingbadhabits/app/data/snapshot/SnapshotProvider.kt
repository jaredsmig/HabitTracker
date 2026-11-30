package com.breakingbadhabits.app.data.snapshot

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

/**
 * Serves [Snapshot] to BBH Lab through `ContentResolver.call(...)`.
 *
 * The provider is guarded by a signature-level permission in the manifest, but `call()` is not
 * covered by a provider's read/write permissions, so it checks the caller itself. Only an app
 * signed with this repo's key — i.e. BBH Lab — gets an answer.
 */
class SnapshotProvider : ContentProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun store(): SnapshotStore
    }

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != METHOD) return null
        val ctx = context ?: return null
        if (ctx.checkCallingPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("BBH snapshot requires $PERMISSION")
        }
        val deps = EntryPointAccessors.fromApplication(ctx.applicationContext, Deps::class.java)
        val text = runBlocking { deps.store().let { it.encode(it.build()) } }
        return Bundle().apply { putString(KEY_JSON, text) }
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0

    companion object {
        const val METHOD = "snapshot"
        const val KEY_JSON = "json"
        const val PERMISSION = "com.breakingbadhabits.permission.READ_SNAPSHOT"
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun authorityFor(packageName: String) = "$packageName.snapshot"
    }
}
