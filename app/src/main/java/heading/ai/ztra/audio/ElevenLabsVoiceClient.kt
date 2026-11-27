package heading.ai.ztra.audio

import heading.ai.ztra.data.preferences.NetworkMode
import kotlinx.coroutines.Dispatchers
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

data class ElevenLabsSubscriptionStatus(
    val tier: String,
    val characterCount: Int,
    val characterLimit: Int,
    val canUseInstantVoiceCloning: Boolean,
    val statusNote: String
)

data class ElevenLabsVoiceSummary(
    val voiceId: String,
    val name: String,
    val category: String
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
        .build()
) {
    companion object {
        const val BASE_URL = "https://api.elevenlabs.io/v1"
        const val MIN_SAMPLE_DURATION_SEC = 10
        const val MAX_SAMPLE_BYTES = 10L * 1024L * 1024L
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
                .url("$BASE_URL/user/subscription")
                .header("xi-api-key", apiKey.trim())
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}: ${extractError(bodyStr)}"))
                }
                val json = JSONObject(bodyStr)
                val tier = json.optString("tier", "free")
                val used = json.optInt("character_count", 0)
                val limit = json.optInt("character_limit", 10000)
                val ivcAllowed = !tier.equals("free", ignoreCase = true)
                val note = if (ivcAllowed) {
                    "Plan '$tier': $used / $limit chars used • Instant Voice Cloning enabled"
                } else {
                    "Free plan detected ($used / $limit chars). ElevenLabs Instant Voice Cloning requires a paid Starter+ plan."
                }
                Result.success(
                    ElevenLabsSubscriptionStatus(
                        tier = tier,
                        characterCount = used,
                        characterLimit = limit,
                        canUseInstantVoiceCloning = ivcAllowed,
                        statusNote = note
                    )
                )
            }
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
                .url("$BASE_URL/voices")
                .header("xi-api-key", apiKey.trim())
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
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
                                    category = item.optString("category", "custom")
                                )
                            )
                        }
                    }
                }
                Result.success(out)
            }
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
                .url("$BASE_URL/voices/add")
                .header("xi-api-key", apiKey.trim())
                .post(multipart)
                .build()

            httpClient.newCall(req).execute().use { resp ->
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
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun synthesizeSpeechMp3(
        apiKey: String,
        voiceId: String,
        text: String,
        networkMode: NetworkMode
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (networkMode == NetworkMode.OFFLINE_ONLY || networkMode == NetworkMode.LAN_ONLY) {
            return@withContext Result.failure(IllegalStateException("Blocked by ${networkMode.label}"))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key not configured"))
        }
        try {
            val payload = JSONObject().apply {
                put("text", text.take(2500))
                put("model_id", "eleven_multilingual_v2")
            }.toString()
            val req = Request.Builder()
                .url("$BASE_URL/text-to-speech/$voiceId")
                .header("xi-api-key", apiKey.trim())
                .header("Accept", "audio/mpeg")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                if (!resp.isSuccessful || bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("TTS failed: HTTP ${resp.code}"))
                }
                Result.success(bytes)
            }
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
