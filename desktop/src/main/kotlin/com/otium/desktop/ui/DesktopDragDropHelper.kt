package com.otium.desktop.ui

import java.awt.Window
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.io.File

/**
 * Installs an AWT PDF drag-and-drop listener on the desktop window.
 */
object DesktopDragDropHelper {
    fun install(
        window: Window,
        onDraggingChanged: (Boolean) -> Unit,
        onPdfFilesDropped: (List<File>) -> Unit
    ) {
        window.dropTarget = object : DropTarget() {
            override fun dragEnter(dtde: DropTargetDragEvent) {
                if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    dtde.acceptDrag(DnDConstants.ACTION_COPY)
                    onDraggingChanged(true)
                } else {
                    dtde.rejectDrag()
                }
            }

            override fun dragExit(dte: DropTargetEvent) {
                onDraggingChanged(false)
            }

            @Synchronized
            override fun drop(evt: DropTargetDropEvent) {
                onDraggingChanged(false)
                var success = false
                try {
                    evt.acceptDrop(DnDConstants.ACTION_COPY)
                    @Suppress("UNCHECKED_CAST")
                    val dropped = evt.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
                    val pdfs = dropped?.filter { it.name.endsWith(".pdf", ignoreCase = true) }.orEmpty()
                    if (pdfs.isNotEmpty()) {
                        onPdfFilesDropped(pdfs)
                        success = true
                    }
                } catch (_: Exception) {
                    success = false
                } finally {
                    runCatching { evt.dropComplete(success) }
                }
            }
        }
    }

    fun uninstall(window: Window) {
        window.dropTarget = null
    }
}
