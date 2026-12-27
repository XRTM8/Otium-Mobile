package com.otium.desktop.model

import com.otium.shared.theme.OtiumLanguageMode
import com.otium.shared.theme.OtiumThemeMode
import kotlinx.serialization.Serializable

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

enum class LibrarySortMode {
    RECENT,
    TITLE,
    PROGRESS
}

enum class LibraryViewMode {
    GRID,
    LIST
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

enum class ZoomFitMode {
    FIT_WIDTH,
    FIT_PAGE,
    CUSTOM
}

@Serializable
data class DesktopPageNote(
    val id: String,
    val page: Int,
    val text: String
)

@Serializable
data class DesktopHighlight(
    val id: String,
    val page: Int,
    val xFraction: Float,
    val yFraction: Float,
    val wFraction: Float,
    val hFraction: Float,
    val colorHex: String = "#FFD54F",
    val textSnippet: String = ""
)

@Serializable
data class DesktopDocument(
    val id: String,
    val filePath: String,
    val title: String,
    val totalPages: Int,
    val lastPage: Int = 1,
    val lastOpenedEpochMs: Long = System.currentTimeMillis(),
    val bookmarks: List<Int> = emptyList(),
    val notes: List<DesktopPageNote> = emptyList(),
    val highlights: List<DesktopHighlight> = emptyList(),
    val folder: String = "",
    val isFavorite: Boolean = false,
    val isRtlReading: Boolean = false
) {
    val progressFraction: Float
        get() = if (totalPages > 0) (lastPage.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f) else 0f

    val isCompleted: Boolean
        get() = totalPages > 0 && lastPage >= totalPages
}

@Serializable
data class DesktopPreferences(
    val themeMode: OtiumThemeMode = OtiumThemeMode.AMOLED,
    val languageMode: OtiumLanguageMode = OtiumLanguageMode.ARABIC,
    val pageColorMode: PageColorMode = PageColorMode.NORMAL,
    val zoomScale: Float = 1.0f,
    val zoomFitMode: ZoomFitMode = ZoomFitMode.FIT_WIDTH,
    val viewLayout: DesktopViewLayout = DesktopViewLayout.CONTINUOUS,
    val libraryViewMode: LibraryViewMode = LibraryViewMode.GRID,
    val librarySortMode: LibrarySortMode = LibrarySortMode.RECENT,
    val inspectorWidthDp: Float = 276f,
    val windowWidthDp: Float = 1360f,
    val windowHeightDp: Float = 860f,
    val windowMaximized: Boolean = false,
    val railCollapsed: Boolean = false,
    val autoCropMargins: Boolean = false,
    val openDocIds: List<String> = emptyList(),
    val activeDocId: String? = null
)
