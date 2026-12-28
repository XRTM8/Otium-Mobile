package com.otium.desktop.reader.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopPageNote
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.shared.core.OtiumHighlightColor

private enum class AnnotationFilterMode { ALL, NOTES_ONLY, HIGHLIGHTS_ONLY }

@Composable
internal fun InspectorAnnotationsTab(
    filePath: String,
    totalPages: Int,
    notes: List<DesktopPageNote>,
    highlights: List<DesktopHighlight>,
    strings: DesktopStrings,
    onSelectPage: (Int) -> Unit,
    onDeleteNote: (String) -> Unit,
    onDeleteHighlight: (String) -> Unit,
    onExportMarkdown: (() -> Unit)?
) {
    val clipboard = LocalClipboardManager.current
    var filterMode by remember(filePath) { mutableStateOf(AnnotationFilterMode.ALL) }
    var colorFilter by remember(filePath) { mutableStateOf<OtiumHighlightColor?>(null) }
    var query by remember(filePath) { mutableStateOf("") }

    val groupedHighlights = remember(highlights) { PdfHighlightGeometry.groupHighlightsByPassage(highlights) }
    val presentColors = remember(groupedHighlights) { groupedHighlights.map { OtiumHighlightColor.fromHex(it.colorHex) }.distinct() }

    val filteredHighlights = remember(groupedHighlights, filterMode, colorFilter, query) {
        if (filterMode == AnnotationFilterMode.NOTES_ONLY) emptyList()
        else groupedHighlights.filter { hl ->
            (colorFilter == null || OtiumHighlightColor.fromHex(hl.colorHex) == colorFilter) &&
                (query.isBlank() || hl.textSnippet.contains(query, ignoreCase = true))
        }
    }

    val filteredNotes = remember(notes, filterMode, colorFilter, query) {
        if (filterMode == AnnotationFilterMode.HIGHLIGHTS_ONLY || colorFilter != null) emptyList()
        else notes.filter { n -> query.isBlank() || n.text.contains(query, ignoreCase = true) }.sortedBy { it.page }
    }

    if (notes.isEmpty() && groupedHighlights.isEmpty()) {
        InspectorEmptyState(Icons.AutoMirrored.Rounded.StickyNote2, strings.noNotesYet)
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (notes.size + groupedHighlights.size >= 3) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            if (strings.isArabic) "تصفية الملاحظات والتظليلات..." else "Filter notes & highlights...",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }, modifier = Modifier.size(22.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(13.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.ContentOrRtl),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CountChip(
                    label = "${strings.tabNotes}: ${notes.size}",
                    selected = filterMode == AnnotationFilterMode.NOTES_ONLY && colorFilter == null,
                    onClick = {
                        colorFilter = null
                        filterMode = if (filterMode == AnnotationFilterMode.NOTES_ONLY) AnnotationFilterMode.ALL else AnnotationFilterMode.NOTES_ONLY
                    }
                )
                CountChip(
                    label = "${strings.highlightsTitle}: ${groupedHighlights.size}",
                    selected = filterMode == AnnotationFilterMode.HIGHLIGHTS_ONLY && colorFilter == null,
                    onClick = {
                        colorFilter = null
                        filterMode = if (filterMode == AnnotationFilterMode.HIGHLIGHTS_ONLY) AnnotationFilterMode.ALL else AnnotationFilterMode.HIGHLIGHTS_ONLY
                    }
                )
                Spacer(Modifier.weight(1f))
                if (onExportMarkdown != null) {
                    IconButton(onClick = onExportMarkdown, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = if (strings.isArabic) "تصدير Markdown" else "Export Markdown",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (presentColors.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    presentColors.forEach { c ->
                        val isActive = colorFilter == c
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color(c.badgeArgb))
                                .border(
                                    width = if (isActive) 2.dp else 1.dp,
                                    color = if (isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable {
                                    filterMode = AnnotationFilterMode.HIGHLIGHTS_ONLY
                                    colorFilter = if (isActive) null else c
                                }
                        )
                    }
                    if (colorFilter != null || filterMode != AnnotationFilterMode.ALL || query.isNotBlank()) {
                        TextButton(
                            onClick = { colorFilter = null; filterMode = AnnotationFilterMode.ALL; query = "" },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(22.dp)
                        ) {
                            Text(strings.filterAll, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

        if (filteredNotes.isEmpty() && filteredHighlights.isEmpty()) {
            InspectorEmptyState(Icons.Rounded.BorderColor, strings.noSearchResults)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredNotes, key = { "note_${it.id}" }) { note ->
                    AnnotationCard(
                        accentColor = MaterialTheme.colorScheme.primary,
                        pageLabel = strings.pageShort(note.page),
                        bodyText = note.text,
                        icon = Icons.AutoMirrored.Rounded.StickyNote2,
                        strings = strings,
                        onClick = { onSelectPage(note.page) },
                        onCopy = { clipboard.setText(AnnotatedString(note.text)) },
                        onDelete = { onDeleteNote(note.id) }
                    )
                }
                if (filteredHighlights.isNotEmpty() && filteredNotes.isNotEmpty()) {
                    item {
                        Text(
                            strings.highlightsTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                    }
                }
                items(filteredHighlights, key = { "hl_${it.id}" }) { hl ->
                    val displayText = hl.textSnippet.ifBlank { strings.pageOf(hl.page, totalPages) }
                    AnnotationCard(
                        accentColor = Color(OtiumHighlightColor.fromHex(hl.colorHex).badgeArgb),
                        pageLabel = strings.pageShort(hl.page),
                        bodyText = displayText,
                        icon = Icons.Rounded.BorderColor,
                        strings = strings,
                        onClick = { onSelectPage(hl.page) },
                        onCopy = if (hl.textSnippet.isNotBlank()) ({ clipboard.setText(AnnotatedString(hl.textSnippet)) }) else null,
                        onDelete = { onDeleteHighlight(hl.id) }
                    )
                }
            }
        }
    }
}
