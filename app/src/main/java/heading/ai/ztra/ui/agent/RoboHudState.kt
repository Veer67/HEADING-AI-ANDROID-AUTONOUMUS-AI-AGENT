package heading.ai.ztra.ui.agent

import heading.ai.ztra.agent.AgentTaskSnapshot
import heading.ai.ztra.agent.AgentTaskStatus
import heading.ai.ztra.agent.TaskStepStatus
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.model.ConversationState

enum class RoboVisualMode {
    IDLE,
    STANDBY,
    LISTENING,
    THINKING,
    SPEAKING,
    TASK_RUNNING,
    TASK_PAUSED,
    TASK_NEEDS_USER,
    TASK_COMPLETED,
    TASK_ERROR
}

enum class RoboTaskSource {
    NONE,
    ORCHESTRATOR,
    EXECUTION_STORE
}

enum class RemainingStepKind {
    ACTIVE,
    RECOVERING,
    BLOCKED,
    PENDING
}

data class RemainingStepItem(
    val stepNumber: Int,
    val title: String,
    val kind: RemainingStepKind
)

data class RoboHudUiState(
    val shouldDisplay: Boolean,
    val mode: RoboVisualMode,
    val taskSource: RoboTaskSource,
    val taskId: String,
    val headline: String,
    val remainingSummary: String,
    val progressLabel: String,
    val progressFraction: Float,
    val remainingCount: Int,
    val completedCount: Int,
    val totalCount: Int,
    val remainingSteps: List<RemainingStepItem>,
    val completedSteps: List<String>,
    val blockerNote: String,
    val isPaused: Boolean,
    val isTerminal: Boolean,
    val badgeText: String,
    val accentHex: String
)

object RoboHudStateResolver {
    const val TERMINAL_RETENTION_MS = 12_000L

    fun resolve(
        snapshot: AgentTaskSnapshot?,
        storeState: TaskExecutionStore.State?,
        isSessionOn: Boolean,
        isStandby: Boolean,
        conversationState: ConversationState,
        dismissedStoreTaskId: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): RoboHudUiState {
        // 1. Structured AgentOrchestrator task takes precedence when non-IDLE.
        if (snapshot != null && snapshot.status != AgentTaskStatus.IDLE) {
            return fromSnapshot(snapshot, conversationState)
        }

        // 2. Voice / autonomous tool TaskExecutionStore next.
        if (storeState != null && storeState.taskId != dismissedStoreTaskId) {
            val isTerminal = storeState.status == TaskExecutionStore.STATUS_COMPLETED ||
                storeState.status == TaskExecutionStore.STATUS_FAILED ||
                storeState.status == TaskExecutionStore.STATUS_CANCELLED
            val ageMs = (nowMs - storeState.updatedAt).coerceAtLeast(0L)
            if (!isTerminal || ageMs <= TERMINAL_RETENTION_MS) {
                return fromStoreState(storeState, conversationState)
            }
        }

        // 3. No active task: show floating HEADING Robo HUD whenever HEADING session is ON.
        if (!isSessionOn && !isStandby) {
            return RoboHudUiState(
                shouldDisplay = false,
                mode = RoboVisualMode.IDLE,
                taskSource = RoboTaskSource.NONE,
                taskId = "",
                headline = "HEADING Offline",
                remainingSummary = "",
                progressLabel = "",
                progressFraction = 0f,
                remainingCount = 0,
                completedCount = 0,
                totalCount = 0,
                remainingSteps = emptyList(),
                completedSteps = emptyList(),
                blockerNote = "",
                isPaused = false,
                isTerminal = false,
                badgeText = "",
                accentHex = "#38BDF8"
            )
        }

        val visualMode = when {
            isStandby && !isSessionOn -> RoboVisualMode.STANDBY
            conversationState == ConversationState.SPEAKING -> RoboVisualMode.SPEAKING
            conversationState == ConversationState.THINKING -> RoboVisualMode.THINKING
            conversationState == ConversationState.LISTENING -> RoboVisualMode.LISTENING
            isStandby -> RoboVisualMode.STANDBY
            else -> RoboVisualMode.LISTENING
        }

        val (headline, summary, badge) = when (visualMode) {
            RoboVisualMode.STANDBY -> Triple("HEADING • Standby", "No pending task • Say wake word", "Zzz")
            RoboVisualMode.THINKING -> Triple("HEADING • Thinking", "Analyzing request & screen...", "•••")
            RoboVisualMode.SPEAKING -> Triple("HEADING • Speaking", "Live voice response active", "LIVE")
            else -> Triple("HEADING • Active", "Ready • Ask any task anytime", "ON")
        }

        return RoboHudUiState(
            shouldDisplay = true,
            mode = visualMode,
            taskSource = RoboTaskSource.NONE,
            taskId = "",
            headline = headline,
            remainingSummary = summary,
            progressLabel = "0 tasks queued • Voice HUD ready",
            progressFraction = 0f,
            remainingCount = 0,
            completedCount = 0,
            totalCount = 0,
            remainingSteps = emptyList(),
            completedSteps = emptyList(),
            blockerNote = "",
            isPaused = false,
            isTerminal = false,
            badgeText = badge,
            accentHex = if (visualMode == RoboVisualMode.STANDBY) "#64748B" else "#00D8FF"
        )
    }

    private fun fromSnapshot(
        snapshot: AgentTaskSnapshot,
        conversationState: ConversationState
    ): RoboHudUiState {
        val total = snapshot.steps.size.coerceAtLeast(1)
        val completedList = snapshot.steps.filter { it.status == TaskStepStatus.COMPLETED }
        val completed = completedList.size
        val openSteps = snapshot.steps.filter { it.status != TaskStepStatus.COMPLETED }
        val remainingItems = openSteps.map { step ->
            val kind = when (step.status) {
                TaskStepStatus.RECOVERING -> RemainingStepKind.RECOVERING
                TaskStepStatus.BLOCKED, TaskStepStatus.FAILED -> RemainingStepKind.BLOCKED
                TaskStepStatus.RUNNING, TaskStepStatus.WAITING_FOR_UI, TaskStepStatus.VERIFYING -> RemainingStepKind.ACTIVE
                else -> RemainingStepKind.PENDING
            }
            RemainingStepItem(stepNumber = step.stepIndex, title = step.title, kind = kind)
        }
        val remainingCount = if (snapshot.status == AgentTaskStatus.COMPLETED) 0 else remainingItems.size
        val nextStepTitle = remainingItems.firstOrNull()?.title
        val progress = (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)

        val isTerminal = snapshot.status == AgentTaskStatus.COMPLETED ||
            snapshot.status == AgentTaskStatus.FAILED ||
            snapshot.status == AgentTaskStatus.CANCELLED
        val isPaused = snapshot.isPaused ||
            snapshot.status == AgentTaskStatus.PAUSED ||
            snapshot.status == AgentTaskStatus.WAITING_CONFIRMATION

        val mode = when {
            snapshot.status == AgentTaskStatus.COMPLETED -> RoboVisualMode.TASK_COMPLETED
            snapshot.status == AgentTaskStatus.FAILED || snapshot.status == AgentTaskStatus.CANCELLED -> RoboVisualMode.TASK_ERROR
            snapshot.status == AgentTaskStatus.WAITING_CONFIRMATION -> RoboVisualMode.TASK_NEEDS_USER
            isPaused -> RoboVisualMode.TASK_PAUSED
            conversationState == ConversationState.SPEAKING -> RoboVisualMode.SPEAKING
            else -> RoboVisualMode.TASK_RUNNING
        }

        val remainingSummary = when (snapshot.status) {
            AgentTaskStatus.COMPLETED -> "Done • All $total steps completed"
            AgentTaskStatus.FAILED -> "Stopped • $remainingCount step${plural(remainingCount)} left"
            AgentTaskStatus.CANCELLED -> "Cancelled • $remainingCount skipped"
            AgentTaskStatus.WAITING_CONFIRMATION -> "Approval needed • $remainingCount left"
            AgentTaskStatus.PAUSED -> "Paused • $remainingCount step${plural(remainingCount)} left"
            else -> if (nextStepTitle != null) {
                "$remainingCount left: $nextStepTitle"
            } else {
                "$remainingCount step${plural(remainingCount)} left"
            }
        }

        val badge = when (snapshot.status) {
            AgentTaskStatus.COMPLETED -> "✓"
            AgentTaskStatus.FAILED, AgentTaskStatus.CANCELLED -> "!"
            AgentTaskStatus.PAUSED, AgentTaskStatus.WAITING_CONFIRMATION -> "||"
            else -> if (remainingCount > 0) "$remainingCount" else "ON"
        }

        val accent = when (mode) {
            RoboVisualMode.TASK_COMPLETED -> "#10B981"
            RoboVisualMode.TASK_ERROR -> "#EF4444"
            RoboVisualMode.TASK_PAUSED, RoboVisualMode.TASK_NEEDS_USER -> "#F59E0B"
            else -> "#00D8FF"
        }

        return RoboHudUiState(
            shouldDisplay = true,
            mode = mode,
            taskSource = RoboTaskSource.ORCHESTRATOR,
            taskId = snapshot.taskId,
            headline = snapshot.objective.ifBlank { "HEADING Agent Task" },
            remainingSummary = remainingSummary,
            progressLabel = "$completed/$total done • $remainingCount remaining",
            progressFraction = if (snapshot.status == AgentTaskStatus.COMPLETED) 1f else progress,
            remainingCount = remainingCount,
            completedCount = completed,
            totalCount = total,
            remainingSteps = remainingItems,
            completedSteps = completedList.map { "${it.stepIndex}. ${it.title}" },
            blockerNote = snapshot.lastObservation,
            isPaused = isPaused,
            isTerminal = isTerminal,
            badgeText = badge,
            accentHex = accent
        )
    }

    private fun fromStoreState(
        state: TaskExecutionStore.State,
        conversationState: ConversationState
    ): RoboHudUiState {
        val isTerminal = state.status == TaskExecutionStore.STATUS_COMPLETED ||
            state.status == TaskExecutionStore.STATUS_FAILED ||
            state.status == TaskExecutionStore.STATUS_CANCELLED
        val isPaused = state.status == TaskExecutionStore.STATUS_PAUSED ||
            state.status == TaskExecutionStore.STATUS_NEEDS_USER ||
            state.status == TaskExecutionStore.STATUS_WAITING_APPROVAL

        val hasPlan = state.plan.isNotEmpty()
        val total = if (hasPlan) state.plan.size else (state.completedActions.size + if (isTerminal) 0 else 1).coerceAtLeast(1)
        val completedCount = if (hasPlan) {
            state.completedSteps.size.coerceAtMost(state.plan.size)
        } else if (state.status == TaskExecutionStore.STATUS_COMPLETED) {
            total
        } else {
            state.completedActions.size
        }

        val remainingItems = if (hasPlan) {
            state.plan.drop(completedCount).mapIndexed { index, stepTitle ->
                val kind = when {
                    index == 0 && (state.status == TaskExecutionStore.STATUS_NEEDS_USER || state.status == TaskExecutionStore.STATUS_PAUSED) ->
                        RemainingStepKind.BLOCKED
                    index == 0 && !isTerminal -> RemainingStepKind.ACTIVE
                    else -> RemainingStepKind.PENDING
                }
                RemainingStepItem(
                    stepNumber = completedCount + index + 1,
                    title = stepTitle,
                    kind = kind
                )
            }
        } else if (!isTerminal) {
            val activeLabel = state.lastTool.takeIf { it.isNotBlank() }?.let { "Running $it" }
                ?: "Executing task step"
            listOf(
                RemainingStepItem(
                    stepNumber = completedCount + 1,
                    title = activeLabel,
                    kind = if (isPaused) RemainingStepKind.BLOCKED else RemainingStepKind.ACTIVE
                )
            )
        } else {
            emptyList()
        }

        val remainingCount = if (state.status == TaskExecutionStore.STATUS_COMPLETED) 0 else remainingItems.size
        val nextTitle = remainingItems.firstOrNull()?.title
        val progress = if (state.status == TaskExecutionStore.STATUS_COMPLETED) {
            1f
        } else {
            (completedCount.toFloat() / total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        }

        val mode = when (state.status) {
            TaskExecutionStore.STATUS_COMPLETED -> RoboVisualMode.TASK_COMPLETED
            TaskExecutionStore.STATUS_FAILED, TaskExecutionStore.STATUS_CANCELLED -> RoboVisualMode.TASK_ERROR
            TaskExecutionStore.STATUS_NEEDS_USER, TaskExecutionStore.STATUS_WAITING_APPROVAL -> RoboVisualMode.TASK_NEEDS_USER
            TaskExecutionStore.STATUS_PAUSED -> RoboVisualMode.TASK_PAUSED
            else -> when (conversationState) {
                ConversationState.SPEAKING -> RoboVisualMode.SPEAKING
                ConversationState.THINKING -> RoboVisualMode.THINKING
                else -> RoboVisualMode.TASK_RUNNING
            }
        }

        val remainingSummary = when (state.status) {
            TaskExecutionStore.STATUS_COMPLETED -> "Done • All $total steps completed"
            TaskExecutionStore.STATUS_FAILED -> "Failed • $remainingCount step${plural(remainingCount)} left"
            TaskExecutionStore.STATUS_CANCELLED -> "Cancelled • $remainingCount skipped"
            TaskExecutionStore.STATUS_NEEDS_USER,
            TaskExecutionStore.STATUS_WAITING_APPROVAL -> "Needs you • $remainingCount left"
            TaskExecutionStore.STATUS_PAUSED -> "Paused • $remainingCount step${plural(remainingCount)} left"
            else -> if (nextTitle != null) {
                "$remainingCount left: $nextTitle"
            } else {
                "$remainingCount step${plural(remainingCount)} left"
            }
        }

        val badge = when (state.status) {
            TaskExecutionStore.STATUS_COMPLETED -> "✓"
            TaskExecutionStore.STATUS_FAILED, TaskExecutionStore.STATUS_CANCELLED -> "!"
            TaskExecutionStore.STATUS_PAUSED,
            TaskExecutionStore.STATUS_NEEDS_USER,
            TaskExecutionStore.STATUS_WAITING_APPROVAL -> "||"
            else -> if (remainingCount > 0) "$remainingCount" else "ON"
        }

        val accent = when (mode) {
            RoboVisualMode.TASK_COMPLETED -> "#10B981"
            RoboVisualMode.TASK_ERROR -> "#EF4444"
            RoboVisualMode.TASK_PAUSED, RoboVisualMode.TASK_NEEDS_USER -> "#F59E0B"
            else -> "#00D8FF"
        }

        return RoboHudUiState(
            shouldDisplay = true,
            mode = mode,
            taskSource = RoboTaskSource.EXECUTION_STORE,
            taskId = state.taskId,
            headline = state.goal.ifBlank { "HEADING Voice Task" },
            remainingSummary = remainingSummary,
            progressLabel = if (hasPlan) "$completedCount/$total done • $remainingCount remaining" else "${state.totalDeviceActions} actions • ${state.status}",
            progressFraction = progress,
            remainingCount = remainingCount,
            completedCount = completedCount,
            totalCount = total,
            remainingSteps = remainingItems,
            completedSteps = if (hasPlan) state.completedSteps else state.completedActions,
            blockerNote = state.blocker.ifBlank { state.lastResult },
            isPaused = isPaused,
            isTerminal = isTerminal,
            badgeText = badge,
            accentHex = accent
        )
    }

    private fun plural(count: Int): String = if (count == 1) "" else "s"
}
