package com.otium.lab.library.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.shared.theme.contentOrRtl

@Composable
fun DocumentFolderDialog(
    initialFolder: String,
    existingFolders: List<String>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var folderName by remember { mutableStateOf(initialFolder) }
    val defaultPresets = listOf(
        stringResource(R.string.folder_preset_docs),
        stringResource(R.string.folder_preset_books),
        stringResource(R.string.folder_preset_study),
        stringResource(R.string.folder_preset_invoices)
    )
    val choices = remember(existingFolders, defaultPresets) {
        (existingFolders + defaultPresets).filter { it.isNotBlank() }.distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.assign_folder_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text(stringResource(R.string.folder_name_label)) },
                    textStyle = MaterialTheme.typography.bodyMedium.contentOrRtl(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (choices.isNotEmpty()) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        choices.forEach { suggestion ->
                            FilterChip(
                                selected = folderName == suggestion,
                                onClick = { folderName = suggestion },
                                label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(folderName.trim()) }, shape = RoundedCornerShape(10.dp)) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) { Text(stringResource(R.string.cancel)) } },
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface
    )
}
