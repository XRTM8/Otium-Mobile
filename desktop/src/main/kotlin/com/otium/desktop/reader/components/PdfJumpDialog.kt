package com.otium.desktop.reader.components

import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.otium.desktop.i18n.DesktopStrings

@Composable
fun PdfJumpDialog(
    currentPage: Int,
    totalPages: Int,
    strings: DesktopStrings,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit
) {
    var input by remember { mutableStateOf(currentPage.toString()) }
    val parsed = input.toIntOrNull()
    val valid = parsed != null && parsed in 1..totalPages

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.jumpToPage) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { raw -> input = raw.filter { it.isDigit() } },
                label = { Text(strings.enterPageNumber(totalPages)) },
                singleLine = true,
                isError = input.isNotEmpty() && !valid
            )
        },
        confirmButton = {
            Button(
                onClick = { if (parsed != null && valid) onJump(parsed) },
                enabled = valid
            ) {
                Text(strings.go)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
