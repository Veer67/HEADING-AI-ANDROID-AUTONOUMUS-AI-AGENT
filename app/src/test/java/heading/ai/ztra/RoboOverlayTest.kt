package heading.ai.ztra

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.agent.AgentTaskSnapshot
import heading.ai.ztra.agent.AgentTaskStatus
import heading.ai.ztra.agent.PlannedAgentStep
import heading.ai.ztra.agent.TaskStepStatus
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.ui.agent.HeadingRoboView
import heading.ai.ztra.ui.agent.InAppTaskHudBanner
import heading.ai.ztra.ui.agent.RemainingStepKind
import heading.ai.ztra.ui.agent.RoboHudStateResolver
import heading.ai.ztra.ui.agent.RoboTaskSource
import heading.ai.ztra.ui.agent.RoboVisualMode
import heading.ai.ztra.ui.agent.TaskProgressOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoboOverlayTest {

    private lateinit var context: Context
    private lateinit var prefs: AppPreferences
    private lateinit var store: TaskExecutionStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("heading_task_execution", Context.MODE_PRIVATE).edit().clear().commit()
        prefs = AppPreferences(context)
        prefs.taskHudEnabled = true
        prefs.reducedMotion = false
        store = TaskExecutionStore(context)
    }

    @Test
    fun resolver_displaysOverlayRoboWhenHeadingIsOnAndHidesWhenOff() {
        val offState = RoboHudStateResolver.resolve(
            snapshot = null,
            storeState = null,
            isSessionOn = false,
            isStandby = false,
            conversationState = ConversationState.IDLE
        )
        assertFalse(offState.shouldDisplay)
        assertEquals(RoboVisualMode.IDLE, offState.mode)

        val listeningState = RoboHudStateResolver.resolve(
            snapshot = null,
            storeState = null,
            isSessionOn = true,
            isStandby = false,
            conversationState = ConversationState.LISTENING
        )
        assertTrue(listeningState.shouldDisplay)
        assertEquals(RoboVisualMode.LISTENING, listeningState.mode)
        assertEquals("ON", listeningState.badgeText)

        val standbyState = RoboHudStateResolver.resolve(
            snapshot = null,
            storeState = null,
            isSessionOn = false,
            isStandby = true,
            conversationState = ConversationState.IDLE
        )
        assertTrue(standbyState.shouldDisplay)
        assertEquals(RoboVisualMode.STANDBY, standbyState.mode)
        assertEquals("Zzz", standbyState.badgeText)
    }

    @Test
    fun resolver_andStoreStateFlow_trackExactRemainingSteps() {
        store.startOrResume("Book cab to airport")
        store.savePlan(
            goal = "Book cab to airport",
            steps = listOf("Open cab app", "Enter destination", "Select Auto", "Confirm ride")
        )
        store.recordAction("open_app", success = true, result = "Opened app", screenSummary = "Home screen visible")
        val (ok, _) = store.completeStep(1, "Home screen verified")
        assertTrue(ok)

        val liveStoreState = store.stateFlow.value
        assertNotNull(liveStoreState)
        assertEquals(1, liveStoreState?.completedSteps?.size)
        assertEquals(3, liveStoreState?.remainingSteps?.size)

        val uiState = RoboHudStateResolver.resolve(
            snapshot = null,
            storeState = liveStoreState,
            isSessionOn = true,
            isStandby = false,
            conversationState = ConversationState.THINKING
        )
        assertTrue(uiState.shouldDisplay)
        assertEquals(RoboTaskSource.EXECUTION_STORE, uiState.taskSource)
        assertEquals(1, uiState.completedCount)
        assertEquals(4, uiState.totalCount)
        assertEquals(3, uiState.remainingCount)
        assertEquals("3 left: Enter destination", uiState.remainingSummary)
        assertEquals("3", uiState.badgeText)
        assertEquals(listOf(2, 3, 4), uiState.remainingSteps.map { it.stepNumber })
        assertEquals(RemainingStepKind.ACTIVE, uiState.remainingSteps.first().kind)
    }

    @Test
    fun resolver_prioritizesOrchestratorSnapshotAndTracksRemaining() {
        val snapshot = AgentTaskSnapshot(
            taskId = "orch-1",
            objective = "Send status update",
            status = AgentTaskStatus.RUNNING,
            steps = listOf(
                PlannedAgentStep(1, "Open Messages", "open_app", status = TaskStepStatus.COMPLETED),
                PlannedAgentStep(2, "Type message", "type_text", status = TaskStepStatus.RUNNING),
                PlannedAgentStep(3, "Tap Send", "click", status = TaskStepStatus.PENDING)
            ),
            currentStepIndex = 2,
            currentStepStatus = TaskStepStatus.RUNNING
        )

        val uiState = RoboHudStateResolver.resolve(
            snapshot = snapshot,
            storeState = null,
            isSessionOn = true,
            isStandby = false,
            conversationState = ConversationState.LISTENING
        )
        assertEquals(RoboTaskSource.ORCHESTRATOR, uiState.taskSource)
        assertEquals(1, uiState.completedCount)
        assertEquals(2, uiState.remainingCount)
        assertEquals("2 left: Type message", uiState.remainingSummary)
        assertEquals(listOf(2, 3), uiState.remainingSteps.map { it.stepNumber })
    }

    @Test
    fun headingRoboView_andOverlayAndBanner_renderCleanlyAcrossStates() {
        val roboView = HeadingRoboView(context)
        roboView.measure(
            View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY)
        )
        roboView.layout(0, 0, 120, 120)

        val speakingState = RoboHudStateResolver.resolve(
            snapshot = null,
            storeState = null,
            isSessionOn = true,
            isStandby = false,
            conversationState = ConversationState.SPEAKING
        )
        roboView.updateVisualState(speakingState, audioLevel = 0.72f, isReducedMotion = true)
        assertEquals(RoboVisualMode.SPEAKING, roboView.visualMode)
        assertTrue(roboView.reducedMotion)

        val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        roboView.draw(Canvas(bmp))

        val overlay = TaskProgressOverlay(context, prefs, {}, {}, {}, {})
        overlay.renderState(
            snapshot = null,
            storeState = null,
            isSessionOn = true,
            isStandby = false,
            conversationState = ConversationState.LISTENING,
            audioLevel = 0.25f
        )
        assertFalse("Must not attach floating window without SYSTEM_ALERT_WINDOW", overlay.isAttached)
        assertEquals(RoboVisualMode.LISTENING, overlay.currentUiState?.mode)

        val banner = InAppTaskHudBanner(context, {}, {}, {}, {})
        banner.bindState(
            snapshot = null,
            storeState = null,
            isSessionOn = true,
            isStandby = false,
            conversationState = ConversationState.LISTENING
        )
        assertEquals(View.VISIBLE, banner.visibility)

        banner.bindState(
            snapshot = null,
            storeState = null,
            isSessionOn = false,
            isStandby = false,
            conversationState = ConversationState.IDLE
        )
        assertEquals(View.GONE, banner.visibility)
    }
}
