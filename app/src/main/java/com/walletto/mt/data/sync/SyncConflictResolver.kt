package com.walletto.mt.data.sync

import com.walletto.mt.core.database.SyncStatus

data class SyncMetadataSnapshot(
    val syncId: String,
    val version: Int,
    val updatedAtMillis: Long,
    val syncStatus: String,
    val isDeleted: Boolean
)

enum class MergeDecision {
    KEEP_LOCAL,
    APPLY_REMOTE
}

/**
 * Pure, deterministic conflict resolution and deduplication rules for Offline-First Sync.
 * Guarantees:
 * - Zero duplicate records (matched strictly by syncId).
 * - Never silently loses unsynced local modifications when remote is older or equal.
 * - Higher version wins; if versions match, newer updatedAtMillis wins.
 */
object SyncConflictResolver {

    fun resolve(
        local: SyncMetadataSnapshot?,
        remoteVersion: Int,
        remoteUpdatedAtMillis: Long
    ): MergeDecision {
        if (local == null) return MergeDecision.APPLY_REMOTE

        if (remoteVersion > local.version) {
            return MergeDecision.APPLY_REMOTE
        }
        if (local.version > remoteVersion) {
            return MergeDecision.KEEP_LOCAL
        }
        // Equal versions: protect unsynced local edits unless remote timestamp is strictly newer
        if (local.syncStatus == SyncStatus.PENDING_UPLOAD || local.syncStatus == SyncStatus.SYNC_ERROR) {
            return if (remoteUpdatedAtMillis > local.updatedAtMillis) {
                MergeDecision.APPLY_REMOTE
            } else {
                MergeDecision.KEEP_LOCAL
            }
        }
        return if (remoteUpdatedAtMillis > local.updatedAtMillis) {
            MergeDecision.APPLY_REMOTE
        } else {
            MergeDecision.KEEP_LOCAL
        }
    }

    fun <T> deduplicateBySyncId(
        items: List<T>,
        syncIdOf: (T) -> String,
        versionOf: (T) -> Int,
        updatedAtOf: (T) -> Long
    ): List<T> {
        val byId = LinkedHashMap<String, T>()
        for (item in items) {
            val key = syncIdOf(item)
            val existing = byId[key]
            if (existing == null) {
                byId[key] = item
            } else {
                val keepNew = versionOf(item) > versionOf(existing) ||
                    (versionOf(item) == versionOf(existing) && updatedAtOf(item) > updatedAtOf(existing))
                if (keepNew) byId[key] = item
            }
        }
        return byId.values.toList()
    }
}
