package heading.ai.ztra.data.memory

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MemoryEntity::class,
        SkillEntity::class,
        SkillVersionEntity::class,
        ToolExecutionLogEntity::class,
        VoiceProfileEntity::class,
        TaskReportEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class MemoryDatabase : RoomDatabase() {

    abstract fun memoryDao(): MemoryDao
    abstract fun skillDao(): SkillDao
    abstract fun toolExecutionLogDao(): ToolExecutionLogDao
    abstract fun voiceProfileDao(): VoiceProfileDao
    abstract fun taskReportDao(): TaskReportDao

    companion object {
        private const val DATABASE_NAME = "heading_memory.db"

        @Volatile
        private var instance: MemoryDatabase? = null

        /**
         * Explicit additive migration from schema v1 -> v2 so existing local memories
         * are never lost on upgrade.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE memories ADD COLUMN version INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE memories ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'LOCAL_ONLY'")
                db.execSQL("ALTER TABLE memories ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE memories SET updatedAt = timestamp WHERE updatedAt = 0")
                db.execSQL("ALTER TABLE memories ADD COLUMN contentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE memories ADD COLUMN projectScope TEXT NOT NULL DEFAULT 'HEADING'")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS skills (
                        slug TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        author TEXT NOT NULL,
                        version INTEGER NOT NULL,
                        category TEXT NOT NULL,
                        markdownContent TEXT NOT NULL,
                        requiredToolsCsv TEXT NOT NULL,
                        requiredPermissionsCsv TEXT NOT NULL,
                        dependenciesCsv TEXT NOT NULL,
                        compatibility TEXT NOT NULL,
                        sourceType TEXT NOT NULL,
                        enabled INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS skill_versions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        skillSlug TEXT NOT NULL,
                        version INTEGER NOT NULL,
                        markdownSnapshot TEXT NOT NULL,
                        changeNote TEXT NOT NULL,
                        savedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS tool_execution_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        toolId TEXT NOT NULL,
                        status TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        errorMessage TEXT NOT NULL,
                        durationMs INTEGER NOT NULL,
                        timestampMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS voice_profiles (
                        profileId TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        provider TEXT NOT NULL,
                        remoteVoiceId TEXT NOT NULL,
                        languageTag TEXT NOT NULL,
                        isCloned INTEGER NOT NULL,
                        offlineSupported INTEGER NOT NULL,
                        consentAcceptedAtMs INTEGER NOT NULL,
                        sampleDurationSec INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Additive migration from schema v2 -> v3 adding memory TTL retention column
         * and persistent agent task_reports table without losing existing records.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE memories ADD COLUMN expiresAtMs INTEGER DEFAULT NULL")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS task_reports (
                        reportId TEXT NOT NULL PRIMARY KEY,
                        taskId TEXT NOT NULL,
                        objective TEXT NOT NULL,
                        finalOutcome TEXT NOT NULL,
                        attemptedActionsJson TEXT NOT NULL,
                        verifiedActionsJson TEXT NOT NULL,
                        failedActionsJson TEXT NOT NULL,
                        durationMs INTEGER NOT NULL,
                        verificationSummary TEXT NOT NULL,
                        timestampMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): MemoryDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MemoryDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
