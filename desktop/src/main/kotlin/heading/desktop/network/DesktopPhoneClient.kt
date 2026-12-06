package heading.desktop.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

data class ParsedPhonePairTarget(
    val url: String,
    val pin: String,
    val type: String
)

data class PhoneHealthInfo(
    val serverName: String,
    val status: String,
    val serverRunning: Boolean,
    val protocol: String,
    val port: Int,
    val pairedClients: Int
)

data class PhonePairResult(
    val clientId: String,
    val clientName: String,
    val token: String,
    val scopes: List<String>,
    val endpointUrl: String
)

data class PhoneMcpTool(
    val name: String,
    val description: String,
    val riskTier: String,
    val requiresConfirmation: Boolean
)

data class PhoneToolCallResult(
    val status: String,
    val tool: String,
    val riskTier: String,
    val verified: Boolean,
    val output: String,
    val error: String
)

/**
 * Pure-JVM HTTP + JSON-RPC 2.0 client connecting HEADING Desktop to an Android phone
 * running HEADING's on-device Phone-as-MCP-Server (/health, /pair, /mcp).
 */
class DesktopPhoneClient {
    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .build()

    private val rpcCounter = AtomicInteger(1)

    fun parsePairingInput(rawInput: String): ParsedPhonePairTarget? {
        val clean = rawInput.trim()
        if (clean.isBlank()) return null

        if (clean.startsWith("heading-pair://", ignoreCase = true)) {
            val uri = runCatching { URI.create(clean) }.getOrNull() ?: return null
            val params = parseQueryParams(uri.rawQuery.orEmpty())
            val url = normalizeBaseUrl(params["url"].orEmpty()) ?: return null
            val pin = params["pin"].orEmpty().filter(Char::isDigit).take(6)
            val type = params["type"].orEmpty().ifBlank { "phone-mcp" }
            return ParsedPhonePairTarget(url = url, pin = pin, type = type)
        }

        if (clean.startsWith("{")) {
            val obj = runCatching { JSONObject(clean) }.getOrNull() ?: return null
            val url = normalizeBaseUrl(obj.optString("url", obj.optString("baseUrl", ""))) ?: return null
            val pin = obj.optString("pin", "").filter(Char::isDigit).take(6)
            val type = obj.optString("type", "phone-mcp")
            return ParsedPhonePairTarget(url = url, pin = pin, type = type)
        }

        val url = normalizeBaseUrl(clean) ?: return null
        return ParsedPhonePairTarget(url = url, pin = "", type = "phone-mcp")
    }

    fun normalizeBaseUrl(rawUrl: String): String? {
        val candidate = rawUrl.trim().trimEnd('/')
        if (candidate.isBlank()) return null
        val uri = runCatching { URI.create(candidate) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.trim().orEmpty()
        if (host.isBlank()) return null
        val port = if (uri.port > 0) ":${uri.port}" else ""
        return "$scheme://$host$port"
    }

    suspend fun probeHealth(rawBaseUrl: String): Result<PhoneHealthInfo> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid phone URL (must use http:// or https://)"))
        runCatching {
            val req = HttpRequest.newBuilder()
                .uri(URI.create("$baseUrl/health"))
                .timeout(Duration.ofSeconds(8))
                .GET()
                .build()
            val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
            if (resp.statusCode() !in 200..299) {
                error("Phone /health HTTP ${resp.statusCode()}")
            }
            val json = JSONObject(resp.body())
            PhoneHealthInfo(
                serverName = json.optString("server", "HEADING-AI-MCP"),
                status = json.optString("status", "unknown"),
                serverRunning = json.optBoolean("serverRunning", false),
                protocol = json.optString("protocol", "2024-11-05"),
                port = json.optInt("port", 8765),
                pairedClients = json.optInt("pairedClients", 0)
            )
        }
    }

    suspend fun pairWithPin(
        rawBaseUrl: String,
        pin: String,
        clientName: String = "HEADING Desktop"
    ): Result<PhonePairResult> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid phone URL"))
        val cleanPin = pin.trim().filter(Char::isDigit)
        if (cleanPin.length != 6) {
            return@withContext Result.failure(IllegalArgumentException("Enter the 6-digit PIN shown on your phone"))
        }
        val cleanName = clientName.trim().ifBlank { "HEADING Desktop" }.take(48)
        runCatching {
            val payload = JSONObject()
                .put("clientName", cleanName)
                .put("pin", cleanPin)
                .put(
                    "scopes",
                    JSONArray(
                        listOf(
                            "device_status",
                            "perceive_screen",
                            "memory_query",
                            "file_list",
                            "browser_read",
                            "tap",
                            "scroll",
                            "back",
                            "launch_app"
                        )
                    )
                )
                .toString()
            val req = HttpRequest.newBuilder()
                .uri(URI.create("$baseUrl/pair"))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build()
            val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
            val json = runCatching { JSONObject(resp.body()) }.getOrNull()
            if (resp.statusCode() !in 200..299 || json == null) {
                val msg = json?.optString("error")?.takeIf { it.isNotBlank() } ?: "Pairing rejected (HTTP ${resp.statusCode()})"
                error(msg)
            }
            val token = json.optString("token")
            val clientId = json.optString("clientId")
            if (token.isBlank() || clientId.isBlank()) {
                error("Phone pairing response missing token or clientId")
            }
            val scopesArr = json.optJSONArray("scopes")
            val scopes = buildList {
                if (scopesArr != null) {
                    for (i in 0 until scopesArr.length()) add(scopesArr.optString(i))
                }
            }
            PhonePairResult(
                clientId = clientId,
                clientName = cleanName,
                token = token,
                scopes = scopes,
                endpointUrl = json.optString("endpointUrl", "$baseUrl/mcp")
            )
        }
    }

    suspend fun listTools(
        rawBaseUrl: String,
        token: String,
        clientId: String = ""
    ): Result<List<PhoneMcpTool>> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid phone URL"))
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Pair with Android phone first"))
        }
        runCatching {
            val rpcReq = JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", rpcCounter.getAndIncrement())
                .put("method", "tools/list")
                .toString()
            val root = postRpc(baseUrl, cleanToken, clientId, rpcReq)
            val toolsArr = root.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
            buildList {
                for (i in 0 until toolsArr.length()) {
                    val obj = toolsArr.optJSONObject(i) ?: continue
                    add(
                        PhoneMcpTool(
                            name = obj.optString("name"),
                            description = obj.optString("description"),
                            riskTier = obj.optString("riskTier", "T0"),
                            requiresConfirmation = obj.optBoolean("requiresConfirmation", false)
                        )
                    )
                }
            }
        }
    }

    suspend fun callTool(
        rawBaseUrl: String,
        token: String,
        clientId: String,
        toolName: String,
        rawArgsJson: String = "{}"
    ): Result<PhoneToolCallResult> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid phone URL"))
        val cleanTool = toolName.trim()
        if (!Regex("^[A-Za-z0-9_.-]{1,64}$").matches(cleanTool)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid MCP tool name"))
        }
        val argsObj = runCatching {
            if (rawArgsJson.isBlank()) JSONObject() else JSONObject(rawArgsJson)
        }.getOrElse {
            return@withContext Result.failure(IllegalArgumentException("Tool arguments must be valid JSON object"))
        }
        runCatching {
            val rpcReq = JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", rpcCounter.getAndIncrement())
                .put("method", "tools/call")
                .put(
                    "params",
                    JSONObject()
                        .put("name", cleanTool)
                        .put("arguments", argsObj)
                )
                .toString()
            val root = postRpc(baseUrl, token.trim(), clientId, rpcReq)
            val result = root.optJSONObject("result") ?: JSONObject()
            PhoneToolCallResult(
                status = result.optString("status", "unknown"),
                tool = result.optString("tool", cleanTool),
                riskTier = result.optString("riskTier", "T0"),
                verified = result.optBoolean("verified", false),
                output = result.optString("output", result.toString()),
                error = result.optString("error", "")
            )
        }
    }

    private fun postRpc(baseUrl: String, token: String, clientId: String, body: String): JSONObject {
        val builder = HttpRequest.newBuilder()
            .uri(URI.create("$baseUrl/mcp"))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $token")
        if (clientId.isNotBlank()) {
            builder.header("X-Heading-Client-Id", clientId.trim())
        }
        val req = builder.POST(HttpRequest.BodyPublishers.ofString(body)).build()
        val resp = http.send(req, HttpResponse.BodyHandlers.ofString())
        val root = runCatching { JSONObject(resp.body()) }.getOrNull()
            ?: error("Malformed response from phone MCP server (HTTP ${resp.statusCode()})")
        if (root.has("error")) {
            val errObj = root.optJSONObject("error")
            error(errObj?.optString("message")?.ifBlank { "MCP RPC error" } ?: "MCP RPC error")
        }
        if (resp.statusCode() !in 200..299) {
            error("Phone MCP HTTP ${resp.statusCode()}")
        }
        return root
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        return rawQuery.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val k = URLDecoder.decode(pair.substring(0, idx), Charsets.UTF_8)
            val v = URLDecoder.decode(pair.substring(idx + 1), Charsets.UTF_8)
            k to v
        }.toMap()
    }
}
