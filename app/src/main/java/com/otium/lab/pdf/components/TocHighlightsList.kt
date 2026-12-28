package com.otium.lab.pdf.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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

    fun copyQuote(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Otium Quote", text))
        Toast.makeText(context, context.getString(R.string.copied_to_clipboard), Toast.LENGTH_SHORT).show()
    }

    fun exportMarkdown() {
        val markdown = com.otium.shared.core.SharedAnnotationsMarkdownExporter.exportToMarkdown(
            documentTitle = documentTitle,
            highlights = visibleHighlights.map { h ->
                com.otium.shared.core.ExportableHighlight(
                    pageNumber = h.pageIndex + 1,
                    text = h.text,
                    note = h.note,
                    colorHex = String.format("#%06X", (0xFFFFFF and h.colorArgb.toInt()))
                )
            }
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            putExtra(Intent.EXTRA_SUBJECT, documentTitle)
            putExtra(Intent.EXTRA_TEXT, markdown)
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
                Text(
                    text = stringResource(R.string.highlights_header_count, visibleHighlights.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                        val swatchColor = Color(colorArgb)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (isSel) 2.5.dp else 1.dp,
                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable { selectedColorFilter = if (isSel) null else colorArgb },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSel) {
                                val checkTint = if (swatchColor.luminance() > 0.5f) Color(0xFF0F172A) else Color.White
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = checkTint, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(visibleHighlights, key = { it.id }) { h ->
                    TocHighlightCard(
                        highlight = h,
                        onSelectPage = { onSelectPage(h.pageIndex) },
                        onCopy = { copyQuote(h.text) },
                        onDelete = { onDeleteHighlight(h) }
                    )
                }
            }
        }
    }
}
