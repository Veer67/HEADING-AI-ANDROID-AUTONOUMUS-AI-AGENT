package heading.ai.ztra.audio

import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.network.provider.ProviderHttpSupport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

enum class ElevenLabsModel(val modelId: String, val label: String, val summary: String) {
    FLASH_V2_5("eleven_flash_v2_5", "Flash v2.5", "Low-latency streaming (~75ms) English & Hindi"),
    MULTILINGUAL_V2("eleven_multilingual_v2", "Multilingual v2", "Expressive speech across 29 languages");

    companion object {
        fun fromId(raw: String?): ElevenLabsModel =
            entries.firstOrNull { it.modelId.equals(raw?.trim(), ignoreCase = true) } ?: FLASH_V2_5
    }
}

data class ElevenLabsSubscriptionStatus(
    val tier: String,
    val characterCount: Int,
    val characterLimit: Int,
    val canUseInstantVoiceCloning: Boolean,
    val statusNote: String,
    val nextCharacterResetUnix: Long = 0L
) {
    val remainingCharacters: Int
        get() = (characterLimit - characterCount).coerceAtLeast(0)

    val usageFraction: Float
        get() = if (characterLimit > 0) (characterCount.toFloat() / characterLimit.toFloat()).coerceIn(0f, 1f) else 0f
}

data class ElevenLabsVoiceSummary(
    val voiceId: String,
    val name: String,
    val category: String,
    val previewUrl: String = ""
)

data class VoiceSampleValidation(
    val valid: Boolean,
    val reason: String
)

/**
 * Modular BYOK ElevenLabs API adapter (https://api.elevenlabs.io/v1).
 * Security & Ethics invariants:
 * - Zero hardcoded keys; caller supplies key from Keystore-backed SecretStorage.
 * - Never runs in OFFLINE_ONLY or LAN_ONLY mode.
 * - Enforces explicit upload consent & >= 10s sample validation before Instant Voice Cloning.
 * - Transparently discloses paid Starter+ plan requirement for `/v1/voices/add`.
 */
class ElevenLabsVoiceClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build(),
    private val baseUrl: String = BASE_URL
) {
    companion object {
        const val BASE_URL = "https://api.elevenlabs.io/v1"
        const val DEFAULT_VOICE_ID = "21m00Tcm4TlvDq8ikWAM" // Rachel (standard public ElevenLabs preset)
        const val MIN_SAMPLE_DURATION_SEC = 10
        const val MAX_SAMPLE_BYTES = 10L * 1024L * 1024L
        private val VOICE_ID_REGEX = Regex("^[A-Za-z0-9_-]{4,64}$")
    }

    fun validateSampleForCloning(
        durationSec: Int,
        sizeBytes: Long,
        explicitConsentConfirmed: Boolean
    ): VoiceSampleValidation {
        if (!explicitConsentConfirmed) {
            return VoiceSampleValidation(
                valid = false,
                reason = "Explicit consent is required: you must confirm this is your own or explicitly authorized voice before uploading."
            )
        }
        if (durationSec < MIN_SAMPLE_DURATION_SEC) {
            return VoiceSampleValidation(
                valid = false,
                reason = "Sample too short (${durationSec}s). At least ${MIN_SAMPLE_DURATION_SEC}s of clean speech is required for cloning."
            )
        }
        if (sizeBytes <= 1024L) {
            return VoiceSampleValidation(false, "Audio sample file is empty or corrupted.")
        }
        if (sizeBytes > MAX_SAMPLE_BYTES) {
            return VoiceSampleValidation(false, "Audio sample exceeds 10 MB size limit.")
        }
        return VoiceSampleValidation(true, "Sample validated (${durationSec}s, ${sizeBytes / 1024} KB)")
    }

    suspend fun fetchSubscriptionStatus(
        apiKey: String,
        networkMode: NetworkMode
    ): Result<ElevenLabsSubscriptionStatus> = withContext(Dispatchers.IO) {
        if (networkMode == NetworkMode.OFFLINE_ONLY || networkMode == NetworkMode.LAN_ONLY) {
            return@withContext Result.failure(IllegalStateException("Blocked by ${networkMode.label}"))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key not configured"))
        }
        try {
            val req = Request.Builder()
                .url("$baseUrl/user/subscription")
                .header("xi-api-key", apiKey.trim())
                .get()
                .build()
            ProviderHttpSupport.executeCancellable(httpClient, req).use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}: ${extractError(bodyStr)}"))
                }
                val json = JSONObject(bodyStr)
                val tier = json.optString("tier", "free")
                val used = json.optInt("character_count", 0)
                val limit = json.optInt("character_limit", 10000)
                val resetUnix = json.optLong("next_character_count_reset_unix", 0L)
                val remaining = (limit - used).coerceAtLeast(0)
                val ivcAllowed = !tier.equals("free", ignoreCase = true)
                val note = if (ivcAllowed) {
                    "Plan '$tier': $remaining / $limit credits left ($used used) • Cloning enabled"
                } else {
                    "Free plan: $remaining / $limit credits left ($used used) • Cloning needs Starter+"
                }
                Result.success(
                    ElevenLabsSubscriptionStatus(
                        tier = tier,
                        characterCount = used,
                        characterLimit = limit,
                        canUseInstantVoiceCloning = ivcAllowed,
                        statusNote = note,
                        nextCharacterResetUnix = resetUnix
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun lookupVoiceById(
        apiKey: String,
        voiceId: String,
        networkMode: NetworkMode
    ): Result<ElevenLabsVoiceSummary> = withContext(Dispatchers.IO) {
        if (networkMode == NetworkMode.OFFLINE_ONLY || networkMode == NetworkMode.LAN_ONLY) {
            return@withContext Result.failure(IllegalStateException("Blocked by ${networkMode.label}"))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key not configured"))
        }
        val cleanVoiceId = voiceId.trim()
        if (!VOICE_ID_REGEX.matches(cleanVoiceId)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid ElevenLabs Voice ID (letters/numbers, 4-64 chars)"))
        }
        try {
            val req = Request.Builder()
                .url("$baseUrl/voices/$cleanVoiceId")
                .header("xi-api-key", apiKey.trim())
                .get()
                .build()
            ProviderHttpSupport.executeCancellable(httpClient, req).use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}: ${extractError(bodyStr)}"))
                }
                val item = JSONObject(bodyStr)
                val resolvedId = item.optString("voice_id").ifBlank { cleanVoiceId }
                val name = item.optString("name").ifBlank { resolvedId }
                val category = item.optString("category", "custom")
                val previewUrl = item.optString("preview_url", "")
                Result.success(
                    ElevenLabsVoiceSummary(
                        voiceId = resolvedId,
                        name = name,
                        category = category,
                        previewUrl = previewUrl
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listVoices(
        apiKey: String,
        networkMode: NetworkMode
    ): Result<List<ElevenLabsVoiceSummary>> = withContext(Dispatchers.IO) {
        if (networkMode == NetworkMode.OFFLINE_ONLY || networkMode == NetworkMode.LAN_ONLY) {
            return@withContext Result.failure(IllegalStateException("Blocked by ${networkMode.label}"))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key not configured"))
        }
        try {
            val req = Request.Builder()
                .url("$baseUrl/voices")
                .header("xi-api-key", apiKey.trim())
                .get()
                .build()
            ProviderHttpSupport.executeCancellable(httpClient, req).use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}: ${extractError(bodyStr)}"))
                }
                val arr = JSONObject(bodyStr).optJSONArray("voices")
                val out = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            add(
                                ElevenLabsVoiceSummary(
                                    voiceId = item.optString("voice_id"),
                                    name = item.optString("name"),
                                    category = item.optString("category", "custom"),
                                    previewUrl = item.optString("preview_url", "")
                                )
                            )
                        }
                    }
                }
                Result.success(out)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createClonedVoice(
        apiKey: String,
        voiceName: String,
        description: String,
        sampleFile: File,
        durationSec: Int,
        explicitConsentConfirmed: Boolean,
        networkMode: NetworkMode
    ): Result<ElevenLabsVoiceSummary> = withContext(Dispatchers.IO) {
        if (networkMode == NetworkMode.OFFLINE_ONLY || networkMode == NetworkMode.LAN_ONLY) {
            return@withContext Result.failure(IllegalStateException("Blocked by ${networkMode.label}"))
        }
        val check = validateSampleForCloning(durationSec, sampleFile.length(), explicitConsentConfirmed)
        if (!check.valid) {
            return@withContext Result.failure(IllegalArgumentException(check.reason))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key not configured"))
        }
        try {
            val mime = when {
                sampleFile.name.endsWith(".mp3", true) -> "audio/mpeg"
                sampleFile.name.endsWith(".m4a", true) -> "audio/mp4"
                else -> "audio/wav"
            }
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("name", voiceName.trim().take(60))
                .addFormDataPart("description", description.trim().take(200))
                .addFormDataPart(
                    "files",
                    sampleFile.name,
                    sampleFile.asRequestBody(mime.toMediaTypeOrNull())
                )
                .build()

            val req = Request.Builder()
                .url("$baseUrl/voices/add")
                .header("xi-api-key", apiKey.trim())
                .post(multipart)
                .build()

            ProviderHttpSupport.executeCancellable(httpClient, req).use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}: ${extractError(bodyStr)}"))
                }
                val json = JSONObject(bodyStr)
                val voiceId = json.optString("voice_id")
                if (voiceId.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Server did not return a voice_id"))
                }
                Result.success(ElevenLabsVoiceSummary(voiceId, voiceName.trim(), "cloned"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Streams signed 16-bit LE 24kHz mono PCM directly from `/v1/text-to-speech/{voice_id}/stream`
     * so audio frames feed straight into [AudioPlayer] with low latency and immediate coroutine cancellation.
     */
    suspend fun streamSpeechAudio(
        apiKey: String,
        voiceId: String,
        text: String,
        modelId: String = ElevenLabsModel.FLASH_V2_5.modelId,
        networkMode: NetworkMode,
        onPcmChunk: (ByteArray) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (networkMode == NetworkMode.OFFLINE_ONLY || networkMode == NetworkMode.LAN_ONLY) {
            return@withContext Result.failure(IllegalStateException("Blocked by ${networkMode.label}"))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key not configured"))
        }
        val cleanText = text.trim().take(2500)
        if (cleanText.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Speech text cannot be blank"))
        }
        val cleanVoiceId = voiceId.trim().ifBlank { DEFAULT_VOICE_ID }
        try {
            val payload = JSONObject().apply {
                put("text", cleanText)
                put("model_id", ElevenLabsModel.fromId(modelId).modelId)
            }.toString()
            val req = Request.Builder()
                .url("$baseUrl/text-to-speech/$cleanVoiceId/stream?output_format=pcm_24000")
                .header("xi-api-key", apiKey.trim())
                .header("Accept", "audio/pcm")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                .build()

            ProviderHttpSupport.executeCancellable(httpClient, req).use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    return@withContext Result.failure(
                        IllegalStateException("ElevenLabs stream HTTP ${resp.code}: ${extractError(errBody)}")
                    )
                }
                val stream = resp.body?.byteStream()
                    ?: return@withContext Result.failure(IllegalStateException("Empty ElevenLabs audio stream"))
                var totalBytes = 0
                val buffer = ByteArray(4096)
                stream.use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        onPcmChunk(buffer.copyOf(read))
                    }
                }
                if (totalBytes == 0) {
                    return@withContext Result.failure(IllegalStateException("ElevenLabs returned zero audio bytes"))
                }
                Result.success(totalBytes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun synthesizeSpeechMp3(
        apiKey: String,
        voiceId: String,
        text: String,
        networkMode: NetworkMode,
        modelId: String = ElevenLabsModel.MULTILINGUAL_V2.modelId
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (networkMode == NetworkMode.OFFLINE_ONLY || networkMode == NetworkMode.LAN_ONLY) {
            return@withContext Result.failure(IllegalStateException("Blocked by ${networkMode.label}"))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key not configured"))
        }
        val cleanVoiceId = voiceId.trim().ifBlank { DEFAULT_VOICE_ID }
        try {
            val payload = JSONObject().apply {
                put("text", text.take(2500))
                put("model_id", ElevenLabsModel.fromId(modelId).modelId)
            }.toString()
            val req = Request.Builder()
                .url("$baseUrl/text-to-speech/$cleanVoiceId")
                .header("xi-api-key", apiKey.trim())
                .header("Accept", "audio/mpeg")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                .build()
            ProviderHttpSupport.executeCancellable(httpClient, req).use { resp ->
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                if (!resp.isSuccessful || bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("TTS failed: HTTP ${resp.code}"))
                }
                Result.success(bytes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractError(body: String): String {
        return try {
            val obj = JSONObject(body)
            obj.optJSONObject("detail")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: body.take(180)
        } catch (_: Exception) {
            body.take(180)
        }
    }
}
