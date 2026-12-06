package heading.ai.ztra.util

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable

@Immutable
data class PdfInspectResult(
    val uriString: String,
    val displayName: String,
    val sizeKb: Long,
    val pageCount: Int,
    val firstPageDimension: String,
    val isPdf: Boolean,
    val previewSummary: String,
    val extractedTextPreview: String = ""
)

object PdfInspector {

    fun inspect(context: Context, uri: Uri): PdfInspectResult {
        var displayName = "Selected Document"
        var sizeBytes = 0L
        val mimeType = context.contentResolver.getType(uri).orEmpty()

        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
        }

        val isPdf = mimeType.equals("application/pdf", ignoreCase = true) ||
            displayName.endsWith(".pdf", ignoreCase = true)

        if (isPdf) {
            try {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val pages = renderer.pageCount
                        val dim = if (pages > 0) {
                            renderer.openPage(0).use { p -> "${p.width}×${p.height} pt" }
                        } else {
                            "0 pages"
                        }
                        val kb = (sizeBytes / 1024L).coerceAtLeast(1L)
                        val summary = "PDF validated via Android PdfRenderer • $pages page(s) • $dim • ${kb} KB"
                        return PdfInspectResult(
                            uriString = uri.toString(),
                            displayName = displayName,
                            sizeKb = kb,
                            pageCount = pages,
                            firstPageDimension = dim,
                            isPdf = true,
                            previewSummary = summary,
                            extractedTextPreview = summary
                        )
                    }
                }
            } catch (e: Exception) {
                val summary = "PDF attached ($displayName). PdfRenderer preview unavailable: ${e.message ?: "protected or unsupported"}"
                return PdfInspectResult(
                    uriString = uri.toString(),
                    displayName = displayName,
                    sizeKb = sizeBytes / 1024L,
                    pageCount = 0,
                    firstPageDimension = "Unavailable",
                    isPdf = true,
                    previewSummary = summary,
                    extractedTextPreview = summary
                )
            }
        }

        val fullExcerpt = try {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                reader.readText().take(6000).trim()
            }.orEmpty()
        } catch (_: Exception) {
            ""
        }
        val textSnippet = fullExcerpt.take(280)
        val kb = (sizeBytes / 1024L).coerceAtLeast(if (sizeBytes > 0L) 1L else 0L)
        return PdfInspectResult(
            uriString = uri.toString(),
            displayName = displayName,
            sizeKb = kb,
            pageCount = if (textSnippet.isNotBlank()) 1 else 0,
            firstPageDimension = mimeType.ifBlank { "Document" },
            isPdf = false,
            previewSummary = if (textSnippet.isNotBlank()) textSnippet else "Document ready ($mimeType, $kb KB)",
            extractedTextPreview = fullExcerpt.ifBlank { "Document attached: $displayName ($mimeType, $kb KB)" }
        )
    }
}
