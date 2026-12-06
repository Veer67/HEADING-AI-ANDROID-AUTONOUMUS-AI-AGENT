package heading.ai.ztra

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.device.DeviceTelemetryManager
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.ui.compose.HeadingAiApp
import heading.ai.ztra.ui.compose.HeadingScreen
import heading.ai.ztra.ui.theme.DevicePerformanceTier
import heading.ai.ztra.ui.theme.HeadingThemeRegistry
import heading.ai.ztra.ui.theme.HeadingUiStyle
import heading.ai.ztra.ui.theme.detectDevicePerformanceProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdaptiveUiAndScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h569dp")
    fun compactSmallPhone_showsBottomDock_home_settings_and_emptyMemory() {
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

        // Bottom dock visible, NavigationRail hidden on 320dp width
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeRule.onAllNodesWithTag("nav_rail_home").assertCountEquals(0)

        // Home components visible & scrollable without clipping
        composeRule.onNodeWithText("Hello Veer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_chat").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_voice").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_tools").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_tasks").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_input_field").performScrollTo().assertIsDisplayed()

        // TopBar Settings shortcut remains pinned above scroll area and navigates to Settings
        composeRule.onNodeWithTag("home_settings_shortcut").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_owner_card").assertIsDisplayed()
        composeRule.onNodeWithText("Vibe Coder | AI App Builder", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("settings_download_models_btn").performScrollTo().assertHeightIsAtLeast(48.dp).assertIsDisplayed()

        // Navigate to Hub via Navigation Drawer -> Memory Center EmptyState
        composeRule.onNodeWithTag("nav_home").assertHeightIsAtLeast(48.dp).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_memory").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_memory").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("memory_list").performScrollToNode(hasText("No Memories Found"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No Memories Found").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w800dp-h360dp")
    fun landscapeCompactPhone_usesNavigationRail_andTwoPaneHome_andScrollableModals() {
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

        // Landscape wide viewport switches to NavigationRail automatically
        composeRule.onNodeWithTag("nav_rail_home").assertIsDisplayed()
        composeRule.onAllNodesWithTag("nav_home").assertCountEquals(0)

        // Two-pane Home content visible
        composeRule.onNodeWithText("Hello Veer").assertIsDisplayed()
        composeRule.onNodeWithTag("tile_tools").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tile_tools").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_tools_modal").assertIsDisplayed()
        composeRule.onNodeWithTag("close_quick_tools").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()

        // NavigationRail navigates cleanly on 360dp height
        composeRule.onNodeWithTag("nav_rail_hub").assertHeightIsAtLeast(48.dp).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("AI Control Center").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w674dp-h841dp")
    fun foldableMediumScreen_verifiesAllRemainingReferenceScreens() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val providers = ProviderRouter.instance.getAllProviders()
        val telemetry = DeviceTelemetryManager(context)
        composeRule.setContent {
            HeadingAiApp(
                initialScreen = HeadingScreen.HUB,
                userName = "Veer",
                isOnline = true,
                providers = providers,
                chatTurns = listOf(
                    ChatTurn(
                        userTranscript = "Check status",
                        headingResponse = "All modules operational."
                    )
                ),
                isChatSending = true,
                hardwareMetrics = telemetry.getHardwareMetrics(),
                batteryMetrics = telemetry.getBatteryMetrics(),
                networkMetrics = telemetry.getNetworkMetrics(),
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        // NavigationRail active on 674dp foldable screen
        composeRule.onNodeWithTag("nav_rail_hub").assertIsDisplayed()

        // Screen 6: Task Execution
        composeRule.onNodeWithTag("hub_tile_tasks").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_tasks").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("task_mode_online").assertIsDisplayed()
        composeRule.onNodeWithTag("task_mode_hybrid").assertIsDisplayed()
        composeRule.onNodeWithTag("task_mode_offline").assertIsDisplayed()
        composeRule.onNodeWithTag("task_cat_app_nav").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tasks_accessibility_btn").performScrollTo().assertHeightIsAtLeast(48.dp).assertIsDisplayed()

        // Screen 11: Device & Runtime -> Screen 14: Diagnostics
        composeRule.onNodeWithTag("nav_rail_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_device").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_device").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("device_view_diagnostics_btn").assertHeightIsAtLeast(48.dp).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("diag_app_health").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_diagnostics_btn").performScrollTo().assertHeightIsAtLeast(48.dp).assertIsDisplayed()

        // Screen 12: Permissions & Privacy -> Screen 13: Screen Awareness
        composeRule.onNodeWithTag("nav_rail_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_permissions").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_tile_permissions").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("permissions_manage_screen_btn").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("permissions_manage_screen_btn").assertHeightIsAtLeast(48.dp).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_awareness_session_btn").performScrollTo().assertHeightIsAtLeast(48.dp).assertIsDisplayed()

        // Screen 2: Chat with typing indicator
        composeRule.onNodeWithTag("nav_rail_chat").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_typing_indicator").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w960dp-h720dp")
    fun expandedTabletScreen_usesTwoColumnCards_andNavigationRail() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val providers = ProviderRouter.instance.getAllProviders()
        val telemetry = DeviceTelemetryManager(context)
        composeRule.setContent {
            HeadingAiApp(
                initialScreen = HeadingScreen.DEVICE_INTEL,
                userName = "Veer",
                isOnline = true,
                providers = providers,
                hardwareMetrics = telemetry.getHardwareMetrics(),
                batteryMetrics = telemetry.getBatteryMetrics(),
                networkMetrics = telemetry.getNetworkMetrics(),
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_rail_home").assertIsDisplayed()
        composeRule.onAllNodesWithTag("nav_home").assertCountEquals(0)
        composeRule.onNodeWithTag("device_view_diagnostics_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("measure_ping_btn").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h640dp")
    fun largeFontScaleAccessibility_keepsHomeAndSettingsReadableAndAccessible() {
        val providers = ProviderRouter.instance.getAllProviders()
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.4f)) {
                HeadingAiApp(
                    userName = "Veer",
                    isOnline = true,
                    providers = providers,
                    onboardingCompleted = true,
                    reducedMotion = true
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Hello Veer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_chat").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_tasks").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_settings").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_owner_card").assertIsDisplayed()
        composeRule.onNodeWithText("Vibe Coder | AI App Builder", substring = true).assertIsDisplayed()
    }

    @Test
    fun performanceProfile_scalesAutomaticallyAcrossLowNormalHighHardware() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val shadowAm = Shadows.shadowOf(activityManager)

        // LOW tier via isLowRamDevice = true
        shadowAm.setIsLowRamDevice(true)
        val lowMemInfo = ActivityManager.MemoryInfo().apply { totalMem = 2L * 1024 * 1024 * 1024 }
        shadowAm.setMemoryInfo(lowMemInfo)
        val lowProfile = detectDevicePerformanceProfile(context, reducedMotion = false)
        assertEquals(DevicePerformanceTier.LOW, lowProfile.tier)
        assertFalse(lowProfile.enableContinuousRotation)
        assertFalse(lowProfile.enableMultiLayerGlow)
        assertEquals(6, lowProfile.orbParticleCount)
        assertEquals(15, lowProfile.orbDegreeStep)

        // HIGH tier via 8 GB RAM + API >= 30
        shadowAm.setIsLowRamDevice(false)
        val highMemInfo = ActivityManager.MemoryInfo().apply { totalMem = 8L * 1024 * 1024 * 1024 }
        shadowAm.setMemoryInfo(highMemInfo)
        val highProfile = detectDevicePerformanceProfile(context, reducedMotion = false)
        assertEquals(DevicePerformanceTier.HIGH, highProfile.tier)
        assertTrue(highProfile.enableContinuousRotation)
        assertTrue(highProfile.enableMultiLayerGlow)
        assertEquals(12, highProfile.orbParticleCount)
        assertEquals(5, highProfile.orbDegreeStep)

        // Reduced motion always stops continuous rotation even on HIGH tier
        val highReduced = detectDevicePerformanceProfile(context, reducedMotion = true)
        assertEquals(DevicePerformanceTier.HIGH, highReduced.tier)
        assertFalse(highReduced.enableContinuousRotation)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp")
    fun uiStyleStudio_switchesBetweenReferenceStyles_andPersistsPreference() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        prefs.uiStyle = HeadingUiStyle.CYBER_JARVIS_HUD
        val providers = ProviderRouter.instance.getAllProviders()

        composeRule.setContent {
            var activeStyle by remember { mutableStateOf(prefs.uiStyle) }
            HeadingAiApp(
                userName = "Veer",
                isOnline = true,
                providers = providers,
                uiStyle = activeStyle,
                onChangeUiStyle = { next ->
                    prefs.uiStyle = next
                    activeStyle = next
                },
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        // Default Cybernetic JARVIS 14-Screen style: 4-tab bottom bar active without floating center mic
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeRule.onAllNodesWithTag("nav_center_mic").assertCountEquals(0)
        composeRule.onNodeWithTag("home_style_shortcut").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ui_style_selector_dialog").assertIsDisplayed()

        // Switch to Arc Reactor Tactical style and verify floating center mic + caption
        composeRule.onNodeWithTag("ui_style_option_arc_reactor_tactical").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ui_style_option_arc_reactor_tactical").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(HeadingUiStyle.ARC_REACTOR_TACTICAL, prefs.uiStyle)
        assertEquals(HeadingUiStyle.ARC_REACTOR_TACTICAL, HeadingThemeRegistry.activeStyle)

        // Switch to Obsidian Neural Glass & Quantum Matrix Pro
        composeRule.onNodeWithTag("ui_style_option_obsidian_glass_minimal").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ui_style_option_obsidian_glass_minimal").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL, prefs.uiStyle)

        composeRule.onNodeWithTag("ui_style_option_quantum_emerald_pro").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ui_style_option_quantum_emerald_pro").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(HeadingUiStyle.QUANTUM_EMERALD_PRO, prefs.uiStyle)

        // Restore Arc Reactor Tactical & verify floating center mic renders on Home
        composeRule.onNodeWithTag("ui_style_option_arc_reactor_tactical").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ui_style_option_arc_reactor_tactical").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ui_style_done_btn").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ui_style_done_btn").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(HeadingUiStyle.ARC_REACTOR_TACTICAL, prefs.uiStyle)
        composeRule.onNodeWithTag("nav_center_mic").assertIsDisplayed()
        composeRule.onNodeWithText("SYSTEM ONLINE • TAP TO SPEAK").assertIsDisplayed()
    }
}
