package com.otium.lab.library.components

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.library.StoredDocument
import com.otium.lab.library.util.PdfThumbnailLoader
import com.otium.lab.ui.theme.pressScale
import com.otium.lab.ui.theme.rememberPressScale
import com.otium.shared.theme.contentOrRtl

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DocumentGridCard(
    doc: StoredDocument,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onShare: () -> Unit,
    onFolder: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onSendToPc: () -> Unit = {},
    onRelink: () -> Unit = {},
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onThumbFailed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var thumbnail by remember(doc.uriString) { mutableStateOf<Bitmap?>(null) }
    var thumbLoadFailed by remember(doc.uriString) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val scale by rememberPressScale(interactionSource)

    LaunchedEffect(doc.uriString) {
        val loaded = PdfThumbnailLoader.loadThumbnail(context, doc.uri, targetWidth = 260)
        thumbnail = loaded
        val failed = loaded == null && doc.uri.scheme == "content"
        thumbLoadFailed = failed
        if (failed) onThumbFailed()
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isSelected) 1.5.dp else 0.5.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxSize().pressScale(scale).clip(RoundedCornerShape(16.dp))
            .combinedClickable(interactionSource = interactionSource, indication = ripple(), onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                val thumb = thumbnail
                if (thumb != null && !thumb.isRecycled) {
                    Image(bitmap = remember(thumb) { thumb.asImageBitmap() }, contentDescription = doc.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(if (doc.isScanned) Icons.Rounded.CameraAlt else Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(32.dp))
                }
                if (isSelected) {
                    Box(
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                    }
                } else {
                    Surface(
                        onClick = onToggleFavorite,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (doc.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = stringResource(R.string.favorite_toggle),
                                tint = if (doc.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.Top) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleSmall.contentOrRtl(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    DocumentCardMenu(
                        onShare = onShare, onRename = onRename, onFolder = onFolder, onExport = onExport,
                        onSendToPc = onSendToPc, onRelink = if (thumbLoadFailed) onRelink else null,
                        onDelete = onDelete, iconTint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(18.dp).padding(horizontal = 2.dp), contentAlignment = Alignment.CenterStart) {
                if (thumbLoadFailed) {
                    Text(stringResource(R.string.permission_expired_badge), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else if (doc.totalPages > 0) {
                    val progress = (doc.lastPage.toFloat() / doc.totalPages.toFloat()).coerceIn(0f, 1f)
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.weight(1f).height(3.5.dp).clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                        Text(stringResource(R.string.page_short, doc.lastPage, doc.totalPages), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}
