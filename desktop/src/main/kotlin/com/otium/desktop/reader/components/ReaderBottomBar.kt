package com.otium.desktop.reader.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import kotlin.math.roundToInt

@Composable
fun ReaderBottomBar(
    currentPage: Int,
    totalPages: Int,
    isBookmarked: Boolean,
    strings: DesktopStrings,
    onPageSelected: (Int) -> Unit,
    onOpenJumpDialog: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier.widthIn(max = 540.dp).padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = { if (currentPage > 1) onPageSelected(currentPage - 1) },
                enabled = currentPage > 1
            ) {
                Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = strings.prevPage)
            }

            if (totalPages > 1) {
                Slider(
                    value = currentPage.toFloat(),
                    onValueChange = { onPageSelected(it.roundToInt().coerceIn(1, totalPages)) },
                    valueRange = 1f..totalPages.toFloat(),
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpenJumpDialog)
            ) {
                Text(
                    text = "$currentPage / $totalPages",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            IconButton(onClick = onToggleBookmark) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = if (isBookmarked) strings.removeBookmark else strings.addBookmark,
                    tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = { if (currentPage < totalPages) onPageSelected(currentPage + 1) },
                enabled = currentPage < totalPages
            ) {
                Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = strings.nextPage)
            }
        }
    }
}
