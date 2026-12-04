package com.otium.lab

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otium.lab.library.DocumentStore
import com.otium.lab.pdf.util.ReaderKeyEvents
import com.otium.lab.ui.OtiumApp
import java.util.concurrent.atomic.AtomicLong

data class IncomingPdfRequest(
    val uri: Uri,
    val title: String,
    val requestId: Long
)

class MainActivity : ComponentActivity() {

    private val requestCounter = AtomicLong(0L)
    private var incomingRequest by mutableStateOf<IncomingPdfRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        handleIntent(intent)
        setContent {
            OtiumApp(incomingRequest = incomingRequest)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val uri = extractPdfUri(intent) ?: return
        if (uri.scheme == "content") {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val title = DocumentStore.resolveDisplayName(this, uri)
        incomingRequest = IncomingPdfRequest(
            uri = uri,
            title = title,
            requestId = requestCounter.incrementAndGet()
        )
    }

    private fun extractPdfUri(intent: Intent?): Uri? {
        if (intent == null) return null
        intent.data?.let { return it }
        if (intent.action == Intent.ACTION_SEND) {
            val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (streamUri != null) return streamUri
        }
        val clip = intent.clipData
        if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0)?.uri?.let { return it }
        }
        return null
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN && ReaderKeyEvents.onNextPage != null) {
            ReaderKeyEvents.onNextPage?.invoke()
            return true
        }
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP && ReaderKeyEvents.onPrevPage != null) {
            ReaderKeyEvents.onPrevPage?.invoke()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
