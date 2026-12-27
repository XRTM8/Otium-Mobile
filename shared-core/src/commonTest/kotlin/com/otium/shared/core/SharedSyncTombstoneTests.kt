package com.otium.shared.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedSyncTombstoneTests {

    @Test
    fun deletedItemDoesNotResurrectFromOlderRemoteSnapshot() {
        val localItems = listOf(
            VersionedSyncItem("hl-keep", updatedAtEpochMs = 200L, value = "Keep me")
        )
        val remoteItems = listOf(
            VersionedSyncItem("hl-deleted", updatedAtEpochMs = 100L, value = "Old highlight"),
            VersionedSyncItem("hl-keep", updatedAtEpochMs = 150L, value = "Stale version")
        )
        val localTombstones = listOf(
            SyncTombstone(entityType = "highlight", entityId = "hl-deleted", deletedAtEpochMs = 300L)
        )

        val result = SharedSyncTombstoneEngine.merge(
            entityType = "highlight",
            localItems = localItems,
            remoteItems = remoteItems,
            localTombstones = localTombstones,
            remoteTombstones = emptyList()
        )

        assertEquals(1, result.activeItems.size)
        assertEquals("hl-keep", result.activeItems.first().entityId)
        assertEquals("Keep me", result.activeItems.first().value)
        assertTrue(result.tombstones.any { it.entityId == "hl-deleted" })
    }

    @Test
    fun newerItemRecreatesAfterOlderTombstone() {
        val result = SharedSyncTombstoneEngine.merge(
            entityType = "note",
            localItems = emptyList(),
            remoteItems = listOf(VersionedSyncItem("note-1", updatedAtEpochMs = 500L, value = "Recreated")),
            localTombstones = listOf(SyncTombstone("note", "note-1", deletedAtEpochMs = 300L)),
            remoteTombstones = emptyList()
        )

        assertEquals(1, result.activeItems.size)
        assertEquals("Recreated", result.activeItems.first().value)
        assertTrue(result.tombstones.isEmpty())
    }
}
