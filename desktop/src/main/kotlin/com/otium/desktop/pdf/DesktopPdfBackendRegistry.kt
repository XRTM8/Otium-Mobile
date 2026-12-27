package com.otium.desktop.pdf

/**
 * Selects the fastest available [DesktopPdfBackend] at runtime.
 * Uses native **PDFium** (bundled in win32-x86-64/pdfium.dll) when available,
 * and falls back transparently to **PDFBox** on other platforms or load errors.
 */
object DesktopPdfBackendRegistry {
    val isPdfiumAvailable: Boolean
        get() = PdfiumDesktopBackend.isAvailable

    val activeBackend: DesktopPdfBackend by lazy {
        if (PdfiumDesktopBackend.isAvailable) PdfiumDesktopBackend else DesktopPdfRenderer
    }

    val activeEngineLabel: String
        get() = activeBackend.name
}
