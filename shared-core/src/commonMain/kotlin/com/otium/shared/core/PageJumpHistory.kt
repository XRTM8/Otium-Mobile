package com.otium.shared.core

/**
 * Bounded Back/Forward navigation stack for PDF readers (Sioyek-style jump history).
 * Records significant jumps (TOC links, search hits, dialog jumps) so readers can
 * return to their previous reading position cleanly without losing context.
 */
class PageJumpHistory(private val maxEntries: Int = 50) {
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
            while (backStack.size > maxEntries) {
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
        }
        return target
    }

    fun goForward(currentPage: Int): Int? {
        if (forwardStack.isEmpty()) return null
        val target = forwardStack.removeLast()
        if (currentPage > 0 && backStack.lastOrNull() != currentPage) {
            backStack.addLast(currentPage)
        }
        return target
    }

    fun clear() {
        backStack.clear()
        forwardStack.clear()
    }
}
