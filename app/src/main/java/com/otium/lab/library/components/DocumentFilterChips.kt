package com.otium.lab.library.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.library.LibrarySortMode

@Composable
fun DocumentFilterChips(
    selectedFilterIndex: Int,
    totalCount: Int,
    deadUriCount: Int = 0,
    folders: List<String> = emptyList(),
    selectedFolder: String? = null,
    sortMode: LibrarySortMode,
    showSortChip: Boolean,
    onSelectFilter: (Int) -> Unit,
    onSelectFolder: (String?) -> Unit = {},
    onManageFolder: (String) -> Unit = {},
    onSelectSortMode: (LibrarySortMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val tabs = buildList {
        add(0 to stringResource(R.string.all_documents_count, totalCount))
        add(1 to stringResource(R.string.filter_favorites))
        add(2 to stringResource(R.string.filter_reading))
        add(3 to stringResource(R.string.filter_unread))
        add(4 to stringResource(R.string.filter_completed))
        add(5 to stringResource(R.string.filter_annotated))
        add(6 to stringResource(R.string.scanned_documents))
        if (deadUriCount > 0) add(7 to stringResource(R.string.filter_broken))
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(tabs, key = { it.first }) { (filterId, title) ->
                    val isSelected = selectedFilterIndex == filterId
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectFilter(filterId) },
                        shape = RoundedCornerShape(10.dp),
                        label = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderWidth = 0.5.dp,
                            selectedBorderWidth = 0.8.dp,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        ),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            }
            if (showSortChip) {
                VerticalDivider(
                    modifier = Modifier.height(20.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Box {
                    val isCustomSort = sortMode != LibrarySortMode.RECENT_DESC
                    Surface(
                        onClick = { sortMenuExpanded = true },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCustomSort) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            if (isCustomSort) 0.8.dp else 0.5.dp,
                            if (isCustomSort) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.SwapVert,
                                contentDescription = stringResource(R.string.sort_label),
                                tint = if (isCustomSort) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(sortMode.labelResId),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isCustomSort) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCustomSort) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                        shape = RoundedCornerShape(14.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        LibrarySortMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(stringResource(mode.labelResId)) },
                                trailingIcon = {
                                    if (sortMode == mode) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                },
                                onClick = {
                                    onSelectSortMode(mode)
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
        if (folders.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                items(folders) { folder ->
                    val isFolderSelected = selectedFolder == folder
                    FilterChip(
                        selected = isFolderSelected,
                        onClick = { onSelectFolder(folder) },
                        leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        trailingIcon = if (isFolderSelected) {
                            {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.rename_folder_title),
                                    modifier = Modifier
                                        .clickable { onManageFolder(folder) }
                                        .padding(4.dp)
                                        .size(14.dp)
                                )
                            }
                        } else null,
                        shape = RoundedCornerShape(10.dp),
                        label = {
                            Text(
                                folder,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isFolderSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
        }
    }
}
