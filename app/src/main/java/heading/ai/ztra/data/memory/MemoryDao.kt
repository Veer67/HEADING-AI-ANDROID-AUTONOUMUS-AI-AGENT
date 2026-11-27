package heading.ai.ztra.data.memory

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {

    @Query("SELECT * FROM memories ORDER BY updatedAt DESC, timestamp DESC")
    fun getAllMemoriesFlow(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories ORDER BY updatedAt DESC, timestamp DESC")
    suspend fun getAllMemories(): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE category = :category ORDER BY updatedAt DESC, timestamp DESC")
    fun getMemoriesByCategoryFlow(category: String): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE projectScope = :projectScope ORDER BY updatedAt DESC, timestamp DESC")
    suspend fun getMemoriesByProject(projectScope: String): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE rawText LIKE '%' || :query || '%' OR `key` LIKE '%' || :query || '%' OR `value` LIKE '%' || :query || '%' ORDER BY updatedAt DESC, timestamp DESC")
    fun searchMemoriesFlow(query: String): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE rawText LIKE '%' || :query || '%' OR `key` LIKE '%' || :query || '%' OR `value` LIKE '%' || :query || '%' ORDER BY updatedAt DESC, timestamp DESC")
    suspend fun searchMemories(query: String): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE contentHash = :hash LIMIT 1")
    suspend fun findByContentHash(hash: String): MemoryEntity?

    @Query("SELECT * FROM memories WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): MemoryEntity?

    @Query("SELECT * FROM memories WHERE syncStatus = :status ORDER BY updatedAt ASC")
    suspend fun getMemoriesBySyncStatus(status: String): List<MemoryEntity>

    @Query("SELECT COUNT(*) FROM memories WHERE syncStatus != 'SYNCED'")
    suspend fun countUnsyncedMemories(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(memory: MemoryEntity): Long

    @Update
    suspend fun updateMemory(memory: MemoryEntity)

    @Delete
    suspend fun deleteMemory(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteMemoryById(id: Long)

    @Query("DELETE FROM memories WHERE id IN (:ids)")
    suspend fun deleteMemoriesByIds(ids: List<Long>): Int

    @Query("DELETE FROM memories WHERE rawText LIKE '%' || :keyword || '%' OR `key` LIKE '%' || :keyword || '%' OR `value` LIKE '%' || :keyword || '%'")
    suspend fun deleteMemoriesByKeyword(keyword: String): Int

    @Query("DELETE FROM memories WHERE expiresAtMs IS NOT NULL AND expiresAtMs <= :nowMs")
    suspend fun deleteExpiredMemories(nowMs: Long = System.currentTimeMillis()): Int

    @Query("SELECT COUNT(*) FROM memories WHERE expiresAtMs IS NOT NULL AND expiresAtMs <= :nowMs")
    suspend fun countExpiredMemories(nowMs: Long = System.currentTimeMillis()): Int

    @Query("DELETE FROM memories")
    suspend fun clearAllMemories()
}
