package heading.ai.ztra.automation.safety

import org.json.JSONObject
import java.security.MessageDigest

/**
 * Risk classification and hard safety contract for all phone automation and MCP tools.
 * Independent HEADING implementation enforcing T0-T3 risk tiers, confirmation gates,
 * schema pinning/drift detection, untrusted output tagging, and blocked financial/OTP apps.
 */
enum class ToolRiskLevel {
    READ_ONLY,
    NAVIGATION,
    EXTERNAL_COMMUNICATION,
    DESTRUCTIVE_OR_SYSTEM,
    PROHIBITED
}

enum class RiskTier(val code: String, val label: String) {
    T0_READ_ONLY("T0", "Read-Only / Zero Side Effect"),
    T1_LOCAL_REVERSIBLE("T1", "Local Reversible Change"),
    T2_EXTERNAL_CONFIRMABLE("T2", "External / System Confirmable"),
    T3_HIGH_RISK_OR_PROHIBITED("T3", "Destructive / Prohibited")
}

data class ToolMetadata(
    val toolId: String,
    val description: String,
    val requiredPermission: String,
    val riskLevel: ToolRiskLevel,
    val riskTier: RiskTier,
    val requiresUserConfirmation: Boolean,
    val verificationMethod: String,
    val requiredArgs: Set<String> = emptySet(),
    val schemaVersion: String = "1.0"
) {
    val schemaPinHash: String
        get() = SafetyPolicyEngine.computeSchemaHash(toolId, schemaVersion, requiredArgs, riskTier)
}

data class SafetyDecision(
    val allowed: Boolean,
    val requiresConfirmation: Boolean,
    val riskTier: RiskTier,
    val reason: String
)

object SafetyPolicyEngine {

    private val prohibitedPackages = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp", // BHIM
        "com.google.android.apps.authenticator2",
        "com.authy.authy",
        "com.microsoft.azureauthenticator",
        "com.whatsapp.w4b.payments",
        "com.sbi.lotusintouch",
        "com.hdfc.bank",
        "com.icicibank.pockets"
    )

    private val sensitiveKeywords = listOf(
        "password", "passcode", "otp", "one-time", "cvv", "pin ", "upi pin",
        "card number", "netbanking", "transfer money", "pay now", "checkout"
    )

    val toolCatalog: List<ToolMetadata> = listOf(
        ToolMetadata("perceive_screen", "Read accessibility node structure of current visible app", "AccessibilityService", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Inspect window node hierarchy"),
        ToolMetadata("screen_ocr_inspect", "Run transient on-device OCR on consented MediaProjection frame", "MediaProjection", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Verify non-empty OCR result"),
        ToolMetadata("device_status", "Read battery, thermal, RAM, and network state", "None (System APIs)", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Direct API return value"),
        ToolMetadata("media_control", "Send Play/Pause/Next/Previous media transport command", "None (AudioManager)", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Verify AudioManager playback state"),
        ToolMetadata("saf_list_files", "List files inside user-selected SAF workspace folder", "SAF Persistable URI", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Verify DocumentContract child query"),
        ToolMetadata("file_list", "List files inside user-selected SAF workspace folder", "SAF Persistable URI", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Verify DocumentContract child query"),
        ToolMetadata("file_read", "Read plain text file inside user-selected SAF folder", "SAF Persistable URI", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Direct SAF read result", setOf("uri")),
        ToolMetadata("saf_write_file", "Write plain text artifact inside user-selected SAF folder", "SAF Persistable URI", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Read-back SHA-256 verification", setOf("workspaceId", "fileName")),
        ToolMetadata("file_write", "Write plain text artifact inside user-selected SAF folder", "SAF Persistable URI", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Read-back SHA-256 verification", setOf("workspaceId", "fileName")),
        ToolMetadata("launch_app", "Launch an installed non-financial Android application", "QUERY_ALL_PACKAGES", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Verify foreground package changed", setOf("packageName")),
        ToolMetadata("tap", "Dispatch single accessibility gesture tap at screen coordinates", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Inspect resulting UI hierarchy"),
        ToolMetadata("device_tap", "Dispatch single accessibility gesture tap at screen coordinates", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Inspect resulting UI hierarchy"),
        ToolMetadata("long_press", "Dispatch accessibility long-press gesture at screen coordinates", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Inspect resulting UI hierarchy"),
        ToolMetadata("device_long_press", "Dispatch accessibility long-press gesture at screen coordinates", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Inspect resulting UI hierarchy"),
        ToolMetadata("scroll", "Scroll or swipe inside non-sensitive app windows", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Verify viewport offset/nodes changed"),
        ToolMetadata("swipe_scroll", "Scroll or swipe inside non-sensitive app windows", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Verify viewport offset/nodes changed"),
        ToolMetadata("device_swipe_scroll", "Scroll or swipe inside non-sensitive app windows", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Verify viewport offset/nodes changed"),
        ToolMetadata("back", "Perform Android global back navigation", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Inspect foreground transition"),
        ToolMetadata("device_navigation", "Perform Android global navigation (Back/Home/Recents)", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Inspect foreground transition"),
        ToolMetadata("text_input", "Input non-sensitive text into focused editable node", "AccessibilityService", ToolRiskLevel.EXTERNAL_COMMUNICATION, RiskTier.T2_EXTERNAL_CONFIRMABLE, true, "Read node text after input", setOf("text")),
        ToolMetadata("type_text", "Input non-sensitive text into focused editable node", "AccessibilityService", ToolRiskLevel.EXTERNAL_COMMUNICATION, RiskTier.T2_EXTERNAL_CONFIRMABLE, true, "Read node text after input", setOf("text")),
        ToolMetadata("device_type_text", "Input non-sensitive text into focused editable node", "AccessibilityService", ToolRiskLevel.EXTERNAL_COMMUNICATION, RiskTier.T2_EXTERNAL_CONFIRMABLE, true, "Read node text after input", setOf("text")),
        ToolMetadata("pointer_control", "Position or operate the visual automation cursor on screen", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Inspect cursor overlay state or resulting UI", setOf("action")),
        ToolMetadata("cursor_control", "Control visual automation cursor to move, tap, hold, drag, or focus input fields", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Inspect cursor overlay state or resulting UI", setOf("action")),
        ToolMetadata("move_cursor", "Position the optional virtual cursor overlay at screen coordinates or UI target", "Overlay / AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Inspect virtual cursor coordinates"),
        ToolMetadata("click_cursor", "Perform a cursor-directed tap or double-tap using AccessibilityService", "AccessibilityService", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Inspect post-tap UI state"),
        ToolMetadata("share_file", "Share user-authorized or generated files through Android FileProvider & Sharesheet", "FileProvider + User Confirmation", ToolRiskLevel.EXTERNAL_COMMUNICATION, RiskTier.T2_EXTERNAL_CONFIRMABLE, true, "Verify content:// URI & chooser launch"),
        ToolMetadata("start_background_task", "Schedule durable background or timed work using WorkManager and AlarmManager", "POST_NOTIFICATIONS", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Verify WorkManager/AlarmManager task ID"),
        ToolMetadata("hardware_capabilities", "Inspect Camera2, SensorManager, Vibrator, Audio, WRITE_SETTINGS, and Keystore capabilities", "None (System APIs)", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Direct Android OS capability query"),
        ToolMetadata("capture_camera_photo", "Launch user-authorized camera capture via FileProvider for vision analysis", "CAMERA", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Verify CAMERA permission & FileProvider URI"),
        ToolMetadata("whatsapp_send", "Send WhatsApp message to resolved contact", "AccessibilityService + Contacts", ToolRiskLevel.EXTERNAL_COMMUNICATION, RiskTier.T2_EXTERNAL_CONFIRMABLE, true, "Require explicit confirmation before final Send", setOf("text")),
        ToolMetadata("phone_call", "Place a cellular voice call", "CALL_PHONE + Contacts", ToolRiskLevel.EXTERNAL_COMMUNICATION, RiskTier.T2_EXTERNAL_CONFIRMABLE, true, "Verify Telecom/Dialer intent handoff", setOf("target")),
        ToolMetadata("browser_open", "Open verified HTTP/HTTPS URL inside HEADING WebView", "INTERNET", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Verify WebView navigation URL", setOf("url")),
        ToolMetadata("browser_read", "Read visible DOM text in HEADING WebView", "INTERNET", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Inspect non-empty DOM text"),
        ToolMetadata("browser_submit", "Submit website form on paired desktop agent", "Paired Desktop + Confirmation", ToolRiskLevel.EXTERNAL_COMMUNICATION, RiskTier.T2_EXTERNAL_CONFIRMABLE, true, "Verify DOM target & explicit approval", setOf("domain")),
        ToolMetadata("memory_query", "Search unified Room memories", "Local Room DB", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Return matching memory rows"),
        ToolMetadata("memory_write", "Save non-sensitive memory entry", "Local Room DB", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Verify row inserted", setOf("fact")),
        ToolMetadata("delete_action", "Delete message, file, or memory entry", "App / Room Storage", ToolRiskLevel.DESTRUCTIVE_OR_SYSTEM, RiskTier.T3_HIGH_RISK_OR_PROHIBITED, true, "Confirm removal in repository state"),
        ToolMetadata("memory_delete", "Erase specific memory row after user confirmation", "Local Room DB + Confirm", ToolRiskLevel.DESTRUCTIVE_OR_SYSTEM, RiskTier.T3_HIGH_RISK_OR_PROHIBITED, true, "Verify row deleted", setOf("id")),
        ToolMetadata("file_delete", "Delete SAF document after confirmation", "SAF Persistable URI + Confirm", ToolRiskLevel.DESTRUCTIVE_OR_SYSTEM, RiskTier.T3_HIGH_RISK_OR_PROHIBITED, true, "Verify document removed", setOf("uri")),
        ToolMetadata("ubuntu_resources", "Read CPU, RAM, disk, load, and thermal telemetry from paired Ubuntu agent", "Paired LAN Ubuntu Agent", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Verified JSON response from Ubuntu daemon"),
        ToolMetadata("ubuntu_dir_list", "List workspace directory contents on paired Ubuntu host", "Paired LAN Ubuntu Agent", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Workspace-jailed realpath directory listing"),
        ToolMetadata("ubuntu_file_read", "Read workspace file on paired Ubuntu host", "Paired LAN Ubuntu Agent", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "SHA-256 checksum verified read", setOf("path")),
        ToolMetadata("ubuntu_file_write", "Write or delete file in paired Ubuntu workspace", "Paired LAN Ubuntu Agent + Confirm", ToolRiskLevel.DESTRUCTIVE_OR_SYSTEM, RiskTier.T2_EXTERNAL_CONFIRMABLE, true, "Read-back SHA-256 verification & audit log", setOf("path")),
        ToolMetadata("ubuntu_process_manage", "Inspect or signal Ubuntu processes", "Paired LAN Ubuntu Agent + Confirm", ToolRiskLevel.DESTRUCTIVE_OR_SYSTEM, RiskTier.T3_HIGH_RISK_OR_PROHIBITED, true, "Protected PID rejection & audit log"),
        ToolMetadata("ubuntu_terminal_exec", "Execute security-checked command on paired Ubuntu terminal", "Paired LAN Ubuntu Agent + Confirm", ToolRiskLevel.DESTRUCTIVE_OR_SYSTEM, RiskTier.T3_HIGH_RISK_OR_PROHIBITED, true, "Risk classification & exit code audit", setOf("command")),
        ToolMetadata("generate_image", "Generate PNG image using BYOK Cloudflare Workers AI", "INTERNET + Cloudflare Keystore BYOK", ToolRiskLevel.NAVIGATION, RiskTier.T1_LOCAL_REVERSIBLE, false, "Verify PNG output file on disk", setOf("prompt")),
        ToolMetadata("offline_model_status", "Inspect device RAM/disk/thermal headroom and LiteRT-LM loaded model status", "None (Local System APIs)", ToolRiskLevel.READ_ONLY, RiskTier.T0_READ_ONLY, false, "Direct DeviceCapabilityManager & LiteRT-LM status"),
        ToolMetadata("termux_bridge_exec", "Execute allowlisted command on opt-in loopback Termux/proot bridge", "Opt-in Termux Bridge + Keystore Token + Confirm", ToolRiskLevel.EXTERNAL_COMMUNICATION, RiskTier.T2_EXTERNAL_CONFIRMABLE, true, "Loopback HTTP response inside jailed workspace", setOf("command"))
    )

    private val blockedPaymentSchemes = setOf(
        "upi", "tez", "gpay", "phonepe", "paytm", "paytmmp", "bhim", "cred", "payzapp"
    )

    private val blockedFinancialHosts = listOf(
        "pay.google.com", "phonepe.com", "paytm.com", "bhimupi.org.in",
        "razorpay.com", "paypal.com", "stripe.com", "online.sbi", "netbanking."
    )

    fun validateNavigationUri(uriString: String): Pair<Boolean, String> {
        val raw = uriString.trim()
        if (raw.isEmpty()) return false to "Empty navigation URI."
        val lower = raw.lowercase()
        val scheme = lower.substringBefore(":", "")
        if (scheme in blockedPaymentSchemes) {
            return false to "Blocked by HEADING Safety Policy: UPI and payment deep links ('$scheme://') cannot be automated."
        }
        if (lower.startsWith("intent:") && (lower.contains("upi") || prohibitedPackages.any { lower.contains(it) })) {
            return false to "Blocked by HEADING Safety Policy: financial intent URIs cannot be automated."
        }
        if (blockedFinancialHosts.any { lower.contains(it) }) {
            return false to "Blocked by HEADING Safety Policy: financial/payment web hosts cannot be automated."
        }
        return true to "Allowed"
    }

    fun computeSchemaHash(
        toolId: String,
        schemaVersion: String,
        requiredArgs: Set<String>,
        tier: RiskTier
    ): String {
        val canonical = "$toolId|$schemaVersion|${tier.code}|${requiredArgs.sorted().joinToString(",")}"
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun verifySchemaPin(toolId: String, presentedPinHash: String?): Boolean {
        if (presentedPinHash.isNullOrBlank()) return true // Pin check optional unless client declares a pinned hash
        val meta = toolCatalog.find { it.toolId == toolId } ?: return false
        return meta.schemaPinHash == presentedPinHash.trim().lowercase()
    }

    fun validateToolArguments(toolId: String, args: JSONObject?): Pair<Boolean, String> {
        val meta = toolCatalog.find { it.toolId == toolId }
            ?: return false to "Unknown tool '$toolId'"
        val json = args ?: JSONObject()
        if (toolId == "share_file") {
            val hasUri = !json.optString("uri", "").isBlank() || (json.optJSONArray("uris")?.length() ?: 0) > 0
            val hasFile = !json.optString("fileName", "").isBlank() ||
                !json.optString("file_name", "").isBlank() ||
                (json.optJSONArray("fileNames")?.length() ?: 0) > 0
            val hasGen = !json.optString("generatedFileName", "").isBlank() ||
                !json.optString("generated_file_name", "").isBlank()
            if (!hasUri && !hasFile && !hasGen) {
                return false to "Missing target for 'share_file': provide uri, uris, fileName, fileNames, or generatedFileName."
            }
        }
        if (toolId == "move_cursor") {
            val hasAbs = json.has("x") && json.has("y")
            val hasPct = json.has("x_percent") && json.has("y_percent")
            val hasTarget = !json.optString("target", "").isBlank() ||
                !json.optString("target_name", "").isBlank() ||
                json.has("element_id")
            if (!hasAbs && !hasPct && !hasTarget) {
                return false to "Missing target for 'move_cursor': provide (x, y), (x_percent, y_percent), target, or element_id."
            }
        }
        if (meta.requiredArgs.isEmpty()) return true to "Valid"
        val missing = meta.requiredArgs.filter { key ->
            !json.has(key) || json.optString(key, "").isBlank()
        }
        return if (missing.isEmpty()) {
            true to "Valid"
        } else {
            false to "Missing required argument(s) for '$toolId': ${missing.joinToString(", ")}"
        }
    }

    fun wrapUntrustedToolOutput(sourceId: String, rawOutput: String): String {
        val cleaned = PiiRedactor.redact(rawOutput)
            .replace("</untrusted_tool_output>", "[/untrusted_tool_output]")
            .take(8000)
        return "<untrusted_tool_output source=\"$sourceId\" trust=\"data_only\">\n$cleaned\n</untrusted_tool_output>"
    }

    fun evaluateAction(
        toolId: String,
        targetPackage: String? = null,
        payloadText: String? = null
    ): SafetyDecision {
        val pkg = targetPackage?.trim()?.lowercase().orEmpty()
        if (pkg.isNotEmpty() && (prohibitedPackages.contains(pkg) || pkg.contains("bank") || pkg.contains("wallet") || pkg.contains("authenticator"))) {
            return SafetyDecision(
                allowed = false,
                requiresConfirmation = false,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                reason = "Blocked by HEADING Safety Policy: financial, banking, and authenticator apps cannot be automated."
            )
        }

        val rawPayload = payloadText.orEmpty()
        val lowerPayload = rawPayload.lowercase()
        if (sensitiveKeywords.any { lowerPayload.contains(it) }) {
            return SafetyDecision(
                allowed = false,
                requiresConfirmation = false,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                reason = "Blocked by HEADING Safety Policy: credentials, OTPs, passwords, and payment details are never entered or stored automatically."
            )
        }

        if (rawPayload.isNotBlank()) {
            if (OtpTracker.containsObservedOtp(rawPayload)) {
                return SafetyDecision(
                    allowed = false,
                    requiresConfirmation = false,
                    riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                    reason = "Blocked by HEADING Safety Policy: recently observed verification OTP cannot be entered or forwarded by automation."
                )
            }
            if (PiiRedactor.containsSensitiveData(rawPayload)) {
                return SafetyDecision(
                    allowed = false,
                    requiresConfirmation = false,
                    riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                    reason = "Blocked by HEADING Safety Policy: sensitive PII (card number, SSN, or inline secret) is prohibited."
                )
            }
            val (uriOk, uriReason) = validateNavigationUri(rawPayload)
            if (!uriOk && rawPayload.contains(":")) {
                return SafetyDecision(
                    allowed = false,
                    requiresConfirmation = false,
                    riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                    reason = uriReason
                )
            }
        }

        val meta = toolCatalog.find { it.toolId == toolId }
            ?: return SafetyDecision(
                allowed = false,
                requiresConfirmation = false,
                riskTier = RiskTier.T3_HIGH_RISK_OR_PROHIBITED,
                reason = "Unknown or non-allowlisted tool '$toolId'."
            )

        if (meta.riskLevel == ToolRiskLevel.PROHIBITED) {
            return SafetyDecision(false, false, RiskTier.T3_HIGH_RISK_OR_PROHIBITED, "Tool '$toolId' is prohibited.")
        }

        return SafetyDecision(
            allowed = true,
            requiresConfirmation = meta.requiresUserConfirmation,
            riskTier = meta.riskTier,
            reason = if (meta.requiresUserConfirmation) "Confirmation required (${meta.riskTier.code}) before executing ${meta.toolId}" else "Permitted (${meta.riskTier.code})"
        )
    }
}
