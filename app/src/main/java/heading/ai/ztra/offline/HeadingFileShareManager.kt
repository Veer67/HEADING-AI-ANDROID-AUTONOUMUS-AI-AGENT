package heading.ai.ztra.offline

import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import heading.ai.ztra.data.preferences.AppPreferences
import java.io.File
import java.util.Locale

data class ShareFileResult(
    val success: Boolean,
    val message: String,
    val mimeType: String = "*/*",
    val sharedCount: Int = 0,
    val resolverCount: Int = 0,
    val contentUris: List<String> = emptyList()
)

/**
 * Safe Android FileProvider + Native Sharesheet integration.
 * Never exposes raw file:// paths or unrestricted storage; stages exports cleanly inside
 * FileProvider-scoped directories, verifies readability, grants temporary read URI permissions,
 * and checks compatible target applications gracefully.
 */
class HeadingFileShareManager(
    private val context: Context,
    private val preferences: AppPreferences
) {
    private val resolver: ContentResolver = context.contentResolver
    private val authority: String = "${context.packageName}.fileprovider"

    fun getSharedExportsDir(): File {
        return File(context.filesDir, "shared_exports").apply {
            if (!exists()) mkdirs()
        }
    }

    fun getFileProviderAuthority(): String = authority

    /**
     * Writes user/AI-generated text or markdown artifact into the scoped FileProvider export folder
     * and returns a verified File object.
     */
    fun createScopedExportFile(fileName: String, content: String): Result<File> {
        val raw = fileName.trim()
        if (raw.contains("..") || raw.contains('/') || raw.contains('\\')) {
            return Result.failure(SecurityException("Path traversal or directory separators are prohibited."))
        }
        val cleanName = sanitizeFileName(raw)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("A valid file name is required."))
        }
        return try {
            val exportRoot = getSharedExportsDir().canonicalFile
            val target = File(exportRoot, cleanName).canonicalFile
            if (!target.path.startsWith(exportRoot.path + File.separator)) {
                return Result.failure(SecurityException("Path traversal outside scoped exports is prohibited."))
            }
            target.writeText(content, Charsets.UTF_8)
            if (!target.exists() || !target.canRead()) {
                return Result.failure(IllegalStateException("Exported file is not readable."))
            }
            Result.success(target)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Stages or resolves user-authorized URIs / generated files into shareable FileProvider-backed
     * or accessible content:// URIs, verifying existence and computing accurate MIME types.
     */
    fun prepareShareUris(
        uriStrings: List<String> = emptyList(),
        localFileNames: List<String> = emptyList(),
        generatedFileName: String? = null,
        generatedContent: String? = null
    ): Result<Pair<ArrayList<Uri>, String>> {
        val outUris = ArrayList<Uri>()
        val detectedMimes = mutableListOf<String>()

        if (!generatedFileName.isNullOrBlank() && generatedContent != null) {
            val created = createScopedExportFile(generatedFileName, generatedContent)
                .getOrElse { return Result.failure(it) }
            val uri = androidx.core.content.FileProvider.getUriForFile(context, authority, created)
            outUris.add(uri)
            detectedMimes.add(guessMimeTypeFromName(created.name))
        }

        val exportRoot = getSharedExportsDir().canonicalFile
        localFileNames.forEach { rawName ->
            val trimmed = rawName.trim()
            if (trimmed.contains("..") || trimmed.contains('/') || trimmed.contains('\\')) {
                return Result.failure(SecurityException("Access outside scoped export folder is blocked."))
            }
            val clean = sanitizeFileName(trimmed)
            if (clean.isBlank()) {
                return Result.failure(IllegalArgumentException("Invalid local export filename '$rawName'."))
            }
            val candidate = File(exportRoot, clean).canonicalFile
            if (!candidate.path.startsWith(exportRoot.path + File.separator)) {
                return Result.failure(SecurityException("Access outside scoped export folder is blocked."))
            }
            if (!candidate.exists() || !candidate.isFile || !candidate.canRead()) {
                return Result.failure(IllegalStateException("File '${candidate.name}' does not exist or is unreadable."))
            }
            outUris.add(androidx.core.content.FileProvider.getUriForFile(context, authority, candidate))
            detectedMimes.add(guessMimeTypeFromName(candidate.name))
        }

        uriStrings.forEach { rawUri ->
            val trimmed = rawUri.trim()
            if (trimmed.isEmpty()) return@forEach
            val parsed = Uri.parse(trimmed)
            when (parsed.scheme?.lowercase(Locale.ROOT)) {
                "content" -> {
                    val readable = verifyContentUriReadable(parsed)
                    if (!readable) {
                        return Result.failure(IllegalStateException("Selected document URI is not accessible or no longer exists."))
                    }
                    outUris.add(parsed)
                    detectedMimes.add(resolver.getType(parsed)?.takeIf { it.isNotBlank() } ?: "*/*")
                }
                "file" -> {
                    val path = parsed.path.orEmpty()
                    val file = File(path).canonicalFile
                    if (!file.path.startsWith(exportRoot.path + File.separator)) {
                        return Result.failure(SecurityException("Direct file:// sharing outside scoped exports is blocked. Select the file via SAF or Photo Picker."))
                    }
                    if (!file.exists() || !file.canRead()) {
                        return Result.failure(IllegalStateException("File '${file.name}' does not exist or cannot be read."))
                    }
                    outUris.add(androidx.core.content.FileProvider.getUriForFile(context, authority, file))
                    detectedMimes.add(guessMimeTypeFromName(file.name))
                }
                else -> {
                    return Result.failure(IllegalArgumentException("Unsupported URI scheme '${parsed.scheme}'. Only FileProvider/SAF content URIs are allowed."))
                }
            }
        }

        if (outUris.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid accessible files were provided to share."))
        }
        if (outUris.size > 1 && !preferences.shareAllowMultipleFiles) {
            return Result.failure(IllegalStateException("Multiple-file sharing is disabled in File-Sharing Preferences."))
        }

        val resolvedMime = unifyMimeTypes(detectedMimes)
        return Result.success(outUris to resolvedMime)
    }

    /**
     * Launches Android's native Sharesheet (ACTION_SEND or ACTION_SEND_MULTIPLE) wrapped in
     * Intent.createChooser with temporary READ URI permissions and target app availability checks.
     */
    fun launchShareSheet(
        uriStrings: List<String> = emptyList(),
        localFileNames: List<String> = emptyList(),
        generatedFileName: String? = null,
        generatedContent: String? = null,
        chooserTitle: String = "Share via HEADING AI",
        subject: String? = null,
        textNote: String? = null,
        launchChooser: Boolean = true
    ): ShareFileResult {
        val prepared = prepareShareUris(
            uriStrings = uriStrings,
            localFileNames = localFileNames,
            generatedFileName = generatedFileName,
            generatedContent = generatedContent
        ).getOrElse { err ->
            return ShareFileResult(
                success = false,
                message = err.message ?: "Unable to verify files for sharing."
            )
        }

        val (uris, mimeType) = prepared
        val sendIntent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                clipData = ClipData.newUri(resolver, "HEADING Shared File", uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                val first = uris.first()
                val clip = ClipData.newUri(resolver, "HEADING Shared Files", first)
                uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                clipData = clip
            }
        }.apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!subject.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, subject.take(140))
            if (!textNote.isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, textNote.take(1000))
        }

        val compatibleApps = context.packageManager.queryIntentActivities(sendIntent, PackageManager.MATCH_DEFAULT_ONLY)
        if (launchChooser && compatibleApps.isEmpty()) {
            return ShareFileResult(
                success = false,
                message = "No compatible installed application can accept type '$mimeType'.",
                mimeType = mimeType,
                sharedCount = 0,
                resolverCount = 0
            )
        }

        if (!launchChooser) {
            return ShareFileResult(
                success = true,
                message = "Verified ${uris.size} file(s) ($mimeType) ready for Sharesheet (${compatibleApps.size} target app(s)).",
                mimeType = mimeType,
                sharedCount = uris.size,
                resolverCount = compatibleApps.size,
                contentUris = uris.map { it.toString() }
            )
        }

        return try {
            val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            ShareFileResult(
                success = true,
                message = "Opened Android Sharesheet for ${uris.size} file(s) ($mimeType).",
                mimeType = mimeType,
                sharedCount = uris.size,
                resolverCount = compatibleApps.size,
                contentUris = uris.map { it.toString() }
            )
        } catch (e: Exception) {
            ShareFileResult(
                success = false,
                message = "Failed to open Sharesheet: ${e.message ?: "no compatible target application"}",
                mimeType = mimeType,
                sharedCount = 0,
                resolverCount = compatibleApps.size
            )
        }
    }

    private fun verifyContentUriReadable(uri: Uri): Boolean {
        return try {
            resolver.openInputStream(uri)?.use { true } ?: run {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { it.moveToFirst() } == true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun guessMimeTypeFromName(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext.isEmpty()) return "application/octet-stream"
        return when (ext) {
            "md" -> "text/markdown"
            "json" -> "application/json"
            "pdf" -> "application/pdf"
            "txt", "log", "csv" -> "text/plain"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }

    private fun unifyMimeTypes(mimes: List<String>): String {
        val distinct = mimes.map { it.lowercase(Locale.ROOT) }.distinct()
        if (distinct.isEmpty()) return "*/*"
        if (distinct.size == 1) return distinct.first()
        val topTypes = distinct.map { it.substringBefore('/') }.distinct()
        return if (topTypes.size == 1) "${topTypes.first()}/*" else "*/*"
    }

    private fun sanitizeFileName(raw: String): String =
        raw.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_").take(120)
}
