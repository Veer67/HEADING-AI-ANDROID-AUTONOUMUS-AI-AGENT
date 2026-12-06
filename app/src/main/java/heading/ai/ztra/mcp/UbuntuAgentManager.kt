package heading.ai.ztra.mcp

import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.data.memory.ToolExecutionLogDao
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.security.DiagnosticRedactor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Real-time Ubuntu & Linux companion orchestrator for HEADING AI.
 * Handles pairing, live connection heartbeat/latency state, workspace-jailed directory/file operations,
 * running process inspection/signaling, terminal execution, security confirmation gates, and audit logging.
 */
class UbuntuAgentManager(
    private val companionClient: DesktopCompanionClient,
    private val preferences: AppPreferences,
    private val toolLogDao: ToolExecutionLogDao?,
    private val scope: CoroutineScope
) {
    private val _pairedDevices = MutableStateFlow<List<PairedDesktopDevice>>(emptyList())
    val pairedDevices: StateFlow<List<PairedDesktopDevice>> = _pairedDevices.asStateFlow()

    private val _connectionState = MutableStateFlow(UbuntuConnectionState())
    val connectionState: StateFlow<UbuntuConnectionState> = _connectionState.asStateFlow()

    private val _resources = MutableStateFlow<UbuntuSystemResources?>(null)
    val resources: StateFlow<UbuntuSystemResources?> = _resources.asStateFlow()

    private val _directoryListing = MutableStateFlow<UbuntuDirectoryListing?>(null)
    val directoryListing: StateFlow<UbuntuDirectoryListing?> = _directoryListing.asStateFlow()

    private val _openedFile = MutableStateFlow<UbuntuFileContent?>(null)
    val openedFile: StateFlow<UbuntuFileContent?> = _openedFile.asStateFlow()

    private val _processes = MutableStateFlow<List<UbuntuProcessInfo>>(emptyList())
    val processes: StateFlow<List<UbuntuProcessInfo>> = _processes.asStateFlow()

    private val _terminalHistory = MutableStateFlow<List<UbuntuTerminalEntry>>(emptyList())
    val terminalHistory: StateFlow<List<UbuntuTerminalEntry>> = _terminalHistory.asStateFlow()

    private val _auditLog = MutableStateFlow<List<UbuntuAuditEntry>>(emptyList())
    val auditLog: StateFlow<List<UbuntuAuditEntry>> = _auditLog.asStateFlow()

    private val _pendingAction = MutableStateFlow<PendingUbuntuAction?>(null)
    val pendingAction: StateFlow<PendingUbuntuAction?> = _pendingAction.asStateFlow()

    private val _busyAction = MutableStateFlow(false)
    val busyAction: StateFlow<Boolean> = _busyAction.asStateFlow()

    private val _lastNotice = MutableStateFlow<String?>(null)
    val lastNotice: StateFlow<String?> = _lastNotice.asStateFlow()

    private var selectedDeviceId: String? = null
    private var heartbeatJob: Job? = null

    init {
        syncDevicesFromStorage()
    }

    fun syncDevicesFromStorage() {
        val list = companionClient.listPairedDevices()
        _pairedDevices.value = list
        if (list.isEmpty()) {
            selectedDeviceId = null
            _resources.value = null
            _directoryListing.value = null
            _processes.value = emptyList()
            _connectionState.value = UbuntuConnectionState(
                status = if (preferences.networkMode == NetworkMode.OFFLINE_ONLY) {
                    UbuntuLinkStatus.BLOCKED_BY_NETWORK_MODE
                } else {
                    UbuntuLinkStatus.NOT_PAIRED
                },
                activeDevice = null,
                statusDetail = if (preferences.networkMode == NetworkMode.OFFLINE_ONLY) {
                    "Offline-Only Mode blocks LAN companion connections."
                } else {
                    "No Ubuntu host paired. Enter host URL and 6-digit PIN."
                }
            )
        } else {
            val active = list.firstOrNull { it.deviceId == selectedDeviceId } ?: list.first()
            selectedDeviceId = active.deviceId
            if (_connectionState.value.activeDevice?.deviceId != active.deviceId ||
                _connectionState.value.status == UbuntuLinkStatus.NOT_PAIRED
            ) {
                _connectionState.value = _connectionState.value.copy(
                    activeDevice = active,
                    status = if (preferences.networkMode == NetworkMode.OFFLINE_ONLY) {
                        UbuntuLinkStatus.BLOCKED_BY_NETWORK_MODE
                    } else {
                        UbuntuLinkStatus.UNREACHABLE
                    },
                    statusDetail = "Ready to verify connection to ${active.name}"
                )
            }
        }
    }

    fun selectDevice(deviceId: String) {
        selectedDeviceId = deviceId
        val dev = _pairedDevices.value.firstOrNull { it.deviceId == deviceId }
        _connectionState.value = UbuntuConnectionState(
            status = UbuntuLinkStatus.CONNECTING,
            activeDevice = dev,
            statusDetail = "Switching active target to ${dev?.name ?: deviceId}"
        )
        scope.launch { refreshConnectionNow() }
    }

    fun startMonitoring(intervalMs: Long = 8_000L) {
        if (heartbeatJob?.isActive == true) return
        syncDevicesFromStorage()
        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                refreshConnectionNow()
                delay(intervalMs)
            }
        }
    }

    fun stopMonitoring() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    suspend fun pairUbuntuHost(baseUrl: String, pin: String): Result<PairedDesktopDevice> {
        _busyAction.value = true
        _connectionState.value = _connectionState.value.copy(
            status = UbuntuLinkStatus.CONNECTING,
            statusDetail = "Authenticating pairing PIN with $baseUrl..."
        )
        val res = companionClient.pairWithPin(baseUrl = baseUrl, pin = pin, clientLabel = "HEADING Android")
        res.onSuccess { device ->
            selectedDeviceId = device.deviceId
            syncDevicesFromStorage()
            recordAudit(
                toolId = "ubuntu_pair",
                target = "${device.name} (${device.baseUrl})",
                riskTier = "T2",
                isPrivileged = false,
                outcome = "EXECUTED",
                detail = "Paired host ${device.os}"
            )
            refreshConnectionNow()
            refreshResources()
            browseDirectory("")
        }.onFailure { err ->
            syncDevicesFromStorage()
            _lastNotice.value = err.message ?: "Pairing failed"
            recordAudit(
                toolId = "ubuntu_pair",
                target = baseUrl,
                riskTier = "T2",
                isPrivileged = false,
                outcome = "ERROR",
                detail = err.message ?: "Pairing error"
            )
        }
        _busyAction.value = false
        return res
    }

    fun registerClaimedDesktopDevice(
        deviceId: String,
        name: String,
        baseUrl: String,
        os: String,
        sessionType: String,
        desktopToken: String,
        capabilities: List<String> = emptyList()
    ): Result<PairedDesktopDevice> {
        val res = companionClient.registerClaimedDesktop(
            deviceId = deviceId,
            name = name,
            baseUrl = baseUrl,
            os = os,
            sessionType = sessionType,
            desktopToken = desktopToken,
            capabilities = capabilities
        )
        res.onSuccess { device ->
            selectedDeviceId = device.deviceId
            syncDevicesFromStorage()
            _lastNotice.value = "Paired ${device.name} (${device.os}) via phone PIN"
            scope.launch(Dispatchers.IO) {
                recordAudit(
                    toolId = "desktop_mobile_pin_claim",
                    target = "${device.name} (${device.baseUrl})",
                    riskTier = "T2",
                    isPrivileged = false,
                    outcome = "EXECUTED",
                    detail = "Desktop claimed phone PIN (${device.os} • ${device.sessionType})"
                )
                refreshConnectionNow()
                refreshResources()
                browseDirectory("")
            }
        }
        return res
    }

    suspend fun revokeDevice(deviceId: String) {
        val dev = _pairedDevices.value.firstOrNull { it.deviceId == deviceId }
        companionClient.revokePairedDevice(deviceId)
        syncDevicesFromStorage()
        recordAudit(
            toolId = "ubuntu_revoke",
            target = dev?.name ?: deviceId,
            riskTier = "T2",
            isPrivileged = true,
            outcome = "EXECUTED",
            detail = "Revoked host credentials and removed local pairing"
        )
        _lastNotice.value = "Revoked Ubuntu companion pairing"
    }

    suspend fun refreshConnectionNow(): UbuntuConnectionState {
        syncDevicesFromStorage()
        val dev = activeDeviceOrNull()
        if (dev == null) {
            return _connectionState.value
        }
        if (preferences.networkMode == NetworkMode.OFFLINE_ONLY) {
            val state = UbuntuConnectionState(
                status = UbuntuLinkStatus.BLOCKED_BY_NETWORK_MODE,
                activeDevice = dev,
                lastCheckedMs = System.currentTimeMillis(),
                statusDetail = "Blocked by Offline-Only Mode policy."
            )
            _connectionState.value = state
            return state
        }

        if (_connectionState.value.status != UbuntuLinkStatus.CONNECTED) {
            _connectionState.value = _connectionState.value.copy(
                status = UbuntuLinkStatus.CONNECTING,
                activeDevice = dev,
                statusDetail = "Probing ${dev.baseUrl}..."
            )
        }

        val healthRes = companionClient.checkHealth(dev.deviceId)
        val updated = healthRes.fold(
            onSuccess = { snap ->
                UbuntuConnectionState(
                    status = UbuntuLinkStatus.CONNECTED,
                    activeDevice = dev,
                    latencyMs = snap.latencyMs,
                    lastCheckedMs = System.currentTimeMillis(),
                    uptimeSeconds = snap.uptimeSeconds,
                    statusDetail = "Connected • ${snap.hostname} (${snap.latencyMs}ms)"
                )
            },
            onFailure = { err ->
                val linkStatus = when (err) {
                    is SecurityException -> UbuntuLinkStatus.AUTH_ERROR
                    is IllegalStateException -> if (err.message.orEmpty().contains("Blocked", ignoreCase = true)) {
                        UbuntuLinkStatus.BLOCKED_BY_NETWORK_MODE
                    } else UbuntuLinkStatus.UNREACHABLE
                    else -> UbuntuLinkStatus.UNREACHABLE
                }
                UbuntuConnectionState(
                    status = linkStatus,
                    activeDevice = dev,
                    latencyMs = null,
                    lastCheckedMs = System.currentTimeMillis(),
                    statusDetail = err.message ?: "Host unreachable"
                )
            }
        )
        _connectionState.value = updated
        return updated
    }

    suspend fun refreshResources(): Result<UbuntuSystemResources> {
        val dev = activeDeviceOrNull()
            ?: return Result.failure(IllegalStateException("No Ubuntu host paired."))
        val t0 = System.currentTimeMillis()
        val res = companionClient.fetchSystemResources(dev.deviceId)
        val elapsed = System.currentTimeMillis() - t0
        res.onSuccess { data ->
            _resources.value = data
            recordAudit("ubuntu_resources", data.hostname, "T0", false, "EXECUTED", "Load ${data.loadAverage1m} • Mem ${data.memPercent ?: 0.0}%", elapsed)
        }.onFailure { err ->
            _lastNotice.value = err.message
            recordAudit("ubuntu_resources", dev.name, "T0", false, "ERROR", err.message ?: "Resource query failed", elapsed)
        }
        return res
    }

    suspend fun browseDirectory(relativePath: String = ""): Result<UbuntuDirectoryListing> {
        val dev = activeDeviceOrNull()
            ?: return Result.failure(IllegalStateException("No Ubuntu host paired."))
        val verdict = UbuntuSecurityPolicy.evaluateFileOperation("list", relativePath)
        if (!verdict.allowed) {
            recordAudit("ubuntu_dir_list", relativePath, verdict.riskTier.code, verdict.isPrivileged, "BLOCKED", verdict.reason)
            return Result.failure(SecurityException(verdict.reason))
        }
        val t0 = System.currentTimeMillis()
        val res = companionClient.listFiles(dev.deviceId, relativePath)
        val elapsed = System.currentTimeMillis() - t0
        res.onSuccess { listing ->
            _directoryListing.value = listing
            recordAudit("ubuntu_dir_list", relativePath.ifBlank { "." }, "T0", false, "EXECUTED", "Listed ${listing.items.size} entries", elapsed)
        }.onFailure { err ->
            _lastNotice.value = err.message
            recordAudit("ubuntu_dir_list", relativePath.ifBlank { "." }, "T0", false, "ERROR", err.message ?: "List failed", elapsed)
        }
        return res
    }

    suspend fun readFile(relativePath: String): Result<UbuntuFileContent> {
        val dev = activeDeviceOrNull()
            ?: return Result.failure(IllegalStateException("No Ubuntu host paired."))
        val verdict = UbuntuSecurityPolicy.evaluateFileOperation("read", relativePath)
        if (!verdict.allowed) {
            recordAudit("ubuntu_file_read", relativePath, verdict.riskTier.code, verdict.isPrivileged, "BLOCKED", verdict.reason)
            return Result.failure(SecurityException(verdict.reason))
        }
        val t0 = System.currentTimeMillis()
        val res = companionClient.readFile(dev.deviceId, relativePath)
        val elapsed = System.currentTimeMillis() - t0
        res.onSuccess { content ->
            _openedFile.value = content
            recordAudit("ubuntu_file_read", relativePath, "T0", false, "EXECUTED", "Read ${content.sizeBytes}B sha256=${content.sha256.take(10)}", elapsed)
        }.onFailure { err ->
            _lastNotice.value = err.message
            recordAudit("ubuntu_file_read", relativePath, "T0", false, "ERROR", err.message ?: "Read failed", elapsed)
        }
        return res
    }

    fun requestWriteFile(relativePath: String, content: String) {
        val dev = activeDeviceOrNull()
        if (dev == null) {
            _lastNotice.value = "No Ubuntu host paired."
            return
        }
        val verdict = UbuntuSecurityPolicy.evaluateFileOperation("write", relativePath, content)
        if (!verdict.allowed) {
            _lastNotice.value = verdict.reason
            scope.launch {
                recordAudit("ubuntu_file_write", verdict.normalizedTarget, verdict.riskTier.code, verdict.isPrivileged, "BLOCKED", verdict.reason)
            }
            return
        }

        queueConfirmationAction(
            toolId = "ubuntu_file_write",
            title = "Confirm Workspace File Write",
            targetSummary = "Write ${content.length} chars to '${verdict.normalizedTarget}' on ${dev.name}",
            verdict = verdict
        ) {
            val t0 = System.currentTimeMillis()
            val res = companionClient.writeFile(dev.deviceId, verdict.normalizedTarget, content)
            val elapsed = System.currentTimeMillis() - t0
            res.map { written ->
                _openedFile.value = UbuntuFileContent(written.path, written.sha256, written.bytesWritten.toLong(), content)
                browseDirectory(_directoryListing.value?.currentRelPath.orEmpty())
                val msg = "Wrote ${written.bytesWritten}B to ${written.path} (SHA-256 verified=${written.verified})"
                recordAudit("ubuntu_file_write", written.path, verdict.riskTier.code, verdict.isPrivileged, "EXECUTED", msg, elapsed)
                msg
            }.onFailure { err ->
                recordAudit("ubuntu_file_write", verdict.normalizedTarget, verdict.riskTier.code, verdict.isPrivileged, "ERROR", err.message ?: "Write failed", elapsed)
            }
        }
    }

    fun requestDeleteFile(relativePath: String) {
        val dev = activeDeviceOrNull() ?: return
        val verdict = UbuntuSecurityPolicy.evaluateFileOperation("delete", relativePath)
        if (!verdict.allowed) {
            _lastNotice.value = verdict.reason
            scope.launch {
                recordAudit("ubuntu_file_write", verdict.normalizedTarget, verdict.riskTier.code, verdict.isPrivileged, "BLOCKED", verdict.reason)
            }
            return
        }
        queueConfirmationAction(
            toolId = "ubuntu_file_write",
            title = "Confirm File Deletion",
            targetSummary = "Delete '${verdict.normalizedTarget}' inside Ubuntu workspace on ${dev.name}",
            verdict = verdict
        ) {
            val t0 = System.currentTimeMillis()
            val summary = "User confirmed deletion of ${verdict.normalizedTarget}"
            val res = companionClient.deleteFile(dev.deviceId, verdict.normalizedTarget, confirmed = true, confirmSummary = summary)
            val elapsed = System.currentTimeMillis() - t0
            res.map {
                browseDirectory(_directoryListing.value?.currentRelPath.orEmpty())
                val msg = "Deleted '${verdict.normalizedTarget}'"
                recordAudit("ubuntu_file_write", verdict.normalizedTarget, verdict.riskTier.code, true, "EXECUTED", msg, elapsed)
                msg
            }.onFailure { err ->
                recordAudit("ubuntu_file_write", verdict.normalizedTarget, verdict.riskTier.code, true, "ERROR", err.message ?: "Delete failed", elapsed)
            }
        }
    }

    suspend fun refreshProcesses(query: String = ""): Result<List<UbuntuProcessInfo>> {
        val dev = activeDeviceOrNull()
            ?: return Result.failure(IllegalStateException("No Ubuntu host paired."))
        val t0 = System.currentTimeMillis()
        val res = companionClient.listProcesses(dev.deviceId, query)
        val elapsed = System.currentTimeMillis() - t0
        res.onSuccess { list ->
            _processes.value = list
            recordAudit("ubuntu_process_manage", "ps(${query.ifBlank { "all" }})", "T0", false, "EXECUTED", "Loaded ${list.size} processes", elapsed)
        }.onFailure { err ->
            _lastNotice.value = err.message
            recordAudit("ubuntu_process_manage", "ps", "T0", false, "ERROR", err.message ?: "Process query failed", elapsed)
        }
        return res
    }

    fun requestManageProcess(proc: UbuntuProcessInfo, signal: String) {
        val dev = activeDeviceOrNull() ?: return
        val verdict = UbuntuSecurityPolicy.evaluateProcessAction(proc.pid, signal, proc.user, proc.command)
        if (!verdict.allowed) {
            _lastNotice.value = verdict.reason
            scope.launch {
                recordAudit("ubuntu_process_manage", verdict.normalizedTarget, verdict.riskTier.code, verdict.isPrivileged, "BLOCKED", verdict.reason)
            }
            return
        }
        queueConfirmationAction(
            toolId = "ubuntu_process_manage",
            title = if (verdict.isPrivileged) "Privileged Process Signal ($signal)" else "Confirm Process Signal",
            targetSummary = "Send $signal to PID ${proc.pid} (${proc.command}, user=${proc.user}) on ${dev.name}",
            verdict = verdict
        ) {
            val t0 = System.currentTimeMillis()
            val summary = "User approved $signal on PID ${proc.pid} (${proc.command})"
            val res = companionClient.manageProcess(dev.deviceId, proc.pid, signal, confirmed = true, confirmSummary = summary)
            val elapsed = System.currentTimeMillis() - t0
            res.onSuccess { msg ->
                refreshProcesses()
                recordAudit("ubuntu_process_manage", verdict.normalizedTarget, verdict.riskTier.code, verdict.isPrivileged, "EXECUTED", msg, elapsed)
            }.onFailure { err ->
                recordAudit("ubuntu_process_manage", verdict.normalizedTarget, verdict.riskTier.code, verdict.isPrivileged, "ERROR", err.message ?: "Signal failed", elapsed)
            }
        }
    }

    suspend fun submitTerminalCommand(rawCommand: String, cwd: String = ""): Result<String> {
        val dev = activeDeviceOrNull()
            ?: return Result.failure(IllegalStateException("No Ubuntu host paired."))
        val verdict = UbuntuSecurityPolicy.evaluateTerminalCommand(rawCommand)
        if (!verdict.allowed) {
            recordAudit("ubuntu_terminal_exec", verdict.normalizedTarget, verdict.riskTier.code, verdict.isPrivileged, "BLOCKED", verdict.reason)
            appendTerminalEntry(
                UbuntuTerminalEntry(
                    id = UUID.randomUUID().toString(),
                    timestampMs = System.currentTimeMillis(),
                    command = rawCommand,
                    cwd = cwd.ifBlank { "." },
                    exitCode = -1,
                    stdout = "",
                    stderr = verdict.reason,
                    durationMs = 0L,
                    riskBadge = "BLOCKED",
                    isPrivileged = verdict.isPrivileged,
                    isError = true
                )
            )
            return Result.failure(SecurityException(verdict.reason))
        }

        if (verdict.requiresConfirmation) {
            queueConfirmationAction(
                toolId = "ubuntu_terminal_exec",
                title = if (verdict.isPrivileged) "Approve Privileged Ubuntu Command" else "Confirm Ubuntu Terminal Command",
                targetSummary = "Execute on ${dev.name}: ${verdict.normalizedTarget}",
                verdict = verdict
            ) {
                executeTerminalConfirmed(dev, rawCommand, cwd, verdict, confirmed = true)
            }
            return Result.success("Security confirmation requested (${verdict.riskTier.code}): ${verdict.reason}")
        }

        return executeTerminalConfirmed(dev, rawCommand, cwd, verdict, confirmed = false)
    }

    private suspend fun executeTerminalConfirmed(
        dev: PairedDesktopDevice,
        command: String,
        cwd: String,
        verdict: UbuntuSecurityVerdict,
        confirmed: Boolean
    ): Result<String> {
        _busyAction.value = true
        val t0 = System.currentTimeMillis()
        val res = companionClient.executeTerminalCommand(
            deviceId = dev.deviceId,
            command = command,
            cwd = cwd,
            timeoutSeconds = 30,
            confirmed = confirmed,
            confirmSummary = if (confirmed) "User approved [${verdict.riskTier.code}] command" else ""
        )
        val elapsed = System.currentTimeMillis() - t0
        _busyAction.value = false

        return res.fold(
            onSuccess = { out ->
                appendTerminalEntry(
                    UbuntuTerminalEntry(
                        id = UUID.randomUUID().toString(),
                        timestampMs = System.currentTimeMillis(),
                        command = out.command,
                        cwd = out.cwd,
                        exitCode = out.exitCode,
                        stdout = out.stdout,
                        stderr = out.stderr,
                        durationMs = out.durationMs,
                        riskBadge = out.riskTier,
                        isPrivileged = out.isPrivileged,
                        isError = out.exitCode != 0
                    )
                )
                recordAudit(
                    toolId = "ubuntu_terminal_exec",
                    target = verdict.normalizedTarget,
                    riskTier = verdict.riskTier.code,
                    isPrivileged = verdict.isPrivileged,
                    outcome = if (out.exitCode == 0) "EXECUTED" else "ERROR",
                    detail = "exit=${out.exitCode} (${out.durationMs}ms)",
                    durationMs = elapsed
                )
                val formatted = buildString {
                    appendLine("[${out.riskTier}] $ ${out.command} (exit=${out.exitCode}, ${out.durationMs}ms)")
                    if (out.stdout.isNotBlank()) appendLine(out.stdout.trimEnd())
                    if (out.stderr.isNotBlank()) appendLine("stderr: ${out.stderr.trimEnd()}")
                }.trim()
                Result.success(formatted)
            },
            onFailure = { err ->
                val msg = err.message ?: "Command failed"
                appendTerminalEntry(
                    UbuntuTerminalEntry(
                        id = UUID.randomUUID().toString(),
                        timestampMs = System.currentTimeMillis(),
                        command = command,
                        cwd = cwd.ifBlank { "." },
                        exitCode = -1,
                        stdout = "",
                        stderr = msg,
                        durationMs = elapsed,
                        riskBadge = verdict.riskTier.code,
                        isPrivileged = verdict.isPrivileged,
                        isError = true
                    )
                )
                recordAudit("ubuntu_terminal_exec", verdict.normalizedTarget, verdict.riskTier.code, verdict.isPrivileged, "ERROR", msg, elapsed)
                Result.failure(err)
            }
        )
    }

    fun approvePendingAction() {
        val pending = _pendingAction.value ?: return
        _pendingAction.value = null
        scope.launch {
            _busyAction.value = true
            val res = pending.onConfirm()
            _lastNotice.value = res.getOrElse { it.message ?: "Action failed" }
            _busyAction.value = false
        }
    }

    fun denyPendingAction() {
        val pending = _pendingAction.value ?: return
        _pendingAction.value = null
        scope.launch {
            recordAudit(
                toolId = pending.toolId,
                target = pending.verdict.normalizedTarget,
                riskTier = pending.verdict.riskTier.code,
                isPrivileged = pending.verdict.isPrivileged,
                outcome = "DENIED",
                detail = "Denied by user at security confirmation prompt"
            )
            _lastNotice.value = "Blocked: user denied '${pending.title}'"
        }
    }

    fun clearNotice() {
        _lastNotice.value = null
    }

    /**
     * Allows HEADING AI chat / voice / offline engine to execute Ubuntu operations via slash commands or natural prompts.
     * Returns null if prompt is unrelated to Ubuntu companion control.
     */
    suspend fun tryHandleAssistantPrompt(rawPrompt: String): String? {
        val trimmed = rawPrompt.trim()
        val lower = trimmed.lowercase()
        val isUbuntuIntent = lower.startsWith("/ubuntu") ||
            lower.startsWith("ubuntu ") ||
            lower.contains("ubuntu resources") ||
            lower.contains("ubuntu status") ||
            lower.contains("ubuntu processes")

        if (!isUbuntuIntent) return null

        val dev = activeDeviceOrNull()
        if (dev == null) {
            return "No Ubuntu companion host is paired yet. Open Hub -> More Features -> Ubuntu Agent and pair your Ubuntu machine first."
        }

        return when {
            lower == "/ubuntu status" || lower.contains("ubuntu status") || lower.contains("ubuntu resources") -> {
                val res = refreshResources()
                res.fold(
                    onSuccess = { r ->
                        val rawText = buildString {
                            appendLine("Ubuntu Host: ${r.hostname} (${r.distro}, kernel ${r.kernel})")
                            appendLine("CPU: ${r.cpuCount} cores | Load: ${r.loadAverage1m}, ${r.loadAverage5m}, ${r.loadAverage15m}")
                            appendLine("RAM: ${r.memUsedMb ?: "?"} / ${r.memTotalMb ?: "?"} MB (${r.memPercent ?: "?"}%)")
                            appendLine("Disk: ${r.diskUsedGb} / ${r.diskTotalGb} GB (${r.diskPercent}%)")
                            append("CPU Temp: ${r.cpuTempCelsius?.let { "$it °C" } ?: "Unavailable"}")
                        }
                        SafetyPolicyEngine.wrapUntrustedToolOutput("ubuntu_resources", rawText)
                    },
                    onFailure = { "Ubuntu resource check failed: ${it.message}" }
                )
            }
            lower.contains("ubuntu processes") || lower == "/ubuntu ps" -> {
                refreshProcesses().fold(
                    onSuccess = { list ->
                        val summary = list.take(10).joinToString("\n") { p ->
                            "PID ${p.pid} | ${p.user} | CPU ${p.cpuPercent}% | MEM ${p.memPercent}% | ${p.command}"
                        }
                        SafetyPolicyEngine.wrapUntrustedToolOutput("ubuntu_processes", summary)
                    },
                    onFailure = { "Ubuntu process inspection failed: ${it.message}" }
                )
            }
            lower.startsWith("/ubuntu ls") || lower.startsWith("ubuntu list") -> {
                val path = trimmed.substringAfter("ls", "").substringAfter("list", "").trim()
                browseDirectory(path).fold(
                    onSuccess = { d ->
                        val lines = d.items.take(20).joinToString("\n") { f ->
                            "${if (f.isDir) "[DIR]" else "[FILE]"} ${f.name} (${f.sizeBytes}B)"
                        }
                        SafetyPolicyEngine.wrapUntrustedToolOutput("ubuntu_dir_list", lines.ifBlank { "(empty directory)" })
                    },
                    onFailure = { "Directory listing failed: ${it.message}" }
                )
            }
            lower.startsWith("/ubuntu read ") || lower.startsWith("ubuntu read ") -> {
                val path = trimmed.substringAfter("read ").trim()
                readFile(path).fold(
                    onSuccess = { f -> SafetyPolicyEngine.wrapUntrustedToolOutput("ubuntu_file_read", f.content) },
                    onFailure = { "File read failed: ${it.message}" }
                )
            }
            else -> {
                val cmd = when {
                    lower.startsWith("/ubuntu exec ") -> trimmed.substringAfter("/ubuntu exec ").trim()
                    lower.startsWith("/ubuntu ") -> trimmed.removePrefix("/ubuntu ").trim()
                    else -> trimmed.substringAfter("ubuntu ").trim()
                }
                submitTerminalCommand(cmd).fold(
                    onSuccess = { out ->
                        if (out.startsWith("Security confirmation requested")) out
                        else SafetyPolicyEngine.wrapUntrustedToolOutput("ubuntu_terminal_exec", out)
                    },
                    onFailure = { "Ubuntu command blocked/failed: ${it.message}" }
                )
            }
        }
    }

    private fun queueConfirmationAction(
        toolId: String,
        title: String,
        targetSummary: String,
        verdict: UbuntuSecurityVerdict,
        onConfirm: suspend () -> Result<String>
    ) {
        scope.launch {
            recordAudit(toolId, verdict.normalizedTarget, verdict.riskTier.code, verdict.isPrivileged, "CONFIRM_PENDING", verdict.reason)
        }
        _pendingAction.value = PendingUbuntuAction(
            id = UUID.randomUUID().toString(),
            toolId = toolId,
            title = title,
            targetSummary = targetSummary,
            verdict = verdict,
            onConfirm = onConfirm
        )
    }

    private fun appendTerminalEntry(entry: UbuntuTerminalEntry) {
        _terminalHistory.value = (listOf(entry) + _terminalHistory.value).take(50)
    }

    private suspend fun recordAudit(
        toolId: String,
        target: String,
        riskTier: String,
        isPrivileged: Boolean,
        outcome: String,
        detail: String,
        durationMs: Long = 0L
    ) {
        val redactedTarget = DiagnosticRedactor.redact(target)
        val redactedDetail = DiagnosticRedactor.redact(detail)
        val entry = UbuntuAuditEntry(
            timestampMs = System.currentTimeMillis(),
            toolId = toolId,
            actionTarget = redactedTarget,
            riskTier = riskTier,
            isPrivileged = isPrivileged,
            outcome = outcome,
            detail = redactedDetail
        )
        _auditLog.value = (listOf(entry) + _auditLog.value).take(100)
        HeadingToolRegistry.recordExecution(
            dao = toolLogDao,
            toolId = toolId,
            success = outcome == "EXECUTED" || outcome == "ALLOWED",
            summary = "[$riskTier/$outcome] $redactedTarget — $redactedDetail",
            errorMessage = if (outcome == "ERROR" || outcome == "BLOCKED" || outcome == "DENIED") redactedDetail else "",
            durationMs = durationMs
        )
    }

    private fun activeDeviceOrNull(): PairedDesktopDevice? {
        val list = _pairedDevices.value
        return list.firstOrNull { it.deviceId == selectedDeviceId } ?: list.firstOrNull()
    }
}
