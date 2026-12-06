package heading.desktop.network

import heading.desktop.storage.DesktopSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

data class ElevenLabsCreditSnapshot(
    val tier: String,
    val used: Int,
    val limit: Int,
    val canClone: Boolean
) {
    val remaining: Int get() = (limit - used).coerceAtLeast(0)
    val usageFraction: Float get() = if (limit > 0) (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f
}

data class ElevenLabsVoiceInfo(
    val voiceId: String,
    val name: String,
    val category: String,
    val previewUrl: String
)

/**
 * Lightweight pure-JDK HttpClient networking for Gemini, OpenRouter, local Ollama,
 * and ElevenLabs API + Credits without heavyweight Android or OkHttp dependencies.
 */
class DesktopAiClient(
    private val geminiBaseUrl: String = "https://generativelanguage.googleapis.com/v1beta",
    private val openRouterBaseUrl: String = "https://openrouter.ai/api/v1",
    private val elevenLabsBaseUrl: String = "https://api.elevenlabs.io/v1"
) {
    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(12))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    suspend fun sendPrompt(
        settings: DesktopSettings,
        prompt: String,
        historyPairs: List<Pair<String, String>>
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Message cannot be blank"))
        }
        val provider = if (!settings.onlineMode) "ollama" else settings.activeProviderId.lowercase()
        when (provider) {
            "ollama" -> callOllama(settings.ollamaBaseUrl, settings.ollamaModel, cleanPrompt, historyPairs)
            "openrouter" -> callOpenRouter(settings.openRouterApiKey, settings.activeModelId, cleanPrompt, historyPairs)
            else -> callGemini(settings.geminiApiKey, settings.activeModelId, cleanPrompt, historyPairs)
        }
    }

    private fun callGemini(
        apiKey: String,
        modelId: String,
        prompt: String,
        history: List<Pair<String, String>>
    ): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return Result.failure(IllegalStateException("Gemini API key missing. Add it in Settings or switch to Offline Ollama."))
        }
        val model = modelId.trim().ifBlank { "gemini-2.5-flash" }
        if (!Regex("^[A-Za-z0-9._:-]{2,80}$").matches(model)) {
            return Result.failure(IllegalArgumentException("Invalid Gemini model ID format"))
        }
        val contents = JSONArray()
        history.takeLast(8).forEach { (role, text) ->
            val mappedRole = if (role == "assistant") "model" else "user"
            contents.put(JSONObject().apply {
                put("role", mappedRole)
                put("parts", JSONArray().put(JSONObject().put("text", text)))
            })
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        })

        val payload = JSONObject().apply {
            put("contents", contents)
        }.toString()

        return runCatching {
            val req = HttpRequest.newBuilder()
                .uri(URI.create("$geminiBaseUrl/models/$model:generateContent"))
                .timeout(Duration.ofSeconds(45))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", cleanKey)
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build()
            val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
            if (resp.statusCode() !in 200..299) {
                error("Gemini HTTP ${resp.statusCode()}: ${extractError(resp.body())}")
            }
            val root = JSONObject(resp.body())
            val candidates = root.optJSONArray("candidates")
            val text = candidates?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
            if (text.isBlank()) error("Gemini returned an empty response.")
            text.trim()
        }
    }

    private fun callOpenRouter(
        apiKey: String,
        modelId: String,
        prompt: String,
        history: List<Pair<String, String>>
    ): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return Result.failure(IllegalStateException("OpenRouter API key missing. Add it in Settings."))
        }
        val model = modelId.trim().ifBlank { "google/gemini-2.5-flash" }
        val messages = JSONArray()
        history.takeLast(8).forEach { (role, text) ->
            messages.put(JSONObject().apply {
                put("role", if (role == "assistant") "assistant" else "user")
                put("content", text)
            })
        }
        messages.put(JSONObject().apply {
            put("role", "user")
            put("content", prompt)
        })
        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messages)
        }.toString()

        return runCatching {
            val req = HttpRequest.newBuilder()
                .uri(URI.create("$openRouterBaseUrl/chat/completions"))
                .timeout(Duration.ofSeconds(45))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $cleanKey")
                .header("HTTP-Referer", "https://heading.ai")
                .header("X-Title", "HEADING AI Desktop")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build()
            val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
            if (resp.statusCode() !in 200..299) {
                error("OpenRouter HTTP ${resp.statusCode()}: ${extractError(resp.body())}")
            }
            val root = JSONObject(resp.body())
            val text = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            if (text.isBlank()) error("OpenRouter returned an empty response.")
            text.trim()
        }
    }

    private fun callOllama(
        baseUrl: String,
        model: String,
        prompt: String,
        history: List<Pair<String, String>>
    ): Result<String> {
        val cleanBase = baseUrl.trim().trimEnd('/').ifBlank { "http://127.0.0.1:11434" }
        val baseUri = runCatching { URI.create(cleanBase) }.getOrNull()
        val scheme = baseUri?.scheme?.lowercase()
        if (baseUri == null || (scheme != "http" && scheme != "https") || baseUri.host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Ollama URL must use http:// or https://"))
        }
        val messages = JSONArray()
        history.takeLast(8).forEach { (role, text) ->
            messages.put(JSONObject().apply {
                put("role", if (role == "assistant") "assistant" else "user")
                put("content", text)
            })
        }
        messages.put(JSONObject().apply {
            put("role", "user")
            put("content", prompt)
        })
        val payload = JSONObject().apply {
            put("model", model.trim().ifBlank { "qwen2.5:1.5b" })
            put("messages", messages)
            put("stream", false)
        }.toString()

        return runCatching {
            val req = HttpRequest.newBuilder()
                .uri(URI.create("$cleanBase/api/chat"))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build()
            val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
            if (resp.statusCode() !in 200..299) {
                error("Ollama HTTP ${resp.statusCode()}: ${extractError(resp.body())}")
            }
            val root = JSONObject(resp.body())
            val text = root.optJSONObject("message")?.optString("content").orEmpty()
            if (text.isBlank()) error("Ollama returned an empty response.")
            text.trim()
        }
    }

    suspend fun fetchElevenLabsCredits(apiKey: String): Result<ElevenLabsCreditSnapshot> =
        withContext(Dispatchers.IO) {
            val clean = apiKey.trim()
            if (clean.isBlank()) return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key missing"))
            runCatching {
                val req = HttpRequest.newBuilder()
                    .uri(URI.create("$elevenLabsBaseUrl/user/subscription"))
                    .timeout(Duration.ofSeconds(15))
                    .header("xi-api-key", clean)
                    .GET()
                    .build()
                val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
                if (resp.statusCode() !in 200..299) {
                    error("HTTP ${resp.statusCode()}: ${extractError(resp.body())}")
                }
                val json = JSONObject(resp.body())
                ElevenLabsCreditSnapshot(
                    tier = json.optString("tier", "free"),
                    used = json.optInt("character_count", 0),
                    limit = json.optInt("character_limit", 10000),
                    canClone = !json.optString("tier", "free").equals("free", ignoreCase = true)
                )
            }
        }

    suspend fun lookupElevenLabsVoice(apiKey: String, voiceId: String): Result<ElevenLabsVoiceInfo> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            val cleanVoice = voiceId.trim()
            if (cleanKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key missing"))
            if (!Regex("^[A-Za-z0-9_-]{4,64}$").matches(cleanVoice)) {
                return@withContext Result.failure(IllegalArgumentException("Invalid Voice ID format"))
            }
            runCatching {
                val req = HttpRequest.newBuilder()
                    .uri(URI.create("$elevenLabsBaseUrl/voices/$cleanVoice"))
                    .timeout(Duration.ofSeconds(15))
                    .header("xi-api-key", cleanKey)
                    .GET()
                    .build()
                val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
                if (resp.statusCode() !in 200..299) {
                    error("HTTP ${resp.statusCode()}: ${extractError(resp.body())}")
                }
                val obj = JSONObject(resp.body())
                ElevenLabsVoiceInfo(
                    voiceId = obj.optString("voice_id", cleanVoice),
                    name = obj.optString("name", cleanVoice),
                    category = obj.optString("category", "custom"),
                    previewUrl = obj.optString("preview_url", "")
                )
            }
        }

    suspend fun synthesizeElevenLabsMp3(
        apiKey: String,
        voiceId: String,
        modelId: String,
        text: String,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanVoice = voiceId.trim().ifBlank { "21m00Tcm4TlvDq8ikWAM" }
        val cleanText = text.trim().take(2000)
        if (cleanKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key missing"))
        if (!Regex("^[A-Za-z0-9_-]{4,64}$").matches(cleanVoice)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid Voice ID format"))
        }
        if (cleanText.isBlank()) return@withContext Result.failure(IllegalArgumentException("Speech text cannot be blank"))
        runCatching {
            val payload = JSONObject().apply {
                put("text", cleanText)
                put("model_id", modelId.ifBlank { "eleven_flash_v2_5" })
            }.toString()
            val req = HttpRequest.newBuilder()
                .uri(URI.create("$elevenLabsBaseUrl/text-to-speech/$cleanVoice"))
                .timeout(Duration.ofSeconds(30))
                .header("xi-api-key", cleanKey)
                .header("Accept", "audio/mpeg")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build()
            val resp = http.send(req, HttpResponse.BodyHandlers.ofByteArray())
            if (resp.statusCode() !in 200..299 || resp.body().isEmpty()) {
                error("HTTP ${resp.statusCode()}: synthesis failed")
            }
            outputFile.parentFile?.mkdirs()
            outputFile.writeBytes(resp.body())
            outputFile
        }
    }

    suspend fun speakFreeLocalSystem(text: String): Result<String> = withContext(Dispatchers.IO) {
        val clean = text.trim().take(400)
        if (clean.isBlank()) return@withContext Result.failure(IllegalArgumentException("Nothing to speak"))
        val os = System.getProperty("os.name").orEmpty().lowercase()
        runCatching {
            val candidates = when {
                os.contains("linux") -> listOf(
                    listOf("spd-say", clean),
                    listOf("espeak-ng", clean),
                    listOf("espeak", clean)
                )
                os.contains("mac") -> listOf(listOf("say", clean))
                else -> emptyList()
            }
            for (cmd in candidates) {
                val started = runCatching { ProcessBuilder(cmd).start() }.getOrNull()
                if (started != null) {
                    return@runCatching "Speaking locally via ${cmd.first()} (0 credits)"
                }
            }
            error("No system speech binary (spd-say / espeak-ng / say) found on this laptop.")
        }
    }

    private fun extractError(body: String): String {
        return runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optJSONObject("detail")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: body.take(180)
        }.getOrElse { body.take(180) }
    }
}
