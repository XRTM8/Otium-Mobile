package com.otium.desktop.reader.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.shared.core.OtiumHighlightColor

@Composable
internal fun HighlightActionPopover(
    highlight: DesktopHighlight,
    strings: DesktopStrings,
    onCopy: () -> Unit,
    onUpdateColor: ((String) -> Unit)?,
    onEditNote: () -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = OtiumHighlightColor.fromHex(highlight.colorHex)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.98f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)),
        shadowElevation = 10.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (highlight.textSnippet.isNotBlank()) {
                Text(
                    text = highlight.textSnippet,
                    style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.ContentOrRtl),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.widthIn(max = 150.dp)
                )
            }

            if (onUpdateColor != null) {
                if (highlight.textSnippet.isNotBlank()) {
                    PopoverDivider()
                }
                HighlightColorSwatches(
                    activeColor = activeColor,
                    isArabic = strings.isArabic,
                    swatchSizeDp = 18,
                    spacingDp = 4,
                    onSelectColor = { newColor -> onUpdateColor(newColor.hex) }
                )
            }

            PopoverDivider()

            if (highlight.textSnippet.isNotBlank()) {
                IconButton(onClick = onCopy, modifier = Modifier.size(26.dp)) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = strings.copyAllText,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            IconButton(onClick = onEditNote, modifier = Modifier.size(26.dp)) {
                Icon(
                    Icons.AutoMirrored.Rounded.NoteAdd,
                    contentDescription = strings.addNote,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            if (onDelete != null) {
                IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = strings.delete,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = strings.cancel,
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PopoverDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(16.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}
