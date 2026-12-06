package heading.ai.ztra.agent

import android.content.Context
import heading.ai.ztra.agent.tools.CaptureCameraPhotoTool
import heading.ai.ztra.agent.tools.ClickCursorTool
import heading.ai.ztra.agent.tools.HardwareCapabilityTool
import heading.ai.ztra.agent.tools.MoveCursorTool
import heading.ai.ztra.agent.tools.ShareFileTool
import heading.ai.ztra.agent.tools.StartBackgroundTaskTool
import heading.ai.ztra.agent.tools.TypeTextTool
import heading.ai.ztra.automation.accessibility.HeadingAccessibilityService
import heading.ai.ztra.automation.browser.HeadingBrowserController
import heading.ai.ztra.automation.media.MediaSessionController
import heading.ai.ztra.automation.safety.PiiRedactor
import heading.ai.ztra.automation.safety.RiskTier
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.automation.task.HeadingBackgroundTaskManager
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.data.memory.MemoryManager
import heading.ai.ztra.data.memory.ToolExecutionLogDao
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.device.DeviceTelemetryManager
import heading.ai.ztra.device.HardwareCapabilityRegistry
import heading.ai.ztra.ai.offline.DeviceCapabilityManager
import heading.ai.ztra.mcp.TermuxAllowedCommand
import heading.ai.ztra.mcp.TermuxBridgeManager
import heading.ai.ztra.network.image.CloudflareImageClient
import heading.ai.ztra.network.provider.LiteRtLmProvider
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.offline.HeadingFileShareManager
import heading.ai.ztra.offline.SafWorkspaceManager
import heading.ai.ztra.security.DiagnosticRedactor
import heading.ai.ztra.util.AppLauncher
import heading.ai.ztra.vision.ScreenCaptureManager
import heading.ai.ztra.vision.ScreenIntelligenceCoordinator
import heading.ai.ztra.vision.UiGroundingEngine
import heading.ai.ztra.vision.VisualTaskOrchestrator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

/**
 * Single uniform tool dispatch gateway enforcing SafetyPolicyEngine (T0-T3),
 * PiiRedactor / OtpTracker / UPI URI guards, NetworkMode constraints, schema validation,
 * UserConfirmationManager gating, and execution audit logging via HeadingToolRegistry.
 */
class ToolExecutor(
    private val context: Context,
    private val confirmationManager: UserConfirmationManager = UserConfirmationManager(),
    private val telemetryManager: DeviceTelemetryManager = DeviceTelemetryManager(context),
    private val mediaController: MediaSessionController = MediaSessionController(context),
    private val memoryManager: MemoryManager? = null,
    private val safWorkspaceManager: SafWorkspaceManager? = null,
    private val browserController: HeadingBrowserController? = null,
    private val toolLogDao: ToolExecutionLogDao? = null,
    private val fileShareManager: HeadingFileShareManager? = null,
    private val backgroundTaskManager: HeadingBackgroundTaskManager? = null,
    private val hardwareCapabilityRegistry: HardwareCapabilityRegistry? = null,
    private val cloudflareImageClient: CloudflareImageClient? = null,
    private val termuxBridgeManager: TermuxBridgeManager? = null
) {
    private val resolvedPrefs by lazy { AppPreferences(context) }
    private val resolvedFileShareManager by lazy { fileShareManager ?: HeadingFileShareManager(context, resolvedPrefs) }
    private val resolvedBackgroundTaskManager by lazy { backgroundTaskManager ?: HeadingBackgroundTaskManager(context) }
    private val resolvedHardwareRegistry by lazy { hardwareCapabilityRegistry ?: HardwareCapabilityRegistry(context, resolvedPrefs.secretStorage) }
    private val resolvedCloudflareImageClient by lazy { cloudflareImageClient ?: CloudflareImageClient(context, resolvedPrefs.secretStorage) }
    private val resolvedTermuxBridgeManager by lazy { termuxBridgeManager ?: TermuxBridgeManager(context, resolvedPrefs) }

    private val typeTextTool by lazy { TypeTextTool() }
    private val moveCursorTool by lazy { MoveCursorTool() }
    private val clickCursorTool by lazy { ClickCursorTool() }
    private val shareFileTool by lazy { ShareFileTool(resolvedFileShareManager) }
    private val startBackgroundTaskTool by lazy { StartBackgroundTaskTool(resolvedBackgroundTaskManager) }
    private val hardwareCapabilityTool by lazy { HardwareCapabilityTool(resolvedHardwareRegistry) }
    private val captureCameraPhotoTool by lazy { CaptureCameraPhotoTool(context) }
    suspend fun executeAction(
        toolId: String,
        args: JSONObject = JSONObject(),
        taskId: String = "direct",
        allowInteractiveConfirmation: Boolean = true,
        isRemoteInvocation: Boolean = false
    ): ActionExecutionResult =
        execute(toolId, args, taskId, allowInteractiveConfirmation, isRemoteInvocation).toActionExecutionResult()

    suspend fun execute(
        toolId: String,
        args: JSONObject = JSONObject(),
        taskId: String = "direct",
        allowInteractiveConfirmation: Boolean = true,
        isRemoteInvocation: Boolean = false
    ): ToolDispatchResult = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val normalizedId = normalizeToolId(toolId)
        val targetPackage = args.optString("packageName", "")
            .ifBlank { args.optString("targetPackage", "") }
            .ifBlank { HeadingAccessibilityService.instance?.currentForegroundPackage().orEmpty() }
            .ifBlank { null }
        val payloadText = args.optString("text", "")
            .ifBlank { args.optString("fact", "") }
            .ifBlank { args.optString("command", "") }
            .ifBlank { args.optString("url", "") }
            .ifBlank { args.optString("uri", "") }
            .ifBlank { null }

        // 1. Validate schema, PII, OTPs, UPI/payment URIs & safety policy
        val safety = SafetyPolicyEngine.evaluateAction(
            toolId = normalizedId,
            targetPackage = targetPackage,
            payloadText = payloadText
        )
        if (!safety.allowed) {
            return@withContext recordAndReturn(
                toolId = normalizedId,
                durationMs = System.currentTimeMillis() - startedAt,
                result = ToolDispatchResult(
                    success = false,
                    outputSummary = safety.reason,
                    error = safety.reason,
                    targetPackage = targetPackage
                )
            )
        }

        val (argsOk, argMsg) = SafetyPolicyEngine.validateToolArguments(normalizedId, args)
        if (!argsOk) {
            return@withContext recordAndReturn(
                toolId = normalizedId,
                durationMs = System.currentTimeMillis() - startedAt,
                result = ToolDispatchResult(
                    success = false,
                    outputSummary = argMsg,
                    error = argMsg,
                    targetPackage = targetPackage
                )
            )
        }

        // 2. Network mode check for public-web tools
        val networkMode = ProviderRouter.instance.networkMode.value
        val toolDef = HeadingToolRegistry.registeredTools.firstOrNull { it.toolId == toolId || it.toolId == normalizedId }
        if (toolDef != null && !toolDef.supportsOffline && (networkMode == NetworkMode.OFFLINE_ONLY || networkMode == NetworkMode.LAN_ONLY)) {
            val msg = "Blocked by ${networkMode.label}: tool '$normalizedId' requires public network access."
            return@withContext recordAndReturn(
                toolId = normalizedId,
                durationMs = System.currentTimeMillis() - startedAt,
                result = ToolDispatchResult(false, false, msg, msg, targetPackage = targetPackage)
            )
        }

        // 3. Explicit confirmation gate for T2/T3 actions (respects shareRequireConfirmation toggle for share_file)
        val confirmationRequired = if (normalizedId == "share_file") {
            safety.requiresConfirmation && resolvedPrefs.shareRequireConfirmation
        } else {
            safety.requiresConfirmation
        }
        if (confirmationRequired || safety.riskTier == RiskTier.T3_HIGH_RISK_OR_PROHIBITED) {
            if (isRemoteInvocation) {
                val remoteBlock = "Explicit user confirmation required on device for ${safety.riskTier.code} tool '$normalizedId'."
                return@withContext recordAndReturn(
                    toolId = normalizedId,
                    durationMs = System.currentTimeMillis() - startedAt,
                    result = ToolDispatchResult(false, false, remoteBlock, remoteBlock, requiresConfirmation = true, targetPackage = targetPackage)
                )
            }
            if (!allowInteractiveConfirmation) {
                return@withContext recordAndReturn(
                    toolId = normalizedId,
                    durationMs = System.currentTimeMillis() - startedAt,
                    result = ToolDispatchResult(
                        success = false,
                        outputSummary = safety.reason,
                        error = safety.reason,
                        requiresConfirmation = true,
                        targetPackage = targetPackage
                    )
                )
            }
            val approved = confirmationManager.requestConfirmation(
                PendingConfirmationRequest(
                    requestId = "conf-${UUID.randomUUID().toString().take(8)}",
                    taskId = taskId,
                    toolId = normalizedId,
                    riskTier = safety.riskTier,
                    targetPackage = targetPackage,
                    reason = safety.reason,
                    argsSummary = PiiRedactor.redact(DiagnosticRedactor.redact(args.toString())).take(240)
                )
            )
            if (!approved) {
                val deniedMsg = "Action '$normalizedId' was cancelled because user confirmation was not granted."
                return@withContext recordAndReturn(
                    toolId = normalizedId,
                    durationMs = System.currentTimeMillis() - startedAt,
                    result = ToolDispatchResult(false, false, deniedMsg, deniedMsg, requiresConfirmation = true, targetPackage = targetPackage)
                )
            }
        }

        // 4. Execute underlying Android/device/memory/browser implementation
        val rawResult = dispatchConcreteTool(normalizedId, args, targetPackage)
        return@withContext recordAndReturn(
            toolId = normalizedId,
            durationMs = System.currentTimeMillis() - startedAt,
            result = rawResult.copy(durationMs = System.currentTimeMillis() - startedAt)
        )
    }

    private suspend fun dispatchConcreteTool(
        toolId: String,
        args: JSONObject,
        targetPackage: String?
    ): ToolDispatchResult {
        return when (toolId) {
            "device_status" -> {
                val batt = telemetryManager.getBatteryMetrics()
                val hw = telemetryManager.getHardwareMetrics()
                val summary = "Battery ${batt.levelPercent}% (${batt.powerSource}, ${batt.temperatureCelsius}C), " +
                    "RAM ${hw.availableRamMb}/${hw.totalRamMb} MB free, Storage ${String.format("%.1f", hw.freeStorageGb)} GB free, Thermal ${hw.thermalStatus}"
                ToolDispatchResult(
                    success = true,
                    verified = true,
                    outputSummary = summary,
                    evidence = "Measured OS telemetry at ${System.currentTimeMillis()}",
                    targetPackage = targetPackage
                )
            }

            "perceive_screen" -> {
                val snap = ScreenIntelligenceCoordinator.getInstance().inspectCurrentContext(runOcrIfSharing = true)
                val ok = snap.accessibilityActive || snap.mediaProjectionActive
                ToolDispatchResult(
                    success = ok,
                    verified = ok,
                    outputSummary = snap.summaryText,
                    error = if (ok) "" else "Enable Accessibility Service or start Screen Sharing first.",
                    evidence = "Tier=${snap.tierUsed.label}, a11y=${snap.accessibleElementCount}, ocr=${snap.ocrBlockCount}",
                    targetPackage = snap.foregroundPackage.ifBlank { targetPackage }
                )
            }

            "screen_ocr_inspect" -> {
                if (!ScreenCaptureManager.getInstance().isScreenShareActive()) {
                    return ToolDispatchResult(
                        success = false,
                        outputSummary = "Screen Sharing is not active. Start a consented MediaProjection session first.",
                        error = "MediaProjection inactive"
                    )
                }
                val snap = ScreenIntelligenceCoordinator.getInstance().inspectCurrentContext(runOcrIfSharing = true)
                ToolDispatchResult(
                    success = true,
                    verified = true,
                    outputSummary = snap.ocrTextPreview.ifBlank { "No OCR text detected on current frame." },
                    evidence = "ML Kit OCR scanned ${snap.ocrBlockCount} line blocks",
                    targetPackage = snap.foregroundPackage.ifBlank { targetPackage }
                )
            }

            "media_control" -> {
                val cmdRaw = args.optString("command", "play_pause").trim().lowercase()
                val command = when (cmdRaw) {
                    "play" -> MediaSessionController.MediaCommand.PLAY
                    "pause" -> MediaSessionController.MediaCommand.PAUSE
                    "next", "skip" -> MediaSessionController.MediaCommand.NEXT
                    "previous", "prev", "back" -> MediaSessionController.MediaCommand.PREVIOUS
                    "stop" -> MediaSessionController.MediaCommand.STOP
                    else -> MediaSessionController.MediaCommand.PLAY_PAUSE
                }
                val (ok, msg) = mediaController.dispatchCommand(command)
                ToolDispatchResult(
                    success = ok,
                    verified = ok,
                    outputSummary = msg,
                    error = if (ok) "" else msg,
                    evidence = if (ok) "AudioManager media key ${command.name} dispatched (musicActive=${mediaController.isMusicActive()})" else ""
                )
            }

            "tap", "device_tap" -> {
                val targetName = args.optString("target", "").ifBlank { args.optString("label", "") }
                val elId = if (args.has("element_id")) args.optInt("element_id") else null
                val x = if (args.has("x")) args.optDouble("x").toFloat() else null
                val y = if (args.has("y")) args.optDouble("y").toFloat() else null
                val xp = if (args.has("x_percent")) args.optDouble("x_percent").toFloat() else null
                val yp = if (args.has("y_percent")) args.optDouble("y_percent").toFloat() else null
                if (targetName.isNotBlank() || elId != null || xp != null || yp != null) {
                    val res = VisualTaskOrchestrator.getInstance().handleClick(
                        targetName = targetName,
                        elementId = elId,
                        x = x,
                        y = y,
                        xPercent = xp,
                        yPercent = yp
                    )
                    ToolDispatchResult(
                        success = res.success,
                        verified = res.success,
                        outputSummary = res.message,
                        error = if (res.success) "" else res.message,
                        requiresConfirmation = res.requiresUserConfirmation,
                        evidence = res.currentStateSummary.take(400),
                        targetPackage = targetPackage
                    )
                } else {
                    val service = HeadingAccessibilityService.instance
                    if (service == null || x == null || y == null || x < 0f || y < 0f) {
                        ToolDispatchResult(false, false, "Accessibility service unavailable or invalid coordinates ($x, $y).", "Invalid tap state")
                    } else {
                        val ok = service.dispatchTapSuspended(x, y)
                        ToolDispatchResult(ok, ok, if (ok) "Tapped ($x, $y)" else "Tap dispatch failed", evidence = if (ok) "Accessibility gesture at ($x,$y)" else "")
                    }
                }
            }

            "long_press", "device_long_press" -> {
                val service = HeadingAccessibilityService.instance
                    ?: return ToolDispatchResult(false, false, "Accessibility service unavailable for long press.", "Accessibility inactive")
                val durationMs = args.optLong("durationMs", 700L).coerceIn(450L, 2500L)
                val targetName = args.optString("target", "").ifBlank { args.optString("label", "") }
                var x = args.optDouble("x", -1.0).toFloat()
                var y = args.optDouble("y", -1.0).toFloat()
                if ((x < 0f || y < 0f) && targetName.isNotBlank()) {
                    val root = service.getActiveRootNode()
                    val grounding = UiGroundingEngine()
                    val el = grounding.findTargetElement(grounding.scanScreen(root), targetName)
                    if (el != null) {
                        x = el.bounds.exactCenterX()
                        y = el.bounds.exactCenterY()
                    }
                }
                if (x < 0f || y < 0f) {
                    ToolDispatchResult(false, false, "No valid target or coordinates for long press.", "Missing target")
                } else {
                    val ok = service.dispatchLongPressSuspended(x, y, durationMs)
                    ToolDispatchResult(ok, ok, if (ok) "Long-pressed ($x, $y) for ${durationMs}ms" else "Long-press dispatch failed", evidence = if (ok) "Long press gesture at ($x,$y)" else "")
                }
            }

            "scroll", "swipe_scroll", "device_swipe_scroll" -> {
                val dir = args.optString("direction", "down")
                val dist = args.optString("distance", "small")
                val res = VisualTaskOrchestrator.getInstance().handleScroll(dir, dist)
                ToolDispatchResult(
                    success = res.success,
                    verified = res.success,
                    outputSummary = res.message,
                    error = if (res.success) "" else res.message,
                    evidence = res.currentStateSummary.take(400)
                )
            }

            "text_input", "type_text", "device_type_text" -> {
                typeTextTool.execute(args, targetPackage)
            }

            "move_cursor" -> {
                if (!resolvedPrefs.automationCursorEnabled) {
                    val msg = "Virtual cursor overlay is disabled in HEADING's Cursor Control Panel. Enable Virtual Cursor first."
                    ToolDispatchResult(false, false, msg, msg, targetPackage = targetPackage)
                } else {
                    moveCursorTool.execute(args, targetPackage)
                }
            }

            "click_cursor" -> {
                if (!resolvedPrefs.automationCursorEnabled) {
                    val msg = "Virtual cursor overlay is disabled in HEADING's Cursor Control Panel. Enable Virtual Cursor first."
                    ToolDispatchResult(false, false, msg, msg, targetPackage = targetPackage)
                } else {
                    clickCursorTool.execute(args, targetPackage)
                }
            }

            "share_file" -> {
                shareFileTool.execute(args, targetPackage)
            }

            "start_background_task" -> {
                startBackgroundTaskTool.execute(args, targetPackage)
            }

            "hardware_capabilities" -> {
                hardwareCapabilityTool.execute(args, targetPackage)
            }

            "capture_camera_photo", "take_photo", "camera_capture" -> {
                captureCameraPhotoTool.execute(args, targetPackage)
            }

            "pointer_control", "cursor_control" -> {
                val action = args.optString("action", "status").ifBlank { "status" }
                val targetName = args.optString("target", "").ifBlank { args.optString("target_name", "") }.ifBlank { null }
                val elId = if (args.has("element_id")) args.optInt("element_id") else null
                val x = if (args.has("x")) args.optDouble("x").toFloat() else null
                val y = if (args.has("y")) args.optDouble("y").toFloat() else null
                val xp = if (args.has("x_percent")) args.optDouble("x_percent").toFloat() else null
                val yp = if (args.has("y_percent")) args.optDouble("y_percent").toFloat() else null
                val ex = if (args.has("end_x")) args.optDouble("end_x").toFloat() else null
                val ey = if (args.has("end_y")) args.optDouble("end_y").toFloat() else null
                val exp = if (args.has("end_x_percent")) args.optDouble("end_x_percent").toFloat() else null
                val eyp = if (args.has("end_y_percent")) args.optDouble("end_y_percent").toFloat() else null
                val text = args.optString("text", "").ifBlank { null }
                val submit = args.optBoolean("submit", false)
                val durationMs = args.optLong("durationMs", 600L)
                val res = VisualTaskOrchestrator.getInstance().handleCursorControl(
                    action = action,
                    x = x,
                    y = y,
                    xPercent = xp,
                    yPercent = yp,
                    endX = ex,
                    endY = ey,
                    endXPercent = exp,
                    endYPercent = eyp,
                    targetName = targetName,
                    elementId = elId,
                    text = text,
                    submit = submit,
                    durationMs = durationMs
                )
                ToolDispatchResult(
                    success = res.success,
                    verified = res.success,
                    outputSummary = res.message,
                    error = if (res.success) "" else res.message,
                    evidence = res.currentStateSummary.take(400),
                    targetPackage = targetPackage
                )
            }

            "back", "device_navigation" -> {
                val nav = args.optString("action", if (toolId == "back") "back" else "back")
                val res = VisualTaskOrchestrator.getInstance().handleKey(nav)
                ToolDispatchResult(
                    success = res.success,
                    verified = res.success,
                    outputSummary = res.message,
                    error = if (res.success) "" else res.message,
                    evidence = res.currentStateSummary.take(400)
                )
            }

            "launch_app" -> {
                val pkgOrName = args.optString("packageName", "").ifBlank { args.optString("appName", "") }
                val ok = AppLauncher.launchApp(context, pkgOrName, null)
                ToolDispatchResult(
                    success = ok,
                    verified = false,
                    outputSummary = if (ok) "Launch intent dispatched for '$pkgOrName'" else "Could not find installed app '$pkgOrName'",
                    error = if (ok) "" else "App launch failed",
                    evidence = if (ok) "Launch intent sent for $pkgOrName" else "",
                    targetPackage = pkgOrName
                )
            }

            "memory_query" -> {
                val mgr = memoryManager ?: return ToolDispatchResult(false, false, "MemoryManager not wired", "Unavailable")
                val q = args.optString("query", "")
                val items = mgr.searchMemories(q)
                val summary = if (items.isEmpty()) "No matching memories found." else {
                    items.take(8).joinToString("\n") { "- [${it.category}] ${PiiRedactor.redact(it.value)}" }
                }
                ToolDispatchResult(true, true, summary, evidence = "Returned ${items.size} Room rows")
            }

            "memory_write" -> {
                val mgr = memoryManager ?: return ToolDispatchResult(false, false, "MemoryManager not wired", "Unavailable")
                val fact = args.optString("fact", "").ifBlank { args.optString("value", "") }
                val response = mgr.rememberFact(fact)
                val blocked = response.startsWith("Blocked", ignoreCase = true)
                ToolDispatchResult(
                    success = !blocked,
                    verified = !blocked,
                    outputSummary = response,
                    error = if (blocked) response else "",
                    evidence = if (!blocked) "Persisted memory fact into Room DB" else ""
                )
            }

            "saf_list_files", "file_list" -> {
                val saf = safWorkspaceManager ?: return ToolDispatchResult(false, false, "SAF manager unavailable", "Unavailable")
                val wsId = args.optString("workspaceId", "").ifBlank { saf.listWorkspaces().firstOrNull()?.id.orEmpty() }
                if (wsId.isBlank()) {
                    return ToolDispatchResult(false, false, "No SAF workspace authorized yet.", "Missing SAF workspace")
                }
                val res = saf.listFiles(wsId)
                res.fold(
                    onSuccess = { list ->
                        ToolDispatchResult(
                            success = true,
                            verified = true,
                            outputSummary = "Found ${list.size} items in SAF workspace $wsId",
                            evidence = list.take(8).joinToString(", ") { it.name }
                        )
                    },
                    onFailure = { e ->
                        ToolDispatchResult(false, false, e.message ?: "SAF list failed", e.message ?: "SAF error")
                    }
                )
            }

            "browser_open" -> {
                val bc = browserController ?: return ToolDispatchResult(false, false, "Browser controller unavailable", "Unavailable")
                val url = args.optString("url", "")
                val (uriOk, uriReason) = SafetyPolicyEngine.validateNavigationUri(url)
                if (!uriOk) {
                    return ToolDispatchResult(false, false, uriReason, uriReason)
                }
                val res = bc.openTab(url)
                res.fold(
                    onSuccess = { tab ->
                        ToolDispatchResult(true, true, "Opened tab ${tab.tabId} -> ${tab.url}", evidence = "Verified HTTP/HTTPS URL ${tab.url}")
                    },
                    onFailure = { e ->
                        ToolDispatchResult(false, false, e.message ?: "Browser open blocked", e.message ?: "Error")
                    }
                )
            }

            "generate_image" -> {
                val prompt = args.optString("prompt", "").trim()
                val modelId = args.optString("modelId", CloudflareImageClient.DEFAULT_MODEL_ID)
                val res = resolvedCloudflareImageClient.generateImage(prompt = prompt, modelId = modelId)
                res.fold(
                    onSuccess = { generated ->
                        ToolDispatchResult(
                            success = true,
                            verified = true,
                            outputSummary = "Generated ${generated.width}x${generated.height} PNG at ${generated.filePath} (~${generated.estimatedNeurons} Neurons)",
                            evidence = "Model=${generated.modelId}, latency=${generated.latencyMs}ms"
                        )
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "Image generation failed"
                        ToolDispatchResult(false, false, msg, msg)
                    }
                )
            }

            "offline_model_status" -> {
                val cap = DeviceCapabilityManager(context).inspect()
                val localProvider = ProviderRouter.instance.getProvider(LiteRtLmProvider.PROVIDER_ID) as? LiteRtLmProvider
                val loaded = localProvider?.loadedState?.value
                val summary = "Tier=${cap.recommendedTier.name}, FreeRAM=${cap.availableRamMb}/${cap.totalRamMb}MB, " +
                    "FreeDisk=${String.format(java.util.Locale.US, "%.1f", cap.freeStorageGb)}GB, Thermal=${cap.thermalStatusLabel}, " +
                    "Runtime=${loaded?.phase?.label ?: "Not Loaded"} (${loaded?.displayName ?: "none"})"
                ToolDispatchResult(
                    success = true,
                    verified = true,
                    outputSummary = summary,
                    evidence = cap.gpuBackendNote
                )
            }

            "termux_bridge_exec" -> {
                val cmdId = args.optString("command", "").trim().lowercase()
                val cmd = TermuxAllowedCommand.entries.firstOrNull { it.commandId == cmdId }
                    ?: return ToolDispatchResult(
                        success = false,
                        verified = false,
                        outputSummary = "Command '$cmdId' is not in the strict Termux allowlist.",
                        error = "Non-allowlisted Termux command"
                    )
                val arg = args.optString("arg", "")
                val res = resolvedTermuxBridgeManager.executeAllowlisted(cmd, arg, userConfirmed = true)
                res.fold(
                    onSuccess = { out ->
                        ToolDispatchResult(true, true, out.take(600), evidence = "Loopback Termux bridge executed ${cmd.commandId}")
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "Termux bridge command failed"
                        ToolDispatchResult(false, false, msg, msg)
                    }
                )
            }

            else -> {
                ToolDispatchResult(
                    success = false,
                    verified = false,
                    outputSummary = "Tool '$toolId' requires dedicated subsystem flow or is not wired for direct dispatch.",
                    error = "Unsupported direct tool '$toolId'"
                )
            }
        }
    }

    private suspend fun recordAndReturn(
        toolId: String,
        durationMs: Long,
        result: ToolDispatchResult
    ): ToolDispatchResult {
        HeadingToolRegistry.recordExecution(
            dao = toolLogDao,
            toolId = toolId,
            success = result.success,
            summary = PiiRedactor.redact(DiagnosticRedactor.redact(result.outputSummary)).take(260),
            errorMessage = PiiRedactor.redact(DiagnosticRedactor.redact(result.error)).take(260),
            durationMs = durationMs
        )
        return result
    }

    private fun normalizeToolId(raw: String): String {
        return when (raw.trim().lowercase()) {
            "inspect_screen" -> "perceive_screen"
            "tap", "click_ui_element" -> "device_tap"
            "long_press" -> "device_long_press"
            "scroll", "scroll_screen", "swipe" -> "device_swipe_scroll"
            "back", "press_key" -> "device_navigation"
            "text_input", "type_text" -> "device_type_text"
            "open_app" -> "launch_app"
            "share_files" -> "share_file"
            "background_task", "schedule_task" -> "start_background_task"
            "device_hardware", "hardware_audit" -> "hardware_capabilities"
            else -> raw.trim().lowercase()
        }
    }
}
