package com.otium.shared.core

/**
 * Pure KMP sync tombstone and Last-Write-Wins (LWW) merge engine.
 * Ensures deleted highlights, notes, bookmarks, or documents never resurrect
 * when syncing with an older device snapshot.
 */
data class SyncTombstone(
    val entityType: String,
    val entityId: String,
    val deletedAtEpochMs: Long
)

data class VersionedSyncItem<T>(
    val entityId: String,
    val updatedAtEpochMs: Long,
    val value: T
)

data class SyncMergeResult<T>(
    val activeItems: List<VersionedSyncItem<T>>,
    val tombstones: List<SyncTombstone>
)

object SharedSyncTombstoneEngine {

    /**
     * Merges local and remote versioned items while honoring deletion tombstones
     * using Last-Write-Wins timestamps (ties prefer deletion for safety).
     */
    fun <T> merge(
        entityType: String,
        localItems: List<VersionedSyncItem<T>>,
        remoteItems: List<VersionedSyncItem<T>>,
        localTombstones: List<SyncTombstone>,
        remoteTombstones: List<SyncTombstone>
    ): SyncMergeResult<T> {
        val mergedTombstones = LinkedHashMap<String, SyncTombstone>()
        (localTombstones + remoteTombstones)
            .filter { it.entityType == entityType }
            .forEach { ts ->
                val prev = mergedTombstones[ts.entityId]
                if (prev == null || ts.deletedAtEpochMs > prev.deletedAtEpochMs) {
                    mergedTombstones[ts.entityId] = ts
                }
            }

        val candidates = LinkedHashMap<String, VersionedSyncItem<T>>()
        (localItems + remoteItems).forEach { item ->
            val prev = candidates[item.entityId]
            if (prev == null || item.updatedAtEpochMs > prev.updatedAtEpochMs) {
                candidates[item.entityId] = item
            }
        }

        val active = candidates.values.filter { item ->
            val tomb = mergedTombstones[item.entityId]
            if (tomb == null) {
                true
            } else {
                // Keep item only if strictly newer than deletion timestamp.
                val keep = item.updatedAtEpochMs > tomb.deletedAtEpochMs
                if (keep) mergedTombstones.remove(item.entityId)
                keep
            }
        }

        return SyncMergeResult(
            activeItems = active,
            tombstones = mergedTombstones.values.toList()
        )
    }
}
