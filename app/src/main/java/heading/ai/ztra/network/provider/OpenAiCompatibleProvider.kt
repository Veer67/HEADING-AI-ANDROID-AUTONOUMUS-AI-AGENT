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

class OpenAiCompatibleProvider(
    override val providerId: String,
    override val displayName: String,
    private val baseUrl: String,
    private val defaultModels: List<ProviderModel>,
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        supportsStreaming = true,
        supportsVision = defaultModels.any { it.supportsVision },
        supportsVoiceLive = false,
        supportsTools = true
    ),
    private val extraHeaders: Map<String, String> = emptyMap(),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) : AiProvider {

    private val gson = GsonBuilder().disableHtmlEscaping().create()

    override fun getModels(): List<ProviderModel> = defaultModels

    override suspend fun testConnection(apiKey: String): ProviderHealth =
        testConnection(apiKey, ProviderProxyConfig())

    override suspend fun testConnection(apiKey: String, proxyConfig: ProviderProxyConfig): ProviderHealth =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank() && !proxyConfig.isActive) {
                return@withContext ProviderHealth(providerId, false, "Missing API Key", errorMessage = "Enter an API key for $displayName")
            }
            val start = System.currentTimeMillis()
            try {
                val (targetUrl, proxyHeaders) = proxyConfig.resolveEndpoint("$baseUrl/models", providerId)
                val builder = Request.Builder().url(targetUrl).get()
                if (apiKey.isNotBlank()) builder.addHeader("Authorization", "Bearer $apiKey")
                extraHeaders.forEach { (k, v) -> builder.addHeader(k, v) }
                proxyHeaders.forEach { (k, v) -> builder.addHeader(k, v) }
                ProviderHttpSupport.executeCancellable(client, builder.build()).use { resp ->
                    val latency = System.currentTimeMillis() - start
                    if (resp.isSuccessful) {
                        val suffix = if (proxyConfig.isActive) " via Proxy" else ""
                        ProviderHealth(providerId, true, "Connected$suffix (${latency} ms)", latencyMs = latency)
                    } else {
                        ProviderHealth(providerId, false, "HTTP ${resp.code}", latencyMs = latency, errorMessage = "$displayName rejected request (${resp.code})")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProviderHealth(providerId, false, "Network Error", errorMessage = e.message)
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
                return@withContext Result.failure(IllegalArgumentException("$displayName API key is required"))
            }

            val messagesArray = JsonArray()
            for (msg in messages) {
                messagesArray.add(buildMessageJson(msg))
            }

            val rootJson = JsonObject().apply {
                addProperty("model", model)
                add("messages", messagesArray)
                addProperty("temperature", 0.7)
            }

            val (targetUrl, proxyHeaders) = proxyConfig.resolveEndpoint("$baseUrl/chat/completions", providerId)
            val requestBody = gson.toJson(rootJson).toRequestBody("application/json".toMediaType())
            val reqBuilder = Request.Builder()
                .url(targetUrl)
                .addHeader("Content-Type", "application/json")
                .post(requestBody)
            if (apiKey.isNotBlank()) reqBuilder.addHeader("Authorization", "Bearer $apiKey")
            extraHeaders.forEach { (k, v) -> reqBuilder.addHeader(k, v) }
            proxyHeaders.forEach { (k, v) -> reqBuilder.addHeader(k, v) }

            ProviderHttpSupport.executeCancellable(client, reqBuilder.build()).use { response ->
                val body = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("$displayName error ${response.code}"))
                }
                val respObj = gson.fromJson(body, JsonObject::class.java)
                val choices = respObj.getAsJsonArray("choices")
                if (choices != null && choices.size() > 0) {
                    val message = choices[0].asJsonObject.getAsJsonObject("message")
                    val content = message.get("content").asString
                    Result.success(content)
                } else {
                    Result.failure(Exception("No choice returned by $displayName"))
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
                return@withContext Result.failure(IllegalArgumentException("$displayName API key is required"))
            }

            val messagesArray = JsonArray()
            for (msg in messages) {
                messagesArray.add(buildMessageJson(msg))
            }

            val rootJson = JsonObject().apply {
                addProperty("model", model)
                add("messages", messagesArray)
                addProperty("stream", true)
            }

            val (targetUrl, proxyHeaders) = proxyConfig.resolveEndpoint("$baseUrl/chat/completions", providerId)
            val requestBody = gson.toJson(rootJson).toRequestBody("application/json".toMediaType())
            val reqBuilder = Request.Builder()
                .url(targetUrl)
                .addHeader("Content-Type", "application/json")
                .post(requestBody)
            if (apiKey.isNotBlank()) reqBuilder.addHeader("Authorization", "Bearer $apiKey")
            extraHeaders.forEach { (k, v) -> reqBuilder.addHeader(k, v) }
            proxyHeaders.forEach { (k, v) -> reqBuilder.addHeader(k, v) }

            ProviderHttpSupport.executeCancellable(client, reqBuilder.build()).use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("$displayName stream error ${response.code}"))
                }
                val full = StringBuilder()
                val body = response.body ?: return@withContext Result.failure(Exception("Empty stream body"))
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String? = reader.readLine()
                    while (line != null) {
                        currentCoroutineContext().ensureActive()
                        val trimmed = line.trim()
                        if (trimmed.startsWith("data:")) {
                            val data = trimmed.removePrefix("data:").trim()
                            if (data == "[DONE]") break
                            try {
                                val chunk = gson.fromJson(data, JsonObject::class.java)
                                val choices = chunk.getAsJsonArray("choices")
                                if (choices != null && choices.size() > 0) {
                                    val delta = choices[0].asJsonObject.getAsJsonObject("delta")
                                    val tok = delta?.get("content")?.takeIf { !it.isJsonNull }?.asString
                                    if (!tok.isNullOrEmpty()) {
                                        full.append(tok)
                                        onToken(tok)
                                    }
                                }
                            } catch (_: Exception) {
                            }
                        }
                        line = reader.readLine()
                    }
                }
                Result.success(full.toString())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildMessageJson(msg: ProviderMessage): JsonObject {
        return JsonObject().apply {
            addProperty("role", msg.role)
            if (!msg.imageBase64.isNullOrBlank()) {
                val parts = JsonArray().apply {
                    if (msg.content.isNotBlank()) {
                        add(JsonObject().apply {
                            addProperty("type", "text")
                            addProperty("text", msg.content)
                        })
                    }
                    add(JsonObject().apply {
                        addProperty("type", "image_url")
                        add("image_url", JsonObject().apply {
                            addProperty("url", "data:${msg.imageMimeType ?: "image/jpeg"};base64,${msg.imageBase64}")
                        })
                    })
                }
                add("content", parts)
            } else {
                addProperty("content", msg.content)
            }
        }
    }
}
