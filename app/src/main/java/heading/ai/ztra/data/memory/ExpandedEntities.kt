package heading.ai.ztra.data.memory

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey
    val slug: String,
    val name: String,
    val description: String,
    val author: String = "User",
    val version: Int = 1,
    val category: String = "Automation",
    val markdownContent: String,
    val requiredToolsCsv: String = "",
    val requiredPermissionsCsv: String = "",
    val dependenciesCsv: String = "",
    val compatibility: String = "Offline & Online",
    val sourceType: String = SOURCE_USER,
    val enabled: Boolean = true,
    val syncStatus: String = MemoryEntity.SYNC_STATUS_LOCAL_ONLY,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    companion object {
        const val SOURCE_BUILTIN = "BUILTIN"
        const val SOURCE_USER = "USER"
        const val SOURCE_IMPORTED = "IMPORTED"
    }
}

@Entity(tableName = "skill_versions")
data class SkillVersionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val skillSlug: String,
    val version: Int,
    val markdownSnapshot: String,
    val changeNote: String = "",
    val savedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "tool_execution_logs")
data class ToolExecutionLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val toolId: String,
    val status: String,
    val summary: String,
    val errorMessage: String = "",
    val durationMs: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "voice_profiles")
data class VoiceProfileEntity(
    @PrimaryKey
    val profileId: String,
    val displayName: String,
    val provider: String, // ELEVENLABS, GEMINI_LIVE, ANDROID_OFFLINE
    val remoteVoiceId: String = "",
    val languageTag: String = "en-US",
    val isCloned: Boolean = false,
    val offlineSupported: Boolean = false,
    val consentAcceptedAtMs: Long = 0L,
    val sampleDurationSec: Int = 0,
    val notes: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface SkillDao {
    @Query("SELECT * FROM skills ORDER BY updatedAtMs DESC")
    fun getAllSkillsFlow(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills ORDER BY updatedAtMs DESC")
    suspend fun getAllSkills(): List<SkillEntity>

    @Query("SELECT * FROM skills WHERE slug = :slug LIMIT 1")
    suspend fun getSkillBySlug(slug: String): SkillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkill(skill: SkillEntity)

    @Query("DELETE FROM skills WHERE slug = :slug")
    suspend fun deleteSkill(slug: String)

    @Insert
    suspend fun insertSkillVersion(version: SkillVersionEntity): Long

    @Query("SELECT * FROM skill_versions WHERE skillSlug = :slug ORDER BY version DESC")
    suspend fun getVersionsForSkill(slug: String): List<SkillVersionEntity>
}

@Dao
interface ToolExecutionLogDao {
    @Query("SELECT * FROM tool_execution_logs ORDER BY timestampMs DESC LIMIT :limit")
    fun getRecentLogsFlow(limit: Int = 100): Flow<List<ToolExecutionLogEntity>>

    @Query("SELECT * FROM tool_execution_logs ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecentLogs(limit: Int = 100): List<ToolExecutionLogEntity>

    @Query("SELECT * FROM tool_execution_logs WHERE toolId = :toolId ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getLogsForTool(toolId: String, limit: Int = 20): List<ToolExecutionLogEntity>

    @Insert
    suspend fun insertLog(log: ToolExecutionLogEntity): Long

    @Query("DELETE FROM tool_execution_logs")
    suspend fun clearAllLogs()
}

@Dao
interface VoiceProfileDao {
    @Query("SELECT * FROM voice_profiles ORDER BY updatedAtMs DESC")
    fun getAllProfilesFlow(): Flow<List<VoiceProfileEntity>>

    @Query("SELECT * FROM voice_profiles ORDER BY updatedAtMs DESC")
    suspend fun getAllProfiles(): List<VoiceProfileEntity>

    @Query("SELECT * FROM voice_profiles WHERE profileId = :profileId LIMIT 1")
    suspend fun getProfile(profileId: String): VoiceProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: VoiceProfileEntity)

    @Query("DELETE FROM voice_profiles WHERE profileId = :profileId")
    suspend fun deleteProfile(profileId: String)
}

@Entity(tableName = "task_reports")
data class TaskReportEntity(
    @PrimaryKey
    val reportId: String,
    val taskId: String,
    val objective: String,
    val finalOutcome: String,
    val attemptedActionsJson: String,
    val verifiedActionsJson: String,
    val failedActionsJson: String,
    val durationMs: Long,
    val verificationSummary: String,
    val timestampMs: Long
)

@Dao
interface TaskReportDao {
    @Query("SELECT * FROM task_reports ORDER BY timestampMs DESC LIMIT :limit")
    fun getRecentReportsFlow(limit: Int = 25): Flow<List<TaskReportEntity>>

    @Query("SELECT * FROM task_reports ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecentReports(limit: Int = 25): List<TaskReportEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: TaskReportEntity)

    @Query("DELETE FROM task_reports")
    suspend fun clearReports()
}

