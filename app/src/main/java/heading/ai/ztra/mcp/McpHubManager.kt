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
import java.security.SecureRandom
import java.util.UUID

data class McpPairedClient(
    val clientId: String,
    val clientName: String,
    val pairedAtMs: Long,
    val allowedScopes: Set<String>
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

    @Volatile
    private var toolExecutorOverride: ToolExecutor? = null

    fun attachToolExecutor(executor: ToolExecutor) {
        toolExecutorOverride = executor
    }

    fun startServer(bindAddress: String = "0.0.0.0", port: Int = McpServerHost.DEFAULT_PORT): Result<Int> {
        val result = serverHost.start(bindAddress, port)
        result.onSuccess { bound ->
            appendAudit("System", "mcp/http", true, "LAN MCP server listening on $bindAddress:$bound")
        }.onFailure { err ->
            appendAudit("System", "mcp/http", false, "Failed starting MCP server: ${err.message}")
        }
        return result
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
        _activePin.value = pin
        appendAudit("System", "mcp/pairing", true, "Generated 2-minute pairing PIN")
        return pin
    }

    fun approvePairing(clientName: String, submittedPin: String, scopes: Set<String> = setOf("device_status", "perceive_screen")): Result<String> {
        if (!_isEnabled.value) {
            return Result.failure(IllegalStateException("Enable MCP Hub before pairing a client"))
        }
        val current = _activePin.value
            ?: return Result.failure(IllegalStateException("No active pairing PIN; generate one first"))
        if (System.currentTimeMillis() > current.expiresAtMs) {
            _activePin.value = null
            return Result.failure(IllegalStateException("Pairing PIN expired"))
        }
        if (current.pin != submittedPin.trim()) {
            appendAudit(clientName, "mcp/pair", false, "Invalid pairing PIN rejected")
            return Result.failure(SecurityException("Invalid pairing PIN"))
        }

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

    fun isClientAuthorized(clientId: String, authToken: String): Boolean {
        if (!_isEnabled.value) return false
        val client = _pairedClients.value.find { it.clientId == clientId } ?: return false
        val expected = preferences.secretStorage.getMcpSecret(client.clientId)
        return !expected.isNullOrBlank() && expected == authToken
    }

    /**
     * Handles an MCP JSON-RPC 2.0 request only when MCP Hub is enabled and the client token is verified.
     */
    fun handleJsonRpcRequest(clientId: String, authToken: String, rawJson: String): String {
        val idPlaceholder = JSONObject.NULL
        if (!_isEnabled.value) {
            return jsonRpcError(idPlaceholder, -32000, "HEADING MCP Hub is disabled")
        }
        val client = _pairedClients.value.find { it.clientId == clientId }
        val expectedToken = preferences.secretStorage.getMcpSecret(clientId)
        if (client == null || expectedToken.isNullOrBlank() || expectedToken != authToken) {
            appendAudit(clientId, "mcp/auth", false, "Unauthorized or revoked client token blocked")
            return jsonRpcError(idPlaceholder, -32001, "Unauthorized or revoked MCP client")
        }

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
                            allowedScopes = scopes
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
