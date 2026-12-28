package com.otium.desktop.reader.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.desktop.pdf.WindowsOcrHelper
import com.otium.shared.theme.contentOrRtl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.imageio.ImageIO

@Composable
fun PdfPageTextDialog(
    filePath: String,
    pageNumber: Int,
    strings: DesktopStrings,
    onDismiss: () -> Unit
) {
    var pageText by remember(filePath, pageNumber) { mutableStateOf<String?>(null) }
    var isRunningOcr by remember(filePath, pageNumber) { mutableStateOf(false) }
    var ocrError by remember(filePath, pageNumber) { mutableStateOf<String?>(null) }
    var copied by remember(filePath, pageNumber) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(filePath, pageNumber) {
        pageText = DesktopPdfRenderer.extractPageText(filePath, pageNumber)
    }

    fun runOcr() {
        scope.launch {
            isRunningOcr = true
            ocrError = null
            val tmpImg = File.createTempFile("otium_ocr_page_", ".png")
            try {
                val bmp = DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, pageNumber - 1, dpi = 200f)
                if (bmp == null) {
                    ocrError = if (strings.isArabic) "تعذّر تصوير الصفحة لـ OCR" else "Failed to render page for OCR"
                    return@launch
                }
                withContext(Dispatchers.IO) {
                    ImageIO.write(bmp.toAwtImage(), "png", tmpImg)
                }
                val lang = if (strings.isArabic) "ar" else "en"
                val result = WindowsOcrHelper.recognizeImageFile(tmpImg, languageTag = lang)
                result.onSuccess { recognized ->
                    pageText = recognized.ifBlank { "" }
                    if (recognized.isBlank()) {
                        ocrError = if (strings.isArabic) "لم يتم العثور على نص واضح" else "No readable text found"
                    }
                }.onFailure { err ->
                    ocrError = err.message ?: if (strings.isArabic) "فشل تشغيل OCR" else "OCR failed"
                }
            } finally {
                runCatching { tmpImg.delete() }
                isRunningOcr = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.copyPageText} (${strings.pageShort(pageNumber)})") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val text = pageText
                if (text == null || isRunningOcr) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (text.isBlank()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (strings.isArabic) "لا توجد طبقة نص في هذه الصفحة (قد تكون مصوّرة)." else "No text layer found on this page (it may be scanned).",
                            style = MaterialTheme.typography.bodyMedium.contentOrRtl(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (WindowsOcrHelper.isSupported()) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = ::runOcr) {
                                Text(if (strings.isArabic) "استخراج النص (Windows OCR)" else "Extract text (Windows OCR)")
                            }
                        }
                        ocrError?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                } else {
                    SelectionContainer(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium.contentOrRtl(),
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val t = pageText.orEmpty()
                    if (t.isNotEmpty()) {
                        clipboard.setText(AnnotatedString(t))
                        copied = true
                    }
                },
                enabled = !pageText.isNullOrBlank() && !isRunningOcr
            ) {
                Text(if (copied) strings.copiedNotice else strings.copyAllText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
