package com.otium.desktop.reader.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.pdf.OtiumNativeSearch
import com.otium.desktop.pdf.PdfSearchHit
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun PdfSearchBar(
    filePath: String,
    strings: DesktopStrings,
    onJumpToPage: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var hits by remember(filePath) { mutableStateOf<List<PdfSearchHit>>(emptyList()) }
    var selectedHitIdx by remember(filePath) { mutableStateOf(0) }
    var hasSearched by remember(filePath) { mutableStateOf(false) }
    var searchJob by remember(filePath) { mutableStateOf<Job?>(null) }

    DisposableEffect(filePath) {
        onDispose { searchJob?.cancel() }
    }

    fun runSearch() {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        searchJob?.cancel()
        searchJob = scope.launch {
            searching = true
            hasSearched = true
            hits = emptyList()
            selectedHitIdx = 0
            var jumpedFirst = false
            try {
                OtiumNativeSearch.searchDocumentStream(filePath, trimmed).collect { hit ->
                    hits = hits + hit
                    if (!jumpedFirst) {
                        jumpedFirst = true
                        onJumpToPage(hit.pageNumber)
                    }
                }
            } finally {
                searching = false
            }
        }
    }

    fun stepHit(delta: Int) {
        if (hits.isEmpty()) return
        val next = (selectedHitIdx + delta + hits.size) % hits.size
        selectedHitIdx = next
        onJumpToPage(hits[next].pageNumber)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val searchFocusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) { searchFocusRequester.requestFocus() }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(strings.searchInDocPlaceholder) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    query = ""
                                    hits = emptyList()
                                    hasSearched = false
                                    searchJob?.cancel()
                                },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).focusRequester(searchFocusRequester).onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                            if (hits.isNotEmpty() && !searching) stepHit(if (event.isShiftPressed) -1 else 1) else runSearch()
                            true
                        } else if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                            onClose(); true
                        } else false
                    }
                )
                Button(onClick = ::runSearch, enabled = query.isNotBlank() && !searching) {
                    Text(if (searching) strings.searchingLabel else strings.searchAction)
                }
                if (hits.isNotEmpty()) {
                    Text("\u2066${selectedHitIdx + 1}/${hits.size}\u2069", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    IconButton(onClick = { stepHit(-1) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = strings.prevMatch)
                    }
                    IconButton(onClick = { stepHit(1) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = strings.nextMatch)
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                }
            }

            if (searching) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(1.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }

            if (hits.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(hits, key = { _, h -> h.pageNumber }) { idx, hit ->
                        val active = idx == selectedHitIdx
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                selectedHitIdx = idx
                                onJumpToPage(hit.pageNumber)
                            }
                        ) {
                            Text(
                                text = "${strings.pageShort(hit.pageNumber)} \u2066(${hit.matchCount})\u2069",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                hits.getOrNull(selectedHitIdx)?.snippet?.takeIf { it.isNotBlank() }?.let { snippet ->
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.ContentOrRtl),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
            } else if (hasSearched && !searching) {
                Text(
                    text = strings.noSearchResults,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
