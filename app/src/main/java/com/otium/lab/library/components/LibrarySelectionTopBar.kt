package com.otium.lab.library.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.lab.R

@Composable
fun LibrarySelectionTopBar(
    selectedCount: Int,
    isMerging: Boolean,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit = {},
    onBatchFolder: () -> Unit,
    onBatchSendToPc: () -> Unit = {},
    onMergeSelected: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 0.dp) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClearSelection) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.clear_selection))
                }
                Text(
                    text = stringResource(R.string.selected_count, selectedCount),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onSelectAll) {
                    Icon(Icons.Rounded.SelectAll, contentDescription = stringResource(R.string.select_all))
                }
                IconButton(onClick = onBatchFolder) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = stringResource(R.string.move_to_folder))
                }
                IconButton(onClick = onBatchSendToPc) {
                    Icon(Icons.Rounded.Cast, contentDescription = stringResource(R.string.beam_menu_action))
                }
                if (selectedCount >= 2) {
                    TextButton(enabled = !isMerging, onClick = onMergeSelected) {
                        Icon(Icons.Rounded.LibraryAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.merge_pdf), fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                IconButton(onClick = onDeleteSelected) {
                    Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete_selected), tint = MaterialTheme.colorScheme.error)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
