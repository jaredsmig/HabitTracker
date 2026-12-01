package com.bloombrew.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps your logins on this phone only, each encrypted with its own Android Keystore key that
 * cannot be exported. Nothing in here is ever written to the repo, the inbox, a log, or an
 * error message. A device backup would carry only ciphertext (and backups are off anyway).
 */
class Vault(context: Context) {
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)

    enum class Slot(val id: String) {
        GITHUB_TOKEN("github"),
        FELLOW_EMAIL("fellow_email"),
        FELLOW_PASSWORD("fellow_password"),
        BOTTOMLESS_EMAIL("bottomless_email"),
        BOTTOMLESS_PASSWORD("bottomless_password"),
    }

    private fun alias(slot: Slot) = "bloom_${slot.id}"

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

    fun save(slot: Slot, value: String) {
        if (value.isBlank()) { clear(slot); return }
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key(slot)) }
        val sealed = cipher.doFinal(value.trim().toByteArray())
        prefs.edit()
            .putString("${slot.id}_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("${slot.id}_data", Base64.encodeToString(sealed, Base64.NO_WRAP))
            .apply()
    }

    fun read(slot: Slot): String? = runCatching {
        val iv = Base64.decode(prefs.getString("${slot.id}_iv", null) ?: return null, Base64.NO_WRAP)
        val data = Base64.decode(prefs.getString("${slot.id}_data", null) ?: return null, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(slot), GCMParameterSpec(128, iv)) }
        String(cipher.doFinal(data)).takeIf { it.isNotBlank() }
    }.getOrNull()

    fun has(slot: Slot): Boolean = prefs.contains("${slot.id}_data")

    fun clear(slot: Slot) {
        prefs.edit().remove("${slot.id}_iv").remove("${slot.id}_data").apply()
    }

    private companion object {
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
