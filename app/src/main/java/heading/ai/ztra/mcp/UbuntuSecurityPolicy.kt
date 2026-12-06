package heading.ai.ztra.mcp

import heading.ai.ztra.automation.safety.RiskTier
import heading.ai.ztra.security.DiagnosticRedactor

/**
 * Security guardrails for real-time Ubuntu system control.
 * - Blocks catastrophic commands & secret/key/OTP exfiltration attempts.
 * - Flags privileged operations (sudo, systemctl, apt, chmod/chown, SIGKILL, system directories) as T3 privileged
 *   requiring explicit user confirmation and audit logging.
 * - Enforces relative workspace confinement for file read/write/delete requests.
 */
object UbuntuSecurityPolicy {

    private val prohibitedCommandPatterns = listOf(
        "rm -rf /",
        "rm -rf /*",
        "mkfs",
        ":(){ :|:& };:",
        "> /dev/sda",
        "> /dev/nvme",
        "dd if=/dev/zero of=/dev/",
        "chmod -r 777 /",
        "chown -r root /",
        "/etc/shadow",
        ".ssh/id_rsa",
        ".ssh/id_ed25519"
    )

    private val secretLeakTokens = listOf(
        "password",
        "passcode",
        "otp",
        "one-time",
        "cvv",
        "upi pin",
        "private_key",
        "aws_secret_access_key"
    )

    private val privilegedCommandPrefixes = listOf(
        "sudo ", "su ", "systemctl ", "service ", "apt ", "apt-get ",
        "dpkg ", "snap ", "chmod ", "chown ", "chgrp ", "shutdown",
        "reboot", "poweroff", "ufw ", "iptables ", "useradd ",
        "usermod ", "userdel ", "passwd", "mount ", "umount ",
        "kill ", "pkill ", "killall "
    )

    private val sensitiveSystemPaths = listOf(
        "/etc/", "/boot/", "/usr/", "/sys/", "/proc/", "/root/", "/var/lib/"
    )

    private val readOnlyCommands = setOf(
        "ls", "pwd", "whoami", "uname", "uptime", "free", "df", "du",
        "ps", "date", "id", "cat", "head", "tail", "wc", "grep", "find",
        "which", "lsb_release", "hostname", "arch", "nproc"
    )

    private val dangerousFindFlags = setOf(
        "-exec", "-execdir", "-ok", "-okdir", "-delete",
        "-fprint", "-fprintf", "-fls", "-fprint0"
    )

    private val dangerousGrepFlags = setOf(
        "--pre", "-f", "--file", "--files-from"
    )

    fun evaluateTerminalCommand(rawCommand: String): UbuntuSecurityVerdict {
        val clean = rawCommand.trim()
        val lower = clean.lowercase()
        val normalizedWs = lower.replace(Regex("\\s+"), " ")
        if (clean.isEmpty() || clean.contains('\u0000')) {
            return UbuntuSecurityVerdict(
                allowed = false,
                requiresConfirmation = false,
                isPrivileged = false,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                riskLevel = UbuntuRiskLevel.PROHIBITED,
                reason = "Command cannot be empty or contain null bytes.",
                normalizedTarget = ""
            )
        }

        val matchedBlocked = prohibitedCommandPatterns.firstOrNull { lower.contains(it) || normalizedWs.contains(it) }
        if (matchedBlocked != null) {
            return UbuntuSecurityVerdict(
                allowed = false,
                requiresConfirmation = false,
                isPrivileged = true,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                riskLevel = UbuntuRiskLevel.PROHIBITED,
                reason = "Blocked by HEADING Ubuntu Security Policy: catastrophic or secret-key target ('$matchedBlocked').",
                normalizedTarget = DiagnosticRedactor.redact(clean)
            )
        }

        val matchedSecret = secretLeakTokens.firstOrNull { lower.contains(it) }
        if (matchedSecret != null) {
            return UbuntuSecurityVerdict(
                allowed = false,
                requiresConfirmation = false,
                isPrivileged = false,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                riskLevel = UbuntuRiskLevel.PROHIBITED,
                reason = "Blocked by HEADING Safety Policy: commands referencing sensitive credentials ('$matchedSecret') are disallowed.",
                normalizedTarget = DiagnosticRedactor.redact(clean)
            )
        }

        if ((normalizedWs.contains("| sh") || normalizedWs.contains("| bash") || normalizedWs.contains("|sh") || normalizedWs.contains("|bash")) &&
            (normalizedWs.contains("curl ") || normalizedWs.contains("wget "))
        ) {
            return UbuntuSecurityVerdict(
                allowed = false,
                requiresConfirmation = false,
                isPrivileged = true,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                riskLevel = UbuntuRiskLevel.PROHIBITED,
                reason = "Blocked by Security Policy: piping remote scripts directly into a shell is prohibited.",
                normalizedTarget = DiagnosticRedactor.redact(clean)
            )
        }

        val isPrivileged = privilegedCommandPrefixes.any { normalizedWs.startsWith(it) || normalizedWs.contains(" $it") } ||
            sensitiveSystemPaths.any { normalizedWs.contains(it) }

        if (isPrivileged) {
            return UbuntuSecurityVerdict(
                allowed = true,
                requiresConfirmation = true,
                isPrivileged = true,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                riskLevel = UbuntuRiskLevel.PRIVILEGED_T3,
                reason = "Privileged Ubuntu operation detected (sudo/system service/package/system path). Explicit user approval required.",
                normalizedTarget = DiagnosticRedactor.redact(clean)
            )
        }

        val hasChaining = listOf(";", "&&", "||", ">", ">>", "<", "<<", "`", "$(", "|", "&", "\n", "\r", "{", "}", "(", ")", "\$IFS").any { clean.contains(it) }
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val firstToken = tokens.firstOrNull()?.lowercase().orEmpty()
        val safeArgs = tokens.drop(1).none { arg ->
            val lowArg = arg.lowercase()
            val flagName = lowArg.substringBefore('=')
            arg.contains("..") ||
                arg.startsWith("/") ||
                (firstToken == "find" && flagName in dangerousFindFlags) ||
                (firstToken == "grep" && (flagName in dangerousGrepFlags || lowArg.startsWith("-f")))
        }
        if (!hasChaining && firstToken in readOnlyCommands && safeArgs) {
            return UbuntuSecurityVerdict(
                allowed = true,
                requiresConfirmation = false,
                isPrivileged = false,
                riskTier = RiskTier.T0_READ_ONLY,
                riskLevel = UbuntuRiskLevel.READ_ONLY_T0,
                reason = "Read-only inspection command ($firstToken).",
                normalizedTarget = clean
            )
        }

        return UbuntuSecurityVerdict(
            allowed = true,
            requiresConfirmation = true,
            isPrivileged = false,
            riskTier = RiskTier.T2_EXTERNAL_CONFIRMABLE,
            riskLevel = UbuntuRiskLevel.CONFIRMABLE_OP_T2,
            reason = "Mutating or chained terminal command requires explicit confirmation before execution.",
            normalizedTarget = DiagnosticRedactor.redact(clean)
        )
    }

    fun evaluateFileOperation(op: String, rawPath: String, contentPreview: String = ""): UbuntuSecurityVerdict {
        val cleanPath = rawPath.trim()
        val lowerPath = cleanPath.lowercase()
        val action = op.trim().lowercase()

        if (cleanPath.isEmpty() && action != "list") {
            return UbuntuSecurityVerdict(
                allowed = false,
                requiresConfirmation = false,
                isPrivileged = false,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                riskLevel = UbuntuRiskLevel.PROHIBITED,
                reason = "File path is required.",
                normalizedTarget = cleanPath
            )
        }

        if (cleanPath.contains("..") || cleanPath.startsWith("/") || cleanPath.contains("\\") || cleanPath.contains('\u0000')) {
            val isPrivilegedTarget = sensitiveSystemPaths.any { lowerPath.startsWith(it) }
            return UbuntuSecurityVerdict(
                allowed = false,
                requiresConfirmation = false,
                isPrivileged = isPrivilegedTarget,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                riskLevel = UbuntuRiskLevel.PROHIBITED,
                reason = "Blocked by workspace jail: absolute paths, backslashes, null bytes, and '..' traversal are prohibited.",
                normalizedTarget = cleanPath
            )
        }

        val lowerContent = contentPreview.lowercase()
        if (action == "write" && secretLeakTokens.any { lowerContent.contains(it) }) {
            return UbuntuSecurityVerdict(
                allowed = false,
                requiresConfirmation = false,
                isPrivileged = false,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                riskLevel = UbuntuRiskLevel.PROHIBITED,
                reason = "Blocked by Safety Policy: file content appears to contain sensitive secrets or OTP/passwords.",
                normalizedTarget = cleanPath
            )
        }

        return when (action) {
            "list", "read" -> UbuntuSecurityVerdict(
                allowed = true,
                requiresConfirmation = false,
                isPrivileged = false,
                riskTier = RiskTier.T0_READ_ONLY,
                riskLevel = UbuntuRiskLevel.READ_ONLY_T0,
                reason = "Read-only workspace file $action.",
                normalizedTarget = cleanPath.ifBlank { "." }
            )
            "delete" -> UbuntuSecurityVerdict(
                allowed = true,
                requiresConfirmation = true,
                isPrivileged = true,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                riskLevel = UbuntuRiskLevel.PRIVILEGED_T3,
                reason = "Deleting workspace path '$cleanPath' permanently removes data and requires explicit confirmation.",
                normalizedTarget = cleanPath
            )
            else -> UbuntuSecurityVerdict(
                allowed = true,
                requiresConfirmation = true,
                isPrivileged = false,
                riskTier = RiskTier.T1_LOCAL_REVERSIBLE,
                riskLevel = UbuntuRiskLevel.CONFIRMABLE_OP_T2,
                reason = "Writing '$cleanPath' on the Ubuntu host requires confirmation before modifying files.",
                normalizedTarget = cleanPath
            )
        }
    }

    fun evaluateProcessAction(pid: Int, signal: String, ownerUser: String, commandName: String): UbuntuSecurityVerdict {
        val sig = signal.trim().uppercase()
        if (pid <= 1) {
            return UbuntuSecurityVerdict(
                allowed = false,
                requiresConfirmation = false,
                isPrivileged = true,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                riskLevel = UbuntuRiskLevel.PROHIBITED,
                reason = "Protected system PID $pid cannot be signaled.",
                normalizedTarget = "PID $pid ($commandName)"
            )
        }
        val isRootOwned = ownerUser.equals("root", ignoreCase = true)
        val isForceKill = sig == "SIGKILL"
        val privileged = isRootOwned || isForceKill || pid <= 100
        return UbuntuSecurityVerdict(
            allowed = true,
            requiresConfirmation = true,
            isPrivileged = privileged,
            riskTier = if (privileged) RiskTier.T3_HIGH_RISK_OR_PROHIBITED else RiskTier.T2_EXTERNAL_CONFIRMABLE,
            riskLevel = if (privileged) UbuntuRiskLevel.PRIVILEGED_T3 else UbuntuRiskLevel.CONFIRMABLE_OP_T2,
            reason = if (privileged) {
                "Privileged process signal $sig targeting PID $pid ($commandName, owner=$ownerUser). Requires explicit approval."
            } else {
                "Sending $sig to PID $pid ($commandName) requires confirmation."
            },
            normalizedTarget = "$sig PID=$pid ($commandName)"
        )
    }
}
