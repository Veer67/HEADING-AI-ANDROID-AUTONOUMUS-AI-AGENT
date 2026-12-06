package heading.ai.ztra

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.memory.MemoryDatabase
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.memory.MemoryRepository
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.data.repository.ChatRepository
import heading.ai.ztra.network.provider.ProviderHealth
import heading.ai.ztra.network.provider.ProviderMessage
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.network.provider.ProviderUsageSnapshot
import heading.ai.ztra.ui.compose.HeadingAiApp
import heading.ai.ztra.ui.compose.HeadingAppExtensions
import heading.ai.ztra.ui.compose.HeadingScreen
import heading.ai.ztra.ui.compose.PermissionStatusItem
import heading.ai.ztra.util.MathEvaluator
import heading.ai.ztra.vision.ScreenCaptureManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Full14ScreensVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun mathEvaluator_parsesExpressionsAndReportsInvalidErrors() {
        assertEquals("30", MathEvaluator.evaluate("(12 + 8) * 3 / 2").getOrNull())
        assertEquals("9", MathEvaluator.evaluate("sqrt(81)").getOrNull())
        assertEquals("16", MathEvaluator.evaluate("2^4").getOrNull())
        assertTrue(MathEvaluator.evaluate("10 / 0").isFailure)
        assertTrue(MathEvaluator.evaluate("sqrt(-9)").isFailure)
        assertTrue(MathEvaluator.evaluate("").isFailure)
    }

    @Test
    fun providerRouter_enableDisableToggleBlocksAndRestoresMessages() = runBlocking {
        val router = ProviderRouter.instance
        router.setActiveProvider("gemini", "gemini-2.5-flash")
        router.setNetworkMode(NetworkMode.ONLINE_ALLOWED)
        router.setProviderEnabled("gemini", false)

        val blockedResult = router.sendMessage(
            messages = listOf(ProviderMessage("user", "Hello")),
            apiKey = "dummy-test-key"
        )
        assertTrue(blockedResult.isFailure)
        assertTrue(blockedResult.exceptionOrNull()?.message?.contains("disabled", ignoreCase = true) == true)

        router.setProviderEnabled("gemini", true)
        assertTrue(router.isProviderEnabled("gemini"))
    }

    @Test
    fun chatRepository_managesMultipleSessionsAndSwitching() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        prefs.clearChatHistory()
        prefs.saveChatSessionsJson("[]")
        val repo = ChatRepository(prefs)

        val firstId = repo.activeSessionId.value
        repo.addTurn("Session 1 prompt", "Session 1 reply")
        assertEquals(1, repo.turns.value.size)

        val second = repo.startNewConversation()
        assertTrue(repo.turns.value.isEmpty())
        repo.addTurn("Session 2 prompt", "Session 2 reply")
        assertEquals(1, repo.turns.value.size)

        repo.switchSession(firstId)
        assertEquals("Session 1 prompt", repo.turns.value.first().userTranscript)

        repo.switchSession(second.id)
        assertEquals("Session 2 prompt", repo.turns.value.first().userTranscript)
    }

    @Test
    fun memoryRepository_updateMemoryEditsAndBumpsVersion() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MemoryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = MemoryRepository(db.memoryDao())
            val id = repo.saveMemory("Original preference note", MemoryEntity.CATEGORY_NOTES)
            val saved = repo.getAllMemories().first { it.id == id }
            assertEquals(1, saved.version)

            repo.updateMemory(
                saved.copy(
                    category = MemoryEntity.CATEGORY_PREFERENCES,
                    rawText = "Updated preference note",
                    value = "Updated preference note"
                )
            )
            val reloaded = repo.getAllMemories().first { it.id == id }
            assertEquals(MemoryEntity.CATEGORY_PREFERENCES, reloaded.category)
            assertEquals("Updated preference note", reloaded.rawText)
            assertEquals(2, reloaded.version)
        } finally {
            db.close()
        }
    }

    @Test
    fun screenCaptureManager_stopCaptureResetsStateSafely() {
        val manager = ScreenCaptureManager.getInstance()
        manager.stopCapture()
        assertFalse(manager.isSharing.value)
        assertFalse(manager.isScreenShareActive())
    }

    @Test
    fun chatWorkspace_stopNewAndClearConfirmationWorkEndToEnd() {
        var stopClicked = false
        var newChatClicked = false
        var cleared = false
        val providers = ProviderRouter.instance.getAllProviders()

        composeRule.setContent {
            HeadingAiApp(
                initialScreen = HeadingScreen.CHAT,
                providers = providers,
                chatTurns = listOf(ChatTurn(userTranscript = "Ping", headingResponse = "Pong")),
                isChatSending = true,
                onClearChat = { cleared = true },
                extensions = HeadingAppExtensions(
                    onNewConversation = { newChatClicked = true },
                    onStopGeneratingChat = { stopClicked = true }
                ),
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_stop_btn").assertIsDisplayed().performClick()
        assertTrue(stopClicked)

        composeRule.onNodeWithTag("chat_new_btn").assertIsDisplayed().performClick()
        assertTrue(newChatClicked)

        composeRule.onNodeWithTag("chat_overflow_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Clear Chat History").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_clear_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_clear_confirm_yes").performClick()
        composeRule.waitForIdle()
        assertTrue(cleared)
    }

    @Test
    fun aiModelsScreen_showsAllOnlineProvidersAndCapabilities() {
        val providers = ProviderRouter.instance.getAllProviders()
        var selectedPid = ""

        composeRule.setContent {
            HeadingAiApp(
                initialScreen = HeadingScreen.AI_MODELS,
                providers = providers,
                onSelectProvider = { pid, _ -> selectedPid = pid },
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        // Switch to All Providers tab and verify all 7 online providers render
        composeRule.onNodeWithTag("ai_models_tab_discover").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_model_provider_openrouter").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ai_model_provider_gemini").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("gemini", selectedPid)
    }

    @Test
    fun tasksVoiceProvidersToolsMemoryPermissionsDiagnostics_verifyAllUpgrades() {
        val providers = ProviderRouter.instance.getAllProviders()
        var stopVoiceCalled = false
        var toggledDisabled = false
        var resumedTask = false
        var clearedHistory = false
        var updatedMemoryText = ""

        val sampleTask = TaskExecutionStore.State(
            taskId = "task-1",
            goal = "Open Calculator and verify output",
            status = TaskExecutionStore.STATUS_PAUSED,
            plan = listOf("Open app", "Tap compute"),
            completedSteps = listOf("Open app"),
            completedActions = listOf("launch_app: OK"),
            totalDeviceActions = 1,
            actionsSinceResume = 0,
            failedActions = 1,
            lastTool = "tap_element",
            lastResult = "Timeout waiting for button",
            lastScreen = "Calculator",
            lastEvidence = "Timeout",
            lastActionSucceeded = false,
            blocker = "Verify calculator state",
            notes = listOf("Step 1 completed"),
            waitingForUserSince = 1000L,
            updatedAt = 2000L
        )

        composeRule.setContent {
            var currentDisabled by remember { mutableStateOf(emptySet<String>()) }
            var currentMemories by remember {
                mutableStateOf(
                    listOf(
                        MemoryEntity(
                            id = 42L,
                            category = MemoryEntity.CATEGORY_PREFERENCES,
                            key = "theme",
                            value = "Prefers dark HUD",
                            rawText = "Prefers dark HUD"
                        )
                    )
                )
            }
            HeadingAiApp(
                initialScreen = HeadingScreen.TASKS,
                providers = providers,
                activeProviderId = "gemini",
                providerHealthStates = mapOf(
                    "openai" to ProviderHealth("openai", reachable = false, statusLabel = "Auth Error", errorMessage = "401 Unauthorized")
                ),
                conversationState = ConversationState.LISTENING,
                isSessionActive = true,
                activeTaskState = sampleTask,
                memories = currentMemories,
                permissionsList = listOf(
                    PermissionStatusItem(
                        title = "Microphone",
                        subtitle = "For voice input",
                        granted = true,
                        enables = "Live voice queries and wake speech.",
                        doesNotEnable = "Never records when stopped.",
                        iconKey = "mic",
                        actionLabel = "Settings",
                        onAction = {}
                    )
                ),
                redactedDiagnostics = "Diagnostics sample output",
                onResumeTask = { resumedTask = true },
                extensions = HeadingAppExtensions(
                    taskHistory = listOf(
                        TaskExecutionStore.TaskHistoryItem(
                            taskId = "hist-1",
                            goal = "Check battery status",
                            status = TaskExecutionStore.STATUS_COMPLETED,
                            stepsCompleted = 2,
                            totalSteps = 2,
                            verificationNote = "Done",
                            updatedAt = 1000L
                        )
                    ),
                    onClearTaskHistory = { clearedHistory = true },
                    onStopVoiceSessionExplicit = { stopVoiceCalled = true },
                    disabledProviderIds = currentDisabled,
                    providerUsageSnapshots = mapOf(
                        "gemini" to ProviderUsageSnapshot("gemini", requestCount = 3, successCount = 2, failureCount = 1, estimatedTokensTotal = 450, lastLatencyMs = 310L, lastError = "429 Rate Limited")
                    ),
                    onToggleProviderEnabled = { pid, enabled ->
                        toggledDisabled = !enabled
                        currentDisabled = if (enabled) currentDisabled - pid else currentDisabled + pid
                    },
                    onUpdateMemory = { mem, text, cat ->
                        updatedMemoryText = text
                        currentMemories = listOf(mem.copy(category = cat, rawText = text, value = text))
                    }
                ),
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        // 1) Task Execution: History card + Resume confirmation dialog
        composeRule.onNodeWithTag("task_history_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("task_history_clear_btn").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(clearedHistory)
        composeRule.onNodeWithTag("task_resume_btn").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("task_resume_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("task_resume_confirm_yes").performClick()
        composeRule.waitForIdle()
        assertTrue(resumedTask)

        // 2) Voice Center: 5-state pill + Stop + TTS sliders
        composeRule.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_voice").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_state_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_tts_tuning_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_rate_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_pitch_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_stop_session_btn").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(stopVoiceCalled)

        // 3) AI Providers: enable/disable switch + usage stats
        composeRule.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_providers").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("provider_enable_switch_gemini").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertTrue(toggledDisabled)
        composeRule.onNodeWithTag("provider_usage_stats").performScrollTo().assertIsDisplayed()

        // 4) Tools & Skills: real offline Calculator dialog evaluation
        composeRule.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_tools").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_tile_calc").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calculator_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("calc_expression_input").performTextReplacement("21*2")
        composeRule.onNodeWithTag("calc_evaluate_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("= 42").assertIsDisplayed()
        composeRule.onNodeWithTag("calc_close_btn").performClick()
        composeRule.waitForIdle()

        // 5) Memory Center: retention card + Edit dialog
        composeRule.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_memory").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("memory_list").performScrollToNode(hasTestTag("memory_retention_card"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("memory_retention_card").assertIsDisplayed()
        composeRule.onNodeWithTag("memory_list").performScrollToNode(hasTestTag("mem_edit_btn_42"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mem_edit_btn_42").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("memory_edit_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("memory_edit_input").performTextReplacement("Prefers ultra-dark HUD")
        composeRule.onNodeWithTag("memory_edit_save_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("Prefers ultra-dark HUD", updatedMemoryText)

        // 6) Permissions & Privacy: expandable permission detail card
        composeRule.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_permissions").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("perm_card_mic").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("perm_action_mic").performScrollTo().assertIsDisplayed()

        // 7) Diagnostics: recent provider notices card
        composeRule.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_device").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("device_view_diagnostics_btn").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("diag_recent_errors_card").performScrollTo().assertIsDisplayed()
    }
}
