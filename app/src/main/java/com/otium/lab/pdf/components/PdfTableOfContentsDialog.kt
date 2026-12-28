package com.otium.lab.pdf.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.pdf.model.PdfBookmark
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.model.PdfOutlineItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfTableOfContentsDialog(
    outline: List<PdfOutlineItem>,
    currentPage: Int,
    highlights: List<PdfHighlight> = emptyList(),
    bookmarks: List<PdfBookmark> = emptyList(),
    documentTitle: String = "",
    onDeleteHighlight: (PdfHighlight) -> Unit = {},
    onDeleteBookmark: (PdfBookmark) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember {
        mutableIntStateOf(
            when {
                outline.isNotEmpty() -> 0
                highlights.isNotEmpty() -> 1
                bookmarks.isNotEmpty() -> 2
                else -> 0
            }
        )
    }
    var tocFilter by remember { mutableStateOf("") }
    val filteredOutline = remember(outline, tocFilter) {
        val q = tocFilter.trim()
        if (q.isEmpty()) outline else outline.filter { it.title.contains(q, ignoreCase = true) }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .fillMaxHeight(0.76f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SecondaryTabRow(selectedTabIndex = selectedTab, modifier = Modifier.weight(1f).padding(end = 4.dp), containerColor = MaterialTheme.colorScheme.surface, divider = {}) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = {
                        Text(text = stringResource(R.string.tab_toc, outline.size), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = {
                        Text(text = stringResource(R.string.tab_highlights, highlights.size), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = {
                        Text(text = stringResource(R.string.tab_bookmarks, bookmarks.size), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    })
                }
                IconButton(onClick = { onDismiss(); onOpenSearch() }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.search_in_doc_title), tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

            when (selectedTab) {
                0 -> {
                    if (outline.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(text = stringResource(R.string.no_toc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (outline.size >= 8) {
                                OutlinedTextField(
                                    value = tocFilter,
                                    onValueChange = { tocFilter = it },
                                    placeholder = { Text(stringResource(R.string.search_toc_hint), style = MaterialTheme.typography.bodySmall) },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    trailingIcon = {
                                        if (tocFilter.isNotEmpty()) {
                                            IconButton(onClick = { tocFilter = "" }, modifier = Modifier.size(32.dp)) {
                                                Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.clear), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                )
                            }
                            if (filteredOutline.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(text = stringResource(R.string.search_no_matches), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    itemsIndexed(filteredOutline) { _, item ->
                                        val isCurrent = item.pageIndex == (currentPage - 1)
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onSelectPage(item.pageIndex); onDismiss() }
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(start = 10.dp + (item.level.coerceAtMost(4) * 14).dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (item.level > 0) {
                                                    Box(
                                                        modifier = Modifier
                                                            .padding(end = 8.dp)
                                                            .size(5.dp)
                                                            .background(
                                                                if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                                CircleShape
                                                            )
                                                    )
                                                }
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else if (item.level == 0) FontWeight.Medium else FontWeight.Normal,
                                                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                                                )
                                                Text(text = "${item.pageIndex + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> TocHighlightsList(
                    highlights = highlights,
                    documentTitle = documentTitle,
                    onSelectPage = { p -> onSelectPage(p); onDismiss() },
                    onDeleteHighlight = onDeleteHighlight
                )
                else -> TocBookmarksList(
                    bookmarks = bookmarks,
                    onSelectPage = { p -> onSelectPage(p); onDismiss() },
                    onDeleteBookmark = onDeleteBookmark
                )
            }
        }
    }
}
