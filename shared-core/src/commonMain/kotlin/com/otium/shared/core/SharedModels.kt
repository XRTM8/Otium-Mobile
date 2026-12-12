package com.otium.shared.core

enum class OtiumHighlightColor(val hex: String, val fillArgb: Long, val badgeArgb: Long) {
    YELLOW("#FFD54F", 0x55FFD54F, 0xFFFFB300),
    GREEN("#81C784", 0x5581C784, 0xFF4CAF50),
    PINK("#F48FB1", 0x55F48FB1, 0xFFE91E63),
    BLUE("#64B5F6", 0x5564B5F6, 0xFF2196F3),
    VIOLET("#A855F7", 0x55A855F7, 0xFFA855F7),
    BURGUNDY("#881337", 0x55881337, 0xFF881337);

    companion object {
        fun fromHex(hex: String?): OtiumHighlightColor =
            entries.firstOrNull { it.hex.equals(hex, ignoreCase = true) } ?: YELLOW
    }
}

data class SharedDocumentProgress(
    val title: String,
    val lastPage: Int,
    val totalPages: Int,
    val bookmarks: List<Int>,
    val updatedAtEpochMs: Long
)

object SharedLibrarySyncEngine {
    fun mergeProgress(local: SharedDocumentProgress, remote: SharedDocumentProgress): SharedDocumentProgress {
        val mergedBookmarks = (local.bookmarks + remote.bookmarks).distinct().sorted()
        val maxPages = maxOf(local.totalPages, remote.totalPages, 1)
        val chosenPage = if (remote.updatedAtEpochMs >= local.updatedAtEpochMs) {
            remote.lastPage.coerceIn(1, maxPages)
        } else {
            local.lastPage.coerceIn(1, maxPages)
        }
        return local.copy(
            lastPage = chosenPage,
            totalPages = maxPages,
            bookmarks = mergedBookmarks,
            updatedAtEpochMs = maxOf(local.updatedAtEpochMs, remote.updatedAtEpochMs)
        )
    }
}
