package heading.ai.ztra

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.automation.accessibility.AccessibilityCommandBridge
import heading.ai.ztra.automation.device.AutoClickerConfig
import heading.ai.ztra.automation.device.AutoClickerStatus
import heading.ai.ztra.automation.device.ControlledAutoClicker
import heading.ai.ztra.automation.device.CursorActionState
import heading.ai.ztra.automation.device.PointerOverlayController
import heading.ai.ztra.automation.task.BackgroundTaskStatus
import heading.ai.ztra.automation.task.HeadingBackgroundTaskManager
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.device.DeviceTelemetryManager
import heading.ai.ztra.device.HardwareCapabilityRegistry
import heading.ai.ztra.offline.HeadingFileShareManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CursorAutomationSafetyTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun pointerOverlayController_transitionsThroughLaptopStyleCursorStates() {
        val controller = PointerOverlayController(context)
        controller.showPointer(240f, 480f, "CURSOR")
        assertTrue(controller.state.value.visible)
        assertEquals(CursorActionState.MOVING, controller.state.value.actionState)

        val inputRect = Rect(80, 420, 620, 500)
        controller.showTypingAt(350f, 460f, "TYPING", inputRect)
        assertEquals(CursorActionState.TYPING, controller.state.value.actionState)
        assertEquals(inputRect, controller.state.value.highlightBounds)

        controller.showSwipe(300f, 900f, 300f, 420f, "SCROLL DOWN")
        assertEquals(CursorActionState.SCROLLING, controller.state.value.actionState)
        assertEquals(420f, controller.state.value.endY, 0.1f)

        controller.showBlockedAt(350f, 460f, "BLOCKED", inputRect)
        assertEquals(CursorActionState.BLOCKED, controller.state.value.actionState)

        controller.hidePointer()
        assertFalse(controller.state.value.visible)
        assertEquals(CursorActionState.IDLE, controller.state.value.actionState)
    }

    @Test
    fun accessibilityCommandBridge_blocksSensitiveFieldsWithoutFalseBlockingNormalInputs() {
        assertTrue(AccessibilityCommandBridge.isSensitiveNodeDescriptor(isPassword = true))
        assertTrue(AccessibilityCommandBridge.isSensitiveNodeDescriptor(false, viewId = "com.example:id/upi_pin_input"))
        assertTrue(AccessibilityCommandBridge.isSensitiveNodeDescriptor(false, contentDescription = "Enter 6 digit OTP"))
        assertTrue(AccessibilityCommandBridge.isSensitiveNodeDescriptor(false, hintText = "Credit Card CVV"))

        assertFalse(AccessibilityCommandBridge.isSensitiveNodeDescriptor(false, viewId = "com.example:id/shopping_search", hintText = "Search products"))
        assertFalse(AccessibilityCommandBridge.isSensitiveNodeDescriptor(false, viewId = "com.example:id/country_spinner"))

        val safeNode = AccessibilityNodeInfo.obtain().apply {
            isPassword = false
            viewIdResourceName = "com.example:id/message_box"
            contentDescription = "Type message"
        }
        assertFalse(AccessibilityCommandBridge.isSecureOrSensitiveNode(safeNode))
        safeNode.recycle()

        val passwordNode = AccessibilityNodeInfo.obtain().apply {
            isPassword = true
            viewIdResourceName = "com.example:id/login_pass"
        }
        assertTrue(AccessibilityCommandBridge.isSecureOrSensitiveNode(passwordNode))
        passwordNode.recycle()

        val unauthorized = AccessibilityCommandBridge.authorizeAndDispatchType("invalid-token", "hello")
        assertFalse(unauthorized.success)
        assertEquals("UNAUTHORIZED_CALLER", unauthorized.failureCode)
    }

    @Test
    fun controlledAutoClicker_enforcesBoundsAndSafetyPackages() {
        val clicker = ControlledAutoClicker(
            dispatchTap = { _, _ -> true },
            foregroundPackageProvider = { "com.android.chrome" }
        )

        val unconfirmed = clicker.start(
            AutoClickerConfig(100f, 100f, intervalMs = 200L, maxRepeats = 3, maxDurationMs = 5000L),
            userConfirmed = false
        )
        assertTrue(unconfirmed.isFailure)

        val tooFast = clicker.validateConfig(
            AutoClickerConfig(100f, 100f, intervalMs = 50L, maxRepeats = 3, maxDurationMs = 5000L)
        )
        assertTrue(tooFast.isFailure)

        val blockedBank = clicker.validateConfig(
            AutoClickerConfig(100f, 100f, intervalMs = 200L, maxRepeats = 3, maxDurationMs = 5000L, targetPackage = "com.phonepe.app")
        )
        assertTrue(blockedBank.isFailure)

        val validStart = clicker.start(
            AutoClickerConfig(120f, 220f, intervalMs = 150L, maxRepeats = 2, maxDurationMs = 5000L),
            userConfirmed = true
        )
        assertTrue(validStart.isSuccess)
        assertEquals(AutoClickerStatus.RUNNING, clicker.state.value.status)

        clicker.emergencyStop("Stopped in test")
        assertEquals(AutoClickerStatus.STOPPED, clicker.state.value.status)
        assertFalse(clicker.state.value.activeIndicatorVisible)
    }

    @Test
    fun hardwareRegistryTelemetryAndFileShare_executeWithoutCrashesInRobolectric() {
        val report = HardwareCapabilityRegistry(context).inspectCapabilities()
        assertTrue(report.sdkInt > 0)
        assertTrue(report.manufacturer.isNotBlank())

        val telemetry = DeviceTelemetryManager(context)
        assertNotNull(telemetry.getHardwareMetrics())
        assertNotNull(telemetry.getUsbDevices())

        val prefs = AppPreferences(context)
        val shareManager = HeadingFileShareManager(context, prefs)
        val traversal = shareManager.createScopedExportFile("../escape.txt", "blocked")
        assertTrue(traversal.isFailure)
        val validExport = shareManager.createScopedExportFile("diagnostic_report.md", "# Status\nOK")
        assertTrue(validExport.isSuccess)

        val taskMgr = HeadingBackgroundTaskManager(context)
        val scheduled = taskMgr.enqueueWorkManagerTask("Test Background Check", delaySeconds = 5L)
        assertNotNull(scheduled.taskId)
        assertTrue(taskMgr.cancelBackgroundTask(scheduled.taskId))
        val afterCancel = taskMgr.tasks.value.firstOrNull { it.taskId == scheduled.taskId }
        assertEquals(BackgroundTaskStatus.CANCELLED, afterCancel?.status)
    }
}
