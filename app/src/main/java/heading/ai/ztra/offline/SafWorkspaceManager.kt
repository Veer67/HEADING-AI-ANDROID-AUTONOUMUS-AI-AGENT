package heading.ai.ztra.offline

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import heading.ai.ztra.data.preferences.AppPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.security.MessageDigest

data class SafWorkspaceEntry(
    val id: String,
    val uriString: String,
    val label: String,
    val addedAtMs: Long
)

data class SafFileItem(
    val name: String,
    val uriString: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val lastModifiedMs: Long = 0L
)

/**
 * Zero-broad-permission Storage Access Framework (SAF) workspace manager.
 * Reads, writes, edits, searches, renames, copies, moves, and deletes strictly inside
 * user-authorized folders via persistable tree URIs. Isolated from Skills storage.
 */
class SafWorkspaceManager(
    private val context: Context,
    private val preferences: AppPreferences
) {
    private val resolver = context.contentResolver

    fun listWorkspaces(): List<SafWorkspaceEntry> {
        return preferences.safWorkspaceUris.mapNotNull { raw ->
            try {
                val obj = JSONObject(raw)
                SafWorkspaceEntry(
                    id = obj.optString("id"),
                    uriString = obj.optString("uriString"),
                    label = obj.optString("label", "Selected Folder"),
                    addedAtMs = obj.optLong("addedAtMs", 0L)
                )
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.addedAtMs }
    }

    fun registerWorkspaceTree(treeUri: Uri, customLabel: String? = null): SafWorkspaceEntry {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(treeUri, flags)
        } catch (_: SecurityException) {
            try {
                resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
        } catch (_: Exception) {}

        val label = customLabel?.takeIf { it.isNotBlank() }
            ?: treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Workspace" }
            ?: "Workspace"
        val id = "ws-${treeUri.toString().hashCode().toUInt()}"
        val entry = SafWorkspaceEntry(
            id = id,
            uriString = treeUri.toString(),
            label = label,
            addedAtMs = System.currentTimeMillis()
        )
        val filtered = preferences.safWorkspaceUris.filterNot {
            it.contains(entry.uriString)
        }.toMutableSet()
        filtered.add(
            JSONObject().apply {
                put("id", entry.id)
                put("uriString", entry.uriString)
                put("label", entry.label)
                put("addedAtMs", entry.addedAtMs)
            }.toString()
        )
        preferences.safWorkspaceUris = filtered
        return entry
    }

    fun removeWorkspace(workspaceId: String): Boolean {
        val existing = listWorkspaces().firstOrNull { it.id == workspaceId } ?: return false
        val updated = preferences.safWorkspaceUris.filterNot { it.contains(existing.uriString) }.toSet()
        preferences.safWorkspaceUris = updated
        return true
    }

    fun listFiles(workspaceId: String): Result<List<SafFileItem>> {
        val ws = listWorkspaces().firstOrNull { it.id == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Unknown SAF workspace: $workspaceId"))
        return try {
            val treeUri = Uri.parse(ws.uriString)
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val items = mutableListOf<SafFileItem>()
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val childId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: childId else childId
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "application/octet-stream" else "application/octet-stream"
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                    val modified = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    items.add(
                        SafFileItem(
                            name = name,
                            uriString = docUri.toString(),
                            mimeType = mime,
                            sizeBytes = size,
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                            lastModifiedMs = modified
                        )
                    )
                }
            }
            Result.success(items.sortedWith(compareBy<SafFileItem> { !it.isDirectory }.thenBy { it.name.lowercase() }))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun searchFiles(workspaceId: String, query: String, mimeFilter: String? = null): Result<List<SafFileItem>> {
        val listRes = listFiles(workspaceId)
        return listRes.map { items ->
            val q = query.trim().lowercase()
            val f = mimeFilter?.trim()?.lowercase().orEmpty()
            items.filter { item ->
                val matchesQuery = q.isEmpty() || item.name.lowercase().contains(q)
                val matchesFilter = f.isEmpty() || item.mimeType.lowercase().contains(f)
                matchesQuery && matchesFilter
            }
        }
    }

    fun readDocumentText(uri: Uri, maxChars: Int = 8192): Result<String> {
        return try {
            resolver.openInputStream(uri)?.use { stream ->
                val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    val buf = CharArray(maxChars)
                    val read = reader.read(buf, 0, maxChars)
                    if (read > 0) String(buf, 0, read) else ""
                }
                Result.success(text)
            } ?: Result.failure(IllegalStateException("Unable to open selected document"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun writeTextFile(workspaceId: String, fileName: String, content: String): Result<String> {
        return writeTextFileInternal(workspaceId, fileName, content, allowOverwrite = false)
    }

    fun writeOrEditTextFile(
        workspaceId: String,
        fileName: String,
        content: String,
        userConfirmedOverwrite: Boolean
    ): Result<String> {
        return writeTextFileInternal(workspaceId, fileName, content, allowOverwrite = userConfirmedOverwrite)
    }

    private fun writeTextFileInternal(
        workspaceId: String,
        fileName: String,
        content: String,
        allowOverwrite: Boolean
    ): Result<String> {
        val cleanName = sanitizeFileName(fileName)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Valid file name is required"))
        }
        val ws = listWorkspaces().firstOrNull { it.id == workspaceId }
            ?: return Result.failure(IllegalArgumentException("Unknown SAF workspace: $workspaceId"))

        return try {
            val existing = listFiles(workspaceId).getOrNull()?.firstOrNull {
                !it.isDirectory && it.name.equals(cleanName, ignoreCase = true)
            }
            if (existing != null && !allowOverwrite) {
                return Result.failure(IllegalStateException("File '$cleanName' already exists. Explicit user confirmation is required before overwriting."))
            }

            val targetUri = if (existing != null) {
                Uri.parse(existing.uriString)
            } else {
                val treeUri = Uri.parse(ws.uriString)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri)
                )
                val mime = if (cleanName.endsWith(".md", true)) "text/markdown"
                else if (cleanName.endsWith(".json", true)) "application/json"
                else "text/plain"
                DocumentsContract.createDocument(resolver, parentDocUri, mime, cleanName)
                    ?: return Result.failure(IllegalStateException("Failed to create file in SAF workspace"))
            }

            resolver.openOutputStream(targetUri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return Result.failure(IllegalStateException("Failed to open output stream for $cleanName"))

            val verifyText = readDocumentText(targetUri, content.length + 128).getOrNull().orEmpty()
            val expectedHash = sha256Short(content)
            val actualHash = sha256Short(verifyText)
            if (expectedHash == actualHash) {
                Result.success("Written & verified '$cleanName' (${content.toByteArray(Charsets.UTF_8).size} bytes, sha256:$actualHash)")
            } else {
                Result.failure(IllegalStateException("Post-write verification mismatch for $cleanName"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun renameDocument(documentUriString: String, newName: String): Result<String> {
        val cleanName = sanitizeFileName(newName)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Valid replacement name is required"))
        }
        return try {
            val renamed = DocumentsContract.renameDocument(resolver, Uri.parse(documentUriString), cleanName)
                ?: return Result.failure(IllegalStateException("Provider refused rename for $cleanName"))
            Result.success(renamed.toString())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun copyDocumentToWorkspace(
        sourceUriString: String,
        targetWorkspaceId: String,
        targetFileName: String,
        userConfirmedOverwrite: Boolean = false
    ): Result<String> {
        val sourceText = readDocumentText(Uri.parse(sourceUriString), 256_000)
            .getOrElse { return Result.failure(it) }
        return writeOrEditTextFile(targetWorkspaceId, targetFileName, sourceText, userConfirmedOverwrite)
    }

    fun moveDocumentToWorkspace(
        sourceUriString: String,
        targetWorkspaceId: String,
        targetFileName: String,
        userConfirmed: Boolean
    ): Result<String> {
        if (!userConfirmed) {
            return Result.failure(IllegalStateException("Explicit confirmation is required before moving '$targetFileName'."))
        }
        val copyRes = copyDocumentToWorkspace(sourceUriString, targetWorkspaceId, targetFileName, userConfirmedOverwrite = true)
        if (copyRes.isFailure) return copyRes
        val deleteRes = deleteDocument(sourceUriString, userConfirmed = true)
        return if (deleteRes.isSuccess) {
            Result.success("Moved & verified '$targetFileName'")
        } else {
            Result.failure(IllegalStateException("Copied '$targetFileName' but could not remove source: ${deleteRes.exceptionOrNull()?.message}"))
        }
    }

    fun deleteDocument(documentUriString: String, userConfirmed: Boolean): Result<Boolean> {
        if (!userConfirmed) {
            return Result.failure(IllegalStateException("Explicit user confirmation is required before deleting files."))
        }
        return try {
            val deleted = DocumentsContract.deleteDocument(resolver, Uri.parse(documentUriString))
            if (deleted) Result.success(true)
            else Result.failure(IllegalStateException("Document provider refused deletion"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun describePickedUri(uri: Uri): String {
        var name = "Selected File"
        var size = -1L
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0) name = c.getString(nIdx) ?: name
                    if (sIdx >= 0) size = c.getLong(sIdx)
                }
            }
        } catch (_: Exception) {}
        val mime = resolver.getType(uri) ?: "unknown"
        val sizeStr = if (size >= 0) " (${size / 1024} KB)" else ""
        return "$name [$mime$sizeStr]"
    }

    fun toWorkspacesJson(): JSONArray {
        val arr = JSONArray()
        listWorkspaces().forEach { ws ->
            arr.put(JSONObject().apply {
                put("id", ws.id)
                put("label", ws.label)
                put("uriString", ws.uriString)
                put("addedAtMs", ws.addedAtMs)
            })
        }
        return arr
    }

    private fun sanitizeFileName(raw: String): String =
        raw.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_").take(140)

    private fun sha256Short(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }
}
