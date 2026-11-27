package heading.ai.ztra.data.memory

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val category: String,
    val key: String,
    val value: String,
    val rawText: String,
    val timestamp: Long = System.currentTimeMillis(),
    val version: Int = 1,
    val syncStatus: String = SYNC_STATUS_LOCAL_ONLY,
    val updatedAt: Long = timestamp,
    val contentHash: String = computeHash(category, key, rawText),
    val projectScope: String = PROJECT_DEFAULT,
    val expiresAtMs: Long? = null
) {
    companion object {
        const val CATEGORY_PERSONAL = "Personal"
        const val CATEGORY_PREFERENCES = "Preferences"
        const val CATEGORY_CONTACTS = "Contacts"
        const val CATEGORY_ROUTINES = "Routines"
        const val CATEGORY_NOTES = "Notes"

        const val SYNC_STATUS_LOCAL_ONLY = "LOCAL_ONLY"
        const val SYNC_STATUS_PENDING_SYNC = "PENDING_SYNC"
        const val SYNC_STATUS_SYNCED = "SYNCED"
        const val SYNC_STATUS_CONFLICT_LOCAL_KEPT = "CONFLICT_LOCAL_KEPT"

        const val PROJECT_DEFAULT = "HEADING"

        val ALL_CATEGORIES = listOf(
            CATEGORY_PERSONAL,
            CATEGORY_PREFERENCES,
            CATEGORY_CONTACTS,
            CATEGORY_ROUTINES,
            CATEGORY_NOTES
        )

        fun computeHash(category: String, key: String, rawText: String): String {
            val canonical = "${category.trim().lowercase(Locale.ROOT)}|${key.trim().lowercase(Locale.ROOT)}|${rawText.trim()}"
            val bytes = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
            return bytes.take(12).joinToString("") { "%02x".format(it) }
        }
    }

    val formattedDate: String
        get() {
            val sdf = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault())
            return sdf.format(Date(updatedAt.takeIf { it > 0L } ?: timestamp))
        }
}
