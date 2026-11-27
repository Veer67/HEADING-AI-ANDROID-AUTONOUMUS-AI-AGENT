package heading.ai.ztra.agent

import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Deterministic Task Planner translating user requests or explicit action sequences into
 * dependency-aware, bounded, verifiable PlannedAgentStep pipelines grounded in registered tool IDs.
 */
class TaskPlanner {

    fun buildPlan(
        objective: String,
        explicitSteps: List<PlannedAgentStep> = emptyList(),
        maxStepsBudget: Int = 20
    ): AgentTaskPlan {
        val taskId = "agent-${UUID.randomUUID().toString().take(8)}"
        val steps = if (explicitSteps.isNotEmpty()) {
            explicitSteps.take(maxStepsBudget).mapIndexed { index, step ->
                val stepNum = index + 1
                val stepId = step.id.ifBlank { "step_$stepNum" }
                val rule = step.verificationRule.ifBlank { step.expectedVerification }
                val ready = step.dependencies.isEmpty()
                step.copy(
                    stepIndex = stepNum,
                    id = stepId,
                    verificationRule = rule,
                    status = if (ready) TaskStepStatus.READY else TaskStepStatus.PENDING
                )
            }
        } else {
            deriveStepsFromObjective(objective).take(maxStepsBudget).mapIndexed { index, step ->
                val stepNum = index + 1
                val deps = if (index == 0) emptyList() else listOf("step_$index")
                step.copy(
                    stepIndex = stepNum,
                    id = "step_$stepNum",
                    dependencies = step.dependencies.ifEmpty { deps },
                    verificationRule = step.verificationRule.ifBlank { step.expectedVerification },
                    status = if (index == 0) TaskStepStatus.READY else TaskStepStatus.PENDING
                )
            }
        }
        return AgentTaskPlan(
            taskId = taskId,
            objective = objective.trim().ifBlank { "Execute requested tool workflow" },
            steps = steps,
            maxStepsBudget = maxStepsBudget
        )
    }

    private fun deriveStepsFromObjective(objective: String): List<PlannedAgentStep> {
        val clean = objective.trim()
        val lower = clean.lowercase(Locale.ROOT)
        val steps = mutableListOf<PlannedAgentStep>()

        when {
            lower.contains("battery") || lower.contains("ram") || lower.contains("storage") || lower.contains("device status") -> {
                steps += PlannedAgentStep(
                    stepIndex = 1,
                    title = "Read measured Android device telemetry",
                    toolId = "device_status",
                    expectedVerification = "Verify real battery, RAM, and storage fields returned"
                )
            }
            lower.contains("pause") || lower.contains("play") || lower.contains("next track") || lower.contains("music") -> {
                val cmd = when {
                    lower.contains("next") -> "next"
                    lower.contains("previous") -> "previous"
                    lower.contains("pause") -> "pause"
                    else -> "play_pause"
                }
                steps += PlannedAgentStep(
                    stepIndex = 1,
                    title = "Dispatch media transport command ($cmd)",
                    toolId = "media_control",
                    args = JSONObject().put("command", cmd),
                    expectedVerification = "Media key dispatched without exception"
                )
            }
            lower.contains("remember") || lower.contains("save memory") -> {
                val fact = clean.removePrefix("remember").trim().ifBlank { clean }
                steps += PlannedAgentStep(
                    stepIndex = 1,
                    title = "Persist fact into Room Memory Core",
                    toolId = "memory_write",
                    args = JSONObject().put("fact", fact),
                    expectedVerification = "Memory row written cleanly"
                )
            }
            lower.startsWith("open app ") || lower.startsWith("launch ") -> {
                val pkg = clean.substringAfter(" ").trim()
                steps += PlannedAgentStep(
                    stepIndex = 1,
                    title = "Observe active screen before launch",
                    toolId = "perceive_screen",
                    expectedVerification = "Initial screen state captured"
                )
                steps += PlannedAgentStep(
                    stepIndex = 2,
                    title = "Launch target app ($pkg)",
                    toolId = "launch_app",
                    args = JSONObject().put("packageName", pkg),
                    expectedVerification = "Foreground package transitions to target app"
                )
            }
            lower.contains("what do you see") || lower.contains("inspect screen") || lower.contains("read screen") -> {
                steps += PlannedAgentStep(
                    stepIndex = 1,
                    title = "Inspect current accessibility & consented OCR context",
                    toolId = "perceive_screen",
                    expectedVerification = "Non-empty screen summary or explicit accessibility requirement"
                )
            }
            else -> {
                steps += PlannedAgentStep(
                    stepIndex = 1,
                    title = "Observe active device and screen state",
                    toolId = "perceive_screen",
                    expectedVerification = "Observation returned cleanly"
                )
            }
        }
        return steps
    }
}
