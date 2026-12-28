package com.otium.desktop.reader.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.pdf.DesktopPdfBackendRegistry

/**
 * Sioyek-inspired floating Page Peek / Portal preview card.
 * Lets the reader inspect another page (e.g. a figure, footnote, or bibliography entry)
 * without losing their primary reading position.
 */
@Composable
fun PdfPagePeekCard(
    filePath: String,
    peekPage: Int,
    totalPages: Int,
    colorFilter: ColorFilter?,
    strings: DesktopStrings,
    onStepPage: (Int) -> Unit,
    onJumpToPeekPage: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pageIndex = (peekPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    var bitmap by remember(filePath, pageIndex) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(filePath, pageIndex) {
        bitmap = DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, pageIndex, dpi = 120f)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 10.dp,
        modifier = modifier.width(290.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = { if (peekPage > 1) onStepPage(peekPage - 1) },
                        enabled = peekPage > 1,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = strings.prevPage, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = if (strings.isArabic) "معاينة ص $peekPage" else "Peek p. $peekPage",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = { if (peekPage < totalPages) onStepPage(peekPage + 1) },
                        enabled = peekPage < totalPages,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = strings.nextPage, modifier = Modifier.size(16.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onJumpToPeekPage(peekPage) }, modifier = Modifier.size(26.dp)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = if (strings.isArabic) "انتقال للصفحة" else "Go to page",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.closeLabel, modifier = Modifier.size(15.dp))
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentAlignment = Alignment.Center
            ) {
                val img = bitmap
                if (img != null) {
                    Image(
                        bitmap = img,
                        contentDescription = strings.pageShort(peekPage),
                        contentScale = ContentScale.Fit,
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }
        }
    }
}
