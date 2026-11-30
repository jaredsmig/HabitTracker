package com.breakingbadhabits.app.data.budget

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the YNAB personal access token on this phone, encrypted with a key that lives in the
 * Android Keystore and cannot be exported.
 *
 * The token opens the whole budget, so it is handled apart from everything else: it is never in
 * the database, never in a Lab snapshot, never in an export file, never logged. A device backup
 * carries only the ciphertext, which the Keystore key on a new phone can't open, so after a
 * restore the token simply reads as absent and is asked for again.
 */
@Singleton
class TokenVault @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    fun save(token: String) {
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.doFinal(token.trim().toByteArray())
        prefs.edit()
            .putString(K_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(K_DATA, Base64.encodeToString(sealed, Base64.NO_WRAP))
            .apply()
    }

    /** The token, or null if none is saved or it can no longer be opened. */
    fun read(): String? = runCatching {
        val iv = Base64.decode(prefs.getString(K_IV, null) ?: return null, Base64.NO_WRAP)
        val data = Base64.decode(prefs.getString(K_DATA, null) ?: return null, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        String(cipher.doFinal(data)).takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clear() {
        prefs.edit().remove(K_IV).remove(K_DATA).apply()
    }

    val hasToken: Boolean get() = prefs.contains(K_DATA)

    private companion object {
        const val ALIAS = "bbh_ynab_token"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val K_IV = "ynab_iv"
        const val K_DATA = "ynab_data"
    }
}
