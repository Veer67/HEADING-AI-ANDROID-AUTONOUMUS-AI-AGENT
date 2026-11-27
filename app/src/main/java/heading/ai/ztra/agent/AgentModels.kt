package heading.ai.ztra.agent

import heading.ai.ztra.automation.safety.RiskTier
import org.json.JSONArray
import org.json.JSONObject

enum class AgentTaskStatus(val label: String) {
    IDLE("Idle"),
    PLANNING("Planning"),
    RUNNING("Running"),
    WAITING_CONFIRMATION("Awaiting Confirmation"),
    PAUSED("Paused"),
    VERIFYING("Verifying"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

enum class TaskStepStatus(val label: String) {
    PENDING("Pending"),
    READY("Ready"),
    RUNNING("Running"),
    WAITING_FOR_UI("Waiting for UI"),
    VERIFYING("Verifying"),
    COMPLETED("Completed"),
    RECOVERING("Recovering"),
    BLOCKED("Blocked"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

enum class StepOutcome {
    PENDING,
    ATTEMPTED,
    VERIFIED,
    FAILED,
    BLOCKED_CONFIRMATION,
    SKIPPED
}

data class PlannedAgentStep(
    val stepIndex: Int,
    val title: String,
    val toolId: String,
    val args: JSONObject = JSONObject(),
    val expectedVerification: String = "",
    val outcome: StepOutcome = StepOutcome.PENDING,
    val detail: String = "",
    val attempts: Int = 0,
    val id: String = "step_$stepIndex",
    val dependencies: List<String> = emptyList(),
    val status: TaskStepStatus = TaskStepStatus.PENDING,
    val retryCount: Int = 0,
    val maxRetries: Int = 2,
    val verificationRule: String = expectedVerification,
    val lastError: String = "",
    val evidence: String = ""
)

typealias TaskPlanStep = PlannedAgentStep

data class ScreenSignature(
    val foregroundPackage: String = "",
    val screenTitle: String = "",
    val nodeCount: Int = 0,
    val fingerprintHash: String = ""
) {
    fun toCompactString(): String = "$foregroundPackage|$screenTitle|$nodeCount|$fingerprintHash"
}

data class ActionExecutionResult(
    val success: Boolean,
    val verified: Boolean = false,
    val summary: String,
    val error: String = "",
    val evidence: String = "",
    val targetPackage: String? = null,
    val requiresConfirmation: Boolean = false,
    val durationMs: Long = 0L
)

data class TaskContext(
    val taskId: String,
    val objective: String,
    val visitedSignatures: MutableSet<String> = LinkedHashSet(),
    val stepOutputs: MutableMap<String, String> = LinkedHashMap(),
    var previousSignature: String = "",
    var recoveryAttempts: Int = 0
)

data class AgentTaskSnapshot(
    val taskId: String = "",
    val objective: String = "",
    val status: AgentTaskStatus = AgentTaskStatus.IDLE,
    val steps: List<PlannedAgentStep> = emptyList(),
    val currentStepIndex: Int = 0,
    val currentStepStatus: TaskStepStatus = TaskStepStatus.PENDING,
    val lastObservation: String = "",
    val lastReport: TaskReport? = null,
    val loopWarning: String? = null,
    val isRecovering: Boolean = false,
    val isPaused: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class AgentTaskPlan(
    val taskId: String,
    val objective: String,
    val steps: List<PlannedAgentStep>,
    val maxStepsBudget: Int = 20,
    val perStepTimeoutMs: Long = 10_000L,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class PendingConfirmationRequest(
    val requestId: String,
    val taskId: String,
    val toolId: String,
    val riskTier: RiskTier,
    val targetPackage: String? = null,
    val reason: String,
    val argsSummary: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class ToolDispatchResult(
    val success: Boolean,
    val verified: Boolean = false,
    val outputSummary: String,
    val error: String = "",
    val requiresConfirmation: Boolean = false,
    val evidence: String = "",
    val targetPackage: String? = null,
    val durationMs: Long = 0L
) {
    fun toActionExecutionResult(): ActionExecutionResult = ActionExecutionResult(
        success = success,
        verified = verified,
        summary = outputSummary,
        error = error,
        evidence = evidence,
        targetPackage = targetPackage,
        requiresConfirmation = requiresConfirmation,
        durationMs = durationMs
    )
}

data class VerificationResult(
    val verified: Boolean,
    val observationSummary: String,
    val foregroundPackage: String? = null,
    val screenSignature: String = "",
    val reason: String
)

data class TaskReport(
    val reportId: String,
    val taskId: String,
    val objective: String,
    val finalOutcome: String,
    val attemptedActions: List<String>,
    val verifiedActions: List<String>,
    val failedActions: List<String>,
    val durationMs: Long,
    val verificationSummary: String,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("reportId", reportId)
        put("taskId", taskId)
        put("objective", objective)
        put("finalOutcome", finalOutcome)
        put("attemptedActions", JSONArray(attemptedActions))
        put("verifiedActions", JSONArray(verifiedActions))
        put("failedActions", JSONArray(failedActions))
        put("durationMs", durationMs)
        put("verificationSummary", verificationSummary)
        put("timestampMs", timestampMs)
    }

    fun formatReadableSummary(): String = buildString {
        appendLine("Objective: $objective")
        appendLine("Outcome: $finalOutcome (${durationMs}ms)")
        appendLine("Verified (${verifiedActions.size}): ${if (verifiedActions.isEmpty()) "None" else verifiedActions.joinToString("; ")}")
        if (failedActions.isNotEmpty()) {
            appendLine("Failed (${failedActions.size}): ${failedActions.joinToString("; ")}")
        }
        append("Verification: $verificationSummary")
    }.trim()
}
