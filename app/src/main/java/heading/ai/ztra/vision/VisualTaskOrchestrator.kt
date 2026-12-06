package heading.ai.ztra.vision

import android.graphics.Rect
import android.util.Log
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.automation.accessibility.AccessibilityCommandBridge
import heading.ai.ztra.automation.accessibility.HeadingAccessibilityService
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.background.HeadingConversationService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

data class TaskActionResult(
    val success: Boolean,
    val message: String,
    val currentStateSummary: String = "",
    val requiresUserConfirmation: Boolean = false
) {
    fun toJsonObject(): JSONObject {
        return JSONObject().apply {
            put("success", success)
            put("message", message)
            if (currentStateSummary.isNotBlank()) {
                put("current_state", currentStateSummary)
            }
            if (requiresUserConfirmation) {
                put("requires_confirmation", true)
            }
        }
    }
}

/**
 * Visual Task Orchestrator.
 * Connects Gemini Live's visual tool calls to the Dual-Anchor Grounding Engine
 * and executes precise, closed-loop verified actions on the Android OS.
 */
class VisualTaskOrchestrator(
    private val groundingEngine: UiGroundingEngine = UiGroundingEngine()
) {
    companion object {
        private const val TAG = "VisualTaskOrchestrator"

        @Volatile
        private var instance: VisualTaskOrchestrator? = null

        fun getInstance(): VisualTaskOrchestrator {
            return instance ?: synchronized(this) {
                instance ?: VisualTaskOrchestrator().also { instance = it }
            }
        }
    }

    private val screenCaptureManager = ScreenCaptureManager.getInstance()
    private var consecutiveScrollCount = 0
    private var lastScreenSignature = ""
    private var duplicateSignatureCount = 0

    private fun resetScrollCount() {
        consecutiveScrollCount = 0
        lastScreenSignature = ""
        duplicateSignatureCount = 0
    }

    private fun dispatchImmediateScreenFrame() {
        if (!screenCaptureManager.isScreenShareActive()) return
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val snapshot = screenCaptureManager.captureSnapshotJpeg(70)
                if (snapshot != null) {
                    HeadingConversationService.sendImmediateVideoFrame(snapshot)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed dispatching immediate frame: ${e.message}")
            }
        }
    }

    private fun pointerControllerOrNull() = runCatching { HeadingApp.instance.pointerOverlayController }.getOrNull()

    private fun resolveScreenPoint(
        service: HeadingAccessibilityService,
        x: Float?,
        y: Float?,
        xPercent: Float?,
        yPercent: Float?
    ): Pair<Float, Float>? {
        val dm = service.resources.displayMetrics
        val w = dm.widthPixels.coerceAtLeast(1080).toFloat()
        val h = dm.heightPixels.coerceAtLeast(2400).toFloat()
        val px = when {
            x != null && x >= 0f -> x.coerceIn(0f, w)
            xPercent != null && xPercent >= 0f -> ((xPercent.coerceIn(0f, 100f) / 100f) * w)
            else -> null
        }
        val py = when {
            y != null && y >= 0f -> y.coerceIn(0f, h)
            yPercent != null && yPercent >= 0f -> ((yPercent.coerceIn(0f, 100f) / 100f) * h)
            else -> null
        }
        return if (px != null && py != null) px to py else null
    }

    /**
     * Executes a precise visual click on the requested UI element or coordinates.
     * Moves the visual automation cursor and snaps to the exact hardware bounding box Rect.
     */
    suspend fun handleClick(
        targetName: String,
        elementId: Int? = null,
        description: String? = null,
        isToggle: Boolean = false,
        x: Float? = null,
        y: Float? = null,
        xPercent: Float? = null,
        yPercent: Float? = null
    ): TaskActionResult = withContext(Dispatchers.IO) {
        resetScrollCount()
        val service = HeadingAccessibilityService.instance
        if (service == null) {
            return@withContext TaskActionResult(
                success = false,
                message = "Accessibility Service is not enabled. Please enable it in Settings."
            )
        }

        val foregroundPkg = service.currentForegroundPackage()
        val pkgGuard = SafetyPolicyEngine.evaluateAction("device_tap", targetPackage = foregroundPkg)
        if (!pkgGuard.allowed) {
            return@withContext TaskActionResult(false, pkgGuard.reason)
        }

        // Direct coordinate click when caller specifies coordinates with empty/coordinate label
        val directCoords = resolveScreenPoint(service, x, y, xPercent, yPercent)
        if (targetName.isBlank() && elementId == null && directCoords != null) {
            val (px, py) = directCoords
            val beforeEvent = service.lastUiEventTimestampMs
            pointerControllerOrNull()?.showTapAt(px, py, "TAP")
            val ok = service.dispatchTapSuspended(px, py)
            service.awaitUiTransition(beforeEvent, minDelayMs = 55L, maxWaitMs = 200L)
            dispatchImmediateScreenFrame()
            return@withContext TaskActionResult(
                success = ok,
                message = if (ok) "Cursor tapped (${px.roundToInt()}, ${py.roundToInt()})." else "Tap failed at (${px.roundToInt()}, ${py.roundToInt()}).",
                currentStateSummary = captureCurrentStateSummary(service)
            )
        }

        // Safety gate check
        if (isSensitiveTarget(targetName, description)) {
            return@withContext TaskActionResult(
                success = false,
                message = "Sensitive action detected ('$targetName'). Please ask the user for explicit confirmation before proceeding.",
                requiresUserConfirmation = true
            )
        }
        // Anti-Clear-Search Guard: prevent AI from reflexively clicking "Clear search" in the middle of a search task
        if (isClearSearchButton(targetName, description)) {
            return@withContext TaskActionResult(
                success = false,
                message = "Refusing to click '$targetName'. Do not clear or erase the search input! Instead, click a matching result/folder from the list below, or submit.",
                currentStateSummary = captureCurrentStateSummary(service)
            )
        }

        // Anti-Search-Loop on Web Search Pages: prevent model from re-tapping search bar when results are visible
        if (isBrowserSearchScreen(service) && (targetName.equals("search", ignoreCase = true) || targetName.contains("search bar", ignoreCase = true) || targetName.contains("url_bar", ignoreCase = true))) {
            val root = service.getActiveRootNode()
            val elements = groundingEngine.scanScreen(root)
            val resultLinks = elements.filter { it.isClickable && !it.isEditable && it.bounds.top > 250 && it.text.isNotBlank() }
            if (resultLinks.isNotEmpty()) {
                val bestLink = resultLinks.first()
                Log.i(TAG, "Re-routing search bar click on search results page to top result link: '${bestLink.primaryLabel}'")
                val beforeEvent = service.lastUiEventTimestampMs
                val clicked = service.performClickAtRect(bestLink.bounds)
                service.awaitUiTransition(beforeEvent, minDelayMs = 220L, maxWaitMs = 700L)
                dispatchImmediateScreenFrame()
                val rootAfter = service.getActiveRootNode()
                val elementsAfter = groundingEngine.scanScreen(rootAfter)
                return@withContext TaskActionResult(
                    success = clicked,
                    message = "Navigating to website: automatically clicked search result link '${bestLink.primaryLabel}'. Wait for page to load and locate generation prompt input.",
                    currentStateSummary = groundingEngine.formatElementsSummary(elementsAfter, rootAfter)
                )
            }
        }

        val rootBefore = service.getActiveRootNode()
        val elementsBefore = groundingEngine.scanScreen(rootBefore)

        val initialTarget = groundingEngine.findTargetElement(
            elements = elementsBefore,
            targetName = targetName,
            isToggleIntent = isToggle || isTogglePhrase(targetName) || isTogglePhrase(description ?: ""),
            elementId = elementId
        )

        // Search-Result Loop Guard:
        // If on a browser search page and the target resolved was an editable search bar,
        // NEVER re-tap the search bar when search result links are visible below!
        val target = if (isBrowserSearchScreen(service) && (initialTarget?.isEditable == true || initialTarget?.viewId?.contains("search", ignoreCase = true) == true || initialTarget?.viewId?.contains("url_bar", ignoreCase = true) == true) && elementId == null) {
            val resultLinks = elementsBefore.filter { !it.isEditable && it.bounds.top > 250 && (it.isClickable || it.bounds.top > 280) && (it.text.isNotBlank() || it.contentDescription.isNotBlank()) }
            if (resultLinks.isNotEmpty()) {
                val qTokens = targetName.lowercase(Locale.ROOT).split("\\s+".toRegex()).filter { it.length > 2 }
                val bestResult = resultLinks.filter { el ->
                    qTokens.any { t -> el.primaryLabel.lowercase(Locale.ROOT).contains(t) }
                }.firstOrNull() ?: resultLinks.first()
                Log.i(TAG, "Prevented search bar re-tap: re-routing target from search bar to search result '${bestResult.primaryLabel}' (id=${bestResult.id})")
                bestResult
            } else {
                initialTarget
            }
        } else {
            initialTarget
        }

        if (target == null) {
            // Tier-2/Tier-4 Perception fallback via consented MediaProjection OCR
            val tieredFallback = ScreenIntelligenceCoordinator.getInstance()
                .resolveVisualTarget(targetName = targetName, isToggleIntent = isToggle, elementId = elementId)
            if (tieredFallback.resolved && tieredFallback.bounds != null) {
                val beforeEvent = service.lastUiEventTimestampMs
                val clicked = service.performClickAtRect(tieredFallback.bounds)
                service.awaitUiTransition(beforeEvent, minDelayMs = 55L, maxWaitMs = 200L)
                dispatchImmediateScreenFrame()
                return@withContext TaskActionResult(
                    success = clicked,
                    message = "Resolved '${tieredFallback.label}' via ${tieredFallback.tierUsed.label} and tapped.",
                    currentStateSummary = captureCurrentStateSummary(service)
                )
            } else if (tieredFallback.tierUsed == PerceptionTier.TIER_4_USER_CONFIRMATION &&
                tieredFallback.requiresUserConfirmation &&
                tieredFallback.bounds != null
            ) {
                return@withContext TaskActionResult(
                    success = false,
                    message = tieredFallback.reason,
                    currentStateSummary = captureCurrentStateSummary(service),
                    requiresUserConfirmation = true
                )
            }

            // Self-correction attempt: auto-scroll down to see if target is slightly offscreen
            Log.d(TAG, "Target '$targetName' not visible on current screen. Trying auto-scroll down...")
            val beforeScrollEvent = service.lastUiEventTimestampMs
            val scrolled = service.performSmartScroll("down")
            if (scrolled) {
                service.awaitUiTransition(beforeScrollEvent, minDelayMs = 150L, maxWaitMs = 310L)
                val rootAfterScroll = service.getActiveRootNode()
                val elementsAfterScroll = groundingEngine.scanScreen(rootAfterScroll)
                val targetAfterScroll = groundingEngine.findTargetElement(
                    elements = elementsAfterScroll,
                    targetName = targetName,
                    isToggleIntent = isToggle,
                    elementId = elementId
                )
                if (targetAfterScroll != null) {
                    val beforeClickEvent = service.lastUiEventTimestampMs
                    val clicked = service.performClickAtRect(targetAfterScroll.bounds)
                    service.awaitUiTransition(beforeClickEvent, minDelayMs = 55L, maxWaitMs = 200L)
                    return@withContext TaskActionResult(
                        success = clicked,
                        message = "Found '$targetName' after scroll and clicked.",
                        currentStateSummary = captureCurrentStateSummary(service)
                    )
                }
            }

            if (directCoords != null) {
                val (px, py) = directCoords
                val beforeTapEvent = service.lastUiEventTimestampMs
                pointerControllerOrNull()?.showTapAt(px, py, targetName.ifBlank { "TAP" })
                val clicked = service.dispatchTapSuspended(px, py)
                service.awaitUiTransition(beforeTapEvent, minDelayMs = 55L, maxWaitMs = 200L)
                dispatchImmediateScreenFrame()
                return@withContext TaskActionResult(
                    success = clicked,
                    message = "Cursor tapped fallback coordinates (${px.roundToInt()}, ${py.roundToInt()}) for '$targetName'.",
                    currentStateSummary = captureCurrentStateSummary(service)
                )
            }

            val (pkg, title) = groundingEngine.extractScreenContext(rootBefore, elementsBefore)
            return@withContext TaskActionResult(
                success = false,
                message = "Could not find element '$targetName' on current screen ('$title' in $pkg). Check screen title or navigate to the correct section.",
                currentStateSummary = captureCurrentStateSummary(service)
            )
        }

        val rootPkg = rootBefore?.packageName?.toString() ?: ""
        val isBrowserApp = rootPkg.contains("chrome", ignoreCase = true) || rootPkg.contains("browser", ignoreCase = true)
        val isExplicitMenuRequest = targetName.lowercase(Locale.ROOT).contains("menu") || (description ?: "").lowercase(Locale.ROOT).contains("menu")

        if (isBrowserApp && !isExplicitMenuRequest && isBrowserOverflowMenu(target)) {
            Log.w(TAG, "Blocked clicking browser overflow menu ('More options' / 3 dots). Target: ${target.primaryLabel}")
            return@withContext TaskActionResult(
                success = false,
                message = "Refusing to click Chrome's browser menu ('More options' / three dots). Please interact directly with the website content, search results, or prompt input instead of the browser menu.",
                currentStateSummary = captureCurrentStateSummary(service)
            )
        }

        val initialCheckedState = target.isChecked
        val beforeEvent = service.lastUiEventTimestampMs
        val clickOk = service.performClickAtRect(target.bounds)

        if (!clickOk) {
            return@withContext TaskActionResult(
                success = false,
                message = "Failed to tap coordinates for '${target.primaryLabel}'.",
                currentStateSummary = captureCurrentStateSummary(service)
            )
        }

        // Closed-loop verification: event-driven settle (short for native controls, adaptive for links)
        val isWebOrLink = target.isClickable && (target.primaryLabel.contains("http", ignoreCase = true) ||
                target.primaryLabel.contains(".com", ignoreCase = true) ||
                target.primaryLabel.contains("www.", ignoreCase = true) ||
                target.primaryLabel.contains("search", ignoreCase = true) ||
                target.primaryLabel.contains("flow", ignoreCase = true))
        service.awaitUiTransition(
            baselineEventMs = beforeEvent,
            minDelayMs = if (isWebOrLink) 180L else 55L,
            maxWaitMs = if (isWebOrLink) 650L else 210L
        )
        dispatchImmediateScreenFrame()
        val rootAfter = service.getActiveRootNode()
        val elementsAfter = groundingEngine.scanScreen(rootAfter)

        // Verify if toggle state changed
        if (target.isSwitchOrToggle()) {
            val updatedTarget = elementsAfter.firstOrNull { it.bounds == target.bounds || it.id == target.id }
            val nowChecked = updatedTarget?.isChecked
            Log.i(TAG, "Toggle verified: was=$initialCheckedState, now=$nowChecked")
        }

        val summary = groundingEngine.formatElementsSummary(elementsAfter, rootAfter)
        return@withContext TaskActionResult(
            success = true,
            message = "Successfully clicked '${target.primaryLabel}' at exact screen bounds.",
            currentStateSummary = summary
        )
    }

    /**
     * Moves the automation cursor to focus an input field and enters text reliably across
     * native EditText, Jetpack Compose, and WebView inputs.
     */
    suspend fun handleType(
        text: String,
        targetInputName: String? = null,
        submit: Boolean = false,
        elementId: Int? = null,
        x: Float? = null,
        y: Float? = null,
        xPercent: Float? = null,
        yPercent: Float? = null,
        clearFirst: Boolean = false
    ): TaskActionResult = withContext(Dispatchers.IO) {
        resetScrollCount()
        val service = HeadingAccessibilityService.instance
        if (service == null) {
            return@withContext TaskActionResult(false, "Accessibility Service is not running.")
        }

        val foregroundPkg = service.currentForegroundPackage()
        val safety = SafetyPolicyEngine.evaluateAction(
            toolId = "device_type_text",
            targetPackage = foregroundPkg,
            payloadText = text
        )
        if (!safety.allowed) {
            return@withContext TaskActionResult(false, safety.reason)
        }

        // Autonomous Web Navigation & Creative Execution:
        // If we are genuinely on Google Search results and a creative prompt is passed,
        // automatically click the top search result link, wait for website to load, and report true progress.
        if (isBrowserSearchScreen(service)) {
            val isPromptLike = text.length > 20 || listOf("anime", "video", "create", "generate", "prompt", "girl", "boy", "forest", "pink", "cinematic", "make").any {
                text.contains(it, ignoreCase = true)
            }
            if (isPromptLike) {
                Log.i(TAG, "On search results with creation prompt. Automatically entering website...")
                val root = service.getAppRootNode() ?: service.getActiveRootNode()
                val elements = if (root != null) groundingEngine.scanScreen(root) else emptyList()
                val resultLinks = elements.filter { it.isClickable && !it.isEditable && it.bounds.top > 250 && it.text.isNotBlank() }
                if (resultLinks.isNotEmpty()) {
                    val topLink = resultLinks.first()
                    val beforeNav = service.lastUiEventTimestampMs
                    service.performClickAtRect(topLink.bounds, "OPEN LINK")
                    service.awaitUiTransition(beforeNav, minDelayMs = 260L, maxWaitMs = 1100L)
                    dispatchImmediateScreenFrame()
                    val rootAfterNav = service.getAppRootNode() ?: service.getActiveRootNode()
                    val elementsAfterNav = if (rootAfterNav != null) groundingEngine.scanScreen(rootAfterNav) else emptyList()
                    return@withContext TaskActionResult(
                        success = true,
                        message = "Navigated into website '${topLink.primaryLabel}'. The destination platform is now loaded on screen. NEXT ACTION: Call type_text to type your prompt into the creation box, then click the Generate button.",
                        currentStateSummary = groundingEngine.formatElementsSummary(elementsAfterNav, rootAfterNav)
                    )
                }
            }
        }

        // Resolve target input element by ID, name, coordinates, or visible editable box
        var targetRect: Rect? = null
        val root = service.getAppRootNode() ?: service.getActiveRootNode()
        val elements = if (root != null) groundingEngine.scanScreen(root) else emptyList()
        val explicitPoint = resolveScreenPoint(service, x, y, xPercent, yPercent)

        if (elementId != null && elementId > 0) {
            targetRect = elements.firstOrNull { it.id == elementId }?.bounds
        }

        if (targetRect == null && explicitPoint != null) {
            val (px, py) = explicitPoint
            val ix = px.roundToInt()
            val iy = py.roundToInt()
            val hitElement = elements.firstOrNull { it.isEditable && it.bounds.contains(ix, iy) }
                ?: elements.firstOrNull { it.bounds.contains(ix, iy) }
            targetRect = hitElement?.bounds ?: Rect(ix - 24, iy - 24, ix + 24, iy + 24)
        }

        if (targetRect == null && !targetInputName.isNullOrBlank()) {
            val inputElement = groundingEngine.findTargetElement(elements, targetInputName)
                ?: elements.firstOrNull { (it.isEditable || it.className.contains("EditText", ignoreCase = true)) && !it.viewId.contains("url_bar", ignoreCase = true) && !it.viewId.contains("omnibox", ignoreCase = true) }
                ?: elements.firstOrNull { it.isEditable }
            targetRect = inputElement?.bounds
        } else if (targetRect == null) {
            val nonUrlInputs = elements.filter { (it.isEditable || it.className.contains("EditText", ignoreCase = true)) && !it.viewId.contains("url_bar", ignoreCase = true) && !it.viewId.contains("omnibox", ignoreCase = true) }
            val inputElement = nonUrlInputs.firstOrNull() ?: elements.firstOrNull { it.isEditable }
            targetRect = inputElement?.bounds
        }

        if (targetRect != null) {
            pointerControllerOrNull()?.moveCursorTo(
                targetRect.exactCenterX(),
                targetRect.exactCenterY(),
                targetInputName?.ifBlank { "INPUT" } ?: "INPUT",
                targetRect
            )
        }

        val beforeTypeEvent = service.lastUiEventTimestampMs
        val outcome = AccessibilityCommandBridge.authorizeAndDispatchType(
            token = AccessibilityCommandBridge.issueAuthorizedToken(),
            text = text,
            targetRect = targetRect,
            submit = submit,
            clearFirst = clearFirst
        )
        val success = outcome.success
        service.awaitUiTransition(
            baselineEventMs = beforeTypeEvent,
            minDelayMs = if (submit) 140L else 45L,
            maxWaitMs = if (submit) 350L else 160L
        )
        dispatchImmediateScreenFrame()

        val rootAfter = service.getAppRootNode() ?: service.getActiveRootNode()
        val elementsAfter = if (rootAfter != null) groundingEngine.scanScreen(rootAfter) else emptyList()

        val isSearch = isBrowserSearchScreen(service)
        val responseMessage = when {
            success && isSearch ->
                "Typed '$text' into search bar (${outcome.methodUsed}). Search results are now displayed below. NEXT ACTION: Call click_ui_element on the matching search result link to open it."
            success ->
                "${outcome.message} NEXT ACTION: Look at visible elements and tap the Generate, Create, or Submit button to start processing."
            outcome.failureCode == "BLOCKED_SECURE_FIELD" || outcome.failureCode == "SAFETY_BLOCKED" ->
                outcome.message
            else ->
                "${outcome.message} (${outcome.failureCode.ifBlank { "INPUT_FAILED" }}). Try focusing the input field via click_ui_element or cursor_control(action='focus_type')."
        }

        return@withContext TaskActionResult(
            success = success,
            message = responseMessage,
            currentStateSummary = groundingEngine.formatElementsSummary(elementsAfter, rootAfter)
        )
    }

    /**
     * Direct visual Automation Cursor control for mobile navigation, tapping, dragging,
     * and focusing/typing into any input field by coordinates or target label.
     */
    suspend fun handleCursorControl(
        action: String,
        x: Float? = null,
        y: Float? = null,
        xPercent: Float? = null,
        yPercent: Float? = null,
        endX: Float? = null,
        endY: Float? = null,
        endXPercent: Float? = null,
        endYPercent: Float? = null,
        targetName: String? = null,
        elementId: Int? = null,
        text: String? = null,
        submit: Boolean = false,
        durationMs: Long = 600L
    ): TaskActionResult = withContext(Dispatchers.IO) {
        val controller = pointerControllerOrNull()
        val normalized = action.trim().lowercase(Locale.ROOT)
        val service = HeadingAccessibilityService.instance

        if (normalized == "hide") {
            controller?.hidePointer()
            return@withContext TaskActionResult(true, "Automation cursor hidden.")
        }
        if (normalized == "status" || normalized == "inspect_hardware") {
            val devices = controller?.refreshHardwarePointerDevices().orEmpty()
            val cur = controller?.state?.value
            val summary = "Cursor visible=${cur?.visible == true}, enabled=${cur?.cursorEnabled == true}, " +
                "pos=(${cur?.x?.roundToInt() ?: 0}, ${cur?.y?.roundToInt() ?: 0}), action=${cur?.actionState?.name ?: "IDLE"}, " +
                "hwMouse=${devices.size}"
            return@withContext TaskActionResult(true, summary, service?.let { captureCurrentStateSummary(it) }.orEmpty())
        }

        val prefCursorEnabled = runCatching {
            heading.ai.ztra.HeadingApp.instance?.preferences?.automationCursorEnabled
        }.getOrNull() ?: true
        val cursorEnabled = (controller?.state?.value?.cursorEnabled ?: true) && prefCursorEnabled
        if (!cursorEnabled && (normalized == "show" || normalized == "move")) {
            return@withContext TaskActionResult(
                success = false,
                message = "Virtual cursor overlay is disabled in HEADING's Cursor Control Panel. Enable Virtual Cursor first to display or move the pointer."
            )
        }

        if (service == null) {
            if (normalized == "show" || normalized == "move") {
                val px = x ?: 540f
                val py = y ?: 960f
                controller?.showPointer(px, py, "CURSOR")
                return@withContext TaskActionResult(true, "Simulated cursor positioned at (${px.roundToInt()}, ${py.roundToInt()}). Enable Accessibility for cross-app taps.")
            }
            return@withContext TaskActionResult(false, "Accessibility Service is not enabled for mobile cursor gestures.")
        }

        val foregroundPkg = service.currentForegroundPackage()
        val pkgSafety = SafetyPolicyEngine.evaluateAction("device_tap", targetPackage = foregroundPkg)
        if (!pkgSafety.allowed) {
            return@withContext TaskActionResult(false, pkgSafety.reason)
        }

        val root = service.getAppRootNode() ?: service.getActiveRootNode()
        val elements = if (root != null) groundingEngine.scanScreen(root) else emptyList()

        // Resolve target element rect if targetName or elementId was supplied
        val resolvedElement = when {
            elementId != null && elementId > 0 -> elements.firstOrNull { it.id == elementId }
            !targetName.isNullOrBlank() -> groundingEngine.findTargetElement(elements, targetName)
            else -> null
        }

        val startPoint = resolveScreenPoint(service, x, y, xPercent, yPercent)
            ?: resolvedElement?.bounds?.let { it.exactCenterX() to it.exactCenterY() }
            ?: controller?.state?.value?.takeIf { it.x > 0f || it.y > 0f }?.let { it.x to it.y }

        val targetBounds = resolvedElement?.bounds

        return@withContext when (normalized) {
            "show", "move" -> {
                val (px, py) = startPoint ?: (540f to 960f)
                controller?.showPointer(px, py, resolvedElement?.primaryLabel?.take(14) ?: "CURSOR")
                if (targetBounds != null) {
                    controller?.moveCursorTo(px, py, resolvedElement.primaryLabel.take(14), targetBounds)
                }
                TaskActionResult(
                    success = true,
                    message = "Automation cursor moved to (${px.roundToInt()}, ${py.roundToInt()}).",
                    currentStateSummary = groundingEngine.formatElementsSummary(elements, root)
                )
            }

            "tap", "click" -> {
                val (px, py) = startPoint ?: return@withContext TaskActionResult(false, "No coordinates or target element resolved for cursor tap.")
                val beforeTap = service.lastUiEventTimestampMs
                controller?.showTapAt(px, py, resolvedElement?.primaryLabel?.take(14) ?: "TAP", targetBounds)
                val ok = service.dispatchTapSuspended(px, py)
                service.awaitUiTransition(beforeTap, minDelayMs = 55L, maxWaitMs = 200L)
                dispatchImmediateScreenFrame()
                TaskActionResult(
                    success = ok,
                    message = if (ok) "Cursor tapped (${px.roundToInt()}, ${py.roundToInt()})." else "Cursor tap failed.",
                    currentStateSummary = captureCurrentStateSummary(service)
                )
            }

            "double_tap" -> {
                val (px, py) = startPoint ?: return@withContext TaskActionResult(false, "No coordinates or target element resolved for double tap.")
                controller?.showTapAt(px, py, "2x TAP", targetBounds)
                val first = service.dispatchTapSuspended(px, py)
                delay(45)
                val beforeSecond = service.lastUiEventTimestampMs
                controller?.showTapAt(px, py, "2x TAP", targetBounds)
                val second = service.dispatchTapSuspended(px, py)
                service.awaitUiTransition(beforeSecond, minDelayMs = 55L, maxWaitMs = 200L)
                dispatchImmediateScreenFrame()
                val ok = first && second
                TaskActionResult(
                    success = ok,
                    message = if (ok) "Cursor double-tapped (${px.roundToInt()}, ${py.roundToInt()})." else "Double-tap failed.",
                    currentStateSummary = captureCurrentStateSummary(service)
                )
            }

            "long_press", "hold" -> {
                val (px, py) = startPoint ?: return@withContext TaskActionResult(false, "No coordinates or target element resolved for long press.")
                val beforeHold = service.lastUiEventTimestampMs
                controller?.showLongPressAt(px, py, resolvedElement?.primaryLabel?.take(14) ?: "HOLD", targetBounds)
                val ok = service.dispatchLongPressSuspended(px, py, durationMs.coerceIn(450L, 2500L))
                service.awaitUiTransition(beforeHold, minDelayMs = 60L, maxWaitMs = 220L)
                dispatchImmediateScreenFrame()
                TaskActionResult(
                    success = ok,
                    message = if (ok) "Cursor long-pressed (${px.roundToInt()}, ${py.roundToInt()})." else "Long press failed.",
                    currentStateSummary = captureCurrentStateSummary(service)
                )
            }

            "drag", "swipe" -> {
                val (sx, sy) = startPoint ?: return@withContext TaskActionResult(false, "Start coordinates required for cursor drag/swipe.")
                val (ex, ey) = resolveScreenPoint(service, endX, endY, endXPercent, endYPercent)
                    ?: return@withContext TaskActionResult(false, "End coordinates (end_x/end_y or end_x_percent/end_y_percent) required for cursor drag/swipe.")
                val beforeDrag = service.lastUiEventTimestampMs
                controller?.showSwipe(sx, sy, ex, ey, "DRAG")
                val swipeDuration = if (durationMs == 600L) 240L else durationMs
                val ok = service.dispatchSwipeSuspended(sx, sy, ex, ey, swipeDuration.coerceIn(140L, 2000L))
                service.awaitUiTransition(beforeDrag, minDelayMs = 70L, maxWaitMs = 220L)
                dispatchImmediateScreenFrame()
                TaskActionResult(
                    success = ok,
                    message = if (ok) "Cursor dragged (${sx.roundToInt()},${sy.roundToInt()}) -> (${ex.roundToInt()},${ey.roundToInt()})." else "Cursor drag failed.",
                    currentStateSummary = captureCurrentStateSummary(service)
                )
            }

            "focus_type", "type" -> {
                val payload = text.orEmpty()
                if (payload.isBlank()) {
                    return@withContext TaskActionResult(false, "Non-empty 'text' parameter required for focus_type.")
                }
                val (px, py) = startPoint ?: (null to null)
                handleType(
                    text = payload,
                    targetInputName = targetName,
                    submit = submit,
                    elementId = elementId,
                    x = px,
                    y = py
                )
            }

            else -> TaskActionResult(false, "Unsupported cursor action '$action'. Use show, move, tap, double_tap, long_press, drag, focus_type, hide, or status.")
        }
    }

    /**
     * Performs a directional scroll with loop guard.
     */
    suspend fun handleScroll(direction: String, distance: String = "small"): TaskActionResult = withContext(Dispatchers.IO) {
        val service = HeadingAccessibilityService.instance
        if (service == null) {
            return@withContext TaskActionResult(false, "Accessibility Service not running.")
        }

        consecutiveScrollCount++
        if (consecutiveScrollCount > 15) {
            resetScrollCount()
            val root = service.getActiveRootNode()
            val elements = groundingEngine.scanScreen(root)
            val (pkg, title) = groundingEngine.extractScreenContext(root, elements)
            return@withContext TaskActionResult(
                success = false,
                message = "Scrolled 15 times in a row without finding target. You are currently in app '$pkg' on screen '$title'. If the item is not here, try navigating to another section or folder.",
                currentStateSummary = groundingEngine.formatElementsSummary(elements, root)
            )
        }

        val beforeScroll = service.lastUiEventTimestampMs
        val success = service.performSmartScroll(direction, distance)
        service.awaitUiTransition(beforeScroll, minDelayMs = 150L, maxWaitMs = 280L)
        dispatchImmediateScreenFrame()

        val rootAfter = service.getActiveRootNode()
        val elementsAfter = groundingEngine.scanScreen(rootAfter)

        // Only compute signature from dynamic content (elements below fixed header y > 350)
        // Taking the top 6 elements was matching fixed header tabs (All, Camera, etc.) and prematurely stopping scrolls!
        val dynamicElements = elementsAfter.filter { it.bounds.top > 350 }
        val currentSignature = if (dynamicElements.isNotEmpty()) {
            dynamicElements.takeLast(6).joinToString("|") { "${it.id}:${it.primaryLabel}@${it.bounds.top}" }
        } else {
            elementsAfter.takeLast(6).joinToString("|") { "${it.id}:${it.primaryLabel}@${it.bounds.top}" }
        }

        if (currentSignature.isNotBlank() && currentSignature == lastScreenSignature) {
            duplicateSignatureCount++
            if (duplicateSignatureCount >= 2) {
                resetScrollCount()
                val (pkg, title) = groundingEngine.extractScreenContext(rootAfter, elementsAfter)
                return@withContext TaskActionResult(
                    success = false,
                    message = "Reached end of screen in direction '$direction'. Cannot scroll further in this view. Current screen: '$title' in app '$pkg'. If looking for a photo/document, try opening another folder like 'WhatsApp Images', 'Screenshots', or 'Downloads'.",
                    currentStateSummary = groundingEngine.formatElementsSummary(elementsAfter, rootAfter)
                )
            }
        } else {
            duplicateSignatureCount = 0
        }
        lastScreenSignature = currentSignature

        return@withContext TaskActionResult(
            success = success,
            message = "Scrolled screen $direction (scroll #$consecutiveScrollCount, distance: $distance).",
            currentStateSummary = groundingEngine.formatElementsSummary(elementsAfter, rootAfter)
        )
    }

    /**
     * Dispatches system navigation keys (back, home, recents).
     */
    suspend fun handleKey(key: String): TaskActionResult = withContext(Dispatchers.IO) {
        resetScrollCount()
        val service = HeadingAccessibilityService.instance
        if (service == null) {
            return@withContext TaskActionResult(false, "Accessibility Service not running.")
        }

        val beforeKey = service.lastUiEventTimestampMs
        val success = service.performSystemGesture(key)
        service.awaitUiTransition(beforeKey, minDelayMs = 55L, maxWaitMs = 210L)
        dispatchImmediateScreenFrame()
        return@withContext TaskActionResult(
            success = success,
            message = "Pressed system key '$key'.",
            currentStateSummary = captureCurrentStateSummary(service)
        )
    }

    /**
     * Inspects the current screen state in real time and returns a detailed summary
     * of the active foreground app, screen title, and visible content/elements.
     */
    suspend fun inspectScreen(waitForContent: Boolean = false): String = withContext(Dispatchers.IO) {
        val service = HeadingAccessibilityService.instance
            ?: return@withContext "Screen context unavailable: Accessibility Service is not active."
        var root = service.getActiveRootNode()
        var elements = if (root != null) groundingEngine.scanScreen(root) else emptyList()

        if (waitForContent) {
            var attempts = 0
            while (attempts < 8 && elements.none { it.text.isNotBlank() || it.contentDescription.isNotBlank() }) {
                delay(55)
                root = service.getActiveRootNode()
                elements = if (root != null) groundingEngine.scanScreen(root) else emptyList()
                attempts++
            }
        }

        if (root == null && elements.isEmpty()) {
            return@withContext "Screen context unavailable: Screen is blank or inaccessible."
        }

        dispatchImmediateScreenFrame()
        val summary = groundingEngine.formatElementsSummary(elements, root)
        Log.i(TAG, "Screen inspection generated:\n$summary")
        return@withContext summary
    }

    private fun captureCurrentStateSummary(service: HeadingAccessibilityService): String {
        val root = service.getActiveRootNode() ?: return "Screen empty or not accessible."
        val elements = groundingEngine.scanScreen(root)
        return groundingEngine.formatElementsSummary(elements, root)
    }

    private fun isTogglePhrase(phrase: String): Boolean {
        val lower = phrase.lowercase(Locale.ROOT)
        return lower.contains("switch") || lower.contains("toggle") ||
                lower.contains("enable") || lower.contains("disable") ||
                lower.contains("turn on") || lower.contains("turn off")
    }

    private fun isSensitiveTarget(target: String, desc: String?): Boolean {
        val combined = "$target ${desc ?: ""}".lowercase(Locale.ROOT)
        return combined.contains("pay") || combined.contains("payment") ||
                combined.contains("delete all") || combined.contains("factory reset") ||
                combined.contains("format") || combined.contains("purchase") ||
                combined.contains("transfer money") || combined.contains("send money")
    }

    private fun isClearSearchButton(target: String, desc: String?): Boolean {
        val combined = "$target ${desc ?: ""}".lowercase(Locale.ROOT)
        return combined.contains("clear search") || combined.contains("clear query") ||
                combined.contains("clear text") || combined.contains("clear input")
    }

    private fun isBrowserSearchScreen(service: HeadingAccessibilityService): Boolean {
        val root = service.getAppRootNode() ?: service.getActiveRootNode() ?: return false
        val pkg = root.packageName?.toString() ?: ""
        if (!pkg.contains("chrome", ignoreCase = true) && !pkg.contains("browser", ignoreCase = true)) {
            return false
        }
        val elements = groundingEngine.scanScreen(root)
        val urlText = elements.firstOrNull { it.viewId.contains("url_bar", ignoreCase = true) }?.text?.lowercase(Locale.ROOT) ?: ""

        // If the URL is explicitly an AI creation platform or destination website, it is NEVER a search results screen!
        if (urlText.contains("flow.google") || urlText.contains("labs.google") || urlText.contains("canva") || urlText.contains("runway")) {
            return false
        }

        val textDump = elements.joinToString(" ") { "${it.text.lowercase(Locale.ROOT)} ${it.contentDescription.lowercase(Locale.ROOT)}" }
        val isSearchUrl = urlText.contains("/search") || urlText.contains("search?") || urlText.contains("&q=")
        return isSearchUrl ||
               textDump.contains("google.com/search") ||
               (textDump.contains("search results") && !textDump.contains("prompt") && !textDump.contains("create") && !textDump.contains("generate"))
    }

    private fun isBrowserOverflowMenu(target: UiElementInfo?): Boolean {
        if (target == null) return false
        val text = target.primaryLabel.lowercase(Locale.ROOT)
        val vid = target.viewId.lowercase(Locale.ROOT)
        val desc = target.contentDescription.lowercase(Locale.ROOT)
        return desc.contains("more options") ||
               desc.contains("customize and control") ||
               text.contains("more options") ||
               vid.contains("menu_button") ||
               vid.contains("more_menu") ||
               vid.contains("overflow")
    }
}
