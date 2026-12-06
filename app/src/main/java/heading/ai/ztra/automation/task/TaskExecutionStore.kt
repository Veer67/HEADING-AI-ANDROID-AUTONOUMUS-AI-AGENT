package heading.ai.ztra.automation.task

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Small durable execution journal for multi-step phone tasks.
 * Stores only task instructions/progress, tool outcomes and short UI summaries;
 * it never stores screenshots, passwords, OTPs or form contents.
 */
class TaskExecutionStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("heading_task_execution", Context.MODE_PRIVATE)
    private val lock = Any()
    private val _stateFlow = MutableStateFlow<State?>(readState())
    val stateFlow: StateFlow<State?> = _stateFlow.asStateFlow()

    data class State(
        val taskId: String,
        val goal: String,
        val status: String,
        val plan: List<String>,
        val completedSteps: List<String>,
        val completedActions: List<String>,
        val totalDeviceActions: Int,
        val actionsSinceResume: Int,
        val failedActions: Int,
        val lastTool: String,
        val lastResult: String,
        val lastScreen: String,
        val lastEvidence: String,
        val lastActionSucceeded: Boolean,
        val blocker: String,
        val notes: List<String>,
        val waitingForUserSince: Long,
        val updatedAt: Long
    ) {
        val nextStepNumber: Int get() = completedSteps.size + 1
        val remainingSteps: List<String> get() = plan.drop(completedSteps.size)
        val isActive: Boolean get() = status == STATUS_RUNNING || status == STATUS_PAUSED || status == STATUS_NEEDS_USER
    }

    data class TaskHistoryItem(
        val taskId: String,
        val goal: String,
        val status: String,
        val stepsCompleted: Int,
        val totalSteps: Int,
        val verificationNote: String,
        val updatedAt: Long
    )

    companion object {
        private const val KEY_STATE = "active_task_state_v1"
        private const val KEY_HISTORY = "task_history_v1"
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_PAUSED = "PAUSED"
        const val STATUS_NEEDS_USER = "NEEDS_USER"
        const val STATUS_WAITING_APPROVAL = "WAITING_FOR_APPROVAL"
        const val STATUS_VERIFYING = "VERIFYING"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_CANCELLED = "CANCELLED"
    }

    fun snapshot(): State? = synchronized(lock) { readState() }

    /**
     * Reconciles interrupted in-flight tasks after process death or disconnect:
     * never silently resumes or claims success on unverified side effects.
     */
    fun reconcileInterruptedTask(): State? = synchronized(lock) {
        val current = readState() ?: return@synchronized null
        if (current.status == STATUS_RUNNING || current.status == STATUS_VERIFYING) {
            val reconciled = current.copy(
                status = STATUS_PAUSED,
                blocker = "In-flight step marked unknown_after_disconnect; verify state before resuming.",
                notes = (current.notes + "Reconciled after disconnect (unknown_after_disconnect)").takeLast(12),
                waitingForUserSince = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            writeState(reconciled)
            return@synchronized reconciled
        }
        current
    }

    fun getTaskHistory(): List<TaskHistoryItem> = synchronized(lock) {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return@synchronized emptyList()
        return@synchronized try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        TaskHistoryItem(
                            taskId = obj.optString("taskId"),
                            goal = obj.optString("goal"),
                            status = obj.optString("status"),
                            stepsCompleted = obj.optInt("stepsCompleted", 0),
                            totalSteps = obj.optInt("totalSteps", 0),
                            verificationNote = obj.optString("verificationNote"),
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearTaskHistory() = synchronized(lock) {
        prefs.edit().remove(KEY_HISTORY).commit()
    }

    private fun recordToHistory(state: State, verificationNote: String) {
        val existing = getTaskHistory().filterNot { it.taskId == state.taskId }
        val entry = TaskHistoryItem(
            taskId = state.taskId,
            goal = state.goal,
            status = state.status,
            stepsCompleted = state.completedSteps.size,
            totalSteps = state.plan.size,
            verificationNote = sanitizeSensitiveText(verificationNote).take(220),
            updatedAt = state.updatedAt
        )
        val combined = (listOf(entry) + existing).take(25)
        val arr = JSONArray()
        combined.forEach { item ->
            arr.put(JSONObject().apply {
                put("taskId", item.taskId)
                put("goal", item.goal)
                put("status", item.status)
                put("stepsCompleted", item.stepsCompleted)
                put("totalSteps", item.totalSteps)
                put("verificationNote", item.verificationNote)
                put("updatedAt", item.updatedAt)
            })
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).commit()
    }

    fun startOrResume(goal: String, allowNeedsUserResume: Boolean = false): State = synchronized(lock) {
        val cleanGoal = sanitizeSensitiveText(goal).trim().take(1200)
        val current = readState()
        if (current != null && current.isActive) {
            if ((current.status == STATUS_NEEDS_USER || current.status == STATUS_PAUSED) && !allowNeedsUserResume) {
                return@synchronized current
            }
            if (cleanGoal.isNotBlank() && !cleanGoal.equals(current.goal, ignoreCase = true)) {
                val isResumingPausedTask = allowNeedsUserResume &&
                    (current.status == STATUS_PAUSED || current.status == STATUS_NEEDS_USER)
                val updated = current.copy(
                    notes = (current.notes + "User follow-up: $cleanGoal").takeLast(12),
                    status = STATUS_RUNNING,
                    blocker = if (allowNeedsUserResume) "" else current.blocker,
                    actionsSinceResume = if (isResumingPausedTask) 0 else current.actionsSinceResume,
                    waitingForUserSince = if (allowNeedsUserResume) 0L else current.waitingForUserSince,
                    updatedAt = System.currentTimeMillis()
                )
                writeState(updated)
                return@synchronized updated
            }
            val resumed = current.copy(
                status = STATUS_RUNNING,
                blocker = "",
                actionsSinceResume = if (allowNeedsUserResume && (current.status == STATUS_PAUSED || current.status == STATUS_NEEDS_USER)) 0 else current.actionsSinceResume,
                waitingForUserSince = if (allowNeedsUserResume) 0L else current.waitingForUserSince,
                updatedAt = System.currentTimeMillis()
            )
            writeState(resumed)
            return@synchronized resumed
        }

        val created = State(
            taskId = "task-${System.currentTimeMillis()}",
            goal = cleanGoal.ifBlank { "Complete the requested phone automation task" },
            status = STATUS_RUNNING,
            plan = emptyList(),
            completedSteps = emptyList(),
            completedActions = emptyList(),
            totalDeviceActions = 0,
            actionsSinceResume = 0,
            failedActions = 0,
            lastTool = "",
            lastResult = "",
            lastScreen = "",
            lastEvidence = "",
            lastActionSucceeded = false,
            blocker = "",
            notes = emptyList(),
            waitingForUserSince = 0L,
            updatedAt = System.currentTimeMillis()
        )
        writeState(created)
        created
    }

    fun savePlan(goal: String, steps: List<String>): State = synchronized(lock) {
        val cleanGoal = sanitizeSensitiveText(goal).trim().take(1200)
        val cleanSteps = steps.map { sanitizeSensitiveText(it).trim().take(260) }.filter { it.isNotBlank() }.take(40)
        val current = readState()
        if (cleanSteps.isEmpty()) return@synchronized current ?: createFreshState(cleanGoal.ifBlank { "Complete the requested phone automation task" })
        // A new save_task_plan call declares a new workflow unless it names the
        // exact active goal. Do not accidentally graft an unrelated request onto
        // an older paused task.
        val sameActiveTask = current != null && current.isActive &&
            cleanGoal.equals(current.goal, ignoreCase = true)
        if (sameActiveTask && current!!.plan.isNotEmpty()) {
            // Never replace a live ordered plan mid-run: it would invalidate already
            // verified steps and make the agent forget what remains.
            return@synchronized current
        }
        val base = if (sameActiveTask) {
            current!!.copy(updatedAt = System.currentTimeMillis())
        } else {
            createFreshState(cleanGoal.ifBlank { "Complete the requested phone automation task" })
        }
        val updated = base.copy(
            goal = cleanGoal.ifBlank { base.goal },
            plan = cleanSteps,
            completedSteps = base.completedSteps.take(cleanSteps.size),
            status = if (base.status == STATUS_NEEDS_USER) STATUS_NEEDS_USER else STATUS_RUNNING,
            blocker = base.blocker,
            notes = (base.notes + "Plan saved with ${cleanSteps.size} ordered steps.").takeLast(12),
            updatedAt = System.currentTimeMillis()
        )
        writeState(updated)
        updated
    }

    fun recordAction(
        tool: String,
        success: Boolean,
        result: String,
        screenSummary: String = "",
        requiresUser: Boolean = false,
        verificationEvidence: String = ""
    ): State = synchronized(lock) {
        val base = readState() ?: startOrResume("Complete the requested phone automation task")
        val safeResult = sanitizeSensitiveText(result).take(420)
        val safeScreen = sanitizeSensitiveText(screenSummary).take(1800)
        val safeEvidence = sanitizeSensitiveText(verificationEvidence).take(1800)
        val usableScreen = safeScreen.isNotBlank() &&
            !safeScreen.startsWith("Screen context unavailable", ignoreCase = true) &&
            !safeScreen.startsWith("Accessibility service not", ignoreCase = true)
        val updated = base.copy(
            status = if (requiresUser) STATUS_NEEDS_USER else STATUS_RUNNING,
            completedActions = if (success && !requiresUser) (base.completedActions + "$tool: $safeResult").takeLast(20) else base.completedActions,
            totalDeviceActions = base.totalDeviceActions + 1,
            actionsSinceResume = base.actionsSinceResume + 1,
            failedActions = base.failedActions + if (success) 0 else 1,
            lastTool = tool.take(80),
            lastResult = safeResult,
            lastScreen = if (usableScreen) safeScreen else "",
            lastEvidence = if (success) safeEvidence else "",
            // A confirmation/setup gate is not a completed action, even if the
            // originating UI helper reports that it reached the prompt.
            lastActionSucceeded = success && !requiresUser,
            blocker = if (requiresUser) safeResult else if (success) "" else safeResult,
            waitingForUserSince = if (requiresUser) System.currentTimeMillis() else base.waitingForUserSince,
            updatedAt = System.currentTimeMillis()
        )
        writeState(updated)
        updated
    }

    fun recordScreen(screenSummary: String): State? = synchronized(lock) {
        val base = readState() ?: return@synchronized null
        val safeScreen = sanitizeSensitiveText(screenSummary).take(1800)
        val usable = safeScreen.isNotBlank() &&
            !safeScreen.startsWith("Screen context unavailable", ignoreCase = true) &&
            !safeScreen.startsWith("Accessibility service not", ignoreCase = true)
        val updated = base.copy(
            lastScreen = if (usable) safeScreen else "",
            lastActionSucceeded = base.lastActionSucceeded && usable,
            blocker = if (usable) base.blocker else "Screen inspection did not return usable visible content.",
            updatedAt = System.currentTimeMillis()
        )
        writeState(updated)
        updated
    }

    fun completeStep(stepNumber: Int, verificationNote: String): Pair<Boolean, String> = synchronized(lock) {
        val base = readState() ?: return@synchronized Pair(false, "No active task plan exists. Save a plan before marking a step complete.")
        if (base.status == STATUS_NEEDS_USER || base.status == STATUS_PAUSED) {
            return@synchronized Pair(false, "This task is paused for your input or continuation. Do not mark a step complete yet.")
        }
        if (base.plan.isEmpty()) {
            return@synchronized Pair(false, "No ordered plan was saved. Save the task plan first.")
        }
        if (stepNumber != base.nextStepNumber) {
            return@synchronized Pair(false, "Expected step ${base.nextStepNumber}, but received step $stepNumber. Follow the saved plan in order.")
        }
        if (!base.lastActionSucceeded) {
            return@synchronized Pair(false, "The latest action has not returned success. Inspect/recover it before completing this step.")
        }
        if (base.lastScreen.isBlank() && base.lastEvidence.isBlank()) {
            return@synchronized Pair(false, "No post-action screen inspection or verified tool output is saved. Inspect the result before completing this step.")
        }
        val step = base.plan[stepNumber - 1]
        val note = sanitizeSensitiveText(verificationNote).trim().take(220)
        if (note.isBlank()) return@synchronized Pair(false, "Provide a brief verification note based on the saved screen or actual tool output evidence.")
        val updated = base.copy(
            completedSteps = base.completedSteps + "Step $stepNumber: $step — $note",
            status = STATUS_RUNNING,
            blocker = "",
            notes = (base.notes + "Verified step $stepNumber: $note").takeLast(12),
            updatedAt = System.currentTimeMillis()
        )
        writeState(updated)
        true to "Step $stepNumber recorded. ${updated.remainingSteps.size} plan step(s) remain."
    }

    fun completeTask(summary: String): Pair<Boolean, String> = synchronized(lock) {
        val base = readState() ?: return@synchronized Pair(false, "No active task record exists. I cannot verify completion.")
        if (base.status == STATUS_NEEDS_USER || base.status == STATUS_PAUSED) {
            return@synchronized Pair(false, "Task is paused for user input or continuation: ${base.blocker}")
        }
        if (base.plan.isNotEmpty() && base.completedSteps.size < base.plan.size) {
            return@synchronized Pair(false, "Task is not complete. ${base.plan.size - base.completedSteps.size} planned step(s) remain: ${base.remainingSteps.joinToString("; ")}")
        }
        if (!base.lastActionSucceeded) {
            return@synchronized Pair(false, "The latest action is not verified as successful. Inspect the current screen and verify before completing.")
        }
        if (base.lastScreen.isBlank() && base.lastEvidence.isBlank()) {
            return@synchronized Pair(false, "No usable post-action screen or tool-output verification is saved. Inspect the result before completing the task.")
        }
        val updated = base.copy(
            status = STATUS_COMPLETED,
            blocker = "",
            waitingForUserSince = 0L,
            notes = (base.notes + "Completion report: ${sanitizeSensitiveText(summary).trim().take(220)}").takeLast(12),
            updatedAt = System.currentTimeMillis()
        )
        writeState(updated)
        recordToHistory(updated, summary)
        true to "Task marked completed after the saved plan and latest successful action were checked."
    }

    fun pause(reason: String): State? = synchronized(lock) {
        val base = readState() ?: return@synchronized null
        if (!base.isActive) return@synchronized base
        val updated = base.copy(
            status = STATUS_PAUSED,
            blocker = reason.take(300),
            waitingForUserSince = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        writeState(updated)
        updated
    }

    fun requireUser(reason: String): State? = synchronized(lock) {
        val base = readState() ?: return@synchronized null
        val updated = base.copy(
            status = STATUS_NEEDS_USER,
            blocker = reason.take(300),
            waitingForUserSince = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        writeState(updated)
        updated
    }

    fun cancel(reason: String = "Cancelled by user"): State? = synchronized(lock) {
        val base = readState() ?: return@synchronized null
        val updated = base.copy(status = STATUS_CANCELLED, blocker = reason.take(300), waitingForUserSince = 0L, updatedAt = System.currentTimeMillis())
        writeState(updated)
        recordToHistory(updated, reason)
        updated
    }

    fun promptContext(): String {
        val state = snapshot() ?: return "[PERSISTENT TASK EXECUTION MEMORY]\nNo task is currently saved."
        val lines = mutableListOf(
            "[PERSISTENT TASK EXECUTION MEMORY]",
            "Task ID: ${state.taskId}",
            "Original goal: ${state.goal}",
            "Status: ${state.status}",
            "Last tool/action: ${state.lastTool.ifBlank { "None" }}",
            "Last result: ${state.lastResult.ifBlank { "None" }}",
            "Latest verified screen summary: ${state.lastScreen.ifBlank { "Not available" }}",
            "Latest verified tool evidence: ${state.lastEvidence.ifBlank { "Not available" }}",
            "Device actions used: ${state.totalDeviceActions}",
            "Device actions since last approved resume: ${state.actionsSinceResume}",
            "Failed action count: ${state.failedActions}",
            "Waiting for a new user response since: ${state.waitingForUserSince}"
        )
        if (state.plan.isNotEmpty()) {
            lines += "Saved ordered plan:"
            state.plan.forEachIndexed { index, step ->
                val marker = if (index < state.completedSteps.size) "DONE" else if (index == state.completedSteps.size) "NEXT" else "PENDING"
                lines += "$marker ${index + 1}. $step"
            }
        }
        if (state.completedSteps.isNotEmpty()) lines += "Verified completed steps: ${state.completedSteps.joinToString(" | ")}"
        if (state.notes.isNotEmpty()) lines += "Recent task notes: ${state.notes.takeLast(6).joinToString(" | ")}"
        if (state.blocker.isNotBlank()) lines += "Current blocker: ${state.blocker}"
        lines += "Resume from the first pending item. Do not ask the user to repeat the original goal."
        return lines.joinToString("\n")
    }

    private fun readState(): State? {
        val raw = prefs.getString(KEY_STATE, null) ?: return null
        return try {
            val json = JSONObject(raw)
            State(
                taskId = json.optString("taskId"),
                goal = json.optString("goal"),
                status = json.optString("status", STATUS_PAUSED),
                plan = jsonArrayToList(json.optJSONArray("plan")),
                completedSteps = jsonArrayToList(json.optJSONArray("completedSteps")),
                completedActions = jsonArrayToList(json.optJSONArray("completedActions")),
                totalDeviceActions = json.optInt("totalDeviceActions", jsonArrayToList(json.optJSONArray("completedActions")).size + json.optInt("failedActions", 0)),
                actionsSinceResume = json.optInt("actionsSinceResume", json.optInt("totalDeviceActions", jsonArrayToList(json.optJSONArray("completedActions")).size + json.optInt("failedActions", 0))),
                failedActions = json.optInt("failedActions", 0),
                lastTool = json.optString("lastTool"),
                lastResult = json.optString("lastResult"),
                lastScreen = json.optString("lastScreen"),
                lastEvidence = json.optString("lastEvidence"),
                lastActionSucceeded = json.optBoolean("lastActionSucceeded", false),
                blocker = json.optString("blocker"),
                notes = jsonArrayToList(json.optJSONArray("notes")),
                waitingForUserSince = json.optLong("waitingForUserSince", if (json.optString("status") == STATUS_NEEDS_USER || json.optString("status") == STATUS_PAUSED) json.optLong("updatedAt", 0L) else 0L),
                updatedAt = json.optLong("updatedAt", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun createFreshState(goal: String): State = State(
        taskId = "task-${System.currentTimeMillis()}",
        goal = goal,
        status = STATUS_RUNNING,
        plan = emptyList(),
        completedSteps = emptyList(),
        completedActions = emptyList(),
        totalDeviceActions = 0,
        actionsSinceResume = 0,
        failedActions = 0,
        lastTool = "",
        lastResult = "",
        lastScreen = "",
        lastEvidence = "",
        lastActionSucceeded = false,
        blocker = "",
        notes = emptyList(),
        waitingForUserSince = 0L,
        updatedAt = System.currentTimeMillis()
    ).also(::writeState)

    private fun sanitizeSensitiveText(input: String): String {
        if (input.isBlank()) return ""
        var value = input
        value = value.replace(Regex("(?i)(password|passcode|otp|verification code|security code|api key|access token)(\\s*[:=]\\s*)[^\\n,;]+"), "$1$2[redacted]")
        value = value.replace(Regex("(?i)(otp|one[- ]time password|verification code|security code|password|passcode)\\b[^\\n]*"), "$1 [redacted]")
        value = value.replace(Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE), "[email redacted]")
        value = value.replace(Regex("(?<!\\d)(?:\\+?\\d[\\s().-]?){9,14}(?!\\d)"), "[number redacted]")
        return value
    }

    private fun writeState(state: State) {
        val json = JSONObject().apply {
            put("taskId", state.taskId)
            put("goal", state.goal)
            put("status", state.status)
            put("plan", state.plan.toJsonArray())
            put("completedSteps", state.completedSteps.toJsonArray())
            put("completedActions", state.completedActions.toJsonArray())
            put("totalDeviceActions", state.totalDeviceActions)
            put("actionsSinceResume", state.actionsSinceResume)
            put("failedActions", state.failedActions)
            put("lastTool", state.lastTool)
            put("lastResult", state.lastResult)
            put("lastScreen", state.lastScreen)
            put("lastEvidence", state.lastEvidence)
            put("lastActionSucceeded", state.lastActionSucceeded)
            put("blocker", state.blocker)
            put("notes", state.notes.toJsonArray())
            put("waitingForUserSince", state.waitingForUserSince)
            put("updatedAt", state.updatedAt)
        }
        _stateFlow.value = state
        prefs.edit().putString(KEY_STATE, json.toString()).apply()
    }

    private fun jsonArrayToList(array: JSONArray?): List<String> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) add(array.optString(i).take(300))
    }

    private fun List<String>.toJsonArray(): JSONArray {
        val array = JSONArray()
        for (value in this) array.put(value)
        return array
    }
}
