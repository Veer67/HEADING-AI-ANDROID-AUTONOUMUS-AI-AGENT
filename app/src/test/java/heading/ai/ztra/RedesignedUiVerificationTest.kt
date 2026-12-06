package heading.ai.ztra

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.MotionIntensity
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.data.repository.ChatRepository
import heading.ai.ztra.device.HardwareMetrics
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.ui.compose.HeadingAiApp
import heading.ai.ztra.ui.compose.HeadingAppExtensions
import heading.ai.ztra.ui.compose.HeadingScreen
import heading.ai.ztra.ui.compose.PermissionStatusItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class RedesignedUiVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun chatRepository_supportsFavoritesDeleteTurnDeleteSessionAndClearAll() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        prefs.clearChatHistory()
        prefs.saveChatSessionsJson("[]")
        val repo = ChatRepository(prefs)

        val firstId = repo.activeSessionId.value
        repo.addTurn("Hello", "Hi Veer!")
        val turn = repo.turns.value.last()
        assertFalse(repo.sessions.value.first { it.id == firstId }.isFavorite)

        repo.toggleFavoriteSession(firstId)
        assertTrue(repo.sessions.value.first { it.id == firstId }.isFavorite)

        repo.deleteTurn(turn.id)
        assertTrue(repo.turns.value.isEmpty())

        val second = repo.startNewConversation()
        repo.addTurn("Second", "Reply")
        repo.deleteSession(firstId)
        assertEquals(1, repo.sessions.value.size)
        assertEquals(second.id, repo.activeSessionId.value)

        repo.clearAllSessions()
        assertEquals(1, repo.sessions.value.size)
        assertTrue(repo.turns.value.isEmpty())
    }

    @Test
    fun chatLanding_filtersFavoritesSearchesAndTriggersDeleteConfirmation() {
        val sessions = listOf(
            heading.ai.ztra.data.repository.ChatSession(
                id = "s1",
                title = "Kotlin Architecture",
                turns = listOf(ChatTurn(id = "t1", userTranscript = "Explain MVVM", headingResponse = "MVVM separates state")),
                updatedAt = 2000L,
                isFavorite = true
            ),
            heading.ai.ztra.data.repository.ChatSession(
                id = "s2",
                title = "Dinner Recipe",
                turns = listOf(ChatTurn(id = "t2", userTranscript = "Pasta recipe", headingResponse = "Boil water")),
                updatedAt = 1000L,
                isFavorite = false
            )
        )
        var deletedSessionId = ""
        var toggledFavId = ""

        composeRule.setContent {
            HeadingAiApp(
                initialScreen = HeadingScreen.CHAT_LANDING,
                providers = ProviderRouter.instance.getAllProviders(),
                extensions = HeadingAppExtensions(
                    chatSessions = sessions,
                    activeChatSessionId = "s1",
                    onToggleFavoriteSession = { toggledFavId = it },
                    onDeleteChatSession = { deletedSessionId = it }
                ),
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_landing_session_s1").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_landing_session_s2").assertIsDisplayed()

        // Filter Favorites only shows s1
        composeRule.onNodeWithTag("chat_filter_favorites").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_landing_session_s1").assertIsDisplayed()
        composeRule.onAllNodesWithTag("chat_landing_session_s2").assertCountEquals(0)

        // Back to All + search
        composeRule.onNodeWithTag("chat_filter_all").performClick()
        composeRule.onNodeWithTag("chat_landing_search_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_landing_search_input").performTextReplacement("Pasta")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_landing_session_s2").assertIsDisplayed()
        composeRule.onAllNodesWithTag("chat_landing_session_s1").assertCountEquals(0)

        // Clear search, favorite s2, delete s2 with confirmation
        composeRule.onNodeWithTag("chat_landing_search_input").performTextReplacement("")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fav_session_s2").performClick()
        assertEquals("s2", toggledFavId)

        composeRule.onNodeWithTag("delete_session_s2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_session_yes").performClick()
        composeRule.waitForIdle()
        assertEquals("s2", deletedSessionId)
    }

    @Test
    fun chatConversation_ttsPlaybackAndDeleteTurnWorkEndToEnd() {
        var playedTurnId = ""
        var deletedTurnId = ""
        val turn = ChatTurn(id = "turn-tts-1", userTranscript = "Tell me about AI", headingResponse = "AI helps automate complex tasks.")

        composeRule.setContent {
            HeadingAiApp(
                initialScreen = HeadingScreen.CHAT,
                providers = ProviderRouter.instance.getAllProviders(),
                chatTurns = listOf(turn),
                extensions = HeadingAppExtensions(
                    onPlayChatTurnTts = { id, _ -> playedTurnId = id },
                    onDeleteChatTurn = { deletedTurnId = it }
                ),
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_tts_btn_turn-tts-1").assertIsDisplayed().performClick()
        assertEquals("turn-tts-1", playedTurnId)

        composeRule.onNodeWithTag("chat_delete_turn_turn-tts-1").assertIsDisplayed().performClick()
        assertEquals("turn-tts-1", deletedTurnId)
    }

    @Test
    fun voiceAssistantAndVoiceSettings_verifyStatesAndRealTestVoiceCallback() {
        var testedPhrase = ""
        var autoPlayEnabled = false
        var fallbackSent = ""

        composeRule.setContent {
            var currentAutoPlay by remember { mutableStateOf(false) }
            HeadingAiApp(
                initialScreen = HeadingScreen.VOICE_ASSISTANT,
                providers = ProviderRouter.instance.getAllProviders(),
                isOnline = false,
                networkMode = NetworkMode.OFFLINE_ONLY,
                isSessionActive = true,
                conversationState = ConversationState.LISTENING,
                liveUserTranscript = "Check weather",
                permissionsList = listOf(
                    PermissionStatusItem("Microphone", "Voice", false, "Mic", "No background", "mic", "Enable", {})
                ),
                extensions = HeadingAppExtensions(
                    autoPlayTts = currentAutoPlay,
                    onToggleAutoPlayTts = {
                        currentAutoPlay = it
                        autoPlayEnabled = it
                    },
                    onTestVoice = { phrase, cb ->
                        testedPhrase = phrase
                        cb(true, "Spoken via Android TTS")
                    }
                ),
                onSendMessage = { fallbackSent = it },
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("voice_perm_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_screen_stop_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_live_transcript_card").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_toggle_keyboard_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_fallback_input").performTextReplacement("Hello typed")
        composeRule.onNodeWithTag("voice_fallback_send_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("Hello typed", fallbackSent)

        // Open Voice & Audio Settings via Settings screen
        composeRule.onNodeWithTag("nav_settings").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_voice_card").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_autoplay_switch").performScrollTo().performClick()
        assertTrue(autoPlayEnabled)
        composeRule.onNodeWithTag("voice_test_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(testedPhrase.isNotBlank())
        composeRule.onNodeWithTag("voice_test_feedback").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun onlineModelsSettingsSubScreensAndMultiStepOnboarding_allWorkCleanly() {
        var completedOnboarding = false

        composeRule.setContent {
            HeadingAiApp(
                initialScreen = HeadingScreen.AI_MODELS,
                providers = ProviderRouter.instance.getAllProviders(),
                voskReady = true,
                hardwareMetrics = HardwareMetrics(
                    totalRamMb = 12288L,
                    availableRamMb = 8192L,
                    isLowMemory = false,
                    totalStorageGb = 128f,
                    freeStorageGb = 64f,
                    thermalStatus = "Nominal",
                    model = "Pixel 9",
                    brand = "Google",
                    androidVersion = "14",
                    abi = "arm64-v8a"
                ),
                onboardingCompleted = false,
                onCompleteOnboarding = { completedOnboarding = true },
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        // Complete 5-step onboarding via Skip
        composeRule.onNodeWithTag("onboarding_modal").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_next_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Step 2 of 5").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_skip_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(completedOnboarding)

        // Verify Online AI Models screen shows providers tab
        composeRule.onNodeWithTag("ai_models_tab_discover").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_model_provider_gemini").performScrollTo().assertIsDisplayed()

        // Navigate Settings -> Search -> Appearance -> Zero "Founder"
        composeRule.onNodeWithTag("nav_settings").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Founder", substring = true, ignoreCase = true).assertCountEquals(0)
        composeRule.onNodeWithTag("settings_search_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_input").performTextReplacement("Appearance")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_appearance_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("appearance_motion_low").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("appearance_motion_balanced").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("appearance_motion_high").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("appearance_reduced_motion_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("appearance_legacy_webview_switch").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun appearanceMotionIntensityAndComposeVoiceEnrollment_workInComposeHud() {
        var selectedIntensity = MotionIntensity.BALANCED
        var legacyFallback = false

        composeRule.setContent {
            var currentScreen by remember { mutableStateOf(HeadingScreen.APPEARANCE) }
            HeadingAiApp(
                initialScreen = currentScreen,
                providers = ProviderRouter.instance.getAllProviders(),
                elevenLabsConfigured = true,
                elevenLabsMaskedKey = "sk-••••99",
                extensions = HeadingAppExtensions(
                    motionIntensity = selectedIntensity,
                    onChangeMotionIntensity = { selectedIntensity = it },
                    useLegacyWebViewHud = legacyFallback,
                    onToggleLegacyWebViewHud = { legacyFallback = it }
                ),
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("appearance_motion_high").performScrollTo().performClick()
        assertEquals(MotionIntensity.HIGH, selectedIntensity)

        composeRule.onNodeWithTag("appearance_legacy_webview_switch").performScrollTo().performClick()
        assertTrue(legacyFallback)
    }

    @Test
    fun nativeComposeVoiceEnrollmentScreen_rendersOwnerVoiceAndElevenLabsSections() {
        composeRule.setContent {
            HeadingAiApp(
                initialScreen = HeadingScreen.VOICE_ENROLLMENT,
                providers = ProviderRouter.instance.getAllProviders(),
                elevenLabsConfigured = true,
                elevenLabsMaskedKey = "el-••••42",
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("voice_enroll_status_card").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_enroll_steps_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_enroll_record_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_enroll_verify_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_enroll_elevenlabs_card").performScrollTo().assertIsDisplayed()
    }
}
