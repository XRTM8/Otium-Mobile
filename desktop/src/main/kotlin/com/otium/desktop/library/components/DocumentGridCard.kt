package com.otium.desktop.library.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DocumentGridCard(
    document: DesktopDocument,
    strings: DesktopStrings,
    onOpen: (DesktopDocument) -> Unit,
    onRename: (DesktopDocument) -> Unit,
    onDelete: (DesktopDocument) -> Unit,
    onRelink: (DesktopDocument) -> Unit = {},
    onToggleFavorite: (DesktopDocument) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var thumbnail by remember(document.filePath) { mutableStateOf<ImageBitmap?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()

    val borderColor by animateColorAsState(if (hovered) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant)
    val bgColor by animateColorAsState(if (hovered) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLow)

    LaunchedEffect(document.filePath) {
        thumbnail = DesktopPdfBackendRegistry.activeBackend.renderThumbnailForPage(document.filePath, 0, 52f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .hoverable(hoverSource)
            .onPointerEvent(PointerEventType.Press) { event ->
                if (event.button == PointerButton.Secondary) menuExpanded = true
            }
            .clickable { onOpen(document) }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(52.dp)
                    .height(74.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                val img = thumbnail
                if (img != null) {
                    Image(bitmap = img, contentDescription = document.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                var fileMissing by remember(document.filePath) { mutableStateOf(false) }
                LaunchedEffect(document.filePath) {
                    fileMissing = withContext(Dispatchers.IO) { !File(document.filePath).exists() }
                }
                Text(
                    document.title,
                    style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.ContentOrRtl),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                val pct = (document.progressFraction * 100).toInt()
                Text(
                    text = if (fileMissing) strings.fileMissingLabel else "${strings.pageOf(document.lastPage, document.totalPages)} • \u2066$pct%\u2069",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (fileMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { document.progressFraction },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onToggleFavorite(document) }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (document.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (strings.isArabic) "مفضلة" else "Favorite",
                        tint = if (document.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = if (strings.isArabic) "خيارات المستند" else "Document options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DocumentActionMenu(expanded = menuExpanded, document = document, strings = strings, onDismiss = { menuExpanded = false }, onRename = onRename, onDelete = onDelete, onRelink = onRelink)
                }
            }
        }
    }
}

@Composable
fun DocumentActionMenu(
    expanded: Boolean,
    document: DesktopDocument,
    strings: DesktopStrings,
    onDismiss: () -> Unit,
    onRename: (DesktopDocument) -> Unit,
    onDelete: (DesktopDocument) -> Unit,
    onRelink: (DesktopDocument) -> Unit = {}
) {
    var fileMissing by remember(document.filePath) { mutableStateOf(false) }
    LaunchedEffect(expanded, document.filePath) {
        if (expanded) {
            fileMissing = withContext(Dispatchers.IO) { !File(document.filePath).exists() }
        }
    }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (fileMissing) {
            DropdownMenuItem(
                text = { Text(strings.relinkFileLabel) },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                onClick = { onDismiss(); onRelink(document) }
            )
        } else {
            DropdownMenuItem(
                text = { Text(strings.openInExplorer) },
                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                onClick = {
                    onDismiss()
                    runCatching { File(document.filePath).parentFile?.let { dir -> if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(dir) } }
                }
            )
        }
        DropdownMenuItem(text = { Text(strings.rename) }, leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) }, onClick = { onDismiss(); onRename(document) })
        DropdownMenuItem(
            text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); onDelete(document) }
        )
    }
}
