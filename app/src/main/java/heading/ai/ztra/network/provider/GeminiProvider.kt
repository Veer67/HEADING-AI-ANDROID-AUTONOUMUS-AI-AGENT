package heading.ai.ztra.network.provider

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class GeminiProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) : AiProvider {

    override val providerId: String = "gemini"
    override val displayName: String = "Google Gemini"
    override val capabilities = ProviderCapabilities(
        supportsStreaming = true,
        supportsVision = true,
        supportsVoiceLive = true, // Bidirectional voice uses GeminiLiveWebSocket
        supportsTools = true
    )
    private val restCapabilities = ProviderCapabilities(
        supportsStreaming = true,
        supportsVision = true,
        supportsVoiceLive = false,
        supportsTools = true
    )
    private val gson = Gson()

    override fun getModels(): List<ProviderModel> = listOf(
        ProviderModel(
            id = "gemini-2.5-flash",
            displayName = "Gemini 2.5 Flash (Fast & Balanced)",
            providerId = providerId,
            supportsVision = true,
            contextWindow = 1048576,
            capabilities = restCapabilities
        ),
        ProviderModel(
            id = "gemini-2.5-pro",
            displayName = "Gemini 2.5 Pro (Deep Reasoning)",
            providerId = providerId,
            supportsVision = true,
            contextWindow = 1048576,
            capabilities = restCapabilities
        ),
        ProviderModel(
            id = "gemini-2.0-flash",
            displayName = "Gemini 2.0 Flash (Legacy REST)",
            providerId = providerId,
            supportsVision = true,
            contextWindow = 1048576,
            capabilities = restCapabilities
        )
    )

    override suspend fun testConnection(apiKey: String): ProviderHealth = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ProviderHealth(providerId, false, "Missing API Key", errorMessage = "Enter a Gemini API key first")
        }
        val start = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey")
                .get()
                .build()
            client.newCall(request).execute().use { resp ->
                val latency = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    ProviderHealth(providerId, true, "Connected (${latency} ms)", latencyMs = latency)
                } else {
                    ProviderHealth(
                        providerId,
                        false,
                        "HTTP ${resp.code}",
                        latencyMs = latency,
                        errorMessage = normalizeHttpError(resp.code)
                    )
                }
            }
        } catch (e: Exception) {
            ProviderHealth(providerId, false, "Network Error", errorMessage = e.message ?: "Unable to reach Gemini API")
        }
    }

    override suspend fun sendMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (apiKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Gemini API key is required"))
            }
            val resolvedModel = normalizeRestModel(model)
            val rootJson = buildRequestPayload(messages)
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$resolvedModel:generateContent?key=$apiKey"
            val requestBody = gson.toJson(rootJson).toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url(url)
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(normalizeHttpError(response.code)))
                }
                val text = extractCandidateText(body)
                if (text != null) {
                    Result.success(text)
                } else {
                    Result.failure(Exception("No candidate text returned by Gemini ($resolvedModel)"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun streamMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String,
        onToken: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (apiKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Gemini API key is required"))
            }
            val resolvedModel = normalizeRestModel(model)
            val rootJson = buildRequestPayload(messages)
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$resolvedModel:streamGenerateContent?alt=sse&key=$apiKey"
            val requestBody = gson.toJson(rootJson).toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url(url)
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(normalizeHttpError(response.code)))
                }
                val body = response.body ?: return@withContext Result.failure(Exception("Empty SSE body"))
                val full = StringBuilder()
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String? = reader.readLine()
                    while (line != null) {
                        val trimmed = line.trim()
                        if (trimmed.startsWith("data:")) {
                            val data = trimmed.removePrefix("data:").trim()
                            if (data.isNotEmpty() && data != "[DONE]") {
                                val chunkText = extractCandidateText(data)
                                if (!chunkText.isNullOrEmpty()) {
                                    full.append(chunkText)
                                    onToken(chunkText)
                                }
                            }
                        }
                        line = reader.readLine()
                    }
                }
                if (full.isNotEmpty()) {
                    Result.success(full.toString())
                } else {
                    Result.failure(Exception("Stream completed with empty response"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildRequestPayload(messages: List<ProviderMessage>): JsonObject {
        val systemParts = mutableListOf<String>()
        val contentsArray = JsonArray()
        for (msg in messages) {
            if (msg.role == "system") {
                if (msg.content.isNotBlank()) systemParts.add(msg.content)
            } else {
                val role = if (msg.role == "assistant") "model" else "user"
                val partObj = JsonObject().apply { addProperty("text", msg.content) }
                val partsArray = JsonArray().apply { add(partObj) }
                val contentObj = JsonObject().apply {
                    addProperty("role", role)
                    add("parts", partsArray)
                }
                contentsArray.add(contentObj)
            }
        }
        return JsonObject().apply {
            add("contents", contentsArray)
            if (systemParts.isNotEmpty()) {
                val sysPart = JsonObject().apply { addProperty("text", systemParts.joinToString("\n\n")) }
                val sysParts = JsonArray().apply { add(sysPart) }
                add("systemInstruction", JsonObject().apply { add("parts", sysParts) })
            }
        }
    }

    private fun extractCandidateText(rawJson: String): String? {
        return try {
            val respObj = gson.fromJson(rawJson, JsonObject::class.java) ?: return null
            val candidates = respObj.getAsJsonArray("candidates") ?: return null
            if (candidates.size() == 0) return null
            val candidate = candidates[0].asJsonObject
            val content = candidate.getAsJsonObject("content") ?: return null
            val parts = content.getAsJsonArray("parts") ?: return null
            buildString {
                for (i in 0 until parts.size()) {
                    val t = parts[i].asJsonObject.get("text")?.takeIf { !it.isJsonNull }?.asString
                    if (!t.isNullOrEmpty()) append(t)
                }
            }.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun normalizeRestModel(model: String): String {
        val clean = model.trim().removePrefix("models/")
        if (clean.isBlank() || clean.contains("live") || clean.contains("native-audio")) {
            return "gemini-2.5-flash"
        }
        return clean
    }

    private fun normalizeHttpError(code: Int): String = when (code) {
        401, 403 -> "Authentication rejected ($code): check your Gemini API key permissions"
        404 -> "Model not found (404): select a supported REST Gemini model"
        429 -> "Rate limit / quota exceeded (429): retry after cooldown or switch provider manually"
        in 500..599 -> "Gemini service unavailable (HTTP $code)"
        else -> "Gemini HTTP error $code"
    }
}
