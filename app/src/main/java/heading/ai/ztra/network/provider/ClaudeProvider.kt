package heading.ai.ztra.network.provider

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class ClaudeProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) : AiProvider {

    override val providerId: String = "claude"
    override val displayName: String = "Anthropic Claude"
    override val capabilities = ProviderCapabilities(
        supportsStreaming = true,
        supportsVision = true,
        supportsVoiceLive = false,
        supportsTools = true
    )
    private val gson = GsonBuilder().disableHtmlEscaping().create()

    override fun getModels(): List<ProviderModel> = listOf(
        ProviderModel("claude-3-5-sonnet-20241022", "Claude 3.5 Sonnet", providerId, supportsVision = true, contextWindow = 200000, capabilities = capabilities),
        ProviderModel("claude-3-5-haiku-20241022", "Claude 3.5 Haiku", providerId, supportsVision = false, contextWindow = 200000, capabilities = capabilities)
    )

    override suspend fun testConnection(apiKey: String): ProviderHealth =
        testConnection(apiKey, ProviderProxyConfig())

    override suspend fun testConnection(apiKey: String, proxyConfig: ProviderProxyConfig): ProviderHealth =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank() && !proxyConfig.isActive) {
                return@withContext ProviderHealth(providerId, false, "Missing API Key", errorMessage = "Enter a Claude API key first")
            }
            val start = System.currentTimeMillis()
            try {
                val (targetUrl, proxyHeaders) = proxyConfig.resolveEndpoint("https://api.anthropic.com/v1/models", providerId)
                val reqBuilder = Request.Builder()
                    .url(targetUrl)
                    .addHeader("anthropic-version", "2023-06-01")
                    .get()
                if (apiKey.isNotBlank()) reqBuilder.addHeader("x-api-key", apiKey)
                proxyHeaders.forEach { (k, v) -> reqBuilder.addHeader(k, v) }
                ProviderHttpSupport.executeCancellable(client, reqBuilder.build()).use { resp ->
                    val latency = System.currentTimeMillis() - start
                    if (resp.isSuccessful) {
                        val suffix = if (proxyConfig.isActive) " via Proxy" else ""
                        ProviderHealth(providerId, true, "Connected$suffix (${latency} ms)", latencyMs = latency)
                    } else {
                        ProviderHealth(providerId, false, "HTTP ${resp.code}", latencyMs = latency, errorMessage = "Anthropic rejected key (${resp.code})")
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
                return@withContext Result.failure(IllegalArgumentException("Claude API key is required"))
            }

            var systemPrompt = ""
            val messagesArray = JsonArray()

            for (msg in messages) {
                if (msg.role == "system") {
                    systemPrompt = msg.content
                } else {
                    val mObj = JsonObject().apply {
                        addProperty("role", msg.role)
                        if (!msg.imageBase64.isNullOrBlank()) {
                            val blocks = JsonArray().apply {
                                add(JsonObject().apply {
                                    addProperty("type", "image")
                                    add("source", JsonObject().apply {
                                        addProperty("type", "base64")
                                        addProperty("media_type", msg.imageMimeType ?: "image/jpeg")
                                        addProperty("data", msg.imageBase64)
                                    })
                                })
                                if (msg.content.isNotBlank()) {
                                    add(JsonObject().apply {
                                        addProperty("type", "text")
                                        addProperty("text", msg.content)
                                    })
                                }
                            }
                            add("content", blocks)
                        } else {
                            addProperty("content", msg.content)
                        }
                    }
                    messagesArray.add(mObj)
                }
            }

            val rootJson = JsonObject().apply {
                addProperty("model", model)
                addProperty("max_tokens", 4096)
                if (systemPrompt.isNotBlank()) {
                    addProperty("system", systemPrompt)
                }
                add("messages", messagesArray)
            }

            val (targetUrl, proxyHeaders) = proxyConfig.resolveEndpoint("https://api.anthropic.com/v1/messages", providerId)
            val requestBody = gson.toJson(rootJson).toRequestBody("application/json".toMediaType())
            val reqBuilder = Request.Builder()
                .url(targetUrl)
                .addHeader("anthropic-version", "2023-06-01")
                .addHeader("content-type", "application/json")
                .post(requestBody)
            if (apiKey.isNotBlank()) reqBuilder.addHeader("x-api-key", apiKey)
            proxyHeaders.forEach { (k, v) -> reqBuilder.addHeader(k, v) }

            ProviderHttpSupport.executeCancellable(client, reqBuilder.build()).use { response ->
                val body = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("Claude error ${response.code}"))
                }
                val respObj = gson.fromJson(body, JsonObject::class.java)
                val contentArray = respObj.getAsJsonArray("content")
                if (contentArray != null && contentArray.size() > 0) {
                    val text = contentArray[0].asJsonObject.get("text").asString
                    Result.success(text)
                } else {
                    Result.failure(Exception("No content returned by Claude"))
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
    ): Result<String> {
        val res = sendMessage(model, messages, apiKey, proxyConfig)
        res.onSuccess { onToken(it) }
        return res
    }
}
