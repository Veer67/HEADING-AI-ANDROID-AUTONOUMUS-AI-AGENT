package heading.ai.ztra.data.memory

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "browser_bookmarks")
data class BrowserBookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val url: String,
    val title: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "browser_history")
data class BrowserHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val url: String,
    val title: String,
    val visitedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_models")
data class LocalModelEntity(
    @PrimaryKey
    val modelId: String,
    val displayName: String,
    val repoId: String,
    val fileName: String,
    val downloadUrl: String,
    val localPath: String = "",
    val expectedSizeBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val sha256: String = "",
    val minRamMb: Long = 4096L,
    val status: String = STATUS_CATALOG,
    val backendPreference: String = "GPU",
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_CATALOG = "CATALOG"
        const val STATUS_DOWNLOADING = "DOWNLOADING"
        const val STATUS_DOWNLOADED = "DOWNLOADED"
        const val STATUS_INSTALLED = "INSTALLED"
        const val STATUS_LOADED = "LOADED"
        const val STATUS_FAILED = "FAILED"
    }
}

@Entity(tableName = "usage_records")
data class UsageRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val providerId: String,
    val modelId: String,
    val operationType: String, // CHAT, VOICE, IMAGE, OFFLINE_LLM
    val tokensOrNeurons: Long = 0L,
    val estimatedCostUsd: Double? = null,
    val latencyMs: Long = 0L,
    val success: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "screen_sessions")
data class ScreenSessionEntity(
    @PrimaryKey
    val sessionId: String,
    val startedAtMs: Long,
    val endedAtMs: Long = 0L,
    val framesScanned: Int = 0,
    val ocrBlocksCount: Int = 0,
    val providerId: String = "",
    val stoppedByUser: Boolean = false
)

@Dao
interface BrowserBookmarkDao {
    @Query("SELECT * FROM browser_bookmarks ORDER BY createdAtMs DESC")
    fun getAllFlow(): Flow<List<BrowserBookmarkEntity>>

    @Query("SELECT * FROM browser_bookmarks ORDER BY createdAtMs DESC")
    suspend fun getAll(): List<BrowserBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BrowserBookmarkEntity): Long

    @Query("DELETE FROM browser_bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM browser_bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)
}

@Dao
interface BrowserHistoryDao {
    @Query("SELECT * FROM browser_history ORDER BY visitedAtMs DESC LIMIT :limit")
    fun getRecentFlow(limit: Int = 50): Flow<List<BrowserHistoryEntity>>

    @Query("SELECT * FROM browser_history ORDER BY visitedAtMs DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 50): List<BrowserHistoryEntity>

    @Insert
    suspend fun insert(entry: BrowserHistoryEntity): Long

    @Query("DELETE FROM browser_history")
    suspend fun clearAll()
}

@Dao
interface LocalModelDao {
    @Query("SELECT * FROM local_models ORDER BY minRamMb ASC, displayName ASC")
    fun getAllFlow(): Flow<List<LocalModelEntity>>

    @Query("SELECT * FROM local_models ORDER BY minRamMb ASC, displayName ASC")
    suspend fun getAll(): List<LocalModelEntity>

    @Query("SELECT * FROM local_models WHERE modelId = :modelId LIMIT 1")
    suspend fun getById(modelId: String): LocalModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: LocalModelEntity)

    @Query("DELETE FROM local_models WHERE modelId = :modelId")
    suspend fun deleteById(modelId: String)
}

@Dao
interface UsageRecordDao {
    @Query("SELECT * FROM usage_records ORDER BY timestampMs DESC LIMIT :limit")
    fun getRecentFlow(limit: Int = 100): Flow<List<UsageRecordEntity>>

    @Query("SELECT COALESCE(SUM(tokensOrNeurons), 0) FROM usage_records WHERE providerId = :providerId AND timestampMs >= :sinceMs")
    suspend fun sumUsageSince(providerId: String, sinceMs: Long): Long

    @Insert
    suspend fun insert(record: UsageRecordEntity): Long

    @Query("DELETE FROM usage_records")
    suspend fun clearAll()
}

@Dao
interface ScreenSessionDao {
    @Query("SELECT * FROM screen_sessions ORDER BY startedAtMs DESC LIMIT :limit")
    fun getRecentFlow(limit: Int = 25): Flow<List<ScreenSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: ScreenSessionEntity)
}
