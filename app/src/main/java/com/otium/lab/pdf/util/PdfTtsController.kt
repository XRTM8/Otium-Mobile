package com.otium.lab.pdf.util

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Independent Text-to-Speech (TTS) controller for reading PDF pages aloud.
 * Supports multi-chunk queuing for long pages, pause/resume, and speech rate control.
 */
class PdfTtsController(
    context: Context,
    private val onPageFinished: () -> Unit
) : AutoCloseable {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pendingText: String? = null
    private var currentPageChunks: List<String> = emptyList()
    private var currentChunkIndex = 0
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var currentBatchPrefix: String? = null
    private var lastUtteranceId: String? = null

    var isSpeaking by mutableStateOf(false)
        private set

    var isPaused by mutableStateOf(false)
        private set

    var speechRate by mutableFloatStateOf(1.0f)
        private set

    val isActive: Boolean
        get() = isSpeaking || isPaused

    private fun ensureInitialized(onInitialized: () -> Unit) {
        if (tts != null) {
            if (isReady) onInitialized()
            return
        }
        tts = TextToSpeech(appContext) { status ->
            mainHandler.post {
                isReady = status == TextToSpeech.SUCCESS
                if (isReady && tts != null) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            mainHandler.post {
                                val prefix = currentBatchPrefix
                                if (prefix != null && utteranceId != null && utteranceId.startsWith(prefix)) {
                                    isSpeaking = true
                                    isPaused = false
                                }
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            mainHandler.post {
                                val prefix = currentBatchPrefix
                                if (prefix == null || utteranceId == null || !utteranceId.startsWith(prefix)) {
                                    return@post
                                }
                                if (utteranceId == lastUtteranceId) {
                                    isSpeaking = false
                                    isPaused = false
                                    currentBatchPrefix = null
                                    lastUtteranceId = null
                                    onPageFinished()
                                } else {
                                    currentChunkIndex = (currentChunkIndex + 1).coerceAtMost(currentPageChunks.lastIndex.coerceAtLeast(0))
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post {
                                val prefix = currentBatchPrefix
                                if (prefix != null && utteranceId != null && utteranceId.startsWith(prefix)) {
                                    isSpeaking = false
                                }
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            mainHandler.post {
                                val prefix = currentBatchPrefix
                                if (prefix != null && utteranceId != null && utteranceId.startsWith(prefix)) {
                                    isSpeaking = false
                                }
                            }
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
    }

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        isPaused = false
        if (!isReady) {
            pendingText = clean
            ensureInitialized {}
            return
        }
        speakNow(clean)
    }

    fun pause() {
        if (!isSpeaking) return
        isSpeaking = false
        isPaused = true
        runCatching { tts?.stop() }
    }

    fun resume() {
        if (!isPaused || currentPageChunks.isEmpty()) return
        val remaining = currentPageChunks.drop(currentChunkIndex).joinToString(" ")
        if (remaining.isBlank()) {
            stop()
            return
        }
        isPaused = false
        speakNow(remaining)
    }

    fun cycleSpeed() {
        speechRate = when {
            speechRate < 0.9f -> 1.0f
            speechRate < 1.15f -> 1.25f
            speechRate < 1.4f -> 1.5f
            else -> 0.75f
        }
        runCatching { tts?.setSpeechRate(speechRate) }
        if (isSpeaking && currentPageChunks.isNotEmpty()) {
            val remaining = currentPageChunks.drop(currentChunkIndex).joinToString(" ")
            if (remaining.isNotBlank()) speakNow(remaining)
        }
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
            engine.setSpeechRate(speechRate)
        }
        val chunks = splitIntoChunks(text, maxLen = 3500)
        currentPageChunks = chunks
        currentChunkIndex = 0
        val batchId = System.nanoTime()
        currentBatchPrefix = "otium_tts_${batchId}_"
        lastUtteranceId = "${currentBatchPrefix}${chunks.lastIndex}"
        isSpeaking = true
        isPaused = false
        chunks.forEachIndexed { idx, chunk ->
            val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(chunk, mode, Bundle(), "${currentBatchPrefix}$idx")
        }
    }

    private fun splitIntoChunks(text: String, maxLen: Int): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val result = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val end = (start + maxLen).coerceAtMost(text.length)
            if (end == text.length) {
                result.add(text.substring(start).trim())
                break
            }
            val splitAt = text.lastIndexOf('.', end).takeIf { it > start + maxLen / 2 }
                ?: text.lastIndexOf('۔', end).takeIf { it > start + maxLen / 2 }
                ?: text.lastIndexOf('؟', end).takeIf { it > start + maxLen / 2 }
                ?: text.lastIndexOf(' ', end).takeIf { it > start + maxLen / 2 }
                ?: end
            result.add(text.substring(start, splitAt).trim())
            start = splitAt
            while (start < text.length && text[start].isWhitespace()) start++
        }
        return result.filter { it.isNotEmpty() }
    }

    fun stop() {
        pendingText = null
        currentPageChunks = emptyList()
        currentChunkIndex = 0
        currentBatchPrefix = null
        lastUtteranceId = null
        isSpeaking = false
        isPaused = false
        runCatching { tts?.stop() }
    }

    override fun close() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        isReady = false
    }
}
