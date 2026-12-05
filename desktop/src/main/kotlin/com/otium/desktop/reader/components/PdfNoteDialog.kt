package com.otium.desktop.reader.components

import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.otium.desktop.i18n.DesktopStrings

@Composable
fun PdfNoteDialog(
    pageNumber: Int,
    strings: DesktopStrings,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.addNote} (${strings.pageShort(pageNumber)})") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(strings.notePlaceholder) },
                minLines = 3,
                maxLines = 6
            )
        },
        confirmButton = {
            Button(
                onClick = { if (text.isNotBlank()) onSave(text.trim()) },
                enabled = text.isNotBlank()
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
