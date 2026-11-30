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
 *
 * Each service has its own slot ([Slot]) with its own Keystore key, under the same rules: the
 * YouTube API key lives here too. The no-argument methods are the YNAB slot, whose key alias and
 * stored names are exactly the ones the first version wrote.
 */
@Singleton
class TokenVault @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)

    /** One stored credential. [YNAB]'s names ("bbh_ynab_token", "ynab_iv", "ynab_data") are the originals. */
    enum class Slot(val id: String) { YNAB("ynab"), YOUTUBE("youtube") }

    private fun alias(slot: Slot) = "bbh_${slot.id}_token"
    private fun ivKey(slot: Slot) = "${slot.id}_iv"
    private fun dataKey(slot: Slot) = "${slot.id}_data"

    private fun key(slot: Slot): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias(slot), null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(alias(slot), KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    fun save(token: String) = save(Slot.YNAB, token)

    /** The YNAB token, or null if none is saved or it can no longer be opened. */
    fun read(): String? = read(Slot.YNAB)

    fun clear() = clear(Slot.YNAB)

    val hasToken: Boolean get() = has(Slot.YNAB)

    fun save(slot: Slot, token: String) {
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key(slot)) }
        val sealed = cipher.doFinal(token.trim().toByteArray())
        prefs.edit()
            .putString(ivKey(slot), Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(dataKey(slot), Base64.encodeToString(sealed, Base64.NO_WRAP))
            .apply()
    }

    /** The slot's token, or null if none is saved or it can no longer be opened. */
    fun read(slot: Slot): String? = runCatching {
        val iv = Base64.decode(prefs.getString(ivKey(slot), null) ?: return null, Base64.NO_WRAP)
        val data = Base64.decode(prefs.getString(dataKey(slot), null) ?: return null, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(slot), GCMParameterSpec(128, iv)) }
        String(cipher.doFinal(data)).takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clear(slot: Slot) {
        prefs.edit().remove(ivKey(slot)).remove(dataKey(slot)).apply()
    }

    fun has(slot: Slot): Boolean = prefs.contains(dataKey(slot))

    private companion object {
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
