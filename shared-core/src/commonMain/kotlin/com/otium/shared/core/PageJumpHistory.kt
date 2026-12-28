package com.otium.shared.core

/**
 * Bounded Back/Forward navigation stack for PDF readers (Sioyek-style jump history).
 * Records significant jumps (TOC links, search hits, dialog jumps) so readers can
 * return to their previous reading position cleanly without losing context.
 */
class PageJumpHistory(private val maxEntries: Int = 50) {
    private val limit = maxEntries.coerceAtLeast(0)
    private val backStack = ArrayDeque<Int>()
    private val forwardStack = ArrayDeque<Int>()

    val canGoBack: Boolean get() = backStack.isNotEmpty()
    val canGoForward: Boolean get() = forwardStack.isNotEmpty()

    fun peekBack(): Int? = backStack.lastOrNull()
    fun peekForward(): Int? = forwardStack.lastOrNull()

    fun recordJump(fromPage: Int, toPage: Int) {
        if (fromPage <= 0 || toPage <= 0 || fromPage == toPage) return
        if (backStack.lastOrNull() != fromPage) {
            backStack.addLast(fromPage)
            while (backStack.size > limit) {
                backStack.removeFirst()
            }
        }
        forwardStack.clear()
    }

    fun goBack(currentPage: Int): Int? {
        if (backStack.isEmpty()) return null
        val target = backStack.removeLast()
        if (currentPage > 0 && forwardStack.lastOrNull() != currentPage) {
            forwardStack.addLast(currentPage)
            while (forwardStack.size > limit) {
                forwardStack.removeFirst()
            }
        }
        return target
    }

    fun goForward(currentPage: Int): Int? {
        if (forwardStack.isEmpty()) return null
        val target = forwardStack.removeLast()
        if (currentPage > 0 && backStack.lastOrNull() != currentPage) {
            backStack.addLast(currentPage)
            while (backStack.size > limit) {
                backStack.removeFirst()
            }
        }
        return target
    }

    fun clear() {
        backStack.clear()
        forwardStack.clear()
    }
}
