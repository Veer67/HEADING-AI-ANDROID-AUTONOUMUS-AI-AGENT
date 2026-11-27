package heading.ai.ztra.mcp

import heading.ai.ztra.automation.safety.RiskTier

enum class UbuntuLinkStatus(val label: String) {
    NOT_PAIRED("Not Paired"),
    CONNECTING("Connecting..."),
    CONNECTED("Connected"),
    AUTH_ERROR("Auth Error"),
    BLOCKED_BY_NETWORK_MODE("Offline Blocked"),
    UNREACHABLE("Unreachable")
}

data class UbuntuConnectionState(
    val status: UbuntuLinkStatus = UbuntuLinkStatus.NOT_PAIRED,
    val activeDevice: PairedDesktopDevice? = null,
    val latencyMs: Long? = null,
    val lastCheckedMs: Long = 0L,
    val uptimeSeconds: Long? = null,
    val statusDetail: String = "Pair an Ubuntu host to enable real-time control."
)

data class UbuntuHealthSnapshot(
    val status: String,
    val version: String,
    val deviceId: String,
    val hostname: String,
    val uptimeSeconds: Long,
    val pairedClient: String,
    val latencyMs: Long
)

data class UbuntuSystemResources(
    val hostname: String,
    val distro: String,
    val os: String,
    val kernel: String,
    val architecture: String,
    val cpuCount: Int,
    val loadAverage1m: Double,
    val loadAverage5m: Double,
    val loadAverage15m: Double,
    val memTotalMb: Double?,
    val memAvailableMb: Double?,
    val memUsedMb: Double?,
    val memPercent: Double?,
    val diskTotalGb: Double,
    val diskUsedGb: Double,
    val diskFreeGb: Double,
    val diskPercent: Double,
    val uptimeSeconds: Long?,
    val cpuTempCelsius: Double?,
    val workspaceDir: String,
    val measuredAtSec: Long
)

data class UbuntuFileItem(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val sizeBytes: Long,
    val modifiedAtSec: Long = 0L,
    val mode: String = ""
)

data class UbuntuDirectoryListing(
    val currentRelPath: String,
    val workspaceRoot: String,
    val items: List<UbuntuFileItem>
)

data class UbuntuFileContent(
    val path: String,
    val sha256: String,
    val sizeBytes: Long,
    val content: String
)

data class UbuntuFileWriteResult(
    val ok: Boolean,
    val path: String,
    val bytesWritten: Int,
    val sha256: String,
    val verified: Boolean
)

data class UbuntuProcessInfo(
    val pid: Int,
    val ppid: Int,
    val user: String,
    val cpuPercent: Double,
    val memPercent: Double,
    val stat: String,
    val command: String
)

data class UbuntuCommandResult(
    val ok: Boolean,
    val command: String,
    val cwd: String,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val durationMs: Long,
    val riskTier: String,
    val isPrivileged: Boolean
)

data class UbuntuTerminalEntry(
    val id: String,
    val timestampMs: Long,
    val command: String,
    val cwd: String,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val durationMs: Long,
    val riskBadge: String,
    val isPrivileged: Boolean,
    val isError: Boolean = false
)

enum class UbuntuRiskLevel {
    READ_ONLY_T0,
    WORKSPACE_MUTATION_T1,
    CONFIRMABLE_OP_T2,
    PRIVILEGED_T3,
    PROHIBITED
}

data class UbuntuSecurityVerdict(
    val allowed: Boolean,
    val requiresConfirmation: Boolean,
    val isPrivileged: Boolean,
    val riskTier: RiskTier,
    val riskLevel: UbuntuRiskLevel,
    val reason: String,
    val normalizedTarget: String
)

data class UbuntuAuditEntry(
    val timestampMs: Long,
    val toolId: String,
    val actionTarget: String,
    val riskTier: String,
    val isPrivileged: Boolean,
    val outcome: String, // ALLOWED, EXECUTED, CONFIRM_PENDING, DENIED, BLOCKED, ERROR
    val detail: String
)

data class PendingUbuntuAction(
    val id: String,
    val toolId: String,
    val title: String,
    val targetSummary: String,
    val verdict: UbuntuSecurityVerdict,
    val onConfirm: suspend () -> Result<String>
)
