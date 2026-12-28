package com.otium.shared.core

/**
 * Sync-ready highlight record supporting conflict-free per-item Last-Write-Wins (LWW)
 * merging with tombstone awareness.
 */
data class SharedSyncedHighlight(
    val id: String,
    val page: Int,
    val text: String,
    val colorHex: String,
    val note: String = "",
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null,
    val bounds: List<SharedRect> = emptyList()
) {
    val isDeleted: Boolean
        get() = deletedAtEpochMs != null && deletedAtEpochMs >= updatedAtEpochMs
}

/**
 * Sync-ready standalone page note record supporting conflict-free per-item LWW merging.
 */
data class SharedSyncedNote(
    val id: String,
    val page: Int,
    val text: String,
    val updatedAtEpochMs: Long,
    val deletedAtEpochMs: Long? = null
) {
    val isDeleted: Boolean
        get() = deletedAtEpochMs != null && deletedAtEpochMs >= updatedAtEpochMs
}

/**
 * Complete document annotation snapshot (including tombstones) exchanged during sync.
 */
data class SharedAnnotationSnapshot(
    val highlights: List<SharedSyncedHighlight> = emptyList(),
    val notes: List<SharedSyncedNote> = emptyList()
) {
    val activeHighlights: List<SharedSyncedHighlight>
        get() = highlights.filterNot { it.isDeleted }

    val activeNotes: List<SharedSyncedNote>
        get() = notes.filterNot { it.isDeleted }

    val highlightTombstones: List<SyncTombstone>
        get() = highlights.mapNotNull { hl ->
            val deletedAt = hl.deletedAtEpochMs
            if (deletedAt != null && hl.isDeleted) {
                SyncTombstone(SharedAnnotationSyncEngine.ENTITY_HIGHLIGHT, hl.id, deletedAt)
            } else {
                null
            }
        }

    val noteTombstones: List<SyncTombstone>
        get() = notes.mapNotNull { note ->
            val deletedAt = note.deletedAtEpochMs
            if (deletedAt != null && note.isDeleted) {
                SyncTombstone(SharedAnnotationSyncEngine.ENTITY_NOTE, note.id, deletedAt)
            } else {
                null
            }
        }
}

/**
 * Pure KMP conflict-free per-item Last-Write-Wins (LWW) annotation sync engine.
 * Guarantees commutativity, associativity, and idempotence across concurrent edits
 * and deletions between Android and Desktop snapshots.
 */
object SharedAnnotationSyncEngine {
    const val ENTITY_HIGHLIGHT = "highlight"
    const val ENTITY_NOTE = "note"

    fun merge(
        local: SharedAnnotationSnapshot,
        remote: SharedAnnotationSnapshot
    ): SharedAnnotationSnapshot = SharedAnnotationSnapshot(
        highlights = mergeHighlights(local.highlights, remote.highlights),
        notes = mergeNotes(local.notes, remote.notes)
    )

    fun mergeHighlights(
        local: List<SharedSyncedHighlight>,
        remote: List<SharedSyncedHighlight>
    ): List<SharedSyncedHighlight> {
        val merged = LinkedHashMap<String, SharedSyncedHighlight>()
        for (item in local + remote) {
            val prev = merged[item.id]
            merged[item.id] = if (prev == null) item else resolveHighlight(prev, item)
        }
        return merged.values.sortedWith(compareBy({ it.page }, { it.id }))
    }

    fun mergeNotes(
        local: List<SharedSyncedNote>,
        remote: List<SharedSyncedNote>
    ): List<SharedSyncedNote> {
        val merged = LinkedHashMap<String, SharedSyncedNote>()
        for (item in local + remote) {
            val prev = merged[item.id]
            merged[item.id] = if (prev == null) item else resolveNote(prev, item)
        }
        return merged.values.sortedWith(compareBy({ it.page }, { it.id }))
    }

    private fun maxNullable(a: Long?, b: Long?): Long? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }

    private fun resolveHighlight(
        a: SharedSyncedHighlight,
        b: SharedSyncedHighlight
    ): SharedSyncedHighlight {
        val winner = when {
            a.updatedAtEpochMs > b.updatedAtEpochMs -> a
            b.updatedAtEpochMs > a.updatedAtEpochMs -> b
            else -> if (highlightTieKey(a) >= highlightTieKey(b)) a else b
        }
        val latestDeletedAt = maxNullable(a.deletedAtEpochMs, b.deletedAtEpochMs)
        val effectiveDeletedAt = if (latestDeletedAt != null && latestDeletedAt >= winner.updatedAtEpochMs) {
            latestDeletedAt
        } else {
            null
        }
        return winner.copy(deletedAtEpochMs = effectiveDeletedAt)
    }

    private fun resolveNote(
        a: SharedSyncedNote,
        b: SharedSyncedNote
    ): SharedSyncedNote {
        val winner = when {
            a.updatedAtEpochMs > b.updatedAtEpochMs -> a
            b.updatedAtEpochMs > a.updatedAtEpochMs -> b
            else -> if (noteTieKey(a) >= noteTieKey(b)) a else b
        }
        val latestDeletedAt = maxNullable(a.deletedAtEpochMs, b.deletedAtEpochMs)
        val effectiveDeletedAt = if (latestDeletedAt != null && latestDeletedAt >= winner.updatedAtEpochMs) {
            latestDeletedAt
        } else {
            null
        }
        return winner.copy(deletedAtEpochMs = effectiveDeletedAt)
    }

    private fun highlightTieKey(hl: SharedSyncedHighlight): String =
        "${hl.page}\u0000${hl.colorHex}\u0000${hl.note}\u0000${hl.text}"

    private fun noteTieKey(note: SharedSyncedNote): String =
        "${note.page}\u0000${note.text}"
}
