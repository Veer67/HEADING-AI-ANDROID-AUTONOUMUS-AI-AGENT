package heading.ai.ztra.agent

import heading.ai.ztra.automation.safety.OtpTracker
import heading.ai.ztra.automation.safety.PiiRedactor
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.memory.MemoryManager
import heading.ai.ztra.data.memory.MemoryRepository

/**
 * Bridges agent workflows with durable TaskExecutionStore + MemoryManager app learnings.
 * Enforces PiiRedactor + OtpTracker on every persisted step log and reusable learning.
 */
class TaskMemory(
    private val taskExecutionStore: TaskExecutionStore,
    private val memoryRepository: MemoryRepository? = null
) {
    fun beginPlan(plan: AgentTaskPlan) {
        val safeObjective = PiiRedactor.redact(plan.objective)
        taskExecutionStore.startOrResume(safeObjective, allowNeedsUserResume = true)
        taskExecutionStore.savePlan(safeObjective, plan.steps.map { PiiRedactor.redact(it.title) })
    }

    fun recordStepResult(
        step: PlannedAgentStep,
        dispatch: ToolDispatchResult,
        verification: VerificationResult
    ) {
        val safeResult = PiiRedactor.redact(dispatch.outputSummary)
        val safeScreen = PiiRedactor.redact(verification.observationSummary)
        val safeEvidence = PiiRedactor.redact(verification.reason)

        taskExecutionStore.recordAction(
            tool = step.toolId,
            success = dispatch.success && verification.verified,
            result = safeResult,
            screenSummary = safeScreen,
            requiresUser = dispatch.requiresConfirmation,
            verificationEvidence = safeEvidence
        )
        if (dispatch.success && verification.verified) {
            taskExecutionStore.completeStep(step.stepIndex, safeEvidence)
        }
    }

    fun markPaused(reason: String) {
        taskExecutionStore.pause(PiiRedactor.redact(reason))
    }

    fun markCancelled(reason: String) {
        taskExecutionStore.cancel(PiiRedactor.redact(reason))
    }

    suspend fun saveReusableLearning(report: TaskReport) {
        if (report.verifiedActions.isEmpty()) return
        val rawObjective = report.objective.take(60)
        if (PiiRedactor.containsSensitiveData(rawObjective) || OtpTracker.containsObservedOtp(rawObjective)) {
            return
        }
        val redactedSummary = PiiRedactor.redact(
            "Workflow '$rawObjective' finished (${report.finalOutcome}): verified ${report.verifiedActions.take(4).joinToString(", ")}"
        )
        if (MemoryManager.containsSensitiveCredential(redactedSummary) || PiiRedactor.containsSensitiveData(redactedSummary)) {
            return
        }
        try {
            memoryRepository?.saveMemory(
                rawText = redactedSummary,
                category = MemoryEntity.CATEGORY_ROUTINES,
                key = "task_learning_${report.taskId}",
                value = redactedSummary,
                projectScope = "HEADING"
            )
        } catch (_: Exception) {
        }
    }
}
