package com.otium.desktop.reader.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.pdf.PdfTocItem

@Composable
internal fun InspectorTocTab(
    filePath: String,
    tocItems: List<PdfTocItem>,
    currentPage: Int,
    strings: DesktopStrings,
    onSelectPage: (Int) -> Unit,
    onPeekPage: ((Int) -> Unit)?
) {
    var tocQuery by remember(filePath) { mutableStateOf("") }
    val filteredToc = remember(tocItems, tocQuery) {
        if (tocQuery.isBlank()) tocItems else tocItems.filter { it.title.contains(tocQuery, ignoreCase = true) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (tocItems.isNotEmpty()) {
            OutlinedTextField(
                value = tocQuery,
                onValueChange = { tocQuery = it },
                placeholder = { Text(strings.searchTocPlaceholder, style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                trailingIcon = if (tocQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { tocQuery = "" }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(14.dp))
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(10.dp)
            )
        }
        if (filteredToc.isEmpty()) {
            InspectorEmptyState(
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                message = if (tocQuery.isNotBlank()) strings.noSearchResults else strings.noTocAvailable
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(filteredToc) { item ->
                    val isCurrent = item.pageNumber == currentPage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
                            .clickable { onSelectPage(item.pageNumber) }
                            .padding(start = (8 + item.level * 12).dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                textDirection = TextDirection.ContentOrRtl
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        if (onPeekPage != null) {
                            TextButton(
                                onClick = { onPeekPage(item.pageNumber) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier.height(22.dp)
                            ) {
                                Text(if (strings.isArabic) "معاينة" else "Peek", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Text(
                            "${item.pageNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
