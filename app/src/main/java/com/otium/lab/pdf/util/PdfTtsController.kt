package com.otium.lab.pdf.util

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Independent Text-to-Speech (TTS) controller for reading PDF pages aloud.
 */
class PdfTtsController(
    context: Context,
    private val onPageFinished: () -> Unit
) : AutoCloseable {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pendingText: String? = null

    var isSpeaking by mutableStateOf(false)
        private set

    private fun ensureInitialized(onInitialized: () -> Unit) {
        if (tts != null) {
            if (isReady) onInitialized()
            return
        }
        tts = TextToSpeech(appContext) { status ->
            isReady = status == TextToSpeech.SUCCESS
            if (isReady) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isSpeaking = true
                    }

                    override fun onDone(utteranceId: String?) {
                        isSpeaking = false
                        onPageFinished()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        isSpeaking = false
                    }
                })
                pendingText?.let { text ->
                    pendingText = null
                    speakNow(text)
                }
                onInitialized()
            }
        }
    }

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!isReady) {
            pendingText = clean
            ensureInitialized {}
            return
        }
        speakNow(clean)
    }

    private fun speakNow(text: String) {
        val engine = tts ?: return
        val hasArabic = text.any { it in '\u0600'..'\u06FF' }
        val targetLocale = if (hasArabic) Locale("ar") else Locale.ENGLISH
        runCatching {
            val res = engine.isLanguageAvailable(targetLocale)
            if (res >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = targetLocale
            }
        }
        val params = Bundle()
        isSpeaking = true
        engine.speak(text.take(3800), TextToSpeech.QUEUE_FLUSH, params, "otium_tts_${System.nanoTime()}")
    }

    fun stop() {
        pendingText = null
        isSpeaking = false
        runCatching { tts?.stop() }
    }

    override fun close() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        isReady = false
    }
}
