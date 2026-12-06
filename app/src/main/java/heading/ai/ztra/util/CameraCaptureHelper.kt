package heading.ai.ztra.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

data class EncodedImageAttachment(
    val displayName: String,
    val mimeType: String,
    val base64Data: String,
    val width: Int,
    val height: Int,
    val byteSize: Int
)

data class CameraCaptureRequest(
    val promptHint: String = "",
    val requestedAtMs: Long = System.currentTimeMillis()
)

/**
 * In-process event bus allowing HEADING's camera tool or overlays to request
 * an interactive FileProvider-backed TakePicture capture in active UI screens.
 */
object CameraCaptureBus {
    private val _requests = MutableSharedFlow<CameraCaptureRequest>(extraBufferCapacity = 4)
    val requests: SharedFlow<CameraCaptureRequest> = _requests.asSharedFlow()

    fun requestCapture(promptHint: String = ""): Boolean {
        return _requests.tryEmit(CameraCaptureRequest(promptHint = promptHint))
    }
}

/**
 * Play-compliant camera & visual media encoder using scoped FileProvider cache paths
 * (no READ_EXTERNAL_STORAGE / WRITE_EXTERNAL_STORAGE required).
 */
object CameraCaptureHelper {

    fun createCaptureUri(context: Context): Pair<Uri, File> {
        val dir = File(context.cacheDir, "shared_cache")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        cleanupOldCaptures(dir)
        val file = File(dir, "cam_${System.currentTimeMillis()}.jpg")
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        return uri to file
    }

    private fun cleanupOldCaptures(dir: File) {
        val cutoff = System.currentTimeMillis() - 6 * 60 * 60 * 1000L
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith("cam_") && f.lastModified() < cutoff) {
                runCatching { f.delete() }
            }
        }
    }

    fun encodeImageUriForVision(
        context: Context,
        uri: Uri,
        fallbackName: String = "Image",
        maxDimension: Int = 1024,
        maxBytes: Int = 650_000
    ): EncodedImageAttachment? {
        return try {
            val displayName = resolveName(context, uri) ?: fallbackName
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            if (longest > maxDimension && maxDimension > 0) {
                while (longest / (sampleSize * 2) >= maxDimension) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val encoded = encodeBitmapForVision(
                bitmap = decoded,
                displayName = displayName,
                maxDimension = maxDimension,
                maxBytes = maxBytes
            )
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
            encoded
        } catch (_: Exception) {
            null
        }
    }

    fun encodeBitmapForVision(
        bitmap: Bitmap,
        displayName: String = "Camera Photo",
        maxDimension: Int = 1024,
        maxBytes: Int = 650_000
    ): EncodedImageAttachment {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val longest = max(w, h)
        val scaled = if (longest > maxDimension && maxDimension > 0) {
            val ratio = maxDimension.toFloat() / longest.toFloat()
            val nw = (w * ratio).toInt().coerceAtLeast(1)
            val nh = (h * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, nw, nh, true)
        } else {
            bitmap
        }

        val out = ByteArrayOutputStream()
        var quality = 84
        var bytes: ByteArray
        do {
            out.reset()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            bytes = out.toByteArray()
            quality -= 14
        } while (bytes.size > maxBytes && quality >= 36)

        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val outWidth = scaled.width
        val outHeight = scaled.height
        if (scaled !== bitmap && !scaled.isRecycled) {
            scaled.recycle()
        }
        return EncodedImageAttachment(
            displayName = displayName,
            mimeType = "image/jpeg",
            base64Data = base64,
            width = outWidth,
            height = outHeight,
            byteSize = bytes.size
        )
    }

    private fun resolveName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
