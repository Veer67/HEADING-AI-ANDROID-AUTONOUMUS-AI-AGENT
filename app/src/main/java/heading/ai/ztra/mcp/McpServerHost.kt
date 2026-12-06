package heading.ai.ztra.mcp

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Lightweight embedded HTTP + JSON-RPC 2.0 + SSE MCP Server Host.
 * Opt-in only: binds socket ONLY when user enables MCP Hub and explicitly starts the host
 * on LAN or loopback (127.0.0.1 for local tests).
 */
class McpServerHost(
    private val hubManager: McpHubManager
) {
    companion object {
        private const val TAG = "McpServerHost"
        const val DEFAULT_PORT = 8765
        private const val MAX_BODY_BYTES = 64 * 1024
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectionPermits = Semaphore(32)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _boundPort = MutableStateFlow(0)
    val boundPort: StateFlow<Int> = _boundPort.asStateFlow()

    @Synchronized
    fun start(bindAddress: String = "0.0.0.0", port: Int = DEFAULT_PORT): Result<Int> {
        if (_isRunning.value && serverSocket?.isClosed == false) {
            return Result.success(_boundPort.value)
        }
        if (!hubManager.isEnabled.value) {
            return Result.failure(IllegalStateException("Enable MCP Hub before starting the LAN server."))
        }
        return try {
            val inet = InetAddress.getByName(bindAddress)
            val ss = ServerSocket(port, 16, inet)
            ss.soTimeout = 0
            serverSocket = ss
            _boundPort.value = ss.localPort
            _isRunning.value = true

            acceptJob = scope.launch {
                while (isActive && !ss.isClosed) {
                    try {
                        val client = ss.accept()
                        if (!connectionPermits.tryAcquire()) {
                            runCatching { client.close() }
                            continue
                        }
                        launch {
                            try {
                                handleConnection(client)
                            } finally {
                                connectionPermits.release()
                            }
                        }
                    } catch (_: Exception) {
                        if (ss.isClosed) break
                    }
                }
                _isRunning.value = false
                _boundPort.value = 0
            }
            Log.i(TAG, "MCP HTTP Server bound on $bindAddress:${ss.localPort}")
            Result.success(ss.localPort)
        } catch (e: Exception) {
            _isRunning.value = false
            _boundPort.value = 0
            Log.e(TAG, "Failed binding MCP Server: ${e.message}", e)
            Result.failure(e)
        }
    }

    @Synchronized
    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        _isRunning.value = false
        _boundPort.value = 0
    }

    private fun handleConnection(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 10_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            val headerBytes = readUntilHeadersEnd(input) ?: return
            val headerText = String(headerBytes, Charsets.UTF_8)
            val lines = headerText.split("\r\n")
            if (lines.isEmpty()) return

            val requestParts = lines[0].split(" ")
            if (requestParts.size < 2) {
                writeHttpResponse(output, 400, "application/json", """{"error":"Bad request line"}""")
                return
            }
            val method = requestParts[0].uppercase()
            val path = requestParts[1].substringBefore("?")

            val headers = mutableMapOf<String, String>()
            for (i in 1 until lines.size) {
                val line = lines[i]
                val idx = line.indexOf(':')
                if (idx > 0) {
                    headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
            }

            val rawContentLen = headers["content-length"]
            val contentLength = if (rawContentLen == null) {
                0
            } else {
                val parsedLen = rawContentLen.toIntOrNull()
                if (parsedLen == null || parsedLen < 0) {
                    writeHttpResponse(output, 400, "application/json", """{"error":"Invalid Content-Length"}""")
                    return
                }
                if (parsedLen > MAX_BODY_BYTES) {
                    writeHttpResponse(output, 413, "application/json", """{"error":"Payload too large"}""")
                    return
                }
                parsedLen
            }
            val bodyBytes = if (contentLength > 0) readExactBytes(input, contentLength) else ByteArray(0)
            val bodyString = String(bodyBytes, Charsets.UTF_8)
            val remoteIp = sock.inetAddress?.hostAddress ?: "unknown"

            when {
                method == "GET" && path == "/health" -> {
                    val healthJson = JSONObject()
                        .put("server", "HEADING-AI-MCP")
                        .put("status", if (hubManager.isEnabled.value) "ok" else "disabled")
                        .put("serverRunning", _isRunning.value)
                        .put("protocol", "2024-11-05")
                        .put("port", _boundPort.value)
                        .put("pairedClients", hubManager.pairedClients.value.size)
                        .toString()
                    writeHttpResponse(output, 200, "application/json", healthJson)
                }

                method == "POST" && path == "/pair" -> {
                    try {
                        val json = JSONObject(bodyString)
                        val clientName = json.optString("clientName", "LAN Client")
                        val pin = json.optString("pin", "")
                        val scopesArr = json.optJSONArray("scopes")
                        val scopes = if (scopesArr != null && scopesArr.length() > 0) {
                            buildSet {
                                for (i in 0 until scopesArr.length()) {
                                    add(scopesArr.optString(i))
                                }
                            }
                        } else {
                            setOf("device_status", "perceive_screen", "memory_query")
                        }
                        val paired = hubManager.approvePairing(clientName, pin, scopes, remoteIp)
                        paired.fold(
                            onSuccess = { token ->
                                val clientId = hubManager.pairedClients.value.lastOrNull()?.clientId.orEmpty()
                                val lanHost = hubManager.getLocalLanIp()
                                val boundPort = _boundPort.value.takeIf { it > 0 } ?: DEFAULT_PORT
                                val baseUrl = if (lanHost.startsWith("127.") || lanHost == "Unavailable") {
                                    "http://127.0.0.1:$boundPort"
                                } else {
                                    "http://$lanHost:$boundPort"
                                }
                                val resp = JSONObject()
                                    .put("clientId", clientId)
                                    .put("token", token)
                                    .put("scopes", org.json.JSONArray(scopes.toList()))
                                    .put("endpointUrl", "$baseUrl/mcp")
                                    .put("sseUrl", "$baseUrl/sse")
                                    .toString()
                                writeHttpResponse(output, 200, "application/json", resp)
                            },
                            onFailure = { err ->
                                writeHttpResponse(
                                    output,
                                    403,
                                    "application/json",
                                    JSONObject().put("error", err.message ?: "Pairing rejected").toString()
                                )
                            }
                        )
                    } catch (e: Exception) {
                        writeHttpResponse(output, 400, "application/json", """{"error":"Invalid pairing payload"}""")
                    }
                }

                method == "POST" && path == "/pair/desktop-claim" -> {
                    try {
                        val json = JSONObject(bodyString)
                        val pin = json.optString("pin", "")
                        val deviceId = json.optString("device_id", json.optString("deviceId", ""))
                        val deviceName = json.optString("device_name", json.optString("deviceName", "Desktop Companion"))
                        val osName = json.optString("os_name", json.optString("osName", "Desktop"))
                        val sessionType = json.optString("session_type", json.optString("sessionType", "desktop"))
                        val companionUrl = json.optString("companion_url", json.optString("companionUrl", ""))
                        val desktopToken = json.optString("desktop_token", json.optString("desktopToken", ""))
                        val capsArr = json.optJSONArray("capabilities")
                        val capabilities = buildList {
                            if (capsArr != null) {
                                for (i in 0 until capsArr.length()) {
                                    add(capsArr.optString(i))
                                }
                            }
                        }
                        val claimed = hubManager.approveDesktopClaim(
                            DesktopClaimRequest(
                                pin = pin,
                                deviceId = deviceId,
                                deviceName = deviceName,
                                osName = osName,
                                sessionType = sessionType,
                                companionUrl = companionUrl,
                                desktopToken = desktopToken,
                                capabilities = capabilities,
                                remoteIp = remoteIp
                            )
                        )
                        claimed.fold(
                            onSuccess = { res ->
                                val lanHost = hubManager.getLocalLanIp()
                                val boundPort = _boundPort.value.takeIf { it > 0 } ?: DEFAULT_PORT
                                val baseUrl = if (lanHost.startsWith("127.") || lanHost == "Unavailable") {
                                    "http://127.0.0.1:$boundPort"
                                } else {
                                    "http://$lanHost:$boundPort"
                                }
                                val resp = JSONObject()
                                    .put("ok", true)
                                    .put("clientId", res.clientId)
                                    .put("token", res.mobileToken)
                                    .put("deviceId", res.deviceId)
                                    .put("companionUrl", res.resolvedCompanionUrl)
                                    .put("scopes", org.json.JSONArray(res.scopes.toList()))
                                    .put("endpointUrl", "$baseUrl/mcp")
                                    .put("sseUrl", "$baseUrl/sse")
                                    .toString()
                                writeHttpResponse(output, 200, "application/json", resp)
                            },
                            onFailure = { err ->
                                val errCode = when {
                                    err.message.orEmpty().contains("Too many pairing attempts", ignoreCase = true) -> 429
                                    err is IllegalArgumentException -> 400
                                    else -> 403
                                }
                                writeHttpResponse(
                                    output,
                                    errCode,
                                    "application/json",
                                    JSONObject().put("ok", false).put("error", err.message ?: "Desktop claim rejected").toString()
                                )
                            }
                        )
                    } catch (_: Exception) {
                        writeHttpResponse(output, 400, "application/json", """{"ok":false,"error":"Invalid desktop claim payload"}""")
                    }
                }

                method == "GET" && path == "/sse" -> {
                    val (clientId, token) = extractAuth(headers, null)
                    if (!hubManager.isClientAuthorized(clientId, token)) {
                        writeHttpResponse(output, 401, "application/json", """{"error":"Unauthorized SSE client"}""")
                        return
                    }
                    val sseHeaders = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: text/event-stream\r\n")
                        append("Cache-Control: no-cache\r\n")
                        append("Connection: close\r\n\r\n")
                        append("event: endpoint\ndata: /mcp\n\n")
                    }
                    output.write(sseHeaders.toByteArray(Charsets.UTF_8))
                    output.flush()
                }

                method == "GET" && path == "/mcp" -> {
                    val info = JSONObject()
                        .put("name", "HEADING-AI-MCP")
                        .put("protocolVersion", "2024-11-05")
                        .put("serverRunning", _isRunning.value)
                        .put("endpoint", "/mcp")
                        .put("sseEndpoint", "/sse")
                        .put("pairEndpoint", "/pair")
                        .toString()
                    writeHttpResponse(output, 200, "application/json", info)
                }

                method == "POST" && path == "/mcp" -> {
                    val reqJson = try { JSONObject(bodyString) } catch (_: Exception) { null }
                    val (clientId, token) = extractAuth(headers, reqJson)
                    val rpcResponse = hubManager.handleJsonRpcRequest(clientId, token, bodyString)
                    val respObj = try { JSONObject(rpcResponse) } catch (_: Exception) { null }
                    val errCode = respObj?.optJSONObject("error")?.optInt("code", 0) ?: 0
                    val statusCode = when (errCode) {
                        -32001 -> 401
                        -32008 -> 429
                        else -> 200
                    }
                    writeHttpResponse(output, statusCode, "application/json", rpcResponse)
                }

                else -> {
                    writeHttpResponse(output, 404, "application/json", """{"error":"Route not found"}""")
                }
            }
        }
    }

    private fun extractAuth(headers: Map<String, String>, body: JSONObject?): Pair<String, String> {
        val authHeader = headers["authorization"].orEmpty()
        val bearer = if (authHeader.startsWith("Bearer ", ignoreCase = true)) {
            authHeader.substring(7).trim()
        } else {
            ""
        }
        val clientId = headers["x-heading-client-id"]
            ?.takeIf { it.isNotBlank() }
            ?: body?.optString("clientId", "").orEmpty()
        return clientId to bearer
    }

    private fun readUntilHeadersEnd(input: BufferedInputStream): ByteArray? {
        val baos = ByteArrayOutputStream()
        var state = 0
        while (baos.size() < 16_384) {
            val b = input.read()
            if (b == -1) break
            baos.write(b)
            state = when (state) {
                0 -> if (b == '\r'.code) 1 else 0
                1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> if (b == '\r'.code) 3 else 0
                3 -> if (b == '\n'.code) 4 else 0
                else -> 0
            }
            if (state == 4) {
                return baos.toByteArray()
            }
        }
        return if (baos.size() > 0) baos.toByteArray() else null
    }

    private fun readExactBytes(input: BufferedInputStream, len: Int): ByteArray {
        val buf = ByteArray(len)
        var offset = 0
        while (offset < len) {
            val read = input.read(buf, offset, len - offset)
            if (read == -1) break
            offset += read
        }
        return if (offset == len) buf else buf.copyOf(offset)
    }

    private fun writeHttpResponse(output: OutputStream, status: Int, contentType: String, body: String) {
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            413 -> "Payload Too Large"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status $reason\r\n" +
            "Content-Type: $contentType; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.UTF_8))
        output.write(bytes)
        output.flush()
    }
}
