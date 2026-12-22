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
import androidx.compose.ui.graphics.Color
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
                    modifier = Modifier.width(44.dp).height(60.dp).shadow(2.dp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val thumb = thumbnail
                    if (thumb != null && !thumb.isRecycled) {
                        val imageBitmap = remember(thumb) { thumb.asImageBitmap() }
                        Image(bitmap = imageBitmap, contentDescription = doc.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(if (doc.isScanned) Icons.Rounded.CameraAlt else Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = doc.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val isCompleted = doc.totalPages > 0 && doc.lastPage >= doc.totalPages
                        if (thumbLoadFailed) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = stringResource(R.string.permission_expired_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        } else if (doc.isScanned || isCompleted) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isCompleted) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = stringResource(if (isCompleted) R.string.completed_badge else R.string.scanned_documents),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        }
                        if (doc.folder.isNotBlank()) {
                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)) {
                                Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(11.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text(doc.folder, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1)
                                }
                            }
                        }
                        if (doc.totalPages > 0) {
                            Text(text = stringResource(R.string.pages_count_short, doc.totalPages), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        if (doc.highlightCount > 0) {
                            Text(text = stringResource(R.string.highlights_count_short, doc.highlightCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, maxLines = 1)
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
                Box { DocumentCardMenu(onShare = onShare, onRename = onRename, onFolder = onFolder, onExport = onExport, onSendToPc = onSendToPc, onRelink = if (thumbLoadFailed) onRelink else null, onDelete = onDelete) }
            }
            if (doc.totalPages > 0 && doc.lastPage > 1) {
                Spacer(modifier = Modifier.height(10.dp))
                val animatedProgress by animateFloatAsState(targetValue = (doc.lastPage.toFloat() / doc.totalPages.toFloat()).coerceIn(0f, 1f), animationSpec = tween(420, easing = FastOutSlowInEasing), label = "doc_progress")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(start = 58.dp)) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)),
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
        Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                val thumb = thumbnail
                if (thumb != null && !thumb.isRecycled) {
                    Image(bitmap = remember(thumb) { thumb.asImageBitmap() }, contentDescription = doc.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(if (doc.isScanned) Icons.Rounded.CameraAlt else Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(32.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = if (doc.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = stringResource(R.string.favorite_toggle),
                            tint = if (doc.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                        DocumentCardMenu(
                            onShare = onShare, onRename = onRename, onFolder = onFolder, onExport = onExport,
                            onSendToPc = onSendToPc,
                            onRelink = if (thumbLoadFailed) onRelink else null,
                            onDelete = onDelete,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(20.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (thumbLoadFailed) {
                    Text(
                        text = stringResource(R.string.permission_expired_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (doc.totalPages > 0) {
                    val progress = (doc.lastPage.toFloat() / doc.totalPages.toFloat()).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                        Text(
                            text = stringResource(R.string.page_short, doc.lastPage, doc.totalPages),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
