package heading.ai.ztra.automation.task

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class BackgroundTaskStatus(val label: String) {
    ENQUEUED("Enqueued"),
    SCHEDULED_ALARM("Scheduled"),
    RUNNING("Running"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled"),
    INTERRUPTED("Interrupted")
}

data class BackgroundTaskItem(
    val taskId: String,
    val title: String,
    val taskType: String,
    val scheduler: String,
    val status: BackgroundTaskStatus,
    val scheduledForMs: Long = 0L,
    val summary: String = "",
    val workUuid: String = "",
    val payloadJson: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Reliable Background Task Manager unifying WorkManager (deferrable / durable work)
 * and AlarmManager exact/inexact broadcast triggers (Android 8–15 safe), with persisted
 * reconciliation across process death.
 */
class HeadingBackgroundTaskManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("heading_background_tasks", Context.MODE_PRIVATE)
    private val lock = Any()

    private val _tasks = MutableStateFlow<List<BackgroundTaskItem>>(readStoredTasks())
    val tasks: StateFlow<List<BackgroundTaskItem>> = _tasks.asStateFlow()

    companion object {
        private const val KEY_ITEMS = "bg_tasks_v1"
        const val WORK_TAG = "heading_bg_task"
    }

    fun enqueueWorkManagerTask(
        title: String,
        taskType: String = "health_snapshot",
        payloadJson: String = "{}",
        delaySeconds: Long = 0L
    ): BackgroundTaskItem {
        val cleanTitle = title.trim().ifBlank { "HEADING Background Check" }.take(90)
        val cleanType = taskType.trim().lowercase().ifBlank { "health_snapshot" }
        val taskId = "bgw-${UUID.randomUUID().toString().take(8)}"
        val targetTime = System.currentTimeMillis() + (delaySeconds.coerceAtLeast(0L) * 1000L)

        val requestBuilder = OneTimeWorkRequestBuilder<HeadingBackgroundWorker>()
            .addTag(WORK_TAG)
            .addTag(taskId)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    HeadingBackgroundWorker.KEY_TASK_ID to taskId,
                    HeadingBackgroundWorker.KEY_TITLE to cleanTitle,
                    HeadingBackgroundWorker.KEY_TASK_TYPE to cleanType,
                    HeadingBackgroundWorker.KEY_PAYLOAD_JSON to payloadJson.take(1500)
                )
            )
        if (delaySeconds > 0L) {
            requestBuilder.setInitialDelay(delaySeconds.coerceAtMost(86_400L), TimeUnit.SECONDS)
        }
        val request = requestBuilder.build()

        val enqueuedOk = runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                taskId,
                ExistingWorkPolicy.REPLACE,
                request
            )
            true
        }.getOrDefault(false)

        val item = BackgroundTaskItem(
            taskId = taskId,
            title = cleanTitle,
            taskType = cleanType,
            scheduler = if (delaySeconds > 0) "WorkManager (+${delaySeconds}s)" else "WorkManager",
            status = if (enqueuedOk) BackgroundTaskStatus.ENQUEUED else BackgroundTaskStatus.FAILED,
            scheduledForMs = targetTime,
            summary = if (enqueuedOk) "Queued in WorkManager" else "WorkManager unavailable in current context",
            workUuid = request.id.toString(),
            payloadJson = payloadJson.take(1500),
            updatedAtMs = System.currentTimeMillis()
        )
        upsertItem(item)
        return item
    }

    fun scheduleTimedTask(
        title: String,
        taskType: String = "reminder_notify",
        payloadJson: String = "{}",
        triggerDelayMs: Long
    ): BackgroundTaskItem {
        val delayMs = triggerDelayMs.coerceIn(1_000L, 7L * 24L * 3600_000L)
        val cleanTitle = title.trim().ifBlank { "Timed HEADING Task" }.take(90)
        val cleanType = taskType.trim().lowercase().ifBlank { "reminder_notify" }
        val taskId = "bga-${UUID.randomUUID().toString().take(8)}"
        val triggerAt = System.currentTimeMillis() + delayMs

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pendingIntent = buildAlarmPendingIntent(taskId, cleanTitle, cleanType, payloadJson)

        var schedulerLabel = "AlarmManager"
        var summary = "Scheduled broadcast trigger"
        if (alarmManager != null) {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
            } else {
                true
            }
            try {
                if (canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                    schedulerLabel = "AlarmManager (Exact)"
                    summary = "Exact alarm scheduled in ${delayMs / 1000L}s"
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                    schedulerLabel = "AlarmManager (Inexact)"
                    summary = "Battery-friendly alarm scheduled in ~${delayMs / 1000L}s"
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                    summary = "Alarm scheduled in ${delayMs / 1000L}s"
                }
            } catch (_: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                }
                schedulerLabel = "AlarmManager (Inexact Fallback)"
                summary = "Fallback alarm scheduled cleanly without exact-alarm privilege"
            }
        } else {
            return enqueueWorkManagerTask(cleanTitle, cleanType, payloadJson, delayMs / 1000L)
        }

        val item = BackgroundTaskItem(
            taskId = taskId,
            title = cleanTitle,
            taskType = cleanType,
            scheduler = schedulerLabel,
            status = BackgroundTaskStatus.SCHEDULED_ALARM,
            scheduledForMs = triggerAt,
            summary = summary,
            payloadJson = payloadJson.take(1500),
            updatedAtMs = System.currentTimeMillis()
        )
        upsertItem(item)
        return item
    }

    fun onAlarmFired(taskId: String, title: String, taskType: String, payloadJson: String) {
        recordWorkerOutcome(
            taskId = taskId,
            status = BackgroundTaskStatus.RUNNING,
            summary = "Alarm fired — dispatching WorkManager job"
        )
        enqueueWorkManagerTask(
            title = title,
            taskType = taskType,
            payloadJson = payloadJson,
            delaySeconds = 0L
        )
    }

    fun cancelBackgroundTask(taskId: String): Boolean {
        val existing = synchronized(lock) { readStoredTasks().firstOrNull { it.taskId == taskId } }
            ?: return false

        runCatching {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(taskId)
            wm.cancelAllWorkByTag(taskId)
            if (existing.workUuid.isNotBlank()) {
                wm.cancelWorkById(UUID.fromString(existing.workUuid))
            }
        }
        runCatching {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            val pi = buildAlarmPendingIntent(taskId, existing.title, existing.taskType, existing.payloadJson)
            alarmManager?.cancel(pi)
            pi.cancel()
        }

        upsertItem(
            existing.copy(
                status = BackgroundTaskStatus.CANCELLED,
                summary = "Cancelled by user",
                updatedAtMs = System.currentTimeMillis()
            )
        )
        return true
    }

    fun recordWorkerOutcome(taskId: String, status: BackgroundTaskStatus, summary: String) {
        synchronized(lock) {
            val list = readStoredTasks().toMutableList()
            val idx = list.indexOfFirst { it.taskId == taskId }
            if (idx >= 0) {
                list[idx] = list[idx].copy(
                    status = status,
                    summary = summary.take(220),
                    updatedAtMs = System.currentTimeMillis()
                )
                saveStoredTasks(list)
            }
        }
    }

    /**
     * Reconciles WorkManager state and overdue AlarmManager entries cleanly after process death.
     */
    fun reconcilePendingTasks(): List<BackgroundTaskItem> = synchronized(lock) {
        val now = System.currentTimeMillis()
        val wmInfos: List<WorkInfo> = runCatching {
            runBlocking {
                withTimeoutOrNull(1200L) {
                    WorkManager.getInstance(context).getWorkInfosByTagFlow(WORK_TAG).first()
                }
            }
        }.getOrNull().orEmpty()

        val current = readStoredTasks().map { item ->
            val matchedWork = wmInfos.firstOrNull { info ->
                info.id.toString() == item.workUuid || info.tags.contains(item.taskId)
            }
            when {
                matchedWork != null -> {
                    val mapped = when (matchedWork.state) {
                        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> BackgroundTaskStatus.ENQUEUED
                        WorkInfo.State.RUNNING -> BackgroundTaskStatus.RUNNING
                        WorkInfo.State.SUCCEEDED -> BackgroundTaskStatus.COMPLETED
                        WorkInfo.State.FAILED -> BackgroundTaskStatus.FAILED
                        WorkInfo.State.CANCELLED -> BackgroundTaskStatus.CANCELLED
                    }
                    val outSummary = matchedWork.outputData.getString(HeadingBackgroundWorker.KEY_SUMMARY)
                        ?: item.summary
                    item.copy(status = mapped, summary = outSummary, updatedAtMs = now)
                }

                item.status == BackgroundTaskStatus.RUNNING -> {
                    item.copy(
                        status = BackgroundTaskStatus.INTERRUPTED,
                        summary = "Process stopped while running; re-queue if still needed.",
                        updatedAtMs = now
                    )
                }

                item.status == BackgroundTaskStatus.SCHEDULED_ALARM &&
                    item.scheduledForMs in 1L until (now - 120_000L) -> {
                    item.copy(
                        status = BackgroundTaskStatus.INTERRUPTED,
                        summary = "Scheduled window elapsed while device/app was idle.",
                        updatedAtMs = now
                    )
                }

                else -> item
            }
        }
        saveStoredTasks(current)
        current
    }

    fun clearCompletedOrCancelled(): Int = synchronized(lock) {
        val all = readStoredTasks()
        val retained = all.filter {
            it.status == BackgroundTaskStatus.ENQUEUED ||
                it.status == BackgroundTaskStatus.RUNNING ||
                it.status == BackgroundTaskStatus.SCHEDULED_ALARM
        }
        val removed = all.size - retained.size
        saveStoredTasks(retained)
        removed
    }

    private fun buildAlarmPendingIntent(
        taskId: String,
        title: String,
        taskType: String,
        payloadJson: String
    ): PendingIntent {
        val intent = Intent(context, HeadingTaskAlarmReceiver::class.java).apply {
            action = HeadingTaskAlarmReceiver.ACTION_RUN_TIMED_TASK
            putExtra(HeadingTaskAlarmReceiver.EXTRA_TASK_ID, taskId)
            putExtra(HeadingTaskAlarmReceiver.EXTRA_TITLE, title)
            putExtra(HeadingTaskAlarmReceiver.EXTRA_TASK_TYPE, taskType)
            putExtra(HeadingTaskAlarmReceiver.EXTRA_PAYLOAD_JSON, payloadJson.take(1000))
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, taskId.hashCode(), intent, flags)
    }

    private fun upsertItem(item: BackgroundTaskItem) = synchronized(lock) {
        val list = readStoredTasks().filterNot { it.taskId == item.taskId }
        val updated = (listOf(item) + list).take(25)
        saveStoredTasks(updated)
    }

    private fun saveStoredTasks(items: List<BackgroundTaskItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("taskId", item.taskId)
                put("title", item.title)
                put("taskType", item.taskType)
                put("scheduler", item.scheduler)
                put("status", item.status.name)
                put("scheduledForMs", item.scheduledForMs)
                put("summary", item.summary)
                put("workUuid", item.workUuid)
                put("payloadJson", item.payloadJson)
                put("updatedAtMs", item.updatedAtMs)
            })
        }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
        _tasks.value = items
    }

    private fun readStoredTasks(): List<BackgroundTaskItem> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val st = runCatching {
                        BackgroundTaskStatus.valueOf(o.optString("status", "ENQUEUED"))
                    }.getOrDefault(BackgroundTaskStatus.ENQUEUED)
                    add(
                        BackgroundTaskItem(
                            taskId = o.optString("taskId"),
                            title = o.optString("title"),
                            taskType = o.optString("taskType", "health_snapshot"),
                            scheduler = o.optString("scheduler", "WorkManager"),
                            status = st,
                            scheduledForMs = o.optLong("scheduledForMs", 0L),
                            summary = o.optString("summary"),
                            workUuid = o.optString("workUuid"),
                            payloadJson = o.optString("payloadJson"),
                            updatedAtMs = o.optLong("updatedAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
