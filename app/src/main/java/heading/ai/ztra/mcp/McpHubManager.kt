package heading.ai.ztra.mcp

import android.content.Context
import heading.ai.ztra.agent.ToolExecutor
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.data.preferences.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

data class McpPairedClient(
    val clientId: String,
    val clientName: String,
    val pairedAtMs: Long,
    val allowedScopes: Set<String>,
    val lastSeenMs: Long = 0L
)

data class McpAuditEntry(
    val timestampMs: Long,
    val clientName: String,
    val toolOrMethod: String,
    val allowed: Boolean,
    val summary: String
)

data class McpPairingPin(
    val pin: String,
    val expiresAtMs: Long
)

data class DesktopClaimRequest(
    val pin: String,
    val deviceId: String,
    val deviceName: String,
    val osName: String,
    val sessionType: String,
    val companionUrl: String,
    val desktopToken: String,
    val capabilities: List<String> = emptyList(),
    val remoteIp: String = "local"
)

data class DesktopClaimResult(
    val clientId: String,
    val mobileToken: String,
    val deviceId: String,
    val resolvedCompanionUrl: String,
    val scopes: Set<String>
)

/**
 * Independent HEADING MCP Hub Manager.
 * Opt-in LAN-only design: disabled by default, requires short-lived 6-digit PIN pairing,
 * per-client token authorization stored in SecretStorage, rate limiting, resources/prompts discovery,
 * instant revocation, and safety-gate routing.
 */
class McpHubManager private constructor(
    private val context: Context,
    private val preferences: AppPreferences
) {
    private val random = SecureRandom()
    private val rateWindowMs = 10_000L
    private val maxCallsPerWindow = 30
    private val clientCallTimestamps = mutableMapOf<String, MutableList<Long>>()
    private val pairAttemptTimestamps = mutableMapOf<String, MutableList<Long>>()
    @Volatile
    private var failedPinAttempts = 0

    @Volatile
    private var desktopClaimListener: ((DesktopClaimRequest, String) -> Result<String>)? = null

    fun setDesktopClaimListener(listener: (DesktopClaimRequest, String) -> Result<String>) {
        desktopClaimListener = listener
    }

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    private val metaPrefs = context.getSharedPreferences("heading_mcp_meta", Context.MODE_PRIVATE)
    private val serverHost = McpServerHost(this)

    private val _isEnabled = MutableStateFlow(preferences.mcpEnabled)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _activePin = MutableStateFlow<McpPairingPin?>(null)
    val activePin: StateFlow<McpPairingPin?> = _activePin.asStateFlow()

    private val _pairedClients = MutableStateFlow<List<McpPairedClient>>(loadPairedClients())
    val pairedClients: StateFlow<List<McpPairedClient>> = _pairedClients.asStateFlow()

    private val _auditLog = MutableStateFlow<List<McpAuditEntry>>(emptyList())
    val auditLog: StateFlow<List<McpAuditEntry>> = _auditLog.asStateFlow()

    val isServerRunning: StateFlow<Boolean> = serverHost.isRunning
    val serverPort: StateFlow<Int> = serverHost.boundPort

    private val _bindAddress = MutableStateFlow("0.0.0.0")
    val bindAddress: StateFlow<String> = _bindAddress.asStateFlow()

    @Volatile
    private var toolExecutorOverride: ToolExecutor? = null

    fun attachToolExecutor(executor: ToolExecutor) {
        toolExecutorOverride = executor
    }

    fun startServer(bindAddress: String = "0.0.0.0", port: Int = McpServerHost.DEFAULT_PORT): Result<Int> {
        val cleanBind = bindAddress.trim().ifBlank { "0.0.0.0" }
        _bindAddress.value = cleanBind
        val result = serverHost.start(cleanBind, port)
        result.onSuccess { bound ->
            appendAudit("System", "mcp/http", true, "MCP server listening on $cleanBind:$bound")
        }.onFailure { err ->
            appendAudit("System", "mcp/http", false, "Failed starting MCP server: ${err.message}")
        }
        return result
    }

    fun enableAndStartServer(bindAddress: String = "0.0.0.0", port: Int = McpServerHost.DEFAULT_PORT): Result<Int> {
        setEnabled(true)
        return startServer(bindAddress = bindAddress, port = port)
    }

    fun stopServer() {
        if (serverHost.isRunning.value) {
            serverHost.stop()
            appendAudit("System", "mcp/http", true, "LAN MCP server stopped")
        }
    }

    fun setEnabled(enabled: Boolean) {
        preferences.mcpEnabled = enabled
        _isEnabled.value = enabled
        if (!enabled) {
            _activePin.value = null
            stopServer()
            appendAudit("System", "mcp/server", true, "MCP Hub stopped by user")
        } else {
            appendAudit("System", "mcp/server", true, "MCP Hub armed (LAN-only, authenticated)")
        }
    }

    fun generatePairingPin(): McpPairingPin {
        val code = (100000 + random.nextInt(900000)).toString()
        val pin = McpPairingPin(code, System.currentTimeMillis() + 120_000L)
        failedPinAttempts = 0
        _activePin.value = pin
        appendAudit("System", "mcp/pairing", true, "Generated 2-minute pairing PIN")
        return pin
    }

    fun approvePairing(
        clientName: String,
        submittedPin: String,
        scopes: Set<String> = setOf("device_status", "perceive_screen"),
        remoteIp: String = "local"
    ): Result<String> {
        val pinVerdict = verifyAndCheckRateLimit(clientName, submittedPin, "mcp/pair", remoteIp)
        pinVerdict.onFailure { return Result.failure(it) }

        failedPinAttempts = 0
        val clientId = "mcp-${UUID.randomUUID().toString().take(8)}"
        val token = UUID.randomUUID().toString().replace("-", "")
        preferences.secretStorage.setMcpSecret(clientId, token)
        val client = McpPairedClient(
            clientId = clientId,
            clientName = clientName.ifBlank { "LAN Client" },
            pairedAtMs = System.currentTimeMillis(),
            allowedScopes = scopes
        )
        val updated = _pairedClients.value + client
        _pairedClients.value = updated
        savePairedClients(updated)
        _activePin.value = null
        appendAudit(client.clientName, "mcp/pair", true, "Paired client with scopes: ${scopes.joinToString()}")
        return Result.success(token)
    }

    /**
     * Authorizes a Windows or Ubuntu Desktop Companion that submits a phone-generated 6-digit PIN.
     * Issues a mobile MCP token back to the desktop while registering the desktop's bearer token on phone.
     */
    fun approveDesktopClaim(request: DesktopClaimRequest): Result<DesktopClaimResult> {
        val actorLabel = request.deviceName.ifBlank { request.osName.ifBlank { "Desktop Companion" } }
        val pinVerdict = verifyAndCheckRateLimit(actorLabel, request.pin, "mcp/desktop-claim", request.remoteIp)
        pinVerdict.onFailure { return Result.failure(it) }

        val cleanDeviceId = request.deviceId.trim()
        val cleanToken = request.desktopToken.trim()
        if (cleanDeviceId.isBlank() || cleanToken.length < 16) {
            appendAudit(actorLabel, "mcp/desktop-claim", false, "Rejected malformed desktop deviceId or bearer token")
            return Result.failure(IllegalArgumentException("Desktop claim requires non-empty deviceId and bearer token"))
        }

        val normalizedUrl = resolveClaimCompanionUrl(request.companionUrl, request.remoteIp)
            ?: return Result.failure(IllegalArgumentException("Valid companionUrl (http/https) is required"))

        val listener = desktopClaimListener
        if (listener != null) {
            val registration = listener(request, normalizedUrl)
            if (registration.isFailure) {
                val msg = registration.exceptionOrNull()?.message ?: "Desktop registration blocked by device policy"
                appendAudit(actorLabel, "mcp/desktop-claim", false, msg)
                return Result.failure(registration.exceptionOrNull() ?: IllegalStateException(msg))
            }
        }

        failedPinAttempts = 0
        _activePin.value = null
        val scopes = setOf("device_status", "perceive_screen", "memory_query", "file_list", "browser_read")
        val clientId = "mcp-${UUID.randomUUID().toString().take(8)}"
        val mobileToken = UUID.randomUUID().toString().replace("-", "")
        preferences.secretStorage.setMcpSecret(clientId, mobileToken)
        val client = McpPairedClient(
            clientId = clientId,
            clientName = "$actorLabel (${request.osName.ifBlank { "Desktop" }})",
            pairedAtMs = System.currentTimeMillis(),
            allowedScopes = scopes
        )
        val updated = _pairedClients.value + client
        _pairedClients.value = updated
        savePairedClients(updated)
        appendAudit(client.clientName, "mcp/desktop-claim", true, "Desktop companion claimed phone PIN -> $normalizedUrl")
        return Result.success(
            DesktopClaimResult(
                clientId = clientId,
                mobileToken = mobileToken,
                deviceId = cleanDeviceId,
                resolvedCompanionUrl = normalizedUrl,
                scopes = scopes
            )
        )
    }

    private fun resolveClaimCompanionUrl(rawUrl: String, remoteIp: String): String? {
        val clean = rawUrl.trim().trimEnd('/')
        if (clean.isBlank()) return null
        val parsed = runCatching { java.net.URI(clean) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = parsed.host?.trim().orEmpty()
        val port = if (parsed.port > 0) parsed.port else McpServerHost.DEFAULT_PORT
        val effectiveHost = if ((host == "0.0.0.0" || host == "127.0.0.1" || host.equals("localhost", true)) &&
            remoteIp.isNotBlank() && remoteIp != "local" && remoteIp != "unknown" &&
            !remoteIp.startsWith("127.") && remoteIp != "::1"
        ) {
            remoteIp
        } else {
            host.ifBlank { return null }
        }
        return "$scheme://$effectiveHost:$port"
    }

    private fun verifyAndCheckRateLimit(
        clientName: String,
        submittedPin: String,
        auditMethod: String,
        remoteIp: String
    ): Result<Unit> {
        if (!_isEnabled.value) {
            return Result.failure(IllegalStateException("Enable MCP Hub before pairing a client"))
        }
        val now = System.currentTimeMillis()
        synchronized(pairAttemptTimestamps) {
            val stamps = pairAttemptTimestamps.getOrPut(remoteIp) { mutableListOf() }
            stamps.removeAll { now - it > 60_000L }
            if (stamps.size >= 8) {
                appendAudit(clientName, auditMethod, false, "Pairing rate limit exceeded from $remoteIp")
                return Result.failure(SecurityException("Too many pairing attempts; try again later"))
            }
            stamps.add(now)
        }
        val current = _activePin.value
            ?: return Result.failure(IllegalStateException("No active pairing PIN; generate one first"))
        if (now > current.expiresAtMs) {
            _activePin.value = null
            failedPinAttempts = 0
            return Result.failure(IllegalStateException("Pairing PIN expired"))
        }
        if (!constantTimeEquals(current.pin, submittedPin.trim())) {
            failedPinAttempts++
            if (failedPinAttempts >= 5) {
                _activePin.value = null
                failedPinAttempts = 0
                appendAudit(clientName, auditMethod, false, "Pairing PIN invalidated after 5 failed attempts")
                return Result.failure(SecurityException("Too many failed PIN attempts; PIN invalidated"))
            }
            appendAudit(clientName, auditMethod, false, "Invalid pairing PIN rejected ($failedPinAttempts/5)")
            return Result.failure(SecurityException("Invalid pairing PIN"))
        }
        return Result.success(Unit)
    }

    fun updateClientScopes(clientId: String, newScopes: Set<String>) {
        val updated = _pairedClients.value.map {
            if (it.clientId == clientId) it.copy(allowedScopes = newScopes) else it
        }
        _pairedClients.value = updated
        savePairedClients(updated)
        appendAudit(clientId, "mcp/scopes", true, "Updated scopes: ${newScopes.joinToString()}")
    }

    fun revokeClient(clientId: String) {
        val target = _pairedClients.value.find { it.clientId == clientId }
        preferences.secretStorage.removeMcpSecret(clientId)
        clientCallTimestamps.remove(clientId)
        val updated = _pairedClients.value.filterNot { it.clientId == clientId }
        _pairedClients.value = updated
        savePairedClients(updated)
        if (target != null) {
            appendAudit(target.clientName, "mcp/revoke", true, "Client access revoked")
        }
    }

    fun resolveClientIdByToken(authToken: String): String? {
        val clean = authToken.trim()
        if (clean.isBlank()) return null
        if (clean.contains(':')) {
            val maybeId = clean.substringBefore(':').trim()
            val maybeToken = clean.substringAfter(':').trim()
            val expected = preferences.secretStorage.getMcpSecret(maybeId)
            if (!expected.isNullOrBlank() && constantTimeEquals(expected, maybeToken)) {
                return maybeId
            }
        }
        return _pairedClients.value.firstOrNull { client ->
            val expected = preferences.secretStorage.getMcpSecret(client.clientId)
            !expected.isNullOrBlank() && constantTimeEquals(expected, clean)
        }?.clientId
    }

    fun isClientAuthorized(clientId: String, authToken: String): Boolean {
        if (!_isEnabled.value) return false
        val cleanToken = authToken.trim()
        val effectiveToken = if (cleanToken.contains(':')) cleanToken.substringAfter(':').trim() else cleanToken
        val resolvedId = clientId.takeIf { it.isNotBlank() } ?: resolveClientIdByToken(cleanToken) ?: return false
        val client = _pairedClients.value.find { it.clientId == resolvedId } ?: return false
        val expected = preferences.secretStorage.getMcpSecret(client.clientId)
        return !expected.isNullOrBlank() && constantTimeEquals(expected, effectiveToken)
    }

    /**
     * Handles an MCP JSON-RPC 2.0 request only when MCP Hub is enabled and the client token is verified.
     */
    fun handleJsonRpcRequest(clientId: String, authToken: String, rawJson: String): String {
        val idPlaceholder = JSONObject.NULL
        if (!_isEnabled.value) {
            return jsonRpcError(idPlaceholder, -32000, "HEADING MCP Hub is disabled")
        }
        val cleanToken = authToken.trim()
        val effectiveToken = if (cleanToken.contains(':')) cleanToken.substringAfter(':').trim() else cleanToken
        val resolvedClientId = clientId.takeIf { it.isNotBlank() } ?: resolveClientIdByToken(cleanToken).orEmpty()
        val client = _pairedClients.value.find { it.clientId == resolvedClientId }
        val expectedToken = if (resolvedClientId.isNotBlank()) preferences.secretStorage.getMcpSecret(resolvedClientId) else null
        if (client == null || expectedToken.isNullOrBlank() || !constantTimeEquals(expectedToken, effectiveToken)) {
            appendAudit(resolvedClientId.ifBlank { "unknown" }, "mcp/auth", false, "Unauthorized or revoked client token blocked")
            return jsonRpcError(idPlaceholder, -32001, "Unauthorized or revoked MCP client")
        }

        touchClientLastSeen(client.clientId)

        val now = System.currentTimeMillis()
        synchronized(clientCallTimestamps) {
            val stamps = clientCallTimestamps.getOrPut(clientId) { mutableListOf() }
            stamps.removeAll { now - it > rateWindowMs }
            if (stamps.size >= maxCallsPerWindow) {
                appendAudit(client.clientName, "mcp/rate_limit", false, "Rate limit exceeded (${maxCallsPerWindow} req / 10s)")
                return jsonRpcError(idPlaceholder, -32008, "MCP rate limit exceeded; retry shortly")
            }
            stamps.add(now)
        }

        return try {
            val req = JSONObject(rawJson)
            val rpcId = req.opt("id") ?: JSONObject.NULL
            val method = req.optString("method", "")
            when (method) {
                "initialize" -> {
                    val result = JSONObject().apply {
                        put("protocolVersion", "2024-11-05")
                        put("serverInfo", JSONObject().apply {
                            put("name", "HEADING-AI-MCP")
                            put("version", "1.9.15")
                        })
                        put("capabilities", JSONObject().apply {
                            put("tools", JSONObject())
                            put("resources", JSONObject())
                            put("prompts", JSONObject())
                        })
                    }
                    jsonRpcResult(rpcId, result)
                }
                "tools/list" -> {
                    val toolsArr = JSONArray()
                    SafetyPolicyEngine.toolCatalog
                        .filter { client.allowedScopes.contains(it.toolId) }
                        .forEach { meta ->
                            toolsArr.put(JSONObject().apply {
                                put("name", meta.toolId)
                                put("description", meta.description)
                                put("riskTier", meta.riskTier.code)
                                put("requiresConfirmation", meta.requiresUserConfirmation)
                                put("schemaVersion", meta.schemaVersion)
                                put("schemaPinHash", meta.schemaPinHash)
                            })
                        }
                    jsonRpcResult(rpcId, JSONObject().apply { put("tools", toolsArr) })
                }
                "tools/call" -> {
                    val params = req.optJSONObject("params") ?: JSONObject()
                    val toolName = params.optString("name", "")
                    if (!client.allowedScopes.contains(toolName)) {
                        appendAudit(client.clientName, toolName, false, "Tool scope not granted to client")
                        return jsonRpcError(rpcId, -32003, "Scope '$toolName' not granted")
                    }
                    val presentedPin = params.optString("schemaPinHash", "")
                    if (presentedPin.isNotBlank() && !SafetyPolicyEngine.verifySchemaPin(toolName, presentedPin)) {
                        appendAudit(client.clientName, toolName, false, "Schema drift detected for '$toolName'")
                        return jsonRpcError(rpcId, -32006, "Schema drift detected for '$toolName'; refresh tools/list before invoking")
                    }
                    val args = params.optJSONObject("arguments") ?: JSONObject()
                    val (argsValid, argsReason) = SafetyPolicyEngine.validateToolArguments(toolName, args)
                    if (!argsValid) {
                        appendAudit(client.clientName, toolName, false, argsReason)
                        return jsonRpcError(rpcId, -32602, argsReason)
                    }
                    val decision = SafetyPolicyEngine.evaluateAction(
                        toolId = toolName,
                        targetPackage = args.optString("packageName", "").takeIf { it.isNotBlank() },
                        payloadText = args.optString("text", "").takeIf { it.isNotBlank() }
                    )
                    if (!decision.allowed) {
                        appendAudit(client.clientName, toolName, false, decision.reason)
                        return jsonRpcError(rpcId, -32004, decision.reason)
                    }
                    if (decision.requiresConfirmation) {
                        appendAudit(client.clientName, toolName, false, "Blocked remote auto-confirm: requires on-device user confirmation")
                        return jsonRpcError(rpcId, -32005, "On-device user confirmation required for '$toolName'")
                    }
                    val dispatchResult = runBlocking(Dispatchers.IO) {
                        val executor = toolExecutorOverride ?: ToolExecutor(context)
                        executor.execute(
                            toolId = toolName,
                            args = args,
                            taskId = "mcp-${client.clientId}",
                            allowInteractiveConfirmation = false,
                            isRemoteInvocation = true
                        )
                    }
                    if (!dispatchResult.success && dispatchResult.requiresConfirmation) {
                        appendAudit(client.clientName, toolName, false, dispatchResult.outputSummary)
                        return jsonRpcError(rpcId, -32005, dispatchResult.outputSummary)
                    }
                    appendAudit(
                        client.clientName,
                        toolName,
                        dispatchResult.success,
                        if (dispatchResult.success) "Executed (${decision.riskTier.code}): ${dispatchResult.outputSummary.take(80)}"
                        else "Execution failed: ${dispatchResult.error}"
                    )
                    jsonRpcResult(rpcId, JSONObject().apply {
                        put("status", if (dispatchResult.success) "executed" else "failed")
                        put("tool", toolName)
                        put("riskTier", decision.riskTier.code)
                        put("verified", dispatchResult.verified)
                        put("output", SafetyPolicyEngine.wrapUntrustedToolOutput(client.clientId, dispatchResult.outputSummary))
                        if (dispatchResult.evidence.isNotBlank()) {
                            put("evidence", dispatchResult.evidence)
                        }
                        if (dispatchResult.error.isNotBlank()) {
                            put("error", dispatchResult.error)
                        }
                    })
                }
                "resources/list" -> {
                    val resArr = JSONArray().apply {
                        put(JSONObject().apply {
                            put("uri", "heading://tools/catalog")
                            put("name", "HEADING Dynamic Tool Registry")
                            put("mimeType", "application/json")
                        })
                        put(JSONObject().apply {
                            put("uri", "heading://device/status")
                            put("name", "Measured Device Telemetry Snapshot")
                            put("mimeType", "application/json")
                        })
                    }
                    jsonRpcResult(rpcId, JSONObject().put("resources", resArr))
                }
                "resources/read" -> {
                    val params = req.optJSONObject("params") ?: JSONObject()
                    val uri = params.optString("uri", "")
                    when (uri) {
                        "heading://tools/catalog" -> {
                            val payload = HeadingToolRegistry.toToolsJson(context).toString()
                            jsonRpcResult(
                                rpcId,
                                JSONObject().put(
                                    "contents",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("uri", uri)
                                            .put("mimeType", "application/json")
                                            .put("text", payload)
                                    )
                                )
                            )
                        }
                        "heading://device/status" -> {
                            jsonRpcResult(
                                rpcId,
                                JSONObject().put(
                                    "contents",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("uri", uri)
                                            .put("mimeType", "application/json")
                                            .put("text", JSONObject().put("networkMode", preferences.networkMode.name).put("toolCount", HeadingToolRegistry.getDynamicToolCount()).toString())
                                    )
                                )
                            )
                        }
                        else -> jsonRpcError(rpcId, -32602, "Unknown MCP resource URI '$uri'")
                    }
                }
                "prompts/list" -> {
                    val prompts = JSONArray().apply {
                        put(JSONObject().put("name", "heading_safety_audit").put("description", "Inspect active HEADING safety tiers and recent MCP tool audit events"))
                        put(JSONObject().put("name", "heading_offline_brief").put("description", "Summarize on-device tools and local memory availability"))
                    }
                    jsonRpcResult(rpcId, JSONObject().put("prompts", prompts))
                }
                "prompts/get" -> {
                    val name = req.optJSONObject("params")?.optString("name", "").orEmpty()
                    when (name) {
                        "heading_safety_audit" -> jsonRpcResult(
                            rpcId,
                            JSONObject().put("description", "Safety Audit Prompt").put(
                                "messages",
                                JSONArray().put(
                                    JSONObject()
                                        .put("role", "user")
                                        .put("content", JSONObject().put("type", "text").put("text", "Review HEADING MCP audit entries and verify no unconfirmed destructive actions exist."))
                                )
                            )
                        )
                        "heading_offline_brief" -> jsonRpcResult(
                            rpcId,
                            JSONObject().put("description", "Offline Capability Brief").put(
                                "messages",
                                JSONArray().put(
                                    JSONObject()
                                        .put("role", "user")
                                        .put("content", JSONObject().put("type", "text").put("text", "List verified offline-ready HEADING tools and check current RAM/storage tier."))
                                )
                            )
                        )
                        else -> jsonRpcError(rpcId, -32602, "Unknown MCP prompt '$name'")
                    }
                }
                else -> jsonRpcError(rpcId, -32601, "Method not supported: $method")
            }
        } catch (e: Exception) {
            jsonRpcError(idPlaceholder, -32700, "Malformed JSON-RPC request")
        }
    }

    fun getLocalLanIp(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress ?: "LAN Active"
                    }
                }
            }
            "127.0.0.1 (No LAN IPv4)"
        } catch (_: Exception) {
            "Unavailable"
        }
    }

    fun buildPairingBundle(useLoopbackForAdb: Boolean = false): JSONObject {
        val port = serverPort.value.takeIf { it > 0 } ?: McpServerHost.DEFAULT_PORT
        val lanIp = getLocalLanIp()
        val host = if (useLoopbackForAdb || _bindAddress.value == "127.0.0.1" || lanIp.startsWith("127.") || lanIp == "Unavailable") {
            "127.0.0.1"
        } else {
            lanIp
        }
        val baseUrl = "http://$host:$port"
        val pin = activePin.value?.pin.orEmpty()
        val pairingUri = if (pin.isNotBlank()) {
            "heading-pair://v1?url=$baseUrl&pin=$pin&type=phone-mcp"
        } else {
            "heading-pair://v1?url=$baseUrl&type=phone-mcp"
        }
        val cliPairCommand = if (pin.isNotBlank()) {
            "node desktop-mcp/dist/cli.js --pair-phone $baseUrl --pin $pin --name \"Desktop AI\""
        } else {
            "node desktop-mcp/dist/cli.js --pair-phone $baseUrl --pin <6_DIGIT_PIN> --name \"Desktop AI\""
        }
        val adbCommand = if (pin.isNotBlank()) {
            "adb forward tcp:$port tcp:$port && node desktop-mcp/dist/cli.js --pair-phone http://127.0.0.1:$port --pin $pin --name \"Desktop USB\""
        } else {
            "adb forward tcp:$port tcp:$port && node desktop-mcp/dist/cli.js --bridge-phone"
        }

        return JSONObject().apply {
            put("baseUrl", baseUrl)
            put("endpointUrl", "$baseUrl/mcp")
            put("sseUrl", "$baseUrl/sse")
            put("pairUrl", "$baseUrl/pair")
            put("pairingUri", pairingUri)
            put("cliPairCommand", cliPairCommand)
            put("adbCommand", adbCommand)
            put("clientConfigSnippet", buildClientConfigSnippet(baseUrl))
        }
    }

    fun buildClientConfigSnippet(baseUrl: String? = null): String {
        val resolvedBase = baseUrl ?: buildString {
            val port = serverPort.value.takeIf { it > 0 } ?: McpServerHost.DEFAULT_PORT
            val lanIp = getLocalLanIp()
            val host = if (_bindAddress.value == "127.0.0.1" || lanIp.startsWith("127.") || lanIp == "Unavailable") "127.0.0.1" else lanIp
            append("http://$host:$port")
        }
        val activeClientId = _pairedClients.value.lastOrNull()?.clientId ?: "<CLIENT_ID_FROM_PAIR>"
        val root = JSONObject().put(
            "mcpServers",
            JSONObject().put(
                "heading-android",
                JSONObject()
                    .put("command", "node")
                    .put("args", JSONArray(listOf("desktop-mcp/dist/cli.js", "--bridge-phone")))
                    .put(
                        "env",
                        JSONObject()
                            .put("HEADING_PHONE_URL", resolvedBase)
                            .put("HEADING_CLIENT_ID", activeClientId)
                            .put("HEADING_PHONE_TOKEN", "<TOKEN_FROM_PAIR_COMMAND>")
                    )
            )
        )
        return root.toString(2)
    }

    fun buildMcpRemoteConfigSnippet(baseUrl: String? = null): String {
        val resolvedBase = baseUrl ?: buildString {
            val port = serverPort.value.takeIf { it > 0 } ?: McpServerHost.DEFAULT_PORT
            val lanIp = getLocalLanIp()
            val host = if (_bindAddress.value == "127.0.0.1" || lanIp.startsWith("127.") || lanIp == "Unavailable") "127.0.0.1" else lanIp
            append("http://$host:$port")
        }
        val root = JSONObject().put(
            "mcpServers",
            JSONObject().put(
                "heading-android",
                JSONObject()
                    .put("command", "npx")
                    .put(
                        "args",
                        JSONArray(
                            listOf(
                                "-y",
                                "mcp-remote",
                                "$resolvedBase/mcp",
                                "--header",
                                "Authorization: Bearer <TOKEN_FROM_PAIR_COMMAND>",
                                "--allow-http"
                            )
                        )
                    )
            )
        )
        return root.toString(2)
    }

    fun buildClaudeCodeCommand(baseUrl: String? = null): String {
        val resolvedBase = baseUrl ?: buildString {
            val port = serverPort.value.takeIf { it > 0 } ?: McpServerHost.DEFAULT_PORT
            val lanIp = getLocalLanIp()
            val host = if (_bindAddress.value == "127.0.0.1" || lanIp.startsWith("127.") || lanIp == "Unavailable") "127.0.0.1" else lanIp
            append("http://$host:$port")
        }
        return "claude mcp add heading-android -- npx -y mcp-remote $resolvedBase/mcp --header \"Authorization: Bearer <TOKEN_FROM_PAIR_COMMAND>\" --allow-http"
    }

    private fun touchClientLastSeen(clientId: String) {
        val now = System.currentTimeMillis()
        val updated = _pairedClients.value.map {
            if (it.clientId == clientId) it.copy(lastSeenMs = now) else it
        }
        _pairedClients.value = updated
    }

    private fun appendAudit(clientName: String, method: String, allowed: Boolean, summary: String) {
        val entry = McpAuditEntry(System.currentTimeMillis(), clientName, method, allowed, summary)
        _auditLog.value = (listOf(entry) + _auditLog.value).take(50)
    }

    private fun savePairedClients(clients: List<McpPairedClient>) {
        val arr = JSONArray()
        clients.forEach { c ->
            arr.put(JSONObject().apply {
                put("clientId", c.clientId)
                put("clientName", c.clientName)
                put("pairedAtMs", c.pairedAtMs)
                put("lastSeenMs", c.lastSeenMs)
                put("scopes", JSONArray(c.allowedScopes.toList()))
            })
        }
        metaPrefs.edit().putString("mcp_paired_clients_v1", arr.toString()).apply()
    }

    private fun loadPairedClients(): List<McpPairedClient> {
        val raw = metaPrefs.getString("mcp_paired_clients_v1", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("clientId")
                    if (id.isBlank()) continue
                    val scopesArr = obj.optJSONArray("scopes")
                    val scopes = buildSet {
                        if (scopesArr != null) {
                            for (j in 0 until scopesArr.length()) add(scopesArr.optString(j))
                        }
                    }
                    add(
                        McpPairedClient(
                            clientId = id,
                            clientName = obj.optString("clientName", "LAN Client"),
                            pairedAtMs = obj.optLong("pairedAtMs", 0L),
                            allowedScopes = scopes,
                            lastSeenMs = obj.optLong("lastSeenMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun jsonRpcResult(id: Any, result: JSONObject): String = JSONObject().apply {
        put("jsonrpc", "2.0")
        put("id", id)
        put("result", result)
    }.toString()

    private fun jsonRpcError(id: Any, code: Int, message: String): String = JSONObject().apply {
        put("jsonrpc", "2.0")
        put("id", id)
        put("error", JSONObject().apply {
            put("code", code)
            put("message", message)
        })
    }.toString()

    companion object {
        @Volatile
        private var instance: McpHubManager? = null

        fun getInstance(context: Context, preferences: AppPreferences): McpHubManager {
            return instance ?: synchronized(this) {
                instance ?: McpHubManager(context.applicationContext, preferences).also { instance = it }
            }
        }
    }
}
