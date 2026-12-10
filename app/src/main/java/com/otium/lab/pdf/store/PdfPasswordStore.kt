package com.otium.lab.pdf.store

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Local store for remembered PDF passwords per document URI,
 * encrypted at rest using AndroidKeyStore AES-256-GCM.
 */
class PdfPasswordStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("otium_pdf_passwords", Context.MODE_PRIVATE)

    fun getPassword(uri: Uri): String? {
        val raw = prefs.getString(uri.toString(), null) ?: return null
        if (raw.startsWith(ENC_PREFIX)) {
            return decrypt(raw.removePrefix(ENC_PREFIX))
        }
        // Seamless migration from legacy Base64 storage
        return runCatching {
            val decoded = String(Base64.decode(raw, Base64.NO_WRAP), Charsets.UTF_8)
            savePassword(uri, decoded)
            decoded
        }.getOrNull()
    }

    fun savePassword(uri: Uri, password: String) {
        val encrypted = encrypt(password)
        if (encrypted != null) {
            prefs.edit().putString(uri.toString(), "$ENC_PREFIX$encrypted").apply()
        }
    }

    fun clearPassword(uri: Uri) {
        prefs.edit().remove(uri.toString()).apply()
    }

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            kg.init(spec)
            kg.generateKey()
        }
    }.getOrNull()

    private fun encrypt(plainText: String): String? = runCatching {
        val key = getOrCreateKey() ?: return@runCatching null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    private fun decrypt(encoded: String): String? = runCatching {
        val key = getOrCreateKey() ?: return@runCatching null
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size < 2) return@runCatching null
        val ivLen = combined[0].toInt() and 0xFF
        if (combined.size <= 1 + ivLen) return@runCatching null
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()

    private companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "otium_pdf_pwd_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val ENC_PREFIX = "enc1:"
    }
}
