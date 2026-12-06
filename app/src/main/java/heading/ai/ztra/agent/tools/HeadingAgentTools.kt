package heading.ai.ztra.agent.tools

import android.content.Context
import heading.ai.ztra.agent.ToolDispatchResult
import heading.ai.ztra.automation.task.HeadingBackgroundTaskManager
import heading.ai.ztra.device.HardwareCapabilityRegistry
import heading.ai.ztra.offline.HeadingFileShareManager
import heading.ai.ztra.vision.VisualTaskOrchestrator
import org.json.JSONObject

/**
 * Structured Agent Tool contract inside HEADING's Agent Core.
 */
interface AgentTool {
    val toolId: String
    suspend fun execute(args: JSONObject, targetPackage: String?): ToolDispatchResult
}

/**
 * Direct non-sensitive text entry into an editable target field via AccessibilityCommandBridge.
 */
class TypeTextTool(
    private val orchestratorProvider: () -> VisualTaskOrchestrator = { VisualTaskOrchestrator.getInstance() }
) : AgentTool {
    override val toolId: String = "device_type_text"

    override suspend fun execute(args: JSONObject, targetPackage: String?): ToolDispatchResult {
        val text = args.optString("text", "")
        val targetInput = args.optString("target", "").ifBlank { args.optString("target_input_name", "") }.ifBlank { null }
        val submit = args.optBoolean("submit", false)
        val clearFirst = args.optBoolean("clear_first", false)
        val elId = if (args.has("element_id")) args.optInt("element_id") else null
        val x = if (args.has("x")) args.optDouble("x").toFloat() else null
        val y = if (args.has("y")) args.optDouble("y").toFloat() else null
        val xp = if (args.has("x_percent")) args.optDouble("x_percent").toFloat() else null
        val yp = if (args.has("y_percent")) args.optDouble("y_percent").toFloat() else null

        val res = orchestratorProvider().handleType(
            text = text,
            targetInputName = targetInput,
            submit = submit,
            elementId = elId,
            x = x,
            y = y,
            xPercent = xp,
            yPercent = yp,
            clearFirst = clearFirst
        )
        return ToolDispatchResult(
            success = res.success,
            verified = res.success,
            outputSummary = res.message,
            error = if (res.success) "" else res.message,
            evidence = res.currentStateSummary.take(400),
            targetPackage = targetPackage
        )
    }
}

/**
 * Structured tool for positioning the visual Automation Cursor overlay.
 */
class MoveCursorTool(
    private val orchestratorProvider: () -> VisualTaskOrchestrator = { VisualTaskOrchestrator.getInstance() }
) : AgentTool {
    override val toolId: String = "move_cursor"

    override suspend fun execute(args: JSONObject, targetPackage: String?): ToolDispatchResult {
        val targetName = args.optString("target", "").ifBlank { args.optString("target_name", "") }.ifBlank { null }
        val elId = if (args.has("element_id")) args.optInt("element_id") else null
        val x = if (args.has("x")) args.optDouble("x").toFloat() else null
        val y = if (args.has("y")) args.optDouble("y").toFloat() else null
        val xp = if (args.has("x_percent")) args.optDouble("x_percent").toFloat() else null
        val yp = if (args.has("y_percent")) args.optDouble("y_percent").toFloat() else null
        val res = orchestratorProvider().handleCursorControl(
            action = "move",
            x = x,
            y = y,
            xPercent = xp,
            yPercent = yp,
            targetName = targetName,
            elementId = elId
        )
        return ToolDispatchResult(
            success = res.success,
            verified = res.success,
            outputSummary = res.message,
            error = if (res.success) "" else res.message,
            evidence = res.currentStateSummary.take(400),
            targetPackage = targetPackage
        )
    }
}

/**
 * Structured tool for triggering a cursor click at the resolved target or active pointer coordinates.
 */
class ClickCursorTool(
    private val orchestratorProvider: () -> VisualTaskOrchestrator = { VisualTaskOrchestrator.getInstance() }
) : AgentTool {
    override val toolId: String = "click_cursor"

    override suspend fun execute(args: JSONObject, targetPackage: String?): ToolDispatchResult {
        val targetName = args.optString("target", "").ifBlank { args.optString("target_name", "") }.ifBlank { null }
        val elId = if (args.has("element_id")) args.optInt("element_id") else null
        val x = if (args.has("x")) args.optDouble("x").toFloat() else null
        val y = if (args.has("y")) args.optDouble("y").toFloat() else null
        val xp = if (args.has("x_percent")) args.optDouble("x_percent").toFloat() else null
        val yp = if (args.has("y_percent")) args.optDouble("y_percent").toFloat() else null
        val doubleTap = args.optBoolean("double_tap", false)
        val res = orchestratorProvider().handleCursorControl(
            action = if (doubleTap) "double_tap" else "tap",
            x = x,
            y = y,
            xPercent = xp,
            yPercent = yp,
            targetName = targetName,
            elementId = elId
        )
        return ToolDispatchResult(
            success = res.success,
            verified = res.success,
            outputSummary = res.message,
            error = if (res.success) "" else res.message,
            evidence = res.currentStateSummary.take(400),
            targetPackage = targetPackage
        )
    }
}

/**
 * Scoped FileProvider + Android Sharesheet tool supporting single/multiple files and generated exports.
 */
class ShareFileTool(
    private val fileShareManager: HeadingFileShareManager
) : AgentTool {
    override val toolId: String = "share_file"

    override suspend fun execute(args: JSONObject, targetPackage: String?): ToolDispatchResult {
        val uris = buildList {
            args.optJSONArray("uris")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
            val single = args.optString("uri", "").trim()
            if (single.isNotEmpty()) add(single)
        }
        val localFiles = buildList {
            args.optJSONArray("fileNames")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
            val single = args.optString("fileName", "").ifBlank { args.optString("file_name", "") }.trim()
            if (single.isNotEmpty()) add(single)
        }
        val generatedName = args.optString("generatedFileName", "")
            .ifBlank { args.optString("generated_file_name", "") }.ifBlank { null }
        val generatedContent = if (args.has("generatedContent")) {
            args.optString("generatedContent")
        } else if (args.has("generated_content")) {
            args.optString("generated_content")
        } else null
        val subject = args.optString("subject", "").ifBlank { null }
        val textNote = args.optString("text", "").ifBlank { null }
        val launchChooser = args.optBoolean("launchChooser", true)

        val outcome = fileShareManager.launchShareSheet(
            uriStrings = uris,
            localFileNames = localFiles,
            generatedFileName = generatedName,
            generatedContent = generatedContent,
            subject = subject,
            textNote = textNote,
            launchChooser = launchChooser
        )
        return ToolDispatchResult(
            success = outcome.success,
            verified = outcome.success,
            outputSummary = outcome.message,
            error = if (outcome.success) "" else outcome.message,
            evidence = "MIME=${outcome.mimeType}, files=${outcome.sharedCount}, targets=${outcome.resolverCount}",
            targetPackage = targetPackage
        )
    }
}

/**
 * Durable background scheduling tool backed by WorkManager and AlarmManager.
 */
class StartBackgroundTaskTool(
    private val taskManager: HeadingBackgroundTaskManager
) : AgentTool {
    override val toolId: String = "start_background_task"

    override suspend fun execute(args: JSONObject, targetPackage: String?): ToolDispatchResult {
        val title = args.optString("title", "HEADING Background Task")
        val taskType = args.optString("taskType", "")
            .ifBlank { args.optString("task_type", "health_snapshot") }
        val payloadJson = args.optString("payload", "{}")
        val delaySeconds = args.optLong("delaySeconds", args.optLong("delay_seconds", 0L))
        val useAlarm = args.optBoolean("useAlarm", args.optBoolean("use_alarm", false))

        val item = if (useAlarm && delaySeconds > 0L) {
            taskManager.scheduleTimedTask(
                title = title,
                taskType = taskType,
                payloadJson = payloadJson,
                triggerDelayMs = delaySeconds * 1000L
            )
        } else {
            taskManager.enqueueWorkManagerTask(
                title = title,
                taskType = taskType,
                payloadJson = payloadJson,
                delaySeconds = delaySeconds
            )
        }
        val ok = item.status != heading.ai.ztra.automation.task.BackgroundTaskStatus.FAILED
        return ToolDispatchResult(
            success = ok,
            verified = ok,
            outputSummary = "${item.title} [${item.taskId}]: ${item.status.label} via ${item.scheduler} — ${item.summary}",
            error = if (ok) "" else item.summary,
            evidence = "taskId=${item.taskId}, scheduler=${item.scheduler}, type=${item.taskType}",
            targetPackage = targetPackage
        )
    }
}

/**
 * Structured device hardware, sensor, camera2, audio, WRITE_SETTINGS, and Keystore audit tool.
 */
class HardwareCapabilityTool(
    private val registry: HardwareCapabilityRegistry
) : AgentTool {
    override val toolId: String = "hardware_capabilities"

    override suspend fun execute(args: JSONObject, targetPackage: String?): ToolDispatchResult {
        val category = args.optString("category", "all").ifBlank { "all" }
        val summary = registry.toSummaryString(category)
        val json = registry.toJson(category)
        return ToolDispatchResult(
            success = true,
            verified = true,
            outputSummary = summary,
            evidence = json.toString().take(900),
            targetPackage = targetPackage
        )
    }
}

/**
 * Triggers HEADING's FileProvider-backed camera capture flow (if CAMERA permission is granted)
 * or falls back to Android's system still-image camera intent cleanly without silent capture.
 */
class CaptureCameraPhotoTool(
    private val context: Context
) : AgentTool {
    override val toolId: String = "capture_camera_photo"

    override suspend fun execute(args: JSONObject, targetPackage: String?): ToolDispatchResult {
        val promptHint = args.optString("prompt", "").trim()
        if (!heading.ai.ztra.util.PermissionHelper.hasCameraPermission(context)) {
            val msg = "Camera permission is required before capturing a photo. Tap the Camera button in Chat or grant CAMERA permission in Permissions."
            return ToolDispatchResult(
                success = false,
                verified = false,
                outputSummary = msg,
                error = msg,
                targetPackage = targetPackage
            )
        }
        val dispatchedInApp = heading.ai.ztra.util.CameraCaptureBus.requestCapture(promptHint)
        if (dispatchedInApp) {
            return ToolDispatchResult(
                success = true,
                verified = true,
                outputSummary = "Camera capture requested in HEADING Chat." +
                    if (promptHint.isNotBlank()) " Prompt hint: $promptHint" else "",
                evidence = "CameraCaptureBus emitted FileProvider capture request",
                targetPackage = targetPackage
            )
        }
        val cameraIntent = android.content.Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = heading.ai.ztra.util.ActivityLauncherHelper.startActivitySafely(context, cameraIntent)
        return ToolDispatchResult(
            success = launched,
            verified = launched,
            outputSummary = if (launched) {
                "Opened device camera app so you can capture a photo."
            } else {
                "No camera app available to handle still image capture."
            },
            error = if (launched) "" else "Camera activity unavailable",
            evidence = if (launched) "MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA launched" else "",
            targetPackage = targetPackage
        )
    }
}
