package com.otium.lab.library.components

import android.content.Context
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.otium.lab.R
import com.otium.lab.beam.BeamSendDialog
import com.otium.lab.library.LibraryUiState
import com.otium.lab.library.LibraryViewModel
import com.otium.lab.library.StoredDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun LibraryDialogsHost(
    context: Context,
    viewModel: LibraryViewModel,
    uiState: LibraryUiState,
    filtered: List<StoredDocument>,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope,
    documentToRename: StoredDocument?,
    documentToDelete: StoredDocument?,
    documentToBeam: StoredDocument?,
    documentToFolder: StoredDocument?,
    showBatchFolderDialog: Boolean,
    showBatchDeleteConfirm: Boolean,
    showBatchBeamDialog: Boolean,
    showMergeOrderDialog: Boolean,
    folderToManage: String?,
    onClearRename: () -> Unit,
    onClearDelete: () -> Unit,
    onClearBeam: () -> Unit,
    onClearFolder: () -> Unit,
    onDismissBatchFolder: () -> Unit,
    onDismissBatchDelete: () -> Unit,
    onDismissBatchBeam: () -> Unit,
    onDismissMergeOrder: () -> Unit,
    onClearManageFolder: () -> Unit
) {
    documentToRename?.let { doc ->
        DocumentRenameDialog(
            initialTitle = doc.title,
            onConfirm = {
                viewModel.renameDocument(doc, it)
                onClearRename()
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.document_renamed_toast)) }
            },
            onDismiss = onClearRename
        )
    }
    documentToDelete?.let { doc ->
        DocumentDeleteDialog(
            documentTitle = doc.title,
            onConfirm = {
                viewModel.deleteDocument(doc)
                onClearDelete()
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.document_deleted_toast)) }
            },
            onDismiss = onClearDelete
        )
    }
    documentToBeam?.let { doc ->
        BeamSendDialog(uri = doc.uri, title = doc.title, lastPage = doc.lastPage, onDismiss = onClearBeam)
    }
    if (showBatchBeamDialog) {
        val selectedDocs = filtered.filter { it.uriString in uiState.selectedUris }
        val first = selectedDocs.firstOrNull()
        if (first != null) {
            BeamSendDialog(
                uri = first.uri,
                title = first.title,
                lastPage = first.lastPage,
                extraDocs = selectedDocs.map { Triple(it.uri, it.title, it.lastPage) },
                onDismiss = { onDismissBatchBeam(); viewModel.clearSelection() }
            )
        } else {
            onDismissBatchBeam()
        }
    }
    documentToFolder?.let { doc ->
        DocumentFolderDialog(
            initialFolder = doc.folder,
            existingFolders = uiState.existingFolders,
            onConfirm = {
                viewModel.updateFolder(doc, it)
                onClearFolder()
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.folder_updated_toast)) }
            },
            onDismiss = onClearFolder
        )
    }
    if (showBatchFolderDialog) {
        DocumentFolderDialog(
            initialFolder = "",
            existingFolders = uiState.existingFolders,
            onConfirm = {
                viewModel.updateSelectedFolders(it)
                onDismissBatchFolder()
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.folder_updated_toast)) }
            },
            onDismiss = onDismissBatchFolder
        )
    }
    if (showBatchDeleteConfirm) {
        val count = uiState.selectedUris.size
        AlertDialog(
            onDismissRequest = onDismissBatchDelete,
            title = { Text(pluralStringResource(R.plurals.delete_selected_plural, count, count)) },
            text = { Text(stringResource(R.string.delete_selected_confirm)) },
            confirmButton = {
                TextButton(onClick = { onDismissBatchDelete(); viewModel.deleteSelected() }) {
                    Text(stringResource(R.string.delete_action), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissBatchDelete) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    if (showMergeOrderDialog) {
        val selectedDocs = uiState.documents.filter { it.uriString in uiState.selectedUris }
        MergeOrderDialog(
            initialDocs = selectedDocs,
            onConfirm = { ordered, name ->
                onDismissMergeOrder()
                viewModel.mergeOrdered(context, ordered, name) { res ->
                    val msg = if (res.isSuccess) context.getString(R.string.merge_success)
                    else context.getString(R.string.merge_failed, res.exceptionOrNull()?.localizedMessage ?: "")
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            },
            onDismiss = onDismissMergeOrder
        )
    }
    folderToManage?.let { folder ->
        FolderManageDialog(
            folderName = folder,
            onRename = { newName ->
                onClearManageFolder()
                viewModel.renameFolder(folder, newName)
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.folder_updated_toast)) }
            },
            onRemoveFolder = {
                onClearManageFolder()
                viewModel.renameFolder(folder, "")
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.folder_updated_toast)) }
            },
            onDismiss = onClearManageFolder
        )
    }
}
