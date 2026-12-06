package heading.ai.ztra.agent

import heading.ai.ztra.automation.accessibility.HeadingAccessibilityService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

data class AgentRunSnapshot(
    val taskId: String = "",
    val objective: String = "",
    val status: AgentTaskStatus = AgentTaskStatus.IDLE,
    val steps: List<PlannedAgentStep> = emptyList(),
    val currentStepIndex: Int = 0,
    val lastObservation: String = "",
    val lastReport: TaskReport? = null,
    val loopWarning: String? = null
)

/**
 * Closed-loop Modular Agent Orchestrator:
 * OBSERVE -> PLAN -> EXECUTE -> VERIFY -> RECOVER -> CONTINUE
 *
 * Safeguards:
 * - Serializes execution cleanly via Mutex
 * - Tracks 10 fine-grained TaskStepStatus transitions + step dependencies
 * - Bounded step budget & bounded RECOVERING retries per step
 * - Loop detector aborting on repeated identical failure signatures
 * - Pause/Resume with fresh screen re-observation before continuing
 * - Clean Cancel aborting pending Accessibility gestures & timers
 */
class AgentOrchestrator(
    private val planner: TaskPlanner = TaskPlanner(),
    private val toolExecutor: ToolExecutor,
    private val verifier: ExecutionVerifier = ExecutionVerifier(),
    private val taskMemory: TaskMemory? = null,
    private val reportGenerator: TaskReportGenerator = TaskReportGenerator(),
    private val maxRetriesPerStep: Int = 2,
    private val maxIdenticalFailureLoops: Int = 2
) {
    private val executionMutex = Mutex()

    private val _state = MutableStateFlow(AgentRunSnapshot())
    val state: StateFlow<AgentRunSnapshot> = _state.asStateFlow()

    private val _taskSnapshot = MutableStateFlow<AgentTaskSnapshot?>(null)
    val taskSnapshot: StateFlow<AgentTaskSnapshot?> = _taskSnapshot.asStateFlow()

    @Volatile
    private var paused = false

    @Volatile
    private var cancelled = false

    private var activeJob: Job? = null

    fun pause() {
        paused = true
        val curr = _state.value
        if (curr.status == AgentTaskStatus.RUNNING ||
            curr.status == AgentTaskStatus.VERIFYING ||
            curr.status == AgentTaskStatus.PLANNING
        ) {
            _state.value = curr.copy(status = AgentTaskStatus.PAUSED)
            _taskSnapshot.value = _taskSnapshot.value?.copy(
                status = AgentTaskStatus.PAUSED,
                isPaused = true,
                updatedAtMs = System.currentTimeMillis()
            )
            taskMemory?.markPaused("Paused by user")
        }
    }

    fun resume() {
        paused = false
        val curr = _state.value
        if (curr.status == AgentTaskStatus.PAUSED) {
            _state.value = curr.copy(status = AgentTaskStatus.RUNNING)
            _taskSnapshot.value = _taskSnapshot.value?.copy(
                status = AgentTaskStatus.RUNNING,
                isPaused = false,
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    fun cancel() {
        cancelled = true
        paused = false
        HeadingAccessibilityService.instance?.cancelAllPendingActions()
        activeJob?.cancel()
        val curr = _state.value
        if (curr.taskId.isNotBlank() &&
            curr.status != AgentTaskStatus.COMPLETED &&
            curr.status != AgentTaskStatus.FAILED &&
            curr.status != AgentTaskStatus.CANCELLED
        ) {
            val updatedSteps = curr.steps.map { st ->
                if (st.status != TaskStepStatus.COMPLETED && st.status != TaskStepStatus.FAILED) {
                    st.copy(status = TaskStepStatus.CANCELLED)
                } else {
                    st
                }
            }
            _state.value = curr.copy(status = AgentTaskStatus.CANCELLED, steps = updatedSteps)
            _taskSnapshot.value = _taskSnapshot.value?.copy(
                status = AgentTaskStatus.CANCELLED,
                currentStepStatus = TaskStepStatus.CANCELLED,
                steps = updatedSteps,
                isPaused = false,
                isRecovering = false,
                updatedAtMs = System.currentTimeMillis()
            )
            taskMemory?.markCancelled("Cancelled by user")
        }
    }

    fun dismissTaskHud() {
        val current = _taskSnapshot.value ?: return
        val terminal = current.status == AgentTaskStatus.COMPLETED ||
            current.status == AgentTaskStatus.FAILED ||
            current.status == AgentTaskStatus.CANCELLED ||
            current.status == AgentTaskStatus.IDLE
        if (terminal) {
            _taskSnapshot.value = null
        }
    }

    suspend fun runObjective(
        objective: String,
        explicitSteps: List<PlannedAgentStep> = emptyList(),
        maxStepsBudget: Int = 15,
        perStepTimeoutMs: Long = 10_000L,
        allowInteractiveConfirmation: Boolean = true
    ): TaskReport = executionMutex.withLock {
        coroutineScope {
            activeJob = coroutineContext[Job]
            paused = false
            cancelled = false
            val startedAt = System.currentTimeMillis()

            // 1. OBSERVE
            publishSnapshot(
                taskId = "",
                objective = objective,
                status = AgentTaskStatus.PLANNING,
                steps = emptyList(),
                currentStepIndex = 0,
                stepStatus = TaskStepStatus.PENDING,
                lastObservation = "Observing screen before planning..."
            )
            val (_, initialSig) = verifier.observeCurrentSignature()

            // 2. PLAN
            val plan = planner.buildPlan(objective, explicitSteps, maxStepsBudget)
                .copy(perStepTimeoutMs = perStepTimeoutMs)
            val mutableSteps = plan.steps.toMutableList()
            val taskContext = TaskContext(
                taskId = plan.taskId,
                objective = plan.objective,
                previousSignature = initialSig
            )
            if (initialSig.isNotBlank()) taskContext.visitedSignatures.add(initialSig)
            taskMemory?.beginPlan(plan)

            publishSnapshot(
                taskId = plan.taskId,
                objective = plan.objective,
                status = AgentTaskStatus.RUNNING,
                steps = mutableSteps.toList(),
                currentStepIndex = 0,
                stepStatus = TaskStepStatus.READY,
                lastObservation = initialSig
            )

            var lastFailureFingerprint = ""
            var identicalFailureCount = 0
            var finalStatus = AgentTaskStatus.COMPLETED
            var finalSummary = "All ${mutableSteps.size} step(s) verified."

            try {
                for (i in mutableSteps.indices) {
                    if (!isActive || cancelled) {
                        finalStatus = AgentTaskStatus.CANCELLED
                        finalSummary = "Execution cancelled by user."
                        break
                    }

                    // Check dependency satisfaction
                    val depCheckStep = mutableSteps[i]
                    val completedIds = mutableSteps
                        .filter { it.status == TaskStepStatus.COMPLETED || it.outcome == StepOutcome.VERIFIED }
                        .map { it.id }
                        .toSet()
                    if (depCheckStep.dependencies.any { it !in completedIds }) {
                        mutableSteps[i] = depCheckStep.copy(
                            status = TaskStepStatus.BLOCKED,
                            outcome = StepOutcome.SKIPPED,
                            lastError = "Unsatisfied dependency: ${depCheckStep.dependencies.joinToString(",")}",
                            detail = "Blocked due to unsatisfied step dependency."
                        )
                        finalStatus = AgentTaskStatus.FAILED
                        finalSummary = "Dependency blocked at step ${i + 1}."
                        break
                    }

                    // Handle Pause -> Re-observe screen on Resume
                    if (paused && !cancelled && isActive) {
                        while (paused && !cancelled && isActive) {
                            publishSnapshot(
                                taskId = plan.taskId,
                                objective = plan.objective,
                                status = AgentTaskStatus.PAUSED,
                                steps = mutableSteps.toList(),
                                currentStepIndex = i + 1,
                                stepStatus = mutableSteps[i].status,
                                lastObservation = taskContext.previousSignature,
                                isPaused = true
                            )
                            delay(40)
                        }
                        if (!cancelled && isActive) {
                            val (_, refreshedSig) = verifier.observeCurrentSignature()
                            taskContext.previousSignature = refreshedSig
                        }
                    }

                    if (cancelled) {
                        mutableSteps[i] = mutableSteps[i].copy(status = TaskStepStatus.CANCELLED)
                        finalStatus = AgentTaskStatus.CANCELLED
                        finalSummary = "Execution cancelled while paused."
                        break
                    }

                    var step = mutableSteps[i].copy(status = TaskStepStatus.READY)
                    mutableSteps[i] = step
                    var attempt = 0
                    var stepVerified = false
                    val stepMaxAttempts = step.maxRetries.coerceAtLeast(maxRetriesPerStep) + 1

                    while (attempt < stepMaxAttempts && !stepVerified && !cancelled) {
                        attempt++
                        val isRecoveryAttempt = attempt > 1
                        if (isRecoveryAttempt) {
                            taskContext.recoveryAttempts++
                            step = step.copy(
                                status = TaskStepStatus.RECOVERING,
                                retryCount = attempt - 1
                            )
                            mutableSteps[i] = step
                            publishSnapshot(
                                taskId = plan.taskId,
                                objective = plan.objective,
                                status = AgentTaskStatus.RUNNING,
                                steps = mutableSteps.toList(),
                                currentStepIndex = i + 1,
                                stepStatus = TaskStepStatus.RECOVERING,
                                lastObservation = "Recovering step ${i + 1} (attempt $attempt)",
                                isRecovering = true
                            )
                            delay(65)
                            val (_, recoverySig) = verifier.observeCurrentSignature()
                            taskContext.previousSignature = recoverySig
                        }

                        step = step.copy(status = TaskStepStatus.RUNNING, retryCount = attempt - 1)
                        mutableSteps[i] = step
                        publishSnapshot(
                            taskId = plan.taskId,
                            objective = plan.objective,
                            status = AgentTaskStatus.RUNNING,
                            steps = mutableSteps.toList(),
                            currentStepIndex = i + 1,
                            stepStatus = TaskStepStatus.RUNNING,
                            lastObservation = taskContext.previousSignature
                        )

                        // 3. EXECUTE with bounded timeout
                        val dispatch = withTimeoutOrNull(plan.perStepTimeoutMs) {
                            toolExecutor.execute(
                                toolId = step.toolId,
                                args = step.args,
                                taskId = plan.taskId,
                                allowInteractiveConfirmation = allowInteractiveConfirmation
                            )
                        } ?: ToolDispatchResult(
                            success = false,
                            verified = false,
                            outputSummary = "Step '${step.title}' timed out after ${plan.perStepTimeoutMs}ms",
                            error = "Timeout"
                        )

                        // 4. WAITING_FOR_UI settle
                        step = step.copy(status = TaskStepStatus.WAITING_FOR_UI)
                        mutableSteps[i] = step
                        publishSnapshot(
                            taskId = plan.taskId,
                            objective = plan.objective,
                            status = AgentTaskStatus.RUNNING,
                            steps = mutableSteps.toList(),
                            currentStepIndex = i + 1,
                            stepStatus = TaskStepStatus.WAITING_FOR_UI,
                            lastObservation = dispatch.outputSummary.take(180)
                        )
                        if (!dispatch.verified && HeadingAccessibilityService.instance?.isRecentSelfAction() == true) {
                            delay(50)
                        }

                        // 5. VERIFY
                        step = step.copy(status = TaskStepStatus.VERIFYING)
                        mutableSteps[i] = step
                        publishSnapshot(
                            taskId = plan.taskId,
                            objective = plan.objective,
                            status = AgentTaskStatus.VERIFYING,
                            steps = mutableSteps.toList(),
                            currentStepIndex = i + 1,
                            stepStatus = TaskStepStatus.VERIFYING,
                            lastObservation = taskContext.previousSignature
                        )
                        val verifyResult = verifier.verifyStep(step, dispatch, taskContext.previousSignature)
                        taskContext.previousSignature = verifyResult.screenSignature
                        if (verifyResult.screenSignature.isNotBlank()) {
                            taskContext.visitedSignatures.add(verifyResult.screenSignature)
                        }

                        if (dispatch.requiresConfirmation && !dispatch.success) {
                            step = step.copy(
                                attempts = attempt,
                                retryCount = attempt - 1,
                                outcome = StepOutcome.BLOCKED_CONFIRMATION,
                                status = TaskStepStatus.BLOCKED,
                                detail = dispatch.outputSummary,
                                lastError = dispatch.error
                            )
                            mutableSteps[i] = step
                            taskMemory?.recordStepResult(step, dispatch, verifyResult)
                            finalStatus = AgentTaskStatus.WAITING_CONFIRMATION
                            finalSummary = dispatch.outputSummary
                            break
                        }

                        if (dispatch.success && verifyResult.verified) {
                            step = step.copy(
                                attempts = attempt,
                                retryCount = attempt - 1,
                                outcome = StepOutcome.VERIFIED,
                                status = TaskStepStatus.COMPLETED,
                                detail = verifyResult.reason,
                                evidence = verifyResult.observationSummary,
                                lastError = ""
                            )
                            mutableSteps[i] = step
                            taskContext.stepOutputs[step.id] = verifyResult.observationSummary
                            taskMemory?.recordStepResult(step, dispatch, verifyResult)
                            identicalFailureCount = 0
                            lastFailureFingerprint = ""
                            stepVerified = true
                        } else {
                            // 6. RECOVER decision + loop guard
                            val fingerprint = "${step.toolId}|${step.args}|${verifyResult.reason}"
                            if (fingerprint == lastFailureFingerprint) {
                                identicalFailureCount++
                            } else {
                                lastFailureFingerprint = fingerprint
                                identicalFailureCount = 1
                            }

                            val hasMoreRetries = attempt < stepMaxAttempts && identicalFailureCount < maxIdenticalFailureLoops
                            step = step.copy(
                                attempts = attempt,
                                retryCount = attempt - 1,
                                outcome = if (hasMoreRetries) StepOutcome.ATTEMPTED else StepOutcome.FAILED,
                                status = if (hasMoreRetries) TaskStepStatus.RECOVERING else TaskStepStatus.FAILED,
                                detail = verifyResult.reason,
                                lastError = verifyResult.reason
                            )
                            mutableSteps[i] = step
                            taskMemory?.recordStepResult(step, dispatch, verifyResult)

                            if (identicalFailureCount >= maxIdenticalFailureLoops) {
                                finalStatus = AgentTaskStatus.FAILED
                                finalSummary = "Loop guard halted execution: repeated failure (${verifyResult.reason})."
                                _state.value = _state.value.copy(loopWarning = finalSummary)
                                _taskSnapshot.value = _taskSnapshot.value?.copy(loopWarning = finalSummary)
                                break
                            }
                        }
                    }

                    if (cancelled && !stepVerified) {
                        mutableSteps[i] = mutableSteps[i].copy(status = TaskStepStatus.CANCELLED)
                        finalStatus = AgentTaskStatus.CANCELLED
                        finalSummary = "Execution cancelled by user."
                        break
                    }

                    if (finalStatus == AgentTaskStatus.WAITING_CONFIRMATION ||
                        finalStatus == AgentTaskStatus.FAILED ||
                        finalStatus == AgentTaskStatus.CANCELLED
                    ) {
                        break
                    }

                    if (!stepVerified) {
                        finalStatus = AgentTaskStatus.FAILED
                        finalSummary = "Step ${i + 1} (${step.title}) failed verification after $attempt attempt(s)."
                        break
                    }
                }
            } catch (_: CancellationException) {
                finalStatus = AgentTaskStatus.CANCELLED
                finalSummary = "Execution cancelled."
            } catch (e: Exception) {
                finalStatus = AgentTaskStatus.FAILED
                finalSummary = "Agent error: ${e.message ?: "unknown failure"}"
            } finally {
                activeJob = null
            }

            // 7. REPORT
            val report = reportGenerator.generate(
                taskId = plan.taskId,
                objective = plan.objective,
                finalStatus = finalStatus,
                steps = mutableSteps,
                startedAtMs = startedAt,
                summaryNote = finalSummary
            )
            taskMemory?.saveReusableLearning(report)

            val terminalStepStatus = when (finalStatus) {
                AgentTaskStatus.COMPLETED -> TaskStepStatus.COMPLETED
                AgentTaskStatus.CANCELLED -> TaskStepStatus.CANCELLED
                AgentTaskStatus.WAITING_CONFIRMATION -> TaskStepStatus.BLOCKED
                else -> TaskStepStatus.FAILED
            }

            _state.value = _state.value.copy(
                taskId = plan.taskId,
                objective = plan.objective,
                status = finalStatus,
                steps = mutableSteps.toList(),
                lastObservation = taskContext.previousSignature,
                lastReport = report
            )
            _taskSnapshot.value = AgentTaskSnapshot(
                taskId = plan.taskId,
                objective = plan.objective,
                status = finalStatus,
                steps = mutableSteps.toList(),
                currentStepIndex = _state.value.currentStepIndex,
                currentStepStatus = terminalStepStatus,
                lastObservation = finalSummary,
                lastReport = report,
                loopWarning = _state.value.loopWarning,
                isRecovering = false,
                isPaused = false,
                updatedAtMs = System.currentTimeMillis()
            )
            report
        }
    }

    private fun publishSnapshot(
        taskId: String,
        objective: String,
        status: AgentTaskStatus,
        steps: List<PlannedAgentStep>,
        currentStepIndex: Int,
        stepStatus: TaskStepStatus,
        lastObservation: String,
        isRecovering: Boolean = false,
        isPaused: Boolean = false
    ) {
        _state.value = _state.value.copy(
            taskId = taskId,
            objective = objective,
            status = status,
            steps = steps,
            currentStepIndex = currentStepIndex,
            lastObservation = lastObservation
        )
        _taskSnapshot.value = AgentTaskSnapshot(
            taskId = taskId,
            objective = objective,
            status = status,
            steps = steps,
            currentStepIndex = currentStepIndex,
            currentStepStatus = stepStatus,
            lastObservation = lastObservation,
            lastReport = _state.value.lastReport,
            loopWarning = _state.value.loopWarning,
            isRecovering = isRecovering,
            isPaused = isPaused,
            updatedAtMs = System.currentTimeMillis()
        )
    }
}
