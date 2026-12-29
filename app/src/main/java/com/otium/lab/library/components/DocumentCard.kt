package com.otium.lab.library.components

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun DocumentCard(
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
    val dateStr = remember(doc.timestamp) { SimpleDateFormat("d MMM · hh:mm a", Locale.getDefault()).format(Date(doc.timestamp)) }

    LaunchedEffect(doc.uriString) {
        val loaded = PdfThumbnailLoader.loadThumbnail(context, doc.uri, targetWidth = 180)
        thumbnail = loaded
        val failed = loaded == null && doc.uri.scheme == "content"
        thumbLoadFailed = failed
        if (failed) onThumbFailed()
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isSelected) 1.5.dp else 0.5.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().pressScale(scale).clip(RoundedCornerShape(16.dp))
            .combinedClickable(interactionSource = interactionSource, indication = ripple(), onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.width(46.dp).height(64.dp).shadow(2.dp, RoundedCornerShape(9.dp))
                        .clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.primaryContainer)
                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val thumb = thumbnail
                    if (thumb != null && !thumb.isRecycled) {
                        val imageBitmap = remember(thumb) { thumb.asImageBitmap() }
                        Image(bitmap = imageBitmap, contentDescription = doc.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(if (doc.isScanned) Icons.Rounded.CameraAlt else Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
                    }
                    if (isSelected) {
                        Box(
                            modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(11.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleSmall.contentOrRtl(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val isCompleted = doc.totalPages > 0 && doc.lastPage >= doc.totalPages
                        if (thumbLoadFailed) {
                            StatusBadge(text = stringResource(R.string.permission_expired_badge), muted = true)
                        } else if (isCompleted) {
                            StatusBadge(text = stringResource(R.string.completed_badge), accent = true)
                        } else if (doc.isScanned) {
                            StatusBadge(text = stringResource(R.string.scanned_documents))
                        }
                        if (doc.folder.isNotBlank()) {
                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)) {
                                Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(11.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text(doc.folder, style = MaterialTheme.typography.labelSmall.contentOrRtl(), color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1)
                                }
                            }
                        }
                        if (doc.totalPages > 0 && !isCompleted) {
                            Text(text = stringResource(R.string.pages_count_short, doc.totalPages), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            Text(text = "·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                        }
                        if (doc.highlightCount > 0) {
                            Text(text = stringResource(R.string.highlights_count_short, doc.highlightCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, maxLines = 1)
                            Text(text = "·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                        }
                        Text(text = dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = onToggleFavorite, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = if (doc.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = stringResource(R.string.favorite_toggle),
                        tint = if (doc.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box {
                    DocumentCardMenu(
                        onShare = onShare, onRename = onRename, onFolder = onFolder, onExport = onExport,
                        onSendToPc = onSendToPc, onRelink = if (thumbLoadFailed) onRelink else null, onDelete = onDelete
                    )
                }
            }
            if (doc.totalPages > 0 && doc.lastPage > 1) {
                Spacer(modifier = Modifier.height(10.dp))
                val animatedProgress by animateFloatAsState(
                    targetValue = (doc.lastPage.toFloat() / doc.totalPages.toFloat()).coerceIn(0f, 1f),
                    animationSpec = tween(420, easing = FastOutSlowInEasing),
                    label = "doc_progress"
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(start = 60.dp)) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.weight(1f).height(3.5.dp).clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                    Text(text = stringResource(R.string.page_short, doc.lastPage, doc.totalPages), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(text: String, accent: Boolean = false, muted: Boolean = false) {
    val bg = when {
        muted -> MaterialTheme.colorScheme.surfaceVariant
        accent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val fg = when {
        muted -> MaterialTheme.colorScheme.onSurfaceVariant
        accent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = if (muted) FontWeight.Medium else FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}
