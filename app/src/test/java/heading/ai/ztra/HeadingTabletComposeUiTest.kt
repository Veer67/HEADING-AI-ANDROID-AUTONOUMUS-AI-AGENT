package heading.ai.ztra

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.automation.skills.SkillParser
import heading.ai.ztra.automation.skills.SkillValidationResult
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.data.memory.SkillEntity
import heading.ai.ztra.data.memory.VoiceProfileEntity
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.ui.compose.HeadingAiApp
import heading.ai.ztra.ui.compose.HeadingScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h720dp")
class HeadingTabletComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun tabletRail_navigatesToolsSkillsAndVoiceLibraryWithHonestStates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val providers = ProviderRouter.instance.getAllProviders()
        val records = HeadingToolRegistry.inspectAll(context)
        val builtInMd = SkillParser.formatCanonicalMarkdown(
            name = "Daily Device Health Check",
            description = "Check battery and RAM",
            tools = listOf("device_status"),
            permissions = listOf("None"),
            steps = listOf("device_status" to "Read battery")
        )
        val sampleSkill = SkillEntity(
            slug = "daily-device-health-check",
            name = "Daily Device Health Check",
            description = "Check battery and RAM",
            markdownContent = builtInMd,
            requiredToolsCsv = "device_status",
            sourceType = SkillEntity.SOURCE_BUILTIN
        )
        val sampleVoice = VoiceProfileEntity(
            profileId = "gemini-puck",
            displayName = "Puck (Gemini Live Neutral)",
            provider = "GEMINI_LIVE",
            remoteVoiceId = "Puck",
            languageTag = "multi",
            offlineSupported = false
        )

        var draftRequested = false
        var savedFromDraft = false
        var generatedDraft: SkillValidationResult? = null

        composeRule.setContent {
            val draftState = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<SkillValidationResult?>(null)
            }
            HeadingAiApp(
                initialScreen = HeadingScreen.HOME,
                userName = "Veer",
                isOnline = true,
                providers = providers,
                onboardingCompleted = true,
                reducedMotion = true,
                toolRecords = records,
                skills = listOf(sampleSkill),
                skillDraftValidation = draftState.value,
                voiceProfiles = listOf(sampleVoice),
                onGenerateSkillDraft = { goal ->
                    draftRequested = true
                    generatedDraft = SkillParser.parseAndValidate(
                        SkillParser.formatCanonicalMarkdown(
                            name = goal.ifBlank { "Custom Battery Skill" },
                            description = "Draft preview",
                            tools = listOf("device_status"),
                            permissions = listOf("None"),
                            steps = listOf("device_status" to "Check device")
                        )
                    )
                    draftState.value = generatedDraft
                },
                onSaveSkillMarkdown = { _, _ ->
                    savedFromDraft = true
                    draftState.value = null
                }
            )
        }

        composeRule.waitForIdle()

        // Tablet NavigationRail visible on >=840dp
        composeRule.onNodeWithTag("nav_rail_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_tools").performClick()
        composeRule.waitForIdle()

        // Tools Screen assertions
        composeRule.onNodeWithTag("tools_header_count").assertIsDisplayed()
        composeRule.onNodeWithText("${records.size} tools the agent can call").assertIsDisplayed()
        composeRule.onNodeWithTag("tools_tab_read").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tools_tab_write").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_row_browser_open").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_detail_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_detail_close").performClick()
        composeRule.waitForIdle()

        // Skills Manager draft preview + explicit save
        composeRule.onNodeWithTag("nav_rail_skills").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("skills_draft_prompt_input").performTextInput("Check battery")
        composeRule.onNodeWithTag("skills_generate_draft_btn").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertTrue(draftRequested)
        composeRule.onNodeWithTag("skills_draft_preview_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("skills_save_draft_btn").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertTrue(savedFromDraft)

        // Tablet NavigationRail -> Hub -> Voice Center -> Voice Library assertions
        composeRule.onNodeWithTag("nav_rail_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_voice").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_center_profile_card").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Open Full Library").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_offline_disclosure").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_profile_gemini-puck").performScrollTo().assertIsDisplayed()
    }
}
