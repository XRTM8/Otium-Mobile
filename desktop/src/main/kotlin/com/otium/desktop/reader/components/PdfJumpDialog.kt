package com.otium.desktop.reader.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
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
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.jumpToPage) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { raw -> input = raw.filter { it.isDigit() } },
                label = { Text(strings.enterPageNumber(totalPages)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                isError = input.isNotEmpty() && !valid,
                modifier = Modifier.focusRequester(focusRequester).onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter) && parsed != null && valid) {
                        onJump(parsed)
                        true
                    } else false
                }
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
