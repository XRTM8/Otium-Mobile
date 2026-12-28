package com.otium.shared.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedAnnotationSyncEngineTest {

    @Test
    fun concurrentEditAndDeleteOfDifferentIdsPreserveBothOutcomes() {
        val android = SharedAnnotationSnapshot(
            highlights = listOf(
                SharedSyncedHighlight("hl-a", 1, "Quote A", "#FFD54F", note = "Edited on Android", updatedAtEpochMs = 200L),
                SharedSyncedHighlight("hl-b", 2, "Quote B", "#81C784", updatedAtEpochMs = 100L)
            ),
            notes = listOf(
                SharedSyncedNote("n-a", 3, "Android note edit", updatedAtEpochMs = 250L),
                SharedSyncedNote("n-b", 4, "Original B", updatedAtEpochMs = 100L)
            )
        )
        val desktop = SharedAnnotationSnapshot(
            highlights = listOf(
                SharedSyncedHighlight("hl-a", 1, "Quote A", "#FFD54F", note = "Old", updatedAtEpochMs = 100L),
                SharedSyncedHighlight("hl-b", 2, "Quote B", "#81C784", updatedAtEpochMs = 100L, deletedAtEpochMs = 300L)
            ),
            notes = listOf(
                SharedSyncedNote("n-a", 3, "Old A", updatedAtEpochMs = 100L),
                SharedSyncedNote("n-b", 4, "Original B", updatedAtEpochMs = 100L, deletedAtEpochMs = 220L)
            )
        )

        val merged = SharedAnnotationSyncEngine.merge(android, desktop)
        assertEquals(listOf("hl-a"), merged.activeHighlights.map { it.id })
        assertEquals("Edited on Android", merged.activeHighlights.first().note)
        assertEquals(listOf("hl-b"), merged.highlightTombstones.map { it.entityId })

        assertEquals(listOf("n-a"), merged.activeNotes.map { it.id })
        assertEquals("Android note edit", merged.activeNotes.first().text)
        assertEquals(listOf("n-b"), merged.noteTombstones.map { it.entityId })
    }

    @Test
    fun sameIdConflictIsCommutativeAssociativeAndIdempotent() {
        val v1 = SharedSyncedNote("n-1", 1, "Initial", updatedAtEpochMs = 100L)
        val vDeleted = SharedSyncedNote("n-1", 1, "Initial", updatedAtEpochMs = 100L, deletedAtEpochMs = 200L)
        val vRecreated = SharedSyncedNote("n-1", 1, "Recreated", updatedAtEpochMs = 300L)
        val tieA = SharedSyncedHighlight("hl-tie", 2, "Alpha", "#FFD54F", updatedAtEpochMs = 500L)
        val tieB = SharedSyncedHighlight("hl-tie", 2, "Beta", "#FFD54F", updatedAtEpochMs = 500L)

        val sA = SharedAnnotationSnapshot(highlights = listOf(tieA), notes = listOf(v1))
        val sB = SharedAnnotationSnapshot(highlights = listOf(tieB), notes = listOf(vDeleted))
        val sC = SharedAnnotationSnapshot(notes = listOf(vRecreated))

        // Commutativity
        assertEquals(
            SharedAnnotationSyncEngine.merge(sA, sB),
            SharedAnnotationSyncEngine.merge(sB, sA)
        )

        // Idempotence
        val ab = SharedAnnotationSyncEngine.merge(sA, sB)
        assertEquals(ab, SharedAnnotationSyncEngine.merge(ab, sB))
        assertEquals(ab, SharedAnnotationSyncEngine.merge(ab, ab))

        // Associativity with recreation after tombstone
        val abcLeft = SharedAnnotationSyncEngine.merge(SharedAnnotationSyncEngine.merge(sA, sB), sC)
        val abcRight = SharedAnnotationSyncEngine.merge(sA, SharedAnnotationSyncEngine.merge(sB, sC))
        assertEquals(abcLeft, abcRight)
        assertFalse(abcLeft.notes.first().isDeleted)
        assertEquals("Recreated", abcLeft.notes.first().text)
    }

    @Test
    fun equalEditAndDeleteTimestampsPreferDeletionForSafety() {
        val edited = SharedSyncedHighlight("hl-1", 5, "Quote", "#64B5F6", note = "Edit", updatedAtEpochMs = 400L)
        val deleted = SharedSyncedHighlight("hl-1", 5, "Quote", "#64B5F6", updatedAtEpochMs = 200L, deletedAtEpochMs = 400L)

        val merged = SharedAnnotationSyncEngine.mergeHighlights(listOf(edited), listOf(deleted))
        assertEquals(1, merged.size)
        assertTrue(merged.first().isDeleted)
        assertEquals(400L, merged.first().deletedAtEpochMs)
    }
}
