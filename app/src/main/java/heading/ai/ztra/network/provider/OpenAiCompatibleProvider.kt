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

    private val gson = Gson()

    override fun getModels(): List<ProviderModel> = defaultModels

    override suspend fun testConnection(apiKey: String): ProviderHealth = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ProviderHealth(providerId, false, "Missing API Key", errorMessage = "Enter an API key for $displayName")
        }
        val start = System.currentTimeMillis()
        try {
            val builder = Request.Builder()
                .url("$baseUrl/models")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
            extraHeaders.forEach { (k, v) -> builder.addHeader(k, v) }
            client.newCall(builder.build()).execute().use { resp ->
                val latency = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    ProviderHealth(providerId, true, "Connected (${latency} ms)", latencyMs = latency)
                } else {
                    ProviderHealth(providerId, false, "HTTP ${resp.code}", latencyMs = latency, errorMessage = "$displayName rejected request (${resp.code})")
                }
            }
        } catch (e: Exception) {
            ProviderHealth(providerId, false, "Network Error", errorMessage = e.message)
        }
    }

    override suspend fun sendMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (apiKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("$displayName API key is required"))
            }

            val messagesArray = JsonArray()
            for (msg in messages) {
                val mObj = JsonObject().apply {
                    addProperty("role", msg.role)
                    addProperty("content", msg.content)
                }
                messagesArray.add(mObj)
            }

            val rootJson = JsonObject().apply {
                addProperty("model", model)
                add("messages", messagesArray)
                addProperty("temperature", 0.7)
            }

            val requestBody = gson.toJson(rootJson).toRequestBody("application/json".toMediaType())
            val reqBuilder = Request.Builder()
                .url("$baseUrl/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(requestBody)
            extraHeaders.forEach { (k, v) -> reqBuilder.addHeader(k, v) }

            client.newCall(reqBuilder.build()).execute().use { response ->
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
                return@withContext Result.failure(IllegalArgumentException("$displayName API key is required"))
            }

            val messagesArray = JsonArray()
            for (msg in messages) {
                messagesArray.add(JsonObject().apply {
                    addProperty("role", msg.role)
                    addProperty("content", msg.content)
                })
            }

            val rootJson = JsonObject().apply {
                addProperty("model", model)
                add("messages", messagesArray)
                addProperty("stream", true)
            }

            val requestBody = gson.toJson(rootJson).toRequestBody("application/json".toMediaType())
            val reqBuilder = Request.Builder()
                .url("$baseUrl/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(requestBody)
            extraHeaders.forEach { (k, v) -> reqBuilder.addHeader(k, v) }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("$displayName stream error ${response.code}"))
                }
                val full = StringBuilder()
                val body = response.body ?: return@withContext Result.failure(Exception("Empty stream body"))
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String? = reader.readLine()
                    while (line != null) {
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
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
