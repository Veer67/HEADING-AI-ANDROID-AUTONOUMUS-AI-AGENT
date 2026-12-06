package heading.ai.ztra.mcp

import android.content.Context
import heading.ai.ztra.automation.safety.PiiRedactor
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.security.DiagnosticRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

enum class TermuxAllowedCommand(
    val commandId: String,
    val label: String,
    val requiresConfirmation: Boolean,
    val description: String
) {
    GET_SYSTEM_INFO("get_system_info", "System Info", false, "Read Termux/proot kernel, arch, RAM & disk info"),
    LIST_PROJECT_FILES("list_project_files", "List Files", false, "List files inside the jailed Termux workspace directory"),
    READ_PROJECT_FILE("read_project_file", "Read File", false, "Read text file inside the jailed Termux workspace"),
    CHECK_SERVICE_STATUS("check_service_status", "Service Status", false, "Inspect local bridge health & active service status"),
    RUN_APPROVED_SCRIPT("run_approved_script", "Run Approved Script", true, "Execute pre-approved project script inside workspace jail (T2 confirmation required)")
}

data class TermuxBridgeStatus(
    val enabled: Boolean = false,
    val bridgeUrl: String = TermuxBridgeManager.DEFAULT_BRIDGE_URL,
    val hasToken: Boolean = false,
    val reachable: Boolean = false,
    val lastStatusNote: String = "Disabled by default. Offline AI runs natively via LiteRT-LM without Termux.",
    val recentOutputs: List<String> = emptyList()
)

/**
 * Strictly opt-in loopback-only (127.0.0.1) bridge for users who explicitly pair a local
 * Termux / Ubuntu proot-distro companion daemon. Disabled by default; never required for offline AI.
 */
class TermuxBridgeManager(
    private val context: Context,
    private val preferences: AppPreferences,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val _status = MutableStateFlow(loadInitialStatus())
    val status: StateFlow<TermuxBridgeStatus> = _status.asStateFlow()

    private fun loadInitialStatus(): TermuxBridgeStatus {
        val token = preferences.secretStorage.getSecureString(KEY_BRIDGE_TOKEN)
        return TermuxBridgeStatus(
            enabled = preferences.termuxBridgeEnabled,
            bridgeUrl = preferences.termuxBridgeUrl,
            hasToken = token.isNotBlank()
        )
    }

    fun setEnabled(enabled: Boolean) {
        preferences.termuxBridgeEnabled = enabled
        _status.value = _status.value.copy(
            enabled = enabled,
            reachable = if (enabled) _status.value.reachable else false,
            lastStatusNote = if (enabled) "Opt-in Termux bridge enabled (loopback 127.0.0.1 only)." else "Termux bridge disabled."
        )
    }

    fun configureBridge(url: String, bearerToken: String): Result<TermuxBridgeStatus> {
        val cleanUrl = url.trim().ifBlank { DEFAULT_BRIDGE_URL }
        validateLoopbackUrl(cleanUrl).onFailure { return Result.failure(it) }
        preferences.termuxBridgeUrl = cleanUrl
        if (bearerToken.isNotBlank()) {
            preferences.secretStorage.putSecureString(KEY_BRIDGE_TOKEN, bearerToken.trim())
        }
        val next = _status.value.copy(
            bridgeUrl = cleanUrl,
            hasToken = preferences.secretStorage.getSecureString(KEY_BRIDGE_TOKEN).isNotBlank(),
            lastStatusNote = "Saved loopback Termux bridge configuration."
        )
        _status.value = next
        return Result.success(next)
    }

    suspend fun probeHealth(): Result<String> = executeAllowlisted(
        command = TermuxAllowedCommand.CHECK_SERVICE_STATUS,
        relativeArg = "",
        userConfirmed = true
    )

    suspend fun executeAllowlisted(
        command: TermuxAllowedCommand,
        relativeArg: String = "",
        userConfirmed: Boolean = !command.requiresConfirmation
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!_status.value.enabled) {
            return@withContext Result.failure(IllegalStateException("Termux bridge is disabled. Enable opt-in pairing first."))
        }
        val url = _status.value.bridgeUrl
        validateLoopbackUrl(url).onFailure { return@withContext Result.failure(it) }

        if (command.requiresConfirmation && !userConfirmed) {
            return@withContext Result.failure(
                SecurityException("Confirmation required before executing '${command.commandId}'.")
            )
        }
        if (relativeArg.isNotBlank()) {
            validateJailedArg(relativeArg).onFailure { return@withContext Result.failure(it) }
        }
        val token = preferences.secretStorage.getSecureString(KEY_BRIDGE_TOKEN)
        if (token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Save a Termux bridge pairing token in Keystore first."))
        }

        val bodyJson = JSONObject().apply {
            put("command", command.commandId)
            put("arg", relativeArg.trim())
        }
        val req = Request.Builder()
            .url("${url.trimEnd('/')}/api/v1/execute")
            .addHeader("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return@withContext try {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty().take(MAX_OUTPUT_BYTES)
                val sanitized = PiiRedactor.redact(DiagnosticRedactor.redact(raw))
                if (!resp.isSuccessful) {
                    _status.value = _status.value.copy(
                        reachable = false,
                        lastStatusNote = "HTTP ${resp.code}: $sanitized"
                    )
                    return@withContext Result.failure(IllegalStateException("Bridge HTTP ${resp.code}: $sanitized"))
                }
                _status.value = _status.value.copy(
                    reachable = true,
                    lastStatusNote = "${command.commandId} ok (${sanitized.length} chars)",
                    recentOutputs = (listOf("[${command.commandId}] $sanitized") + _status.value.recentOutputs).take(12)
                )
                Result.success(sanitized)
            }
        } catch (t: Throwable) {
            val note = DiagnosticRedactor.redact(t.message ?: "Termux loopback bridge unreachable")
            _status.value = _status.value.copy(reachable = false, lastStatusNote = note)
            Result.failure(IllegalStateException(note))
        }
    }

    companion object {
        const val DEFAULT_BRIDGE_URL = "http://127.0.0.1:8787"
        const val KEY_BRIDGE_TOKEN = "termux_bridge_token"
        const val MAX_OUTPUT_BYTES = 32 * 1024

        fun validateLoopbackUrl(rawUrl: String): Result<Unit> {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Malformed bridge URL."))
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            if (scheme != "http" && scheme != "https") {
                return Result.failure(SecurityException("Only http/https loopback bridge URLs are allowed."))
            }
            if (host != "127.0.0.1" && host != "localhost") {
                return Result.failure(SecurityException("Termux bridge is strictly restricted to loopback (127.0.0.1 / localhost)."))
            }
            return Result.success(Unit)
        }

        fun validateJailedArg(rawArg: String): Result<Unit> {
            val trimmed = rawArg.trim()
            if (trimmed.startsWith("/") || trimmed.contains("..") || trimmed.contains(";") || trimmed.contains("|") || trimmed.contains("&") || trimmed.contains("`") || trimmed.contains("$(")) {
                return Result.failure(SecurityException("Blocked unsafe path or shell metacharacter in jailed Termux argument."))
            }
            return Result.success(Unit)
        }
    }
}
