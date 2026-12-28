package com.otium.desktop.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

internal object DesktopKeyboardShortcuts {
    fun handleWindowKey(
        event: KeyEvent,
        isReaderActive: Boolean,
        isFullscreen: Boolean,
        onPrint: () -> Unit,
        onToggleCommandPalette: () -> Unit,
        onOpenPdf: () -> Unit,
        onToggleFullscreen: () -> Unit,
        onExitFullscreen: () -> Unit,
        onOpenJumpDialog: () -> Unit,
        onToggleSearch: () -> Unit,
        onCloseTab: () -> Unit,
        onZoomIn: () -> Unit,
        onZoomOut: () -> Unit,
        onResetZoom: () -> Unit = {}
    ): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        return when {
            event.isCtrlPressed && event.key == Key.P -> { onPrint(); true }
            event.isCtrlPressed && event.key == Key.K -> { onToggleCommandPalette(); true }
            event.isCtrlPressed && event.key == Key.O -> { onOpenPdf(); true }
            event.key == Key.F11 -> { onToggleFullscreen(); true }
            event.key == Key.Escape && isFullscreen -> { onExitFullscreen(); true }
            isReaderActive && event.isCtrlPressed && event.key == Key.G -> { onOpenJumpDialog(); true }
            isReaderActive && event.isCtrlPressed && event.key == Key.F -> { onToggleSearch(); true }
            isReaderActive && event.isCtrlPressed && event.key == Key.W -> { onCloseTab(); true }
            isReaderActive && event.isCtrlPressed && (event.key == Key.Equals || event.key == Key.NumPadAdd) -> { onZoomIn(); true }
            isReaderActive && event.isCtrlPressed && (event.key == Key.Minus || event.key == Key.NumPadSubtract) -> { onZoomOut(); true }
            isReaderActive && event.isCtrlPressed && (event.key == Key.Zero || event.key == Key.NumPad0) -> { onResetZoom(); true }
            else -> false
        }
    }
}
