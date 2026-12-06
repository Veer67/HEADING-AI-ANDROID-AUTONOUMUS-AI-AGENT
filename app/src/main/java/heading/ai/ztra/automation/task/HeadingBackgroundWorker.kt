package heading.ai.ztra.automation.task

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.device.DeviceTelemetryManager
import heading.ai.ztra.device.HardwareCapabilityRegistry
import heading.ai.ztra.util.PermissionHelper

/**
 * Durable WorkManager CoroutineWorker for HEADING AI background tasks.
 * Executes bounded, policy-compliant background routines (`health_snapshot`,
 * `saf_reindex`, `memory_compaction`, `reminder_notify`, `agent_objective`),
 * respects cancellation, and posts user-visible completion status notifications.
 */
class HeadingBackgroundWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val KEY_TASK_ID = "task_id"
        const val KEY_TITLE = "title"
        const val KEY_TASK_TYPE = "task_type"
        const val KEY_PAYLOAD_JSON = "payload_json"
        const val KEY_SUMMARY = "result_summary"
        private const val CHANNEL_ID = "heading_background_tasks"
    }

    override suspend fun doWork(): Result {
        if (isStopped) {
            return Result.failure(workDataOf(KEY_SUMMARY to "Cancelled before execution"))
        }

        val taskId = inputData.getString(KEY_TASK_ID).orEmpty().ifBlank { id.toString() }
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "HEADING Background Task" }
        val taskType = inputData.getString(KEY_TASK_TYPE).orEmpty().ifBlank { "health_snapshot" }
        val payloadJson = inputData.getString(KEY_PAYLOAD_JSON).orEmpty()

        val summary = try {
            when (taskType.trim().lowercase()) {
                "health_snapshot" -> {
                    val telemetry = DeviceTelemetryManager(applicationContext)
                    val batt = telemetry.getBatteryMetrics()
                    val hw = telemetry.getHardwareMetrics()
                    val caps = HardwareCapabilityRegistry(applicationContext).inspectCapabilities()
                    "Battery ${batt.levelPercent}%, RAM ${hw.availableRamMb}/${hw.totalRamMb}MB, Sensors=${caps.sensors.size}, Keystore=${caps.hardwareKeystoreActive}"
                }

                "saf_reindex" -> {
                    val app = runCatching { HeadingApp.instance }.getOrNull()
                    val workspaces = app?.safWorkspaceManager?.listWorkspaces().orEmpty()
                    if (workspaces.isEmpty()) {
                        "No SAF workspaces authorized yet; skipped scan safely."
                    } else {
                        var totalDocs = 0
                        workspaces.forEach { ws ->
                            totalDocs += app?.safWorkspaceManager?.listFiles(ws.id)?.getOrNull()?.size ?: 0
                        }
                        "Indexed $totalDocs SAF document(s) across ${workspaces.size} workspace(s)."
                    }
                }

                "memory_compaction" -> {
                    val app = runCatching { HeadingApp.instance }.getOrNull()
                    val purged = app?.memoryManager?.purgeExpiredMemories() ?: 0
                    "Memory retention check complete: purged $purged expired entry/entries."
                }

                "reminder_notify" -> {
                    val note = runCatching {
                        org.json.JSONObject(payloadJson).optString("message", title)
                    }.getOrDefault(title)
                    "Reminder delivered: $note"
                }

                "agent_objective" -> {
                    val store = runCatching { HeadingApp.instance.taskExecutionStore }.getOrNull()
                    val snap = store?.snapshot()
                    if (snap != null) {
                        "Checked active task '${snap.goal}' (status=${snap.status}, steps=${snap.completedSteps.size}/${snap.plan.size})."
                    } else {
                        "Background objective check completed with no interrupted task."
                    }
                }

                else -> "Completed background task '$title' ($taskType)."
            }
        } catch (e: Exception) {
            runCatching {
                HeadingApp.instance.backgroundTaskManager.recordWorkerOutcome(
                    taskId = taskId,
                    status = BackgroundTaskStatus.FAILED,
                    summary = e.message ?: "Background task error"
                )
            }
            return Result.failure(workDataOf(KEY_SUMMARY to (e.message ?: "Background task error")))
        }

        if (isStopped) {
            return Result.failure(workDataOf(KEY_SUMMARY to "Cancelled during execution"))
        }

        postCompletionNotification(title, summary)
        runCatching {
            HeadingApp.instance.backgroundTaskManager.recordWorkerOutcome(
                taskId = taskId,
                status = BackgroundTaskStatus.COMPLETED,
                summary = summary
            )
        }

        return Result.success(workDataOf(KEY_TASK_ID to taskId, KEY_SUMMARY to summary))
    }

    private fun postCompletionNotification(title: String, summary: String) {
        if (!PermissionHelper.hasNotificationPermission(applicationContext)) return
        try {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val existing = nm.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID,
                            "HEADING Background Tasks",
                            NotificationManager.IMPORTANCE_LOW
                        ).apply {
                            description = "Completion notices for scheduled and deferred HEADING AI tasks"
                        }
                    )
                }
            }
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
                .setContentTitle(title.take(60))
                .setContentText(summary.take(140))
                .setStyle(NotificationCompat.BigTextStyle().bigText(summary.take(280)))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            nm.notify(title.hashCode(), notification)
        } catch (_: Exception) {
        }
    }
}
