package com.otium.lab.pdf.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.76f).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SecondaryTabRow(selectedTabIndex = selectedTab, modifier = Modifier.weight(1f).padding(end = 4.dp), containerColor = MaterialTheme.colorScheme.surface, divider = {}) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = {
                        Text(text = stringResource(R.string.tab_toc, outline.size), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = {
                        Text(text = stringResource(R.string.tab_highlights, highlights.size), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = {
                        Text(text = stringResource(R.string.tab_bookmarks, bookmarks.size), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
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
                            Text(text = stringResource(R.string.no_toc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(outline) { item ->
                                val isCurrent = item.pageIndex == (currentPage - 1)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth().clickable { onSelectPage(item.pageIndex); onDismiss() }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp + (item.level * 14).dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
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
