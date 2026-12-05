package com.otium.desktop.library.components

import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument

@Composable
fun DocumentRenameDialog(
    document: DesktopDocument,
    strings: DesktopStrings,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(document.id) { mutableStateOf(document.title) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.renameTitle) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true
            )
        },
        confirmButton = {
            Button(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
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
