package com.otium.lab.pdf.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.pdf.model.PdfHighlight

@Composable
fun TocHighlightsList(
    highlights: List<PdfHighlight>,
    documentTitle: String,
    onSelectPage: (Int) -> Unit,
    onDeleteHighlight: (PdfHighlight) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedColorFilter by remember { mutableStateOf<Long?>(null) }
    val distinctColors = remember(highlights) { highlights.map { it.colorArgb }.distinct() }
    val visibleHighlights = remember(highlights, selectedColorFilter) {
        if (selectedColorFilter == null) highlights else highlights.filter { it.colorArgb == selectedColorFilter }
    }

    fun exportMarkdown() {
        val sb = StringBuilder()
        sb.append(context.getString(R.string.markdown_export_header, documentTitle)).append("\n")
        sb.append(context.getString(R.string.markdown_export_footer)).append("\n\n---\n\n")
        highlights.forEach { h ->
            sb.append("### ").append(context.getString(R.string.page_label, h.pageIndex + 1)).append(":\n")
            sb.append("> ${h.text}\n")
            if (h.note.isNotBlank()) {
                sb.append("\n${context.getString(R.string.markdown_note_prefix)} ${h.note}\n")
            }
            sb.append("\n")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, documentTitle)
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.export_quotes_chooser)))
    }

    if (highlights.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = stringResource(R.string.no_highlights), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = stringResource(R.string.highlights_header_count, visibleHighlights.size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = ::exportMarkdown, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.export_markdown), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }

            if (distinctColors.size > 1) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        FilterChip(
                            selected = selectedColorFilter == null,
                            onClick = { selectedColorFilter = null },
                            label = { Text(stringResource(R.string.filter_all_colors), style = MaterialTheme.typography.labelSmall) },
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                    items(distinctColors) { colorArgb ->
                        val isSel = selectedColorFilter == colorArgb
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(colorArgb))
                                .border(
                                    width = if (isSel) 2.5.dp else 1.dp,
                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable { selectedColorFilter = if (isSel) null else colorArgb }
                        )
                    }
                }
            }

            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(visibleHighlights, key = { it.id }) { h ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onSelectPage(h.pageIndex) }
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.Top) {
                            Box(modifier = Modifier.padding(top = 4.dp).size(12.dp).clip(CircleShape).background(Color(h.colorArgb)))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = stringResource(R.string.page_label, h.pageIndex + 1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(text = h.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                if (h.note.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
                                        Text(text = h.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                }
                            }
                            IconButton(onClick = { onDeleteHighlight(h) }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.delete_action), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
