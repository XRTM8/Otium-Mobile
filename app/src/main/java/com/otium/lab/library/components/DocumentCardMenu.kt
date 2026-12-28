package com.otium.lab.library.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.otium.lab.R

@Composable
fun DocumentCardMenu(
    onShare: () -> Unit,
    onRename: () -> Unit,
    onFolder: () -> Unit,
    onExport: () -> Unit,
    onSendToPc: (() -> Unit)? = null,
    onRelink: (() -> Unit)? = null,
    onDelete: () -> Unit,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    var showMenu by remember { mutableStateOf(false) }

    IconButton(onClick = { showMenu = true }) {
        Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.options), tint = iconTint)
    }
    DropdownMenu(
        expanded = showMenu,
        onDismissRequest = { showMenu = false },
        shape = RoundedCornerShape(14.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        DropdownMenuItem(text = { Text(stringResource(R.string.share_document)) }, onClick = { showMenu = false; onShare() }, leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) })
        DropdownMenuItem(text = { Text(stringResource(R.string.move_to_folder)) }, onClick = { showMenu = false; onFolder() }, leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) })
        DropdownMenuItem(text = { Text(stringResource(R.string.rename_document)) }, onClick = { showMenu = false; onRename() }, leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) })
        DropdownMenuItem(text = { Text(stringResource(R.string.export_downloads)) }, onClick = { showMenu = false; onExport() }, leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) })
        if (onSendToPc != null) {
            DropdownMenuItem(text = { Text(stringResource(R.string.beam_menu_action)) }, onClick = { showMenu = false; onSendToPc() }, leadingIcon = { Icon(Icons.Rounded.Cast, contentDescription = null) })
        }
        if (onRelink != null) {
            DropdownMenuItem(text = { Text(stringResource(R.string.relink_file)) }, onClick = { showMenu = false; onRelink() }, leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) })
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DropdownMenuItem(
            text = { Text(stringResource(R.string.delete_action), color = MaterialTheme.colorScheme.error) },
            onClick = { showMenu = false; onDelete() },
            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
        )
    }
}
