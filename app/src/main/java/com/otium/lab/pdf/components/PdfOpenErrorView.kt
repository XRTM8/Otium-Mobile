package com.otium.lab.pdf.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.pdf.PdfOpenException

@Composable
internal fun PdfOpenErrorView(
    openError: PdfOpenException?,
    errorMessage: String,
    onSubmitPassword: (String, Boolean) -> Unit,
    onRelinkFile: () -> Unit,
    onClose: () -> Unit
) {
    val isPasswordError = openError is PdfOpenException.PasswordProtected || openError is PdfOpenException.InvalidPassword
    var passwordInput by remember(openError) { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var rememberPassword by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = if (isPasswordError) Icons.Rounded.Lock else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (openError is PdfOpenException.PasswordProtected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (isPasswordError) stringResource(R.string.password_dialog_title) else errorMessage,
            color = MaterialTheme.colorScheme.onBackground,
            style = if (isPasswordError) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        if (isPasswordError) {
            if (openError is PdfOpenException.InvalidPassword) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                singleLine = true,
                label = { Text(stringResource(R.string.password_dialog_hint)) },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (passwordInput.isNotEmpty()) onSubmitPassword(passwordInput, rememberPassword) }),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(R.string.password_toggle_visibility)
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().widthIn(max = 320.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                Checkbox(
                    checked = rememberPassword,
                    onCheckedChange = { rememberPassword = it }
                )
                Text(
                    text = stringResource(R.string.remember_password_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (isPasswordError) {
                Button(
                    onClick = { if (passwordInput.isNotEmpty()) onSubmitPassword(passwordInput, rememberPassword) },
                    enabled = passwordInput.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.unlock_pdf))
                }
            } else if (openError is PdfOpenException.PermissionDenied) {
                Button(
                    onClick = onRelinkFile,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.relink_file))
                }
            }
            OutlinedButton(onClick = onClose, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.back))
            }
        }
    }
}
