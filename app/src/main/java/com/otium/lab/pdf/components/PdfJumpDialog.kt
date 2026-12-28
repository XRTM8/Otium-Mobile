package com.otium.lab.pdf.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.otium.lab.R

@Composable
fun PdfJumpDialog(
    pageCount: Int,
    initialPage: Int,
    onDismiss: () -> Unit,
    onConfirmJump: (Int) -> Unit
) {
    val initialText = initialPage.toString()
    var jumpInput by remember {
        mutableStateOf(TextFieldValue(text = initialText, selection = TextRange(0, initialText.length)))
    }
    val focusRequester = remember { FocusRequester() }
    val parsedPage = jumpInput.text.toIntOrNull()
    val isValid = parsedPage != null && parsedPage in 1..pageCount
    val isOutOfRange = jumpInput.text.isNotEmpty() && !isValid

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = stringResource(R.string.jump_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.jump_dialog_prompt, pageCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = jumpInput,
                    onValueChange = { next ->
                        val digits = next.text.filter { it.isDigit() }
                        jumpInput = TextFieldValue(digits, TextRange(digits.length))
                    },
                    singleLine = true,
                    isError = isOutOfRange,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (parsedPage != null && parsedPage in 1..pageCount) onConfirmJump(parsedPage)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val setQuickPage: (Int) -> Unit = { p ->
                        val txt = p.toString()
                        jumpInput = TextFieldValue(txt, TextRange(0, txt.length))
                    }
                    OutlinedButton(onClick = { setQuickPage(1) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.jump_first), style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(onClick = { setQuickPage((pageCount / 2).coerceAtLeast(1)) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.jump_middle), style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(onClick = { setQuickPage(pageCount) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.jump_last), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedPage != null && parsedPage in 1..pageCount) onConfirmJump(parsedPage)
                },
                enabled = isValid,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(stringResource(R.string.jump_go), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
