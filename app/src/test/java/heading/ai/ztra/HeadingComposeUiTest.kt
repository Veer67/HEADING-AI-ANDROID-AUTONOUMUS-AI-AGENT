package heading.ai.ztra

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.ui.compose.HeadingAiApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class HeadingComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun navigateHomeToHub() {
        composeRule.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun threeTabDockAndHub_navigatesHomeChatLandingSettings_andVerifiesAllReferenceScreens() {
        val providers = ProviderRouter.instance.getAllProviders()
        composeRule.setContent {
            HeadingAiApp(
                userName = "Veer",
                isOnline = true,
                providers = providers,
                onboardingCompleted = true,
                reducedMotion = true
            )
        }

        composeRule.waitForIdle()

        // Screen 1: Home Dashboard checks
        composeRule.onNodeWithTag("home_mode_online_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("home_mode_offline_pill").assertIsDisplayed()
        composeRule.onNodeWithText("Hello Veer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_chat").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_voice").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_tools").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_tasks").performScrollTo().assertIsDisplayed()

        // Overlay Modal: Quick Tools open & dismiss
        composeRule.onNodeWithTag("tile_tools").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_tools_modal").assertIsDisplayed()
        composeRule.onNodeWithTag("close_quick_tools").performClick()
        composeRule.waitForIdle()

        // Screen 2: Navigate to Chat Landing via 3-tab dock -> New Conversation -> Chat Workspace
        composeRule.onNodeWithTag("nav_chat").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_landing_new_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("starter_explain_kotlin").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("starter_make_an_image").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("starter_write_code").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("starter_summarize").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("chat_mic_button").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_input_field").assertIsDisplayed()

        // Screen 4: Navigate to Settings via 3-tab dock & ensure package name & Founder word are absent
        composeRule.onNodeWithTag("nav_settings").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_owner_card").assertIsDisplayed()
        composeRule.onNodeWithText("v1.9.15 • Professional Build").assertIsDisplayed()
        composeRule.onNodeWithText("Made with ❤️ by Veer").assertIsDisplayed()
        composeRule.onAllNodesWithText("heading.ai.ztra").assertCountEquals(0)
        composeRule.onAllNodesWithText("Founder", substring = true, ignoreCase = true).assertCountEquals(0)
        composeRule.onNodeWithTag("social_link_personal").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("social_link_creator").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_download_models_btn").performScrollTo().assertIsDisplayed()

        // Screen 3: Navigate to Hub via Home top menu & verify modules
        navigateHomeToHub()
        composeRule.onNodeWithText("AI Control Center").assertIsDisplayed()

        // Hub -> Screen 5: AI Models
        composeRule.onNodeWithTag("hub_tile_ai_models").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_models_tab_installed").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_models_tab_discover").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        // Hub -> Screen 8: AI Providers
        navigateHomeToHub()
        composeRule.onNodeWithTag("hub_tile_providers").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("provider_detail_hero_card").assertIsDisplayed()
        composeRule.onNodeWithTag("provider_card_openai").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("paste_provider_key_btn").performScrollTo().assertIsDisplayed()

        // Hub -> Screen 7: Voice Center
        navigateHomeToHub()
        composeRule.onNodeWithTag("hub_tile_voice").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_center_mic_orb").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_live_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_test_btn").performScrollTo().assertIsDisplayed()

        // Hub -> Screen 9: Tools & Skills 3x3 grid
        navigateHomeToHub()
        composeRule.onNodeWithTag("hub_tile_tools").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_tile_files").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tools_hub_explore_all_btn").performScrollTo().assertIsDisplayed()

        // Hub -> Screen 10: Memory Center
        navigateHomeToHub()
        composeRule.onNodeWithTag("hub_tile_memory").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("memory_search_input").performScrollTo().assertIsDisplayed()

        // Hub -> More Features -> Screen 13 (Screen Awareness) & Screen 14 (Diagnostics)
        navigateHomeToHub()
        composeRule.onNodeWithTag("hub_more_features_btn").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_extra_screen_awareness").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_awareness_session_btn").assertIsDisplayed()

        navigateHomeToHub()
        composeRule.onNodeWithTag("hub_more_features_btn").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_extra_diagnostics").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("copy_diagnostics_btn").performScrollTo().assertIsDisplayed()
    }
}
