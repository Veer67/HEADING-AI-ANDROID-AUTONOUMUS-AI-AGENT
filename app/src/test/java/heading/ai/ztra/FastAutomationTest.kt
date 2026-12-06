package heading.ai.ztra

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.agent.AgentOrchestrator
import heading.ai.ztra.agent.AgentTaskStatus
import heading.ai.ztra.agent.ExecutionVerifier
import heading.ai.ztra.agent.PlannedAgentStep
import heading.ai.ztra.agent.ToolDispatchResult
import heading.ai.ztra.agent.ToolExecutor
import heading.ai.ztra.automation.safety.OtpTracker
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.network.provider.ProviderRouter
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FastAutomationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("heading_task_execution", Context.MODE_PRIVATE).edit().clear().commit()
        AppPreferences(context).automationCursorEnabled = false
        OtpTracker.clearAll()
        ProviderRouter.instance.setNetworkMode(NetworkMode.ONLINE_ALLOWED)
    }

    @After
    fun tearDown() {
        OtpTracker.clearAll()
    }

    @Test
    fun executionVerifier_fastPathSkipsRedundantSleepsWhilePreservingVerification() = runBlocking {
        val verifier = ExecutionVerifier()

        // 1. UI step with verified dispatch evidence should verify immediately without a fixed 280ms delay
        val uiStep = PlannedAgentStep(
            stepIndex = 1,
            title = "Tap Submit",
            toolId = "device_tap",
            args = JSONObject().put("target", "Submit")
        )
        val verifiedDispatch = ToolDispatchResult(
            success = true,
            verified = true,
            outputSummary = "Tapped Submit",
            evidence = "Tapped Submit at (540,1200)",
            targetPackage = "com.example.app"
        )

        val t0 = System.currentTimeMillis()
        val result = verifier.verifyStep(uiStep, verifiedDispatch, previousSignature = "com.example.app|Main|10|abc123")
        val elapsedMs = System.currentTimeMillis() - t0

        assertTrue("Verified dispatch with evidence must pass verification", result.verified)
        assertTrue("Verified UI step should not incur old 280ms+ fixed sleep (took ${elapsedMs}ms)", elapsedMs < 240L)

        // 2. launch_app without AccessibilityService attached must return immediately without 450ms wait
        val launchStep = PlannedAgentStep(
            stepIndex = 2,
            title = "Open Settings",
            toolId = "launch_app",
            args = JSONObject().put("packageName", "com.android.settings")
        )
        val t1 = System.currentTimeMillis()
        val launchRes = verifier.verifyStep(
            launchStep,
            ToolDispatchResult(success = true, verified = true, outputSummary = "Launched Settings"),
            previousSignature = ""
        )
        val launchElapsedMs = System.currentTimeMillis() - t1

        assertTrue(launchRes.verified)
        assertTrue("launch_app without live accessibility should avoid fixed 450ms wait (took ${launchElapsedMs}ms)", launchElapsedMs < 250L)
    }

    @Test
    fun agentOrchestrator_runsMultiStepPipelineQuicklyAndStillEnforcesSafetyGuards() = runBlocking {
        val executor = ToolExecutor(context)
        val orchestrator = AgentOrchestrator(toolExecutor = executor)

        val steps = (1..5).map { idx ->
            PlannedAgentStep(
                stepIndex = idx,
                title = "Fast telemetry step #$idx",
                toolId = "device_status",
                expectedVerification = "Return battery and memory metrics"
            )
        }

        val startMs = System.currentTimeMillis()
        val report = orchestrator.runObjective(
            objective = "Run 5-step health check",
            explicitSteps = steps
        )
        val elapsedMs = System.currentTimeMillis() - startMs

        assertEquals("Completed", report.finalOutcome)
        assertEquals(5, report.verifiedActions.size)
        assertEquals(AgentTaskStatus.COMPLETED, orchestrator.taskSnapshot.value?.status)
        assertTrue("5 sequential verified steps should finish fast without multi-100ms sleeps (took ${elapsedMs}ms)", elapsedMs < 1_500L)

        // Safety checks must still block restricted payment/OTP actions immediately
        val blockedPayment = executor.execute(
            toolId = "browser_open",
            args = JSONObject().put("url", "upi://pay?pa=merchant@bank"),
            allowInteractiveConfirmation = false
        )
        assertFalse("Payment URI must stay blocked in fast mode", blockedPayment.success)
    }

    @Test
    fun taskExecutionStore_updatesStateFlowSynchronouslyForRapidSteps() {
        val store = TaskExecutionStore(context)
        store.startOrResume("Quick multi-step workflow")
        store.savePlan(
            goal = "Quick multi-step workflow",
            steps = listOf("Open Settings", "Tap Network", "Toggle Wi-Fi")
        )

        assertEquals(3, store.stateFlow.value?.remainingSteps?.size)
        store.recordAction("open_app", success = true, result = "Opened Settings", screenSummary = "Settings home")
        store.completeStep(1, "Settings opened")

        val state = store.stateFlow.value
        assertEquals(1, state?.completedSteps?.size)
        assertEquals(2, state?.remainingSteps?.size)
        assertEquals("Tap Network", state?.remainingSteps?.firstOrNull())
    }
}
