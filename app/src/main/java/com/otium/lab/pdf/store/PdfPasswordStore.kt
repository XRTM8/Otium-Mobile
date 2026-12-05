package com.otium.lab.pdf.store

import android.content.Context
import android.net.Uri
import android.util.Base64

/**
 * Local store for remembered PDF passwords per document URI.
 */
class PdfPasswordStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("otium_pdf_passwords", Context.MODE_PRIVATE)

    fun getPassword(uri: Uri): String? {
        val encoded = prefs.getString(uri.toString(), null) ?: return null
        return runCatching {
            String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8)
        }.getOrNull()
    }

    fun savePassword(uri: Uri, password: String) {
        val encoded = Base64.encodeToString(password.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        prefs.edit().putString(uri.toString(), encoded).apply()
    }

    fun clearPassword(uri: Uri) {
        prefs.edit().remove(uri.toString()).apply()
    }
}
