package com.otium.shared.core

/**
 * KOReader-inspired offline reading session & pace estimator.
 * Tracks pages turned and active reading duration without any telemetry or network calls.
 */
data class ReadingStatsSnapshot(
    val totalReadingSeconds: Long = 0L,
    val pagesRead: Int = 0,
    val pagesRemaining: Int = 0
) {
    val pagesPerHour: Float
        get() = if (totalReadingSeconds < 30L || pagesRead <= 0) 0f
        else (pagesRead.toFloat() * 3600f) / totalReadingSeconds.toFloat()

    val estimatedMinutesLeft: Int?
        get() {
            val pace = pagesPerHour
            if (pace <= 0.1f || pagesRemaining <= 0) return null
            return ((pagesRemaining.toFloat() / pace) * 60f).toInt().coerceAtLeast(1)
        }
}

class ReadingSessionTracker(
    private val totalPages: Int,
    initialPage: Int = 1,
    private val maxIdleGapMs: Long = 180_000L
) {
    private var lastPage: Int = initialPage.coerceIn(1, totalPages.coerceAtLeast(1))
    private var lastEventMs: Long? = null
    private var activeMs: Long = 0L
    private val visitedPages = mutableSetOf<Int>().apply { add(lastPage) }

    fun onPageVisited(page: Int, nowEpochMs: Long) {
        val clamped = page.coerceIn(1, totalPages.coerceAtLeast(1))
        val prevMs = lastEventMs
        if (prevMs != null && nowEpochMs > prevMs) {
            val deltaMs = nowEpochMs - prevMs
            if (deltaMs <= maxIdleGapMs) {
                activeMs += deltaMs
            }
        }
        lastEventMs = nowEpochMs
        lastPage = clamped
        visitedPages.add(clamped)
    }

    fun snapshot(currentPage: Int = lastPage): ReadingStatsSnapshot {
        val clampedCurrent = if (totalPages > 0) currentPage.coerceIn(1, totalPages) else currentPage.coerceAtLeast(1)
        val remaining = (totalPages - clampedCurrent).coerceAtLeast(0)
        return ReadingStatsSnapshot(
            totalReadingSeconds = activeMs / 1000L,
            pagesRead = (visitedPages.size - 1).coerceAtLeast(0),
            pagesRemaining = remaining
        )
    }
}
