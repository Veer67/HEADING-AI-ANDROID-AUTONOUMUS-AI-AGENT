package heading.ai.ztra.agent

import heading.ai.ztra.data.memory.TaskReportDao
import heading.ai.ztra.data.memory.TaskReportEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.UUID

/**
 * Generates structured TaskReport records for every completed, failed, or cancelled workflow
 * and publishes them for Diagnostics/Tasks UI and Room persistence.
 */
class TaskReportGenerator(
    private var reportDao: TaskReportDao? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {

    private val _recentReports = MutableStateFlow<List<TaskReport>>(emptyList())
    val recentReports: StateFlow<List<TaskReport>> = _recentReports.asStateFlow()

    fun attachDao(dao: TaskReportDao) {
        reportDao = dao
        scope.launch {
            val saved = runCatching { dao.getRecentReports(25) }.getOrDefault(emptyList())
            if (saved.isNotEmpty()) {
                _recentReports.value = saved.map { it.toDomain() }
            }
        }
    }

    fun generate(
        taskId: String,
        objective: String,
        finalStatus: AgentTaskStatus,
        steps: List<PlannedAgentStep>,
        startedAtMs: Long,
        summaryNote: String
    ): TaskReport {
        val attempted = steps.filter { it.attempts > 0 }.map { "${it.stepIndex}. ${it.title} [${it.toolId}]" }
        val verified = steps.filter { it.outcome == StepOutcome.VERIFIED }.map { "${it.stepIndex}. ${it.title}: ${it.detail}" }
        val failed = steps.filter { it.outcome == StepOutcome.FAILED || it.outcome == StepOutcome.BLOCKED_CONFIRMATION }
            .map { "${it.stepIndex}. ${it.title}: ${it.detail}" }
        val duration = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)

        val report = TaskReport(
            reportId = "rep-${UUID.randomUUID().toString().take(8)}",
            taskId = taskId,
            objective = objective,
            finalOutcome = finalStatus.label,
            attemptedActions = attempted,
            verifiedActions = verified,
            failedActions = failed,
            durationMs = duration,
            verificationSummary = summaryNote
        )
        _recentReports.value = (listOf(report) + _recentReports.value).take(25)

        val dao = reportDao
        if (dao != null) {
            scope.launch {
                runCatching { dao.insertReport(report.toEntity()) }
            }
        }
        return report
    }

    private fun TaskReport.toEntity(): TaskReportEntity = TaskReportEntity(
        reportId = reportId,
        taskId = taskId,
        objective = objective,
        finalOutcome = finalOutcome,
        attemptedActionsJson = JSONArray(attemptedActions).toString(),
        verifiedActionsJson = JSONArray(verifiedActions).toString(),
        failedActionsJson = JSONArray(failedActions).toString(),
        durationMs = durationMs,
        verificationSummary = verificationSummary,
        timestampMs = timestampMs
    )

    private fun TaskReportEntity.toDomain(): TaskReport = TaskReport(
        reportId = reportId,
        taskId = taskId,
        objective = objective,
        finalOutcome = finalOutcome,
        attemptedActions = jsonArrayToList(attemptedActionsJson),
        verifiedActions = jsonArrayToList(verifiedActionsJson),
        failedActions = jsonArrayToList(failedActionsJson),
        durationMs = durationMs,
        verificationSummary = verificationSummary,
        timestampMs = timestampMs
    )

    private fun jsonArrayToList(raw: String): List<String> = try {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) add(arr.optString(i))
        }
    } catch (_: Exception) {
        emptyList()
    }
}
