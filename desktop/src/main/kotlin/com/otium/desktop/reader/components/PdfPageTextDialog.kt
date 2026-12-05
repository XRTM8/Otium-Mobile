package com.otium.desktop.reader.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.pdf.DesktopPdfRenderer

@Composable
fun PdfPageTextDialog(
    filePath: String,
    pageNumber: Int,
    strings: DesktopStrings,
    onDismiss: () -> Unit
) {
    var pageText by remember(filePath, pageNumber) { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(filePath, pageNumber) {
        pageText = DesktopPdfRenderer.extractPageText(filePath, pageNumber)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.copyPageText} (${strings.pageShort(pageNumber)})") },
        text = {
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 380.dp)) {
                val text = pageText
                if (text == null) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else {
                    SelectionContainer {
                        Text(
                            text = text.ifBlank { "—" },
                            style = MaterialTheme.typography.bodyMedium,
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
                enabled = !pageText.isNullOrBlank()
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
