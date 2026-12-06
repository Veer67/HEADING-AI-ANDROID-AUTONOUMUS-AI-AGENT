package heading.ai.ztra

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import heading.ai.ztra.agent.ToolExecutor
import heading.ai.ztra.automation.accessibility.AccessibilityBridgeStatus
import heading.ai.ztra.automation.accessibility.AccessibilityCommandBridge
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.automation.task.BackgroundTaskItem
import heading.ai.ztra.automation.task.BackgroundTaskStatus
import heading.ai.ztra.automation.task.HeadingBackgroundTaskManager
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.device.HardwareCapabilityRegistry
import heading.ai.ztra.offline.HeadingFileShareManager
import heading.ai.ztra.security.SecretStorage
import heading.ai.ztra.ui.compose.DeviceIntelligenceScreen
import heading.ai.ztra.ui.compose.HeadingAppExtensions
import heading.ai.ztra.ui.compose.PermissionStatusItem
import heading.ai.ztra.ui.compose.PermissionsPrivacyScreen
import heading.ai.ztra.ui.compose.TasksAndSafetyScreen
import heading.ai.ztra.ui.theme.HeadingMaterialTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class AdvancedInteractionUpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var prefs: AppPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = AppPreferences(context)
        context.getSharedPreferences("heading_background_tasks", Context.MODE_PRIVATE).edit().clear().commit()
        runCatching {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
        prefs.automationCursorEnabled = true
        prefs.shareRequireConfirmation = true
        prefs.shareAllowMultipleFiles = true
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("heading_background_tasks", Context.MODE_PRIVATE).edit().clear().commit()
        AccessibilityCommandBridge.markServiceConnected(false)
    }

    // -------------------------------------------------------------------------
    // 1. AccessibilityCommandBridge & Direct Text Input Guards
    // -------------------------------------------------------------------------

    @Test
    fun accessibilityBridge_validatesTokens_andBlocksSensitiveOrDisabledTargets() {
        val validToken = AccessibilityCommandBridge.issueAuthorizedToken()
        assertTrue(AccessibilityCommandBridge.isTokenValid(validToken))
        assertFalse(AccessibilityCommandBridge.isTokenValid("forged-token"))
        assertFalse(AccessibilityCommandBridge.isTokenValid(null))

        val unauthorized = AccessibilityCommandBridge.authorizeAndDispatchType(
            token = "forged-token",
            text = "Hello"
        )
        assertFalse(unauthorized.success)
        assertEquals("UNAUTHORIZED_CALLER", unauthorized.failureCode)

        val disabledService = AccessibilityCommandBridge.authorizeAndDispatchType(
            token = validToken,
            text = "Search notes"
        )
        assertFalse(disabledService.success)
        assertEquals("SERVICE_DISABLED", disabledService.failureCode)

        AccessibilityCommandBridge.markServiceConnected(true)
        assertTrue(AccessibilityCommandBridge.status.value.connected)
        AccessibilityCommandBridge.markServiceConnected(false)
        assertFalse(AccessibilityCommandBridge.status.value.connected)
    }

    @Test
    fun accessibilityBridge_detectsPasswordOtpAndCardNodes_whileAllowingNormalSearchFields() {
        val pwdNode = AccessibilityNodeInfo().apply {
            isPassword = true
            isEditable = true
        }
        assertTrue(AccessibilityCommandBridge.isSecureOrSensitiveNode(pwdNode))

        val otpNode = AccessibilityNodeInfo().apply {
            isEditable = true
            viewIdResourceName = "com.example.app:id/otp_code_input"
        }
        assertTrue(AccessibilityCommandBridge.isSecureOrSensitiveNode(otpNode))

        val cvvNode = AccessibilityNodeInfo().apply {
            isEditable = true
            contentDescription = "Card CVV security code"
        }
        assertTrue(AccessibilityCommandBridge.isSecureOrSensitiveNode(cvvNode))

        val searchNode = AccessibilityNodeInfo().apply {
            isEditable = true
            viewIdResourceName = "com.example.notes:id/search_query"
            contentDescription = "Search notes"
        }
        assertFalse(AccessibilityCommandBridge.isSecureOrSensitiveNode(searchNode))
        assertEquals("Search notes", AccessibilityCommandBridge.describeNodeLabel(searchNode))
    }

    // -------------------------------------------------------------------------
    // 2. Scoped FileProvider & Android Sharesheet Integration
    // -------------------------------------------------------------------------

    @Test
    fun fileShareManager_enforcesScopedExports_blocksTraversalAndRawFiles_andBuildsShareIntents() {
        val manager = HeadingFileShareManager(context, prefs)

        // Path traversal blocked
        val traversal = manager.createScopedExportFile("../escape.txt", "bad")
        assertTrue("Path traversal must fail", traversal.isFailure)

        // Missing file blocked
        val missing = manager.prepareShareUris(localFileNames = listOf("does_not_exist.pdf"))
        assertTrue("Nonexistent local file must fail", missing.isFailure)

        // Raw file:// outside scoped exports blocked
        val rawExternal = manager.prepareShareUris(uriStrings = listOf("file:///sdcard/Download/private.pdf"))
        assertTrue("External file:// path must be rejected", rawExternal.isFailure)

        // Unsupported scheme blocked
        val httpScheme = manager.prepareShareUris(uriStrings = listOf("https://example.com/doc.pdf"))
        assertTrue("Non-content scheme must be rejected", httpScheme.isFailure)

        // Valid generated markdown export -> FileProvider content URI + text/markdown MIME
        val prepared = manager.prepareShareUris(
            generatedFileName = "summary_notes.md",
            generatedContent = "# HEADING Report\nEverything verified."
        )
        assertTrue("Scoped export preparation must succeed", prepared.isSuccess)
        val (uris, mime) = prepared.getOrThrow()
        assertEquals(1, uris.size)
        assertEquals("content", uris.first().scheme)
        assertEquals(manager.getFileProviderAuthority(), uris.first().authority)
        assertEquals("text/markdown", mime)

        // Multiple-file MIME unification + preference toggle check
        val createdTxt = manager.createScopedExportFile("log.txt", "line 1").getOrThrow()
        val multiRes = manager.prepareShareUris(localFileNames = listOf("summary_notes.md", createdTxt.name))
        assertTrue(multiRes.isSuccess)
        assertEquals(2, multiRes.getOrThrow().first.size)
        assertEquals("text/*", multiRes.getOrThrow().second)

        prefs.shareAllowMultipleFiles = false
        val multiBlocked = manager.prepareShareUris(localFileNames = listOf("summary_notes.md", createdTxt.name))
        assertTrue("Multiple files must respect shareAllowMultipleFiles=false", multiBlocked.isFailure)
        prefs.shareAllowMultipleFiles = true

        // Without any installed target activity for SEND, reports graceful unavailability
        val noTargets = manager.launchShareSheet(localFileNames = listOf("summary_notes.md"), launchChooser = true)
        assertFalse(noTargets.success)
        assertEquals(0, noTargets.resolverCount)

        // Register a mock target activity on ShadowPackageManager for ACTION_SEND and ACTION_SEND_MULTIPLE
        val shadowPm = Shadows.shadowOf(context.packageManager)
        val receiverComponent = ComponentName(context.packageName, "heading.ai.ztra.TestShareReceiver")
        shadowPm.addOrUpdateActivity(
            android.content.pm.ActivityInfo().apply {
                packageName = receiverComponent.packageName
                name = receiverComponent.className
                exported = true
            }
        )
        val singleFilter = IntentFilter(Intent.ACTION_SEND).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataType("*/*")
        }
        val multiFilter = IntentFilter(Intent.ACTION_SEND_MULTIPLE).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataType("*/*")
        }
        shadowPm.addIntentFilterForActivity(receiverComponent, singleFilter)
        shadowPm.addIntentFilterForActivity(receiverComponent, multiFilter)

        val singleShare = manager.launchShareSheet(
            localFileNames = listOf("summary_notes.md"),
            subject = "Notes",
            launchChooser = false
        )
        assertTrue("Single share should succeed when target app exists: ${singleShare.message}", singleShare.success)
        assertEquals(1, singleShare.sharedCount)

        val multiShare = manager.launchShareSheet(
            localFileNames = listOf("summary_notes.md", createdTxt.name),
            launchChooser = false
        )
        assertTrue("Multi share should succeed when target app exists: ${multiShare.message}", multiShare.success)
        assertEquals(2, multiShare.sharedCount)
    }

    // -------------------------------------------------------------------------
    // 3. WorkManager + AlarmManager Background Task Persistence & Reconciliation
    // -------------------------------------------------------------------------

    @Test
    fun backgroundTaskManager_schedulesWorkAndAlarms_andReconcilesAfterProcessDeath() {
        val manager = HeadingBackgroundTaskManager(context)

        val wmItem = manager.enqueueWorkManagerTask(
            title = "Runtime Snapshot",
            taskType = "health_snapshot",
            delaySeconds = 0L
        )
        assertEquals(BackgroundTaskStatus.ENQUEUED, wmItem.status)
        assertTrue(wmItem.workUuid.isNotBlank())

        val alarmItem = manager.scheduleTimedTask(
            title = "Standup Ping",
            taskType = "reminder_notify",
            triggerDelayMs = 15_000L
        )
        assertEquals(BackgroundTaskStatus.SCHEDULED_ALARM, alarmItem.status)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val nextAlarm = Shadows.shadowOf(alarmManager).nextScheduledAlarm
        assertTrue("AlarmManager should hold scheduled broadcast", nextAlarm != null)

        // Simulate alarm firing -> transitions alarm record to RUNNING & dispatches WorkManager job
        manager.onAlarmFired(alarmItem.taskId, alarmItem.title, alarmItem.taskType, "{}")
        val fired = manager.tasks.value.first { it.taskId == alarmItem.taskId }
        assertEquals(BackgroundTaskStatus.RUNNING, fired.status)
        assertTrue(manager.tasks.value.any { it.taskId.startsWith("bgw-") && it.title == alarmItem.title })

        // Cancel WorkManager task
        assertTrue(manager.cancelBackgroundTask(wmItem.taskId))
        assertEquals(
            BackgroundTaskStatus.CANCELLED,
            manager.tasks.value.first { it.taskId == wmItem.taskId }.status
        )

        // Seed stale RUNNING + overdue SCHEDULED_ALARM directly to simulate process death
        val staleJson = JSONArray().apply {
            put(JSONObject().apply {
                put("taskId", "bgw-stale")
                put("title", "Interrupted Job")
                put("taskType", "health_snapshot")
                put("scheduler", "WorkManager")
                put("status", BackgroundTaskStatus.RUNNING.name)
                put("scheduledForMs", System.currentTimeMillis() - 10_000L)
                put("summary", "Running before crash")
                put("workUuid", "")
                put("payloadJson", "{}")
                put("updatedAtMs", System.currentTimeMillis() - 10_000L)
            })
            put(JSONObject().apply {
                put("taskId", "bga-missed")
                put("title", "Missed Alarm")
                put("taskType", "reminder_notify")
                put("scheduler", "AlarmManager")
                put("status", BackgroundTaskStatus.SCHEDULED_ALARM.name)
                put("scheduledForMs", System.currentTimeMillis() - 300_000L)
                put("summary", "Overdue")
                put("workUuid", "")
                put("payloadJson", "{}")
                put("updatedAtMs", System.currentTimeMillis() - 300_000L)
            })
        }
        context.getSharedPreferences("heading_background_tasks", Context.MODE_PRIVATE)
            .edit().putString("bg_tasks_v1", staleJson.toString()).commit()

        val reconciled = manager.reconcilePendingTasks()
        assertEquals(BackgroundTaskStatus.INTERRUPTED, reconciled.first { it.taskId == "bgw-stale" }.status)
        assertEquals(BackgroundTaskStatus.INTERRUPTED, reconciled.first { it.taskId == "bga-missed" }.status)
    }

    // -------------------------------------------------------------------------
    // 4. Hardware Capability Registry, SecretStorage & Agent Core Tools
    // -------------------------------------------------------------------------

    @Test
    fun hardwareRegistry_andSecretStorage_auditAndEncryptProperly() {
        val secretStorage = SecretStorage(context)
        secretStorage.putSecureString("test_token", "sk-heading-secret-1234")
        assertEquals("sk-heading-secret-1234", secretStorage.getSecureString("test_token"))
        secretStorage.removeSecureKey("test_token")
        assertEquals("", secretStorage.getSecureString("test_token"))

        val registry = HardwareCapabilityRegistry(context, secretStorage)
        val report = registry.inspectCapabilities()
        assertTrue(report.sdkInt >= 26)
        assertTrue(registry.toSummaryString("all").contains("SDK"))
        val json = registry.toJson("all")
        assertTrue(json.has("cameras"))
        assertTrue(json.has("sensors"))
        assertTrue(json.has("hardwareKeystoreActive"))
    }

    @Test
    fun toolExecutor_andRegistry_validateSchemas_andRespectCursorAndShareGuards() = runBlocking {
        val requiredIds = listOf(
            "device_type_text", "move_cursor", "click_cursor",
            "share_file", "start_background_task", "hardware_capabilities"
        )
        requiredIds.forEach { id ->
            assertTrue("ToolRegistry missing $id", HeadingToolRegistry.registeredTools.any { it.toolId == id })
            assertTrue("SafetyPolicyEngine missing $id", SafetyPolicyEngine.toolCatalog.any { it.toolId == id })
        }

        // Validation guards
        assertFalse(SafetyPolicyEngine.validateToolArguments("share_file", JSONObject()).first)
        assertFalse(SafetyPolicyEngine.validateToolArguments("move_cursor", JSONObject()).first)
        assertTrue(
            SafetyPolicyEngine.validateToolArguments(
                "move_cursor",
                JSONObject().put("x", 100).put("y", 200)
            ).first
        )

        val executor = ToolExecutor(context)

        val hwResult = executor.execute("hardware_capabilities", JSONObject().put("category", "all"))
        assertTrue(hwResult.success)
        assertTrue(hwResult.outputSummary.contains("SDK"))

        val bgResult = executor.execute(
            "start_background_task",
            JSONObject().put("title", "Agent Scheduled Audit").put("taskType", "health_snapshot")
        )
        assertTrue(bgResult.success)
        assertTrue(bgResult.outputSummary.contains("Agent Scheduled Audit"))

        // Virtual cursor disabled -> move_cursor fails cleanly without interference
        prefs.automationCursorEnabled = false
        val blockedCursor = executor.execute(
            "move_cursor",
            JSONObject().put("x", 320).put("y", 640),
            allowInteractiveConfirmation = false
        )
        assertFalse(blockedCursor.success)
        assertTrue(blockedCursor.outputSummary.contains("disabled", ignoreCase = true))
        prefs.automationCursorEnabled = true

        // Share requires confirmation when enabled
        prefs.shareRequireConfirmation = true
        val confirmNeeded = executor.execute(
            "share_file",
            JSONObject().put("generatedFileName", "note.txt").put("generatedContent", "hello"),
            allowInteractiveConfirmation = false
        )
        assertFalse(confirmNeeded.success)
        assertTrue(confirmNeeded.requiresConfirmation)
    }

    // -------------------------------------------------------------------------
    // 5. Jetpack Compose UI Integration (Cursor Panel, A11y Onboarding, Sharing, Hardware)
    // -------------------------------------------------------------------------

    @Test
    fun tasksAndSafetyScreen_displaysVirtualCursorPanel_backgroundQueue_andAccessibilityOnboarding() {
        var cursorToggledTo: Boolean? = null
        var queuedTitle: String? = null
        var explainedMarked = false

        composeRule.setContent {
            HeadingMaterialTheme {
                TasksAndSafetyScreen(
                    activeTaskState = null,
                    accessibilityEnabled = false,
                    networkMode = NetworkMode.ONLINE_ALLOWED,
                    onChangeNetworkMode = {},
                    onResumeTask = {},
                    onCancelTask = {},
                    onOpenAccessibilitySettings = {},
                    onNavigate = {},
                    onLaunchTaskPrompt = {},
                    onBack = {},
                    onOpenVoiceOverlay = {},
                    extensions = HeadingAppExtensions(
                        cursorEnabled = true,
                        cursorUseAccessibilityOverlay = true,
                        cursorPositionLabel = "Pointer positioned at (540, 960)",
                        onToggleCursorEnabled = { cursorToggledTo = it },
                        onQueueBackgroundTask = { title, _, _, _ -> queuedTitle = title },
                        backgroundTasks = listOf(
                            BackgroundTaskItem(
                                taskId = "bgw-101",
                                title = "Nightly Health Audit",
                                taskType = "health_snapshot",
                                scheduler = "WorkManager",
                                status = BackgroundTaskStatus.ENQUEUED,
                                summary = "Queued in WorkManager"
                            )
                        ),
                        onMarkAccessibilityExplained = { explainedMarked = true }
                    )
                )
            }
        }

        composeRule.waitForIdle()

        composeRule.onNodeWithTag("virtual_cursor_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_virtual_cursor").performScrollTo().performClick()
        assertEquals(false, cursorToggledTo)

        composeRule.onNodeWithTag("background_tasks_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("bg_queue_health_btn").performScrollTo().performClick()
        assertEquals("Device Health Snapshot", queuedTitle)

        composeRule.onNodeWithTag("tasks_a11y_onboarding_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a11y_onboarding_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("a11y_onboarding_open_settings").performClick()
        assertTrue(explainedMarked)
    }

    @Test
    fun permissionsAndDeviceIntelScreens_renderBridgeSharingAndHardwareCapabilityAudit() {
        val hwReport = HardwareCapabilityRegistry(context).inspectCapabilities()
        var shareSampleTriggered = false
        var multiShareToggled: Boolean? = null

        composeRule.setContent {
            HeadingMaterialTheme {
                PermissionsPrivacyScreen(
                    permissions = listOf(
                        PermissionStatusItem(
                            title = "Accessibility",
                            subtitle = "Optional automation",
                            granted = true,
                            enables = "UI clicks & non-sensitive text",
                            doesNotEnable = "Passwords or OTPs",
                            iconKey = "accessibility",
                            actionLabel = "Open",
                            onAction = {}
                        )
                    ),
                    isScreenSharing = false,
                    reducedMotion = false,
                    offlineOnlyMode = false,
                    onStopScreenSharing = {},
                    onToggleReducedMotion = {},
                    onToggleOfflineOnly = {},
                    onOpenScreenAwareness = {},
                    onBack = {},
                    onOpenVoiceOverlay = {},
                    extensions = HeadingAppExtensions(
                        accessibilityBridgeStatus = AccessibilityBridgeStatus(
                            connected = true,
                            activePackage = "com.example.notes",
                            focusedFieldLabel = "Title",
                            editableFieldCount = 2
                        ),
                        shareRequireConfirmation = true,
                        shareAllowMultipleFiles = true,
                        shareProviderAuthority = "heading.ai.ztra.fileprovider",
                        onToggleShareAllowMultiple = { multiShareToggled = it },
                        onShareSampleExport = { shareSampleTriggered = true },
                        hardwareCapabilityReport = hwReport
                    )
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("permissions_a11y_bridge_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("file_share_prefs_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_share_multiple").performScrollTo().performClick()
        assertEquals(false, multiShareToggled)

        composeRule.onNodeWithTag("test_share_export_btn").performScrollTo().performClick()
        assertTrue(shareSampleTriggered)

        composeRule.onNodeWithTag("permissions_a11y_onboarding_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("a11y_onboarding_dialog").assertIsDisplayed()
    }

    @Test
    fun deviceIntelligenceScreen_rendersHardwareCapabilityAuditCard() {
        val hwReport = HardwareCapabilityRegistry(context).inspectCapabilities()
        composeRule.setContent {
            HeadingMaterialTheme {
                DeviceIntelligenceScreen(
                    battery = null,
                    hardware = null,
                    network = null,
                    usb = null,
                    voskReady = true,
                    onMeasurePing = { 12L },
                    onOpenDiagnostics = {},
                    onBack = {},
                    onOpenVoiceOverlay = {},
                    extensions = HeadingAppExtensions(hardwareCapabilityReport = hwReport)
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hardware_capability_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Hardware Capability Audit [Measured]").assertIsDisplayed()
    }
}
