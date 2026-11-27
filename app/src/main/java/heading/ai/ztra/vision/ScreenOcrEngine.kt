package heading.ai.ztra.vision

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class OcrTextBlock(
    val text: String,
    val bounds: Rect,
    val confidence: Float
)

data class OcrScanResult(
    val blocks: List<OcrTextBlock>,
    val fullText: String,
    val scanTimeMs: Long,
    val sourceWidth: Int,
    val sourceHeight: Int
)

/**
 * Tier-2 On-Device OCR Engine using Apache-2.0 Google ML Kit Text Recognition.
 * Processes only transient, downscaled MediaProjection bitmaps (never persisted to disk)
 * and recycles scaled temporary bitmaps immediately for Galaxy M14 5G (6 GB RAM) efficiency.
 */
class ScreenOcrEngine {

    companion object {
        private const val TAG = "ScreenOcrEngine"
        private const val MAX_OCR_DIMENSION = 720f
        private const val OCR_TIMEOUT_MS = 2200L
    }

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractTextFromBitmap(sourceBitmap: Bitmap): OcrScanResult = withContext(Dispatchers.Default) {
        val start = System.currentTimeMillis()
        if (sourceBitmap.isRecycled) {
            return@withContext OcrScanResult(emptyList(), "", 0L, 0, 0)
        }

        val origW = sourceBitmap.width
        val origH = sourceBitmap.height
        val scale = (MAX_OCR_DIMENSION / maxOf(origW, origH)).coerceAtMost(1.0f)
        val scaledBitmap = if (scale < 1.0f) {
            val w = (origW * scale).toInt().coerceAtLeast(32)
            val h = (origH * scale).toInt().coerceAtLeast(32)
            Bitmap.createScaledBitmap(sourceBitmap, w, h, true)
        } else {
            sourceBitmap
        }

        val invScale = if (scale > 0f && scale < 1.0f) 1.0f / scale else 1.0f

        try {
            val visionText = withTimeoutOrNull(OCR_TIMEOUT_MS) {
                recognizeInternal(scaledBitmap)
            }
            if (visionText == null) {
                return@withContext OcrScanResult(
                    blocks = emptyList(),
                    fullText = "",
                    scanTimeMs = System.currentTimeMillis() - start,
                    sourceWidth = origW,
                    sourceHeight = origH
                )
            }
            val parsed = parseMlKitText(visionText, invScale)
            OcrScanResult(
                blocks = parsed,
                fullText = parsed.joinToString("\n") { it.text }.take(4000),
                scanTimeMs = System.currentTimeMillis() - start,
                sourceWidth = origW,
                sourceHeight = origH
            )
        } catch (e: Exception) {
            Log.w(TAG, "OCR failed gracefully: ${e.message}")
            OcrScanResult(emptyList(), "", System.currentTimeMillis() - start, origW, origH)
        } finally {
            if (scaledBitmap !== sourceBitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    private suspend fun recognizeInternal(bitmap: Bitmap): Text? {
        return suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { e ->
                    Log.w(TAG, "ML Kit TextRecognition error: ${e.message}")
                    if (cont.isActive) cont.resume(null)
                }
        }
    }

    fun parseMlKitText(visionText: Text, coordinateScale: Float = 1.0f): List<OcrTextBlock> {
        val out = mutableListOf<OcrTextBlock>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val txt = line.text.trim()
                val rect = line.boundingBox ?: continue
                if (txt.isBlank()) continue
                val scaledRect = Rect(
                    (rect.left * coordinateScale).toInt(),
                    (rect.top * coordinateScale).toInt(),
                    (rect.right * coordinateScale).toInt(),
                    (rect.bottom * coordinateScale).toInt()
                )
                out.add(
                    OcrTextBlock(
                        text = txt,
                        bounds = scaledRect,
                        confidence = 0.88f
                    )
                )
            }
        }
        return out
    }
}
