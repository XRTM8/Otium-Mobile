package com.otium.desktop.model

import com.otium.shared.theme.OtiumLanguageMode
import com.otium.shared.theme.OtiumThemeMode

enum class DesktopNavTab {
    LIBRARY,
    READER,
    SETTINGS
}

enum class LibraryFilter {
    ALL,
    IN_PROGRESS,
    COMPLETED
}

enum class PageColorMode {
    NORMAL,
    CREAM,
    DARK
}

enum class DesktopViewLayout {
    CONTINUOUS,
    SINGLE,
    SPREAD
}

data class DesktopPageNote(
    val id: String,
    val page: Int,
    val text: String
)

data class DesktopHighlight(
    val id: String,
    val page: Int,
    val xFraction: Float,
    val yFraction: Float,
    val wFraction: Float,
    val hFraction: Float,
    val colorHex: String = "#FFD54F"
)

data class DesktopDocument(
    val id: String,
    val filePath: String,
    val title: String,
    val totalPages: Int,
    val lastPage: Int = 1,
    val lastOpenedEpochMs: Long = System.currentTimeMillis(),
    val bookmarks: List<Int> = emptyList(),
    val notes: List<DesktopPageNote> = emptyList(),
    val highlights: List<DesktopHighlight> = emptyList()
) {
    val progressFraction: Float
        get() = if (totalPages > 0) (lastPage.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f) else 0f

    val isCompleted: Boolean
        get() = totalPages > 0 && lastPage >= totalPages
}

data class DesktopPreferences(
    val themeMode: OtiumThemeMode = OtiumThemeMode.AMOLED,
    val languageMode: OtiumLanguageMode = OtiumLanguageMode.ARABIC,
    val pageColorMode: PageColorMode = PageColorMode.NORMAL,
    val zoomScale: Float = 1.0f,
    val viewLayout: DesktopViewLayout = DesktopViewLayout.CONTINUOUS
)
