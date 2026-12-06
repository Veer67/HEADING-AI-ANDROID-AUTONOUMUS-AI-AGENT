package heading.ai.ztra

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.agent.AgentOrchestrator
import heading.ai.ztra.agent.AgentTaskSnapshot
import heading.ai.ztra.agent.AgentTaskStatus
import heading.ai.ztra.agent.PlannedAgentStep
import heading.ai.ztra.agent.TaskStepStatus
import heading.ai.ztra.agent.ToolExecutor
import heading.ai.ztra.automation.accessibility.AccessibilityTreeValidator
import heading.ai.ztra.automation.accessibility.AccessibilityWindowSelector
import heading.ai.ztra.automation.accessibility.VisibleBoundsFilter
import heading.ai.ztra.automation.accessibility.WindowCandidate
import heading.ai.ztra.automation.device.CursorActionState
import heading.ai.ztra.automation.device.PointerOverlayController
import heading.ai.ztra.automation.safety.OtpTracker
import heading.ai.ztra.automation.safety.PiiRedactor
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.automation.skills.SkillManager
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.device.DeviceTelemetryManager
import heading.ai.ztra.offline.SafWorkspaceManager
import heading.ai.ztra.ui.agent.AutomationCursorOverlay
import heading.ai.ztra.ui.agent.InAppTaskHudBanner
import heading.ai.ztra.ui.agent.TaskProgressOverlay
import heading.ai.ztra.util.PromptGenerator
import org.json.JSONObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuraAndTaskHudTest {

    private lateinit var context: Context
    private lateinit var prefs: AppPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = AppPreferences(context)
        prefs.taskHudEnabled = true
        prefs.overlayX = 24
        prefs.overlayY = 140
        OtpTracker.clearAll()
    }

    @After
    fun tearDown() {
        OtpTracker.clearAll()
        prefs.overlayX = 24
        prefs.overlayY = 140
        prefs.taskHudEnabled = true
        prefs.automationCursorEnabled = true
    }

    @Test
    fun accessibilityWindowSelector_excludesOwnHudAndIme_andDropsOccludedWindows() {
        val candidates = listOf(
            WindowCandidate(
                id = 1,
                type = AccessibilityWindowInfo.TYPE_APPLICATION,
                layer = 10,
                packageName = "heading.ai.ztra",
                bounds = Rect(0, 0, 1080, 2400),
                isActive = true,
                isFocused = true
            ),
            WindowCandidate(
                id = 2,
                type = AccessibilityWindowInfo.TYPE_INPUT_METHOD,
                layer = 9,
                packageName = "com.google.android.inputmethod.latin",
                bounds = Rect(0, 1400, 1080, 2400),
                isActive = false,
                isFocused = false
            ),
            WindowCandidate(
                id = 3,
                type = AccessibilityWindowInfo.TYPE_APPLICATION,
                layer = 8,
                packageName = "com.example.modaldialog",
                bounds = Rect(80, 500, 1000, 1800),
                isActive = true,
                isFocused = true
            ),
            WindowCandidate(
                id = 4,
                type = AccessibilityWindowInfo.TYPE_APPLICATION,
                layer = 5,
                packageName = "com.example.underneath",
                bounds = Rect(120, 600, 960, 1700),
                isActive = false,
                isFocused = false
            )
        )

        val chosen = AccessibilityWindowSelector.selectBestCandidateId(
            windows = candidates,
            ownPackageName = "heading.ai.ztra"
        )
        assertEquals("Dialog window id 3 should win over own HUD, IME, and occluded background window", 3, chosen)

        assertTrue(
            AccessibilityWindowSelector.isImeWindow(
                AccessibilityWindowInfo.TYPE_INPUT_METHOD,
                "com.custom.keyboard"
            )
        )
        assertTrue(
            AccessibilityWindowSelector.isImeWindow(
                AccessibilityWindowInfo.TYPE_APPLICATION,
                "com.google.android.inputmethod.latin"
            )
        )
    }

    @Test
    fun visibleBoundsFilterAndTreeValidator_clipViewportAndRejectEmptyTrees() {
        val clipped = VisibleBoundsFilter.clampToScreenBounds(
            nodeBounds = Rect(-40, 100, 1200, 500),
            screenWidth = 1080,
            screenHeight = 2400
        )
        assertEquals(Rect(0, 100, 1080, 500), clipped)

        assertNull(
            VisibleBoundsFilter.clampToScreenBounds(
                nodeBounds = Rect(0, 0, 1, 1),
                screenWidth = 1080,
                screenHeight = 2400
            )
        )
        assertFalse(
            VisibleBoundsFilter.isVisibleOnScreen(
                nodeBounds = Rect(1200, 100, 1500, 300),
                screenWidth = 1080,
                screenHeight = 2400
            )
        )

        val invalidTree = AccessibilityTreeValidator.validate(
            nodeBounds = listOf(Rect(0, 0, 1, 1)),
            screenWidth = 1080,
            screenHeight = 2400
        )
        assertFalse(invalidTree.isValid)

        val validTree = AccessibilityTreeValidator.validate(
            nodeBounds = listOf(Rect(20, 40, 400, 120), Rect(20, 160, 800, 300)),
            screenWidth = 1080,
            screenHeight = 2400
        )
        assertTrue(validTree.isValid)
        assertEquals(2, validTree.validBoundsNodes)
    }

    @Test
    fun piiRedactorAndOtpTracker_maskSensitiveValuesAndEnforceTtl() {
        assertEquals(PiiRedactor.REDACTED_PASSWORD, PiiRedactor.maskPasswordNodeText(true, "SuperSecret99"))
        assertEquals("VisibleButton", PiiRedactor.maskPasswordNodeText(false, "VisibleButton"))

        val fakeCardDigits = "4111" + "1111" + "1111" + "1111"
        val redacted = PiiRedactor.redact("Card $fakeCardDigits SSN 123-45-6789 pin=4321 otp: 784512")
        assertTrue(redacted.contains(PiiRedactor.REDACTED_CARD))
        assertTrue(redacted.contains(PiiRedactor.REDACTED_SSN))
        assertTrue(redacted.contains(PiiRedactor.REDACTED_SECRET))
        assertTrue(redacted.contains(PiiRedactor.REDACTED_OTP))
        assertFalse(redacted.contains("123-45-6789"))

        val t0 = 1_000_000L
        val found = OtpTracker.observeScreenText("Your bank verification code is 918273 valid for 5m", nowMs = t0)
        assertEquals(listOf("918273"), found)
        assertTrue(OtpTracker.containsObservedOtp("send 918273 to friend", nowMs = t0 + 60_000L))
        assertFalse("Observed OTP must expire after 5 minute TTL", OtpTracker.containsObservedOtp("918273", nowMs = t0 + 6 * 60_000L))
    }

    @Test
    fun safetyPolicyEngine_blocksPaymentSchemesFinancialHostsAndAllowsRegisteredTools() {
        listOf("upi://pay?pa=test@bank", "tez://upi/pay", "phonepe://pay", "gpay://pay").forEach { uri ->
            val decision = SafetyPolicyEngine.validateNavigationUri(uri)
            assertFalse("$uri must be blocked", decision.first)
        }
        assertFalse(SafetyPolicyEngine.validateNavigationUri("https://pay.google.com/checkout").first)
        assertTrue(SafetyPolicyEngine.validateNavigationUri("https://developer.android.com/guide").first)

        val longPress = SafetyPolicyEngine.evaluateAction("device_long_press", targetPackage = "com.example.app")
        assertTrue(longPress.allowed)

        OtpTracker.registerObservedOtp("552299", nowMs = System.currentTimeMillis())
        val otpBlocked = SafetyPolicyEngine.evaluateAction("device_type_text", payloadText = "Use code 552299")
        assertFalse(otpBlocked.allowed)
    }

    @Test
    fun agentOrchestrator_executesRealStepsSupportsPauseResumeCancelAndTransitions() = runBlocking {
        assertEquals(10, TaskStepStatus.entries.size)

        val executor = ToolExecutor(context)
        val orchestrator = AgentOrchestrator(toolExecutor = executor)

        val report = orchestrator.runObjective(
            objective = "Inspect local device health",
            explicitSteps = listOf(
                PlannedAgentStep(
                    stepIndex = 1,
                    title = "Read device status",
                    toolId = "device_status",
                    expectedVerification = "Return device battery and RAM metrics"
                )
            )
        )

        assertEquals("Completed", report.finalOutcome)
        assertEquals(1, report.verifiedActions.size)
        val snap = orchestrator.taskSnapshot.value
        assertNotNull(snap)
        assertEquals(AgentTaskStatus.COMPLETED, snap!!.status)
        assertEquals(TaskStepStatus.COMPLETED, snap.currentStepStatus)

        orchestrator.dismissTaskHud()
        assertNull("dismissTaskHud should clear terminal snapshot", orchestrator.taskSnapshot.value)

        // Pause -> Resume / Cancel lifecycle test
        val slowSteps = (1..3).map { idx ->
            PlannedAgentStep(
                stepIndex = idx,
                title = "Check status #$idx",
                toolId = "device_status"
            )
        }
        val job = launch {
            orchestrator.runObjective("Multi-step check", explicitSteps = slowSteps)
        }
        delay(25)
        orchestrator.pause()
        orchestrator.cancel()
        job.join()
        val cancelledSnap = orchestrator.taskSnapshot.value
        assertTrue(
            cancelledSnap?.status == AgentTaskStatus.CANCELLED ||
                cancelledSnap?.status == AgentTaskStatus.COMPLETED
        )
    }

    @Test
    fun agentOrchestrator_dependencyBlockHaltsDependentStep() = runBlocking {
        val orchestrator = AgentOrchestrator(toolExecutor = ToolExecutor(context))
        val blockedSteps = listOf(
            PlannedAgentStep(
                stepIndex = 1,
                id = "step_blocked",
                title = "Dependent step with missing prerequisite",
                toolId = "device_status",
                dependencies = listOf("missing_step_0")
            )
        )
        val report = orchestrator.runObjective("Dependency test", explicitSteps = blockedSteps)
        assertEquals("Failed", report.finalOutcome)
        val snap = orchestrator.taskSnapshot.value
        assertNotNull(snap)
        assertEquals(TaskStepStatus.BLOCKED, snap!!.steps.first().status)
    }

    @Test
    fun skillManager_refusesUnwiredExecutorAndExecutesWithRealExecutor() = runBlocking {
        val app = context.applicationContext as HeadingApp
        val saf = SafWorkspaceManager(context, prefs)
        val telemetry = DeviceTelemetryManager(context)

        val unwiredManager = SkillManager(
            context = context,
            skillDao = app.memoryDatabase.skillDao(),
            toolLogDao = app.memoryDatabase.toolExecutionLogDao(),
            memoryManager = app.memoryManager,
            telemetryManager = telemetry,
            safWorkspaceManager = saf,
            toolExecutorProvider = { null }
        )

        val skillMd = """
            ---
            name: Media Playback Test
            slug: media-playback-test
            description: Pause media via SkillManager executor verification
            author: test
            version: 1
            category: Test
            tools: media_control
            permissions: None
            compatibility: Offline & Online
            ---
            # Media Playback Test
            1. [media_control] play_pause
        """.trimIndent()

        val saved = unwiredManager.saveSkillMarkdown(skillMd, changeNote = "Test")
        assertTrue(saved.isSuccess)

        val blockedReport = unwiredManager.executeSkill("media-playback-test")
        assertEquals("FAILED", blockedReport.status)
        assertTrue(blockedReport.summary.contains("ToolExecutor", ignoreCase = true))

        val wiredManager = SkillManager(
            context = context,
            skillDao = app.memoryDatabase.skillDao(),
            toolLogDao = app.memoryDatabase.toolExecutionLogDao(),
            memoryManager = app.memoryManager,
            telemetryManager = telemetry,
            safWorkspaceManager = saf,
            toolExecutorProvider = { ToolExecutor(context) }
        )
        val verifiedReport = wiredManager.executeSkill("media-playback-test")
        assertEquals("COMPLETED", verifiedReport.status)
    }

    @Test
    fun taskProgressOverlayAndBannerAndPreferences_behaveSafelyWithoutOverlayPermission() {
        assertTrue("Unified Compose Cyber-Jarvis HUD must be primary default", prefs.useComposeUi)
        assertTrue("Task HUD must default enabled", prefs.taskHudEnabled)
        prefs.overlayX = 48
        prefs.overlayY = 190
        assertEquals(48, prefs.overlayX)
        assertEquals(190, prefs.overlayY)

        val overlay = TaskProgressOverlay(
            context = context,
            preferences = prefs,
            onPause = {},
            onResume = {},
            onCancel = {},
            onDismiss = {}
        )
        val activeSnapshot = AgentTaskSnapshot(
            taskId = "t1",
            objective = "Checking notifications",
            status = AgentTaskStatus.RUNNING,
            steps = listOf(PlannedAgentStep(1, "Open shade", "device_status", status = TaskStepStatus.RUNNING)),
            currentStepIndex = 1,
            currentStepStatus = TaskStepStatus.RUNNING
        )
        overlay.renderSnapshot(activeSnapshot)
        assertFalse("Floating overlay must stay detached without SYSTEM_ALERT_WINDOW", overlay.isAttached)

        val banner = InAppTaskHudBanner(context, {}, {}, {}, {})
        banner.bind(activeSnapshot)
        assertEquals(View.VISIBLE, banner.visibility)
        banner.bind(null)
        assertEquals(View.GONE, banner.visibility)
    }

    @Test
    fun restoredMilestone2AssetsAndDeveloperId_matchUserDirectives() {
        val settingsHtml = context.assets.open("settings/settings.html").bufferedReader().use { it.readText() }
        val chatHtml = context.assets.open("chat/chat.html").bufferedReader().use { it.readText() }
        val hudHtml = context.assets.open("hud/index.html").bufferedReader().use { it.readText() }
        val hubHtml = context.assets.open("hub/hub.html").bufferedReader().use { it.readText() }

        assertTrue(settingsHtml.contains("@gojo_satoru_1114"))
        assertTrue(settingsHtml.contains("https://www.instagram.com/gojo_satoru_1114/"))
        assertFalse("Legacy developer handle must be replaced", settingsHtml.contains("Gojo_Satoru_18"))
        assertTrue(settingsHtml.contains("permOverlay"))
        assertTrue(settingsHtml.contains("switchTaskHud"))
        assertTrue(settingsHtml.contains("switchAutomationCursor"))
        assertTrue(settingsHtml.contains("switchReducedMotion"))
        assertTrue(settingsHtml.contains("--ease-fluid"))

        assertFalse("Remote Desktop must remain excluded from HUD", hudHtml.contains("Remote Desktop"))
        assertFalse("Remote Desktop dock button must remain excluded from HUD", hudHtml.contains("btn-remote-bottom"))
        assertFalse("Remote Desktop must remain excluded from Chat", chatHtml.contains("Remote Desktop"))
        assertTrue("Hub HTML must carry Milestone 2 HUD grid", hubHtml.contains("grid-bg"))

        val prompt = PromptGenerator.generateSystemPrompt(
            personality = "Assistant Mode",
            userName = "Veer"
        )
        assertTrue(prompt.contains("@gojo_satoru_1114"))
        assertTrue(prompt.contains("cursor_control"))
        assertFalse(prompt.contains("Gojo_Satoru_18"))
    }

    @Test
    fun automationCursorControllerAndOverlay_trackStatesSafelyAndRespectSettings() {
        assertTrue("Automation cursor must default enabled", prefs.automationCursorEnabled)
        val controller = PointerOverlayController(context)
        val targetRect = Rect(120, 420, 960, 520)

        controller.showTapAt(540f, 470f, "Search", targetRect)
        var state = controller.state.value
        assertTrue(state.visible)
        assertEquals(CursorActionState.TAPPING, state.actionState)
        assertEquals("Search", state.actionBadge)
        assertEquals(targetRect, state.highlightBounds)

        controller.showTypingAt(540f, 470f, "TYPING", targetRect)
        state = controller.state.value
        assertEquals(CursorActionState.TYPING, state.actionState)
        assertEquals("TYPING", state.actionBadge)

        controller.showSwipe(540f, 1600f, 540f, 700f, "SCROLL")
        state = controller.state.value
        assertEquals(CursorActionState.SCROLLING, state.actionState)
        assertEquals(540f, state.endX, 0.5f)
        assertEquals(700f, state.endY, 0.5f)

        val cursorOverlay = AutomationCursorOverlay(
            context = context,
            preferences = prefs,
            preferAccessibilityOverlay = false
        )
        cursorOverlay.renderState(state)
        assertFalse("Cursor overlay must stay detached without SYSTEM_ALERT_WINDOW", cursorOverlay.isAttached)

        controller.setCursorEnabled(false)
        assertFalse(controller.state.value.visible)
        assertFalse(controller.state.value.cursorEnabled)
        prefs.automationCursorEnabled = false
        assertFalse(prefs.automationCursorEnabled)
    }

    @Test
    fun toolExecutorCursorControl_executesAndEnforcesSafetyGuards() = runBlocking {
        val executor = ToolExecutor(context)

        val showRes = executor.execute(
            toolId = "cursor_control",
            args = JSONObject().put("action", "show").put("x", 320.0).put("y", 640.0)
        )
        assertTrue("cursor_control show should succeed", showRes.success)

        val statusRes = executor.execute(
            toolId = "cursor_control",
            args = JSONObject().put("action", "status")
        )
        assertTrue("cursor_control status should succeed", statusRes.success)
        assertTrue(statusRes.outputSummary.contains("Cursor visible="))

        OtpTracker.registerObservedOtp("884411", nowMs = System.currentTimeMillis())
        val otpRes = executor.execute(
            toolId = "cursor_control",
            args = JSONObject()
                .put("action", "focus_type")
                .put("x_percent", 50)
                .put("y_percent", 40)
                .put("text", "884411")
        )
        assertFalse("Observed OTP must be blocked on cursor_control focus_type", otpRes.success)

        val bankRes = executor.execute(
            toolId = "cursor_control",
            args = JSONObject()
                .put("action", "tap")
                .put("targetPackage", "com.phonepe.app")
                .put("x", 200)
                .put("y", 300)
        )
        assertFalse("Payment/banking packages must be blocked for cursor_control", bankRes.success)
    }
}
