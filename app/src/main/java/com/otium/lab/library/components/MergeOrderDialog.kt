package com.otium.lab.library.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.library.StoredDocument
import com.otium.shared.theme.contentOrRtl

@Composable
fun MergeOrderDialog(
    initialDocs: List<StoredDocument>,
    onConfirm: (List<StoredDocument>, String) -> Unit,
    onDismiss: () -> Unit
) {
    var orderedDocs by remember(initialDocs) { mutableStateOf(initialDocs) }
    var outputName by remember(initialDocs) {
        mutableStateOf(initialDocs.firstOrNull()?.title?.take(24)?.plus("_merged") ?: "merged")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.merge_order_title, orderedDocs.size), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = outputName,
                    onValueChange = { outputName = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.contentOrRtl(),
                    label = { Text(stringResource(R.string.merge_filename_label)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(orderedDocs, key = { _, d -> d.uriString }) { idx, doc ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. ${doc.title}",
                                    style = MaterialTheme.typography.bodySmall.contentOrRtl(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        val mutable = orderedDocs.toMutableList()
                                        val item = mutable.removeAt(idx)
                                        mutable.add(idx - 1, item)
                                        orderedDocs = mutable
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        contentDescription = stringResource(R.string.merge_move_up),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    enabled = idx < orderedDocs.lastIndex,
                                    onClick = {
                                        val mutable = orderedDocs.toMutableList()
                                        val item = mutable.removeAt(idx)
                                        mutable.add(idx + 1, item)
                                        orderedDocs = mutable
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowDownward,
                                        contentDescription = stringResource(R.string.merge_move_down),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = orderedDocs.size >= 2,
                onClick = { onConfirm(orderedDocs, outputName.trim()) }
            ) {
                Text(stringResource(R.string.merge_pdf))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
