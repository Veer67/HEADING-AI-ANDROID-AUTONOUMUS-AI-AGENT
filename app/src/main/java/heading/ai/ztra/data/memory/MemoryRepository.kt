package heading.ai.ztra.data.memory

import kotlinx.coroutines.flow.Flow

data class MemorySyncSummary(
    val totalCount: Int,
    val pendingSyncCount: Int,
    val localOnlyCount: Int,
    val syncedCount: Int,
    val conflictKeptLocalCount: Int
)

class MemoryRepository(private val memoryDao: MemoryDao) {

    fun getAllMemoriesFlow(): Flow<List<MemoryEntity>> = memoryDao.getAllMemoriesFlow()

    suspend fun getAllMemories(): List<MemoryEntity> = memoryDao.getAllMemories()

    suspend fun getMemoriesByProject(projectScope: String): List<MemoryEntity> =
        memoryDao.getMemoriesByProject(projectScope.ifBlank { MemoryEntity.PROJECT_DEFAULT })

    fun getMemoriesByCategoryFlow(category: String): Flow<List<MemoryEntity>> {
        return if (category == "All") {
            memoryDao.getAllMemoriesFlow()
        } else {
            memoryDao.getMemoriesByCategoryFlow(category)
        }
    }

    fun searchMemoriesFlow(query: String): Flow<List<MemoryEntity>> = memoryDao.searchMemoriesFlow(query)

    suspend fun searchMemories(query: String): List<MemoryEntity> = memoryDao.searchMemories(query)

    suspend fun saveMemory(
        rawText: String,
        category: String = MemoryEntity.CATEGORY_NOTES,
        key: String = "",
        value: String = "",
        projectScope: String = MemoryEntity.PROJECT_DEFAULT,
        syncStatus: String = MemoryEntity.SYNC_STATUS_PENDING_SYNC,
        ttlDays: Int = 0
    ): Long {
        val calculatedKey = key.ifBlank {
            rawText.take(30).trim()
        }
        val calculatedValue = value.ifBlank { rawText }
        val hash = MemoryEntity.computeHash(category, calculatedKey, rawText)
        val existing = memoryDao.findByContentHash(hash)
        val now = System.currentTimeMillis()
        val expiresAt = if (ttlDays > 0) now + ttlDays.toLong() * 86_400_000L else null
        if (existing != null) {
            val bumped = existing.copy(
                value = calculatedValue,
                updatedAt = now,
                version = existing.version + 1,
                syncStatus = syncStatus,
                projectScope = projectScope.ifBlank { existing.projectScope },
                expiresAtMs = expiresAt ?: existing.expiresAtMs
            )
            memoryDao.updateMemory(bumped)
            return existing.id
        }

        val entity = MemoryEntity(
            category = category,
            key = calculatedKey,
            value = calculatedValue,
            rawText = rawText,
            timestamp = now,
            version = 1,
            syncStatus = syncStatus,
            updatedAt = now,
            contentHash = hash,
            projectScope = projectScope.ifBlank { MemoryEntity.PROJECT_DEFAULT },
            expiresAtMs = expiresAt
        )
        return memoryDao.insertMemory(entity)
    }

    suspend fun updateMemory(memory: MemoryEntity) {
        val now = System.currentTimeMillis()
        val updated = memory.copy(
            version = memory.version + 1,
            updatedAt = now,
            contentHash = MemoryEntity.computeHash(memory.category, memory.key, memory.rawText),
            syncStatus = if (memory.syncStatus == MemoryEntity.SYNC_STATUS_LOCAL_ONLY) {
                MemoryEntity.SYNC_STATUS_LOCAL_ONLY
            } else {
                MemoryEntity.SYNC_STATUS_PENDING_SYNC
            }
        )
        memoryDao.updateMemory(updated)
    }

    /**
     * Conflict-safe reconciliation for remote/cloud memory records:
     * never overwrites newer unsynced local user edits with stale cloud versions.
     * Returns true if cloud record was applied, false if local newer edit was preserved.
     */
    suspend fun mergeRemoteRecord(
        localId: Long?,
        category: String,
        key: String,
        value: String,
        rawText: String,
        remoteVersion: Int,
        remoteUpdatedAt: Long,
        projectScope: String = MemoryEntity.PROJECT_DEFAULT
    ): Boolean {
        val hash = MemoryEntity.computeHash(category, key, rawText)
        val local = localId?.let { memoryDao.findById(it) } ?: memoryDao.findByContentHash(hash)
        if (local == null) {
            memoryDao.insertMemory(
                MemoryEntity(
                    category = category,
                    key = key,
                    value = value,
                    rawText = rawText,
                    timestamp = remoteUpdatedAt,
                    version = remoteVersion,
                    syncStatus = MemoryEntity.SYNC_STATUS_SYNCED,
                    updatedAt = remoteUpdatedAt,
                    contentHash = hash,
                    projectScope = projectScope
                )
            )
            return true
        }

        val hasLocalUnsyncedChange = local.syncStatus == MemoryEntity.SYNC_STATUS_PENDING_SYNC ||
            local.syncStatus == MemoryEntity.SYNC_STATUS_LOCAL_ONLY ||
            local.syncStatus == MemoryEntity.SYNC_STATUS_CONFLICT_LOCAL_KEPT
        val localIsNewer = local.updatedAt > remoteUpdatedAt || local.version > remoteVersion

        return if (hasLocalUnsyncedChange && localIsNewer) {
            memoryDao.updateMemory(
                local.copy(syncStatus = MemoryEntity.SYNC_STATUS_CONFLICT_LOCAL_KEPT)
            )
            false
        } else {
            memoryDao.updateMemory(
                local.copy(
                    category = category,
                    key = key,
                    value = value,
                    rawText = rawText,
                    version = maxOf(local.version, remoteVersion),
                    updatedAt = maxOf(local.updatedAt, remoteUpdatedAt),
                    contentHash = hash,
                    syncStatus = MemoryEntity.SYNC_STATUS_SYNCED,
                    projectScope = projectScope
                )
            )
            true
        }
    }

    suspend fun getSyncSummary(): MemorySyncSummary {
        val all = memoryDao.getAllMemories()
        return MemorySyncSummary(
            totalCount = all.size,
            pendingSyncCount = all.count { it.syncStatus == MemoryEntity.SYNC_STATUS_PENDING_SYNC },
            localOnlyCount = all.count { it.syncStatus == MemoryEntity.SYNC_STATUS_LOCAL_ONLY },
            syncedCount = all.count { it.syncStatus == MemoryEntity.SYNC_STATUS_SYNCED },
            conflictKeptLocalCount = all.count { it.syncStatus == MemoryEntity.SYNC_STATUS_CONFLICT_LOCAL_KEPT }
        )
    }

    suspend fun flushPendingLocalQueueToSynced(): Int {
        val pending = memoryDao.getMemoriesBySyncStatus(MemoryEntity.SYNC_STATUS_PENDING_SYNC)
        pending.forEach { item ->
            memoryDao.updateMemory(item.copy(syncStatus = MemoryEntity.SYNC_STATUS_SYNCED))
        }
        return pending.size
    }

    suspend fun deleteMemoryById(id: Long) {
        memoryDao.deleteMemoryById(id)
    }

    suspend fun deleteMemoriesByIds(ids: List<Long>): Int {
        if (ids.isEmpty()) return 0
        return memoryDao.deleteMemoriesByIds(ids)
    }

    suspend fun deleteMemoriesByKeyword(keyword: String): Int {
        return memoryDao.deleteMemoriesByKeyword(keyword)
    }

    suspend fun purgeExpiredMemories(nowMs: Long = System.currentTimeMillis()): Int {
        return memoryDao.deleteExpiredMemories(nowMs)
    }

    suspend fun countExpiredMemories(nowMs: Long = System.currentTimeMillis()): Int {
        return memoryDao.countExpiredMemories(nowMs)
    }

    suspend fun clearAll() {
        memoryDao.clearAllMemories()
    }
}
