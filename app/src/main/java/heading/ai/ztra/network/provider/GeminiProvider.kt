package heading.ai.ztra.network.provider

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
    private val gson = GsonBuilder().disableHtmlEscaping().create()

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

    override suspend fun testConnection(apiKey: String): ProviderHealth =
        testConnection(apiKey, ProviderProxyConfig())

    override suspend fun testConnection(apiKey: String, proxyConfig: ProviderProxyConfig): ProviderHealth =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank() && !proxyConfig.isActive) {
                return@withContext ProviderHealth(providerId, false, "Missing API Key", errorMessage = "Enter a Gemini API key first")
            }
            val start = System.currentTimeMillis()
            try {
                val (targetUrl, proxyHeaders) = proxyConfig.resolveEndpoint(
                    "https://generativelanguage.googleapis.com/v1beta/models",
                    providerId
                )
                val reqBuilder = Request.Builder().url(targetUrl).get()
                if (apiKey.isNotBlank()) reqBuilder.header("x-goog-api-key", apiKey)
                proxyHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
                ProviderHttpSupport.executeCancellable(client, reqBuilder.build()).use { resp ->
                    val latency = System.currentTimeMillis() - start
                    if (resp.isSuccessful) {
                        val suffix = if (proxyConfig.isActive) " via Proxy" else ""
                        ProviderHealth(providerId, true, "Connected$suffix (${latency} ms)", latencyMs = latency)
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
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProviderHealth(providerId, false, "Network Error", errorMessage = e.message ?: "Unable to reach Gemini API")
            }
        }

    override suspend fun sendMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String
    ): Result<String> = sendMessage(model, messages, apiKey, ProviderProxyConfig())

    override suspend fun sendMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String,
        proxyConfig: ProviderProxyConfig
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (apiKey.isBlank() && !proxyConfig.isActive) {
                return@withContext Result.failure(IllegalArgumentException("Gemini API key is required"))
            }
            val resolvedModel = normalizeRestModel(model)
            val rootJson = buildRequestPayload(messages)
            val directUrl = "https://generativelanguage.googleapis.com/v1beta/models/$resolvedModel:generateContent"
            val (targetUrl, proxyHeaders) = proxyConfig.resolveEndpoint(directUrl, providerId)
            val requestBody = gson.toJson(rootJson).toRequestBody("application/json".toMediaType())

            val reqBuilder = Request.Builder().url(targetUrl).post(requestBody)
            if (apiKey.isNotBlank()) reqBuilder.header("x-goog-api-key", apiKey)
            proxyHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

            ProviderHttpSupport.executeCancellable(client, reqBuilder.build()).use { response ->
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun streamMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String,
        onToken: (String) -> Unit
    ): Result<String> = streamMessage(model, messages, apiKey, ProviderProxyConfig(), onToken)

    override suspend fun streamMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String,
        proxyConfig: ProviderProxyConfig,
        onToken: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (apiKey.isBlank() && !proxyConfig.isActive) {
                return@withContext Result.failure(IllegalArgumentException("Gemini API key is required"))
            }
            val resolvedModel = normalizeRestModel(model)
            val rootJson = buildRequestPayload(messages)
            val directUrl = "https://generativelanguage.googleapis.com/v1beta/models/$resolvedModel:streamGenerateContent?alt=sse"
            val (targetUrl, proxyHeaders) = proxyConfig.resolveEndpoint(directUrl, providerId)
            val requestBody = gson.toJson(rootJson).toRequestBody("application/json".toMediaType())

            val reqBuilder = Request.Builder().url(targetUrl).post(requestBody)
            if (apiKey.isNotBlank()) reqBuilder.header("x-goog-api-key", apiKey)
            proxyHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

            ProviderHttpSupport.executeCancellable(client, reqBuilder.build()).use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(normalizeHttpError(response.code)))
                }
                val body = response.body ?: return@withContext Result.failure(Exception("Empty SSE body"))
                val full = StringBuilder()
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String? = reader.readLine()
                    while (line != null) {
                        currentCoroutineContext().ensureActive()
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
        } catch (e: CancellationException) {
            throw e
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
                val partsArray = JsonArray().apply {
                    if (msg.content.isNotBlank()) {
                        add(JsonObject().apply { addProperty("text", msg.content) })
                    }
                    if (!msg.imageBase64.isNullOrBlank()) {
                        add(JsonObject().apply {
                            add("inlineData", JsonObject().apply {
                                addProperty("mimeType", msg.imageMimeType ?: "image/jpeg")
                                addProperty("data", msg.imageBase64)
                            })
                        })
                    }
                }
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
