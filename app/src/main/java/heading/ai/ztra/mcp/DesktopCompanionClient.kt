package heading.ai.ztra.mcp

import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class PairedDesktopDevice(
    val deviceId: String,
    val name: String,
    val baseUrl: String,
    val os: String,
    val sessionType: String,
    val pairedAtMs: Long,
    val capabilitiesJson: String = "[]"
)

/**
 * Authenticated LAN client for the independent HEADING Desktop Agent (Ubuntu Linux & Windows).
 * Keeps computer control completely separate from Android UI rendering.
 * Stores session tokens strictly in SecretStorage; respects NetworkMode policy.
 */
class DesktopCompanionClient(
    private val preferences: AppPreferences,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {

    fun listPairedDevices(): List<PairedDesktopDevice> {
        return try {
            val arr = JSONArray(preferences.pairedDesktopsJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        PairedDesktopDevice(
                            deviceId = o.optString("deviceId"),
                            name = o.optString("name", "Desktop Agent"),
                            baseUrl = o.optString("baseUrl"),
                            os = o.optString("os", "Unknown OS"),
                            sessionType = o.optString("sessionType", "unknown"),
                            pairedAtMs = o.optLong("pairedAtMs", 0L),
                            capabilitiesJson = o.optString("capabilitiesJson", "[]")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun revokePairedDevice(deviceId: String): Boolean {
        val current = listPairedDevices()
        val updated = current.filterNot { it.deviceId == deviceId }
        preferences.secretStorage.removeMcpSecret("desktop_$deviceId")
        saveDevices(updated)
        return updated.size != current.size
    }

    fun isEndpointAllowed(baseUrl: String, mode: NetworkMode = preferences.networkMode): Pair<Boolean, String> {
        val clean = baseUrl.trim().trimEnd('/')
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            return false to "Companion URL must start with http:// or https://"
        }
        return when (mode) {
            NetworkMode.OFFLINE_ONLY -> false to "Blocked: Offline-Only Mode disables LAN companion requests."
            NetworkMode.LAN_ONLY, NetworkMode.ASK_BEFORE_CLOUD, NetworkMode.ONLINE_ALLOWED -> {
                if (NetworkMode.isLanOrLoopbackUrl(clean) || mode == NetworkMode.ONLINE_ALLOWED) {
                    true to "Permitted"
                } else {
                    false to "Blocked by $mode: only LAN/loopback companion hosts are permitted."
                }
            }
        }
    }

    suspend fun pairWithPin(
        baseUrl: String,
        pin: String,
        clientLabel: String = "HEADING Android"
    ): Result<PairedDesktopDevice> = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        val (allowed, reason) = isEndpointAllowed(cleanUrl)
        if (!allowed) return@withContext Result.failure(IllegalStateException(reason))

        try {
            val payload = JSONObject().apply {
                put("pin", pin.trim())
                put("client_name", clientLabel)
            }.toString().toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url("$cleanUrl/api/pair/confirm")
                .post(payload)
                .build()

            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = try {
                        JSONObject(raw).optString("error", "HTTP ${resp.code}")
                    } catch (_: Exception) {
                        "HTTP ${resp.code}"
                    }
                    return@withContext Result.failure(Exception("Pairing failed: $msg"))
                }
                val json = JSONObject(raw)
                val token = json.optString("token", "")
                val deviceId = json.optString("device_id", "desktop-${System.currentTimeMillis()}")
                val platform = json.optJSONObject("platform")
                val osLabel = platform?.let { "${it.optString("os")} ${it.optString("version")}".trim() } ?: "Desktop Agent"
                val session = platform?.optString("session", "headless") ?: "headless"
                val name = json.optString("hostname", osLabel)
                val caps = json.optJSONArray("capabilities")?.toString() ?: "[]"

                if (token.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Desktop Agent did not issue an auth token"))
                }

                preferences.secretStorage.setMcpSecret("desktop_$deviceId", token)
                val device = PairedDesktopDevice(
                    deviceId = deviceId,
                    name = name,
                    baseUrl = cleanUrl,
                    os = osLabel,
                    sessionType = session,
                    pairedAtMs = System.currentTimeMillis(),
                    capabilitiesJson = caps
                )
                val updated = listPairedDevices().filterNot { it.deviceId == deviceId } + device
                saveDevices(updated)
                Result.success(device)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun registerClaimedDesktop(
        deviceId: String,
        name: String,
        baseUrl: String,
        os: String,
        sessionType: String,
        desktopToken: String,
        capabilities: List<String> = emptyList()
    ): Result<PairedDesktopDevice> {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        val (allowed, reason) = isEndpointAllowed(cleanUrl)
        if (!allowed) return Result.failure(IllegalStateException(reason))

        val cleanDeviceId = deviceId.trim()
        val cleanToken = desktopToken.trim()
        if (cleanDeviceId.isBlank() || cleanToken.length < 16) {
            return Result.failure(IllegalArgumentException("Invalid claimed desktop identifier or bearer token"))
        }

        preferences.secretStorage.setMcpSecret("desktop_$cleanDeviceId", cleanToken)
        val device = PairedDesktopDevice(
            deviceId = cleanDeviceId,
            name = name.ifBlank { os.ifBlank { "Desktop Companion" } },
            baseUrl = cleanUrl,
            os = os.ifBlank { "Desktop" },
            sessionType = sessionType.ifBlank { "desktop" },
            pairedAtMs = System.currentTimeMillis(),
            capabilitiesJson = JSONArray(capabilities).toString()
        )
        val updated = listPairedDevices().filterNot { it.deviceId == cleanDeviceId } + device
        saveDevices(updated)
        return Result.success(device)
    }

    suspend fun fetchCapabilities(deviceId: String): Result<JSONObject> = withContext(Dispatchers.IO) {
        callDeviceGet(deviceId, "/api/capabilities")
    }

    suspend fun discoverApps(deviceId: String): Result<JSONObject> = withContext(Dispatchers.IO) {
        callDeviceGet(deviceId, "/api/apps")
    }

    suspend fun checkHealth(deviceId: String): Result<UbuntuHealthSnapshot> = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        callDeviceGet(deviceId, "/api/health").map { json ->
            val rtt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            UbuntuHealthSnapshot(
                status = json.optString("status", "online"),
                version = json.optString("version", ""),
                deviceId = json.optString("device_id", deviceId),
                hostname = json.optString("hostname", "Ubuntu"),
                uptimeSeconds = json.optLong("uptime_seconds", 0L),
                pairedClient = json.optString("paired_client", "HEADING Android"),
                latencyMs = rtt
            )
        }
    }

    suspend fun fetchSystemResources(deviceId: String): Result<UbuntuSystemResources> = withContext(Dispatchers.IO) {
        callDeviceGet(deviceId, "/api/system/resources").map { json ->
            val mem = json.optJSONObject("memory")
            val disk = json.optJSONObject("disk")
            val loads = json.optJSONArray("load_average")
            UbuntuSystemResources(
                hostname = json.optString("hostname", "Ubuntu"),
                distro = json.optString("distro", json.optString("os", "Ubuntu Linux")),
                os = json.optString("os", "Linux"),
                kernel = json.optString("kernel", ""),
                architecture = json.optString("architecture", ""),
                cpuCount = json.optInt("cpu_count", 1),
                loadAverage1m = loads?.optDouble(0, 0.0) ?: 0.0,
                loadAverage5m = loads?.optDouble(1, 0.0) ?: 0.0,
                loadAverage15m = loads?.optDouble(2, 0.0) ?: 0.0,
                memTotalMb = if (mem != null && !mem.isNull("total_mb")) mem.optDouble("total_mb") else null,
                memAvailableMb = if (mem != null && !mem.isNull("available_mb")) mem.optDouble("available_mb") else null,
                memUsedMb = if (mem != null && !mem.isNull("used_mb")) mem.optDouble("used_mb") else null,
                memPercent = if (mem != null && !mem.isNull("percent")) mem.optDouble("percent") else null,
                diskTotalGb = disk?.optDouble("total_gb", 0.0) ?: 0.0,
                diskUsedGb = disk?.optDouble("used_gb", 0.0) ?: 0.0,
                diskFreeGb = disk?.optDouble("free_gb", 0.0) ?: 0.0,
                diskPercent = disk?.optDouble("percent", 0.0) ?: 0.0,
                uptimeSeconds = if (!json.isNull("uptime_seconds")) json.optLong("uptime_seconds") else null,
                cpuTempCelsius = if (!json.isNull("cpu_temp_c")) json.optDouble("cpu_temp_c") else null,
                workspaceDir = json.optString("workspace_dir", "~/HeadingWorkspace"),
                measuredAtSec = json.optLong("measured_at", System.currentTimeMillis() / 1000L)
            )
        }
    }

    suspend fun listFiles(deviceId: String, relativePath: String = ""): Result<UbuntuDirectoryListing> = withContext(Dispatchers.IO) {
        val body = JSONObject().put("path", relativePath)
        callDevicePost(deviceId, "/api/files/list", body).map { json ->
            val arr = json.optJSONArray("items") ?: JSONArray()
            val items = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name", "")
                    val fallbackRel = if (relativePath.isBlank()) name else "${relativePath.trimEnd('/')}/$name"
                    add(
                        UbuntuFileItem(
                            name = name,
                            path = o.optString("path", fallbackRel).ifBlank { fallbackRel },
                            isDir = o.optBoolean("is_dir", false),
                            sizeBytes = o.optLong("size", 0L),
                            modifiedAtSec = o.optLong("modified_at", 0L),
                            mode = o.optString("mode", "")
                        )
                    )
                }
            }
            UbuntuDirectoryListing(
                currentRelPath = json.optString("workspace_rel", relativePath).let { if (it == ".") "" else it },
                workspaceRoot = json.optString("workspace_root", "~/HeadingWorkspace"),
                items = items
            )
        }
    }

    suspend fun readFile(deviceId: String, relativePath: String): Result<UbuntuFileContent> = withContext(Dispatchers.IO) {
        val body = JSONObject().put("path", relativePath)
        callDevicePost(deviceId, "/api/files/read", body).map { json ->
            UbuntuFileContent(
                path = json.optString("path", relativePath),
                sha256 = json.optString("sha256", ""),
                sizeBytes = json.optLong("size", 0L),
                content = json.optString("content", "")
            )
        }
    }

    suspend fun writeFile(deviceId: String, relativePath: String, content: String): Result<UbuntuFileWriteResult> = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("path", relativePath)
            .put("content", content)
        callDevicePost(deviceId, "/api/files/write", body).map { json ->
            UbuntuFileWriteResult(
                ok = json.optBoolean("ok", false),
                path = json.optString("path", relativePath),
                bytesWritten = json.optInt("bytes_written", 0),
                sha256 = json.optString("sha256", ""),
                verified = json.optBoolean("verified", false)
            )
        }
    }

    suspend fun deleteFile(
        deviceId: String,
        relativePath: String,
        confirmed: Boolean,
        confirmSummary: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("path", relativePath)
            .put("confirmed", confirmed)
            .put("confirm_summary", confirmSummary)
        callDevicePost(deviceId, "/api/files/delete", body).map { json ->
            json.optBoolean("ok", true)
        }
    }

    suspend fun listProcesses(deviceId: String, query: String = ""): Result<List<UbuntuProcessInfo>> = withContext(Dispatchers.IO) {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        val path = if (encoded.isNotBlank()) "/api/processes?q=$encoded" else "/api/processes"
        callDeviceGet(deviceId, path).map { json ->
            val arr = json.optJSONArray("processes") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        UbuntuProcessInfo(
                            pid = o.optInt("pid", 0),
                            ppid = o.optInt("ppid", 0),
                            user = o.optString("user", ""),
                            cpuPercent = o.optDouble("cpu_percent", 0.0),
                            memPercent = o.optDouble("mem_percent", 0.0),
                            stat = o.optString("stat", ""),
                            command = o.optString("command", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun manageProcess(
        deviceId: String,
        pid: Int,
        signal: String,
        confirmed: Boolean,
        confirmSummary: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("pid", pid)
            .put("signal", signal)
            .put("confirmed", confirmed)
            .put("confirm_summary", confirmSummary)
        callDevicePost(deviceId, "/api/processes/manage", body).map { json ->
            "Signal ${json.optString("signal", signal)} delivered to PID ${json.optInt("pid", pid)}"
        }
    }

    suspend fun executeTerminalCommand(
        deviceId: String,
        command: String,
        cwd: String = "",
        timeoutSeconds: Int = 30,
        confirmed: Boolean = false,
        confirmSummary: String = ""
    ): Result<UbuntuCommandResult> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("command", command)
            put("cwd", cwd)
            put("timeout_seconds", timeoutSeconds.coerceIn(1, 120))
            put("confirmed", confirmed)
            if (confirmSummary.isNotBlank()) {
                put("confirm_summary", confirmSummary)
            }
        }
        callDevicePost(deviceId, "/api/terminal/exec", body).map { json ->
            UbuntuCommandResult(
                ok = json.optBoolean("ok", false),
                command = json.optString("command", command),
                cwd = json.optString("cwd", "."),
                exitCode = json.optInt("exit_code", -1),
                stdout = json.optString("stdout", ""),
                stderr = json.optString("stderr", ""),
                durationMs = json.optLong("duration_ms", 0L),
                riskTier = json.optString("risk_tier", "T0"),
                isPrivileged = json.optBoolean("is_privileged", false)
            )
        }
    }

    private fun callDeviceGet(deviceId: String, path: String): Result<JSONObject> {
        val resolved = resolveAuthorizedDevice(deviceId) ?: return Result.failure(
            IllegalArgumentException("Unknown paired desktop '$deviceId'")
        )
        val (device, token) = resolved.getOrElse { return Result.failure(it) }
        return try {
            val req = Request.Builder()
                .url("${device.baseUrl}$path")
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            executeJsonCall(req)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun callDevicePost(deviceId: String, path: String, payloadJson: JSONObject): Result<JSONObject> {
        val resolved = resolveAuthorizedDevice(deviceId) ?: return Result.failure(
            IllegalArgumentException("Unknown paired desktop '$deviceId'")
        )
        val (device, token) = resolved.getOrElse { return Result.failure(it) }
        return try {
            val reqBody = payloadJson.toString().toRequestBody("application/json".toMediaType())
            val req = Request.Builder()
                .url("${device.baseUrl}$path")
                .addHeader("Authorization", "Bearer $token")
                .post(reqBody)
                .build()
            executeJsonCall(req)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveAuthorizedDevice(deviceId: String): Result<Pair<PairedDesktopDevice, String>>? {
        val device = listPairedDevices().firstOrNull { it.deviceId == deviceId } ?: return null
        val (allowed, reason) = isEndpointAllowed(device.baseUrl)
        if (!allowed) return Result.failure(IllegalStateException(reason))
        val token = preferences.secretStorage.getMcpSecret("desktop_$deviceId")
            ?: return Result.failure(SecurityException("Missing credential token for ${device.name}; re-pair device"))
        return Result.success(device to token)
    }

    private fun executeJsonCall(req: Request): Result<JSONObject> {
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = try {
                    JSONObject(raw).optString("error", "").ifBlank { "HTTP ${resp.code}" }
                } catch (_: Exception) {
                    "HTTP ${resp.code}"
                }
                return if (resp.code == 401) {
                    Result.failure(SecurityException("HTTP 401 Unauthorized: $errMsg"))
                } else {
                    Result.failure(IllegalStateException("HTTP ${resp.code}: $errMsg"))
                }
            }
            return Result.success(JSONObject(raw))
        }
    }

    private fun saveDevices(list: List<PairedDesktopDevice>) {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("deviceId", d.deviceId)
                put("name", d.name)
                put("baseUrl", d.baseUrl)
                put("os", d.os)
                put("sessionType", d.sessionType)
                put("pairedAtMs", d.pairedAtMs)
                put("capabilitiesJson", d.capabilitiesJson)
            })
        }
        preferences.pairedDesktopsJson = arr.toString()
    }
}
