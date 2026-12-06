package heading.ai.ztra.network.image

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import heading.ai.ztra.data.memory.UsageRecordDao
import heading.ai.ztra.data.memory.UsageRecordEntity
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.security.DiagnosticRedactor
import heading.ai.ztra.security.SecretStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class CloudflareImageModelSpec(
    val id: String,
    val displayName: String,
    val defaultSteps: Int,
    val estimatedNeurons: Long
)

data class GeneratedImageResult(
    val filePath: String,
    val modelId: String,
    val prompt: String,
    val width: Int,
    val height: Int,
    val estimatedNeurons: Long,
    val latencyMs: Long
)

/**
 * Modular Cloudflare Workers AI Image Generation adapter backed by Android Keystore BYOK credentials
 * (`cloudflare_account` for Account ID and `cloudflare` for API Token) + Room Neuron quota tracking.
 */
class CloudflareImageClient(
    private val context: Context,
    private val secretStorage: SecretStorage,
    private val usageDao: UsageRecordDao? = null,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()
) {
    fun getAccountId(): String = secretStorage.getProviderApiKey(KEY_ACCOUNT_ID)

    fun getApiToken(): String = secretStorage.getProviderApiKey(KEY_API_TOKEN)

    fun hasCredentials(): Boolean = getAccountId().isNotBlank() && getApiToken().isNotBlank()

    fun saveCredentials(accountId: String, apiToken: String) {
        if (accountId.isNotBlank()) secretStorage.setProviderApiKey(KEY_ACCOUNT_ID, accountId.trim())
        if (apiToken.isNotBlank()) secretStorage.setProviderApiKey(KEY_API_TOKEN, apiToken.trim())
    }

    fun clearCredentials() {
        secretStorage.clearProviderApiKey(KEY_ACCOUNT_ID)
        secretStorage.clearProviderApiKey(KEY_API_TOKEN)
    }

    suspend fun getNeuronsUsedLast24Hours(): Long = withContext(Dispatchers.IO) {
        val dao = usageDao ?: return@withContext 0L
        val since = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        dao.sumUsageSince("cloudflare", since)
    }

    suspend fun generateImage(
        prompt: String,
        negativePrompt: String = "",
        modelId: String = DEFAULT_MODEL_ID,
        width: Int = 768,
        height: Int = 768,
        steps: Int = 4,
        baseUrlOverride: String? = null
    ): Result<GeneratedImageResult> = withContext(Dispatchers.IO) {
        val mode = ProviderRouter.instance.networkMode.value
        if (mode == NetworkMode.OFFLINE_ONLY || mode == NetworkMode.LAN_ONLY) {
            return@withContext Result.failure(
                IllegalStateException("${mode.label} is active: Cloudflare Workers AI requires Online Allowed mode.")
            )
        }
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter an image prompt first."))
        }
        val accountId = getAccountId()
        val apiToken = getApiToken()
        if (accountId.isBlank() || apiToken.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Save both your Cloudflare Account ID and API Token in Keystore first.")
            )
        }

        val spec = supportedModels.firstOrNull { it.id == modelId } ?: supportedModels.first()
        val started = System.currentTimeMillis()
        val endpoint = (baseUrlOverride ?: "https://api.cloudflare.com/client/v4") +
            "/accounts/$accountId/ai/run/${spec.id}"

        val payload = JSONObject().apply {
            put("prompt", cleanPrompt)
            if (negativePrompt.isNotBlank()) put("negative_prompt", negativePrompt.trim())
            put("num_steps", steps.coerceIn(1, 25))
            put("width", width.coerceIn(256, 1024))
            put("height", height.coerceIn(256, 1024))
        }

        val req = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiToken")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return@withContext try {
            client.newCall(req).execute().use { resp ->
                val rawBytes = resp.body?.bytes() ?: ByteArray(0)
                val latency = System.currentTimeMillis() - started
                if (!resp.isSuccessful) {
                    val errText = DiagnosticRedactor.redact(String(rawBytes, Charsets.UTF_8)).take(280)
                    recordUsage(spec.id, 0L, latency, false)
                    return@withContext Result.failure(
                        IllegalStateException("Cloudflare HTTP ${resp.code}: $errText")
                    )
                }

                val imageBytes = extractImageBytes(
                    contentType = resp.header("Content-Type").orEmpty(),
                    rawBytes = rawBytes
                ).getOrElse { err ->
                    recordUsage(spec.id, 0L, latency, false)
                    return@withContext Result.failure(err)
                }

                val outDir = File(context.filesDir, "generated_images").apply { mkdirs() }
                val outFile = File(outDir, "heading_cf_${System.currentTimeMillis()}.png")
                outFile.writeBytes(imageBytes)
                recordUsage(spec.id, spec.estimatedNeurons, latency, true)

                Result.success(
                    GeneratedImageResult(
                        filePath = outFile.absolutePath,
                        modelId = spec.id,
                        prompt = cleanPrompt,
                        width = width,
                        height = height,
                        estimatedNeurons = spec.estimatedNeurons,
                        latencyMs = latency
                    )
                )
            }
        } catch (t: Throwable) {
            val latency = System.currentTimeMillis() - started
            recordUsage(spec.id, 0L, latency, false)
            Result.failure(IllegalStateException(DiagnosticRedactor.redact(t.message ?: "Image generation failed")))
        }
    }

    fun saveToGallery(imagePath: String, displayName: String = "HEADING_AI_${System.currentTimeMillis()}.png"): Result<Uri> {
        return runCatching {
            val file = File(imagePath)
            require(file.exists()) { "Generated image file not found." }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/HEADING_AI")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to create MediaStore gallery entry.")
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } ?: throw IllegalStateException("Unable to open gallery output stream.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }
    }

    private suspend fun recordUsage(modelId: String, neurons: Long, latencyMs: Long, success: Boolean) {
        runCatching {
            usageDao?.insert(
                UsageRecordEntity(
                    providerId = "cloudflare",
                    modelId = modelId,
                    operationType = "IMAGE",
                    tokensOrNeurons = neurons,
                    latencyMs = latencyMs,
                    success = success
                )
            )
        }
    }

    companion object {
        const val KEY_API_TOKEN = "cloudflare"
        const val KEY_ACCOUNT_ID = "cloudflare_account"
        const val DEFAULT_MODEL_ID = "@cf/black-forest-labs/flux-1-schnell"
        const val DAILY_FREE_NEURON_LIMIT = 10_000L

        val supportedModels = listOf(
            CloudflareImageModelSpec("@cf/black-forest-labs/flux-1-schnell", "FLUX.1 Schnell (Fast)", 4, 180L),
            CloudflareImageModelSpec("@cf/bytedance/stable-diffusion-xl-lightning", "SDXL Lightning", 4, 140L),
            CloudflareImageModelSpec("@cf/stabilityai/stable-diffusion-xl-base-1.0", "SDXL Base 1.0", 20, 280L),
            CloudflareImageModelSpec("@cf/leonardo/lucid-origin", "Leonardo Lucid Origin", 20, 320L)
        )

        fun extractImageBytes(contentType: String, rawBytes: ByteArray): Result<ByteArray> {
            if (rawBytes.isEmpty()) return Result.failure(IllegalStateException("Empty image response"))
            val lowerCt = contentType.lowercase()
            if (lowerCt.contains("image/") || (rawBytes.size >= 4 && rawBytes[0] == 0x89.toByte() && rawBytes[1] == 0x50.toByte())) {
                return Result.success(rawBytes)
            }
            return runCatching {
                val root = JSONObject(String(rawBytes, Charsets.UTF_8))
                val b64 = root.optJSONObject("result")?.optString("image").orEmpty()
                    .ifBlank { root.optString("image") }
                if (b64.isBlank()) throw IllegalStateException("Cloudflare JSON response missing result.image")
                Base64.decode(b64, Base64.DEFAULT)
            }
        }
    }
}
