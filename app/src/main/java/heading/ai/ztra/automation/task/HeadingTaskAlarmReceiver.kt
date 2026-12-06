package heading.ai.ztra.automation.task

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import heading.ai.ztra.HeadingApp

/**
 * Internal-only (exported=false) BroadcastReceiver triggered by AlarmManager timed tasks.
 * Hands work off to WorkManager via HeadingBackgroundTaskManager without invoking illegal
 * background service starts on Android 8+.
 */
class HeadingTaskAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "HeadingTaskAlarmRx"
        const val ACTION_RUN_TIMED_TASK = "heading.ai.ztra.action.RUN_TIMED_TASK"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_TASK_TYPE = "extra_task_type"
        const val EXTRA_PAYLOAD_JSON = "extra_payload_json"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_RUN_TIMED_TASK) return
        val taskId = intent.getStringExtra(EXTRA_TASK_ID).orEmpty().ifBlank { "alarm-${System.currentTimeMillis()}" }
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Scheduled HEADING Task" }
        val taskType = intent.getStringExtra(EXTRA_TASK_TYPE).orEmpty().ifBlank { "reminder_notify" }
        val payload = intent.getStringExtra(EXTRA_PAYLOAD_JSON).orEmpty()

        Log.i(TAG, "Received timed alarm taskId=$taskId type=$taskType; handing off to WorkManager")
        val manager = runCatching { HeadingApp.instance.backgroundTaskManager }.getOrNull()
            ?: HeadingBackgroundTaskManager(context.applicationContext)
        manager.onAlarmFired(taskId = taskId, title = title, taskType = taskType, payloadJson = payload)
    }
}
