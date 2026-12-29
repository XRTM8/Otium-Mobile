package com.otium.lab.pdf.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.otium.lab.R

@Composable
internal fun DisplayDocActionsCard(
    onExportToDownloads: () -> Unit,
    onSendToPc: () -> Unit,
    onPrintDocument: () -> Unit,
    onShareDocument: () -> Unit,
    onOpenInLibrary: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    OptionsGroupCard {
        SheetActionRow(Icons.Rounded.Download, stringResource(R.string.export_annotated_title), stringResource(R.string.export_annotated_subtitle), false) {
            onDismiss(); onExportToDownloads()
        }
        OptionsGroupDivider()
        SheetActionRow(Icons.Rounded.Cast, stringResource(R.string.beam_send_to_pc_title), stringResource(R.string.beam_send_to_pc_subtitle), false) {
            onDismiss(); onSendToPc()
        }
        OptionsGroupDivider()
        SheetActionRow(Icons.Rounded.Print, stringResource(R.string.print_document), stringResource(R.string.print_doc_subtitle), false) {
            onDismiss(); onPrintDocument()
        }
        OptionsGroupDivider()
        SheetActionRow(Icons.Rounded.Share, stringResource(R.string.share_document), stringResource(R.string.share_doc_subtitle), false) {
            onDismiss(); onShareDocument()
        }
        if (onOpenInLibrary != null) {
            OptionsGroupDivider()
            SheetActionRow(Icons.AutoMirrored.Rounded.LibraryBooks, stringResource(R.string.open_in_library), stringResource(R.string.library), false) {
                onDismiss(); onOpenInLibrary()
            }
        }
    }
}
