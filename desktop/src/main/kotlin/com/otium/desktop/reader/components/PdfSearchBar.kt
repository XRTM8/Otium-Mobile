package com.otium.desktop.reader.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.pdf.OtiumNativeSearch
import com.otium.desktop.pdf.PdfSearchHit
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

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(strings.searchInDocPlaceholder) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter) && query.isNotBlank() && !searching) {
                            scope.launch {
                                searching = true
                                hits = OtiumNativeSearch.searchDocument(filePath, query)
                                searching = false
                                hits.firstOrNull()?.let { onJumpToPage(it.pageNumber) }
                            }
                            true
                        } else false
                    }
                )
                Button(
                    onClick = {
                        scope.launch {
                            searching = true
                            hits = OtiumNativeSearch.searchDocument(filePath, query)
                            searching = false
                            hits.firstOrNull()?.let { onJumpToPage(it.pageNumber) }
                        }
                    },
                    enabled = query.isNotBlank() && !searching
                ) {
                    Text(if (searching) strings.searchingLabel else strings.searchAction)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                }
            }

            if (hits.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(hits, key = { it.pageNumber }) { hit ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onJumpToPage(hit.pageNumber) }
                        ) {
                            Text(
                                text = "${strings.pageShort(hit.pageNumber)} (${hit.matchCount})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
