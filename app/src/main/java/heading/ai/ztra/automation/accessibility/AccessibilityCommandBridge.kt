package heading.ai.ztra.automation.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class TextInputOutcome(
    val success: Boolean,
    val failureCode: String = "",
    val message: String,
    val fieldLabel: String = "",
    val isEditable: Boolean = false,
    val methodUsed: String = "",
    val readBackVerified: Boolean = false
)

data class AccessibilityBridgeStatus(
    val connected: Boolean = false,
    val activePackage: String = "",
    val focusedFieldLabel: String = "",
    val editableFieldCount: Int = 0,
    val authorizedActionsExecuted: Int = 0,
    val blockedRequestsCount: Int = 0,
    val lastActionSummary: String = "No accessibility actions yet",
    val lastUpdatedMs: Long = 0L
)

/**
 * Authorized communication layer between HEADING's Agent Core and HeadingAccessibilityService.
 * Enforces explicit caller authorization tokens, sensitive/password field isolation,
 * window state inspection, and fail-closed checks when disabled or restricted.
 */
object AccessibilityCommandBridge {

    private val sessionToken: String = UUID.randomUUID().toString()

    private val _status = MutableStateFlow(AccessibilityBridgeStatus())
    val status: StateFlow<AccessibilityBridgeStatus> = _status.asStateFlow()

    private val sensitiveNodePhraseHints = listOf(
        "password", "passcode", "card number", "card_number", "credit card",
        "debit card", "security code", "upi pin"
    )

    private val sensitiveNodeWordRegex = Regex("""\b(pin|otp|cvv|cvc|mpin|secret)\b""")

    fun issueAuthorizedToken(): String = sessionToken

    fun isTokenValid(token: String?): Boolean = token != null && token == sessionToken

    fun markServiceConnected(connected: Boolean) {
        _status.value = _status.value.copy(
            connected = connected,
            lastUpdatedMs = System.currentTimeMillis(),
            lastActionSummary = if (connected) "Accessibility service connected" else "Accessibility service disconnected"
        )
    }

    fun isSensitiveNodeDescriptor(
        isPassword: Boolean,
        viewId: String? = null,
        contentDescription: String? = null,
        hintText: String? = null
    ): Boolean {
        if (isPassword) return true
        val combined = listOfNotNull(viewId, contentDescription, hintText)
            .joinToString(" ")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("""([a-z])([A-Z])"""), "$1 $2")
            .lowercase(Locale.ROOT)
        if (combined.isBlank()) return false
        return sensitiveNodePhraseHints.any { combined.contains(it) } ||
            sensitiveNodeWordRegex.containsMatchIn(combined)
    }

    fun isSecureOrSensitiveNode(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        val hint = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            node.hintText?.toString()
        } else {
            null
        }
        return isSensitiveNodeDescriptor(
            isPassword = node.isPassword,
            viewId = node.viewIdResourceName,
            contentDescription = node.contentDescription?.toString(),
            hintText = hint
        )
    }

    fun describeNodeLabel(node: AccessibilityNodeInfo?): String {
        if (node == null) return ""
        val hint = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            node.hintText?.toString().orEmpty()
        } else {
            ""
        }
        return sequenceOf(
            node.contentDescription?.toString(),
            hint,
            node.text?.toString(),
            node.viewIdResourceName?.substringAfterLast('/')
        ).mapNotNull { it?.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()
    }

    fun inspectBridgeSnapshot(): AccessibilityBridgeStatus {
        val service = HeadingAccessibilityService.instance
        if (service == null) {
            val updated = _status.value.copy(connected = false, lastUpdatedMs = System.currentTimeMillis())
            _status.value = updated
            return updated
        }
        val pkg = service.currentForegroundPackage().orEmpty()
        val safety = SafetyPolicyEngine.evaluateAction("perceive_screen", targetPackage = pkg.ifBlank { null })
        if (!safety.allowed) {
            val blocked = _status.value.copy(
                connected = true,
                activePackage = "PROTECTED_APP",
                focusedFieldLabel = "",
                editableFieldCount = 0,
                lastUpdatedMs = System.currentTimeMillis()
            )
            _status.value = blocked
            return blocked
        }
        val root = service.getAppRootNode() ?: service.getActiveRootNode()
        val focused = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val focusedSafeLabel = if (focused != null && !isSecureOrSensitiveNode(focused)) {
            describeNodeLabel(focused)
        } else {
            ""
        }
        val editableCount = root?.let { countNonSensitiveEditables(it) } ?: 0
        val updated = _status.value.copy(
            connected = true,
            activePackage = pkg,
            focusedFieldLabel = focusedSafeLabel,
            editableFieldCount = editableCount,
            lastUpdatedMs = System.currentTimeMillis()
        )
        _status.value = updated
        return updated
    }

    private fun countNonSensitiveEditables(node: AccessibilityNodeInfo): Int {
        var count = 0
        fun walk(n: AccessibilityNodeInfo) {
            val hasInput = n.isEditable || n.actionList.any {
                it.id == AccessibilityNodeInfo.ACTION_SET_TEXT || it.id == AccessibilityNodeInfo.ACTION_PASTE
            }
            if (hasInput && !isSecureOrSensitiveNode(n)) {
                count++
            }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { walk(it) }
            }
        }
        walk(node)
        return count
    }

    fun authorizeAndDispatchType(
        token: String,
        text: String,
        targetRect: Rect? = null,
        submit: Boolean = false,
        clearFirst: Boolean = false
    ): TextInputOutcome {
        if (!isTokenValid(token)) {
            recordBlocked("Unauthorized accessibility caller token")
            return TextInputOutcome(false, "UNAUTHORIZED_CALLER", "Unauthorized accessibility request rejected.")
        }
        val service = HeadingAccessibilityService.instance
        if (service == null) {
            return TextInputOutcome(
                success = false,
                failureCode = "SERVICE_DISABLED",
                message = "HEADING Accessibility Service is not enabled by the user."
            )
        }
        val pkg = service.currentForegroundPackage()
        val safety = SafetyPolicyEngine.evaluateAction("device_type_text", targetPackage = pkg, payloadText = text)
        if (!safety.allowed) {
            recordBlocked(safety.reason)
            return TextInputOutcome(false, "SAFETY_BLOCKED", safety.reason)
        }
        val outcome = service.smartTypeTextDetailed(text, targetRect, submit, clearFirst)
        recordAction(outcome.success, outcome.message)
        return outcome
    }

    private fun recordAction(success: Boolean, summary: String) {
        val cur = _status.value
        _status.value = cur.copy(
            connected = HeadingAccessibilityService.instance != null,
            authorizedActionsExecuted = cur.authorizedActionsExecuted + 1,
            blockedRequestsCount = if (success) cur.blockedRequestsCount else cur.blockedRequestsCount + 1,
            lastActionSummary = summary.take(160),
            lastUpdatedMs = System.currentTimeMillis()
        )
    }

    private fun recordBlocked(summary: String) {
        val cur = _status.value
        _status.value = cur.copy(
            blockedRequestsCount = cur.blockedRequestsCount + 1,
            lastActionSummary = summary.take(160),
            lastUpdatedMs = System.currentTimeMillis()
        )
    }
}
