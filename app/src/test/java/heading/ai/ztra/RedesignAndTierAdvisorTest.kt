package heading.ai.ztra

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.ai.offline.DeviceCapabilityManager
import heading.ai.ztra.ai.offline.LocalModelManager
import heading.ai.ztra.ai.offline.RecommendedDeviceRamTier
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.repository.AgentProfileStore
import heading.ai.ztra.data.repository.ProjectWorkspaceItem
import heading.ai.ztra.data.repository.ProjectsWorkspaceStore
import heading.ai.ztra.mcp.PairedDesktopDevice
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.ui.compose.HeadingAiApp
import heading.ai.ztra.ui.compose.HeadingAppExtensions
import heading.ai.ztra.ui.compose.HeadingScreen
import heading.ai.ztra.ui.compose.Mesh3DParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class RedesignAndTierAdvisorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun deviceCapabilityManager_computes4TierRecommendationsAndKvHeadroom() {
        assertEquals(
            RecommendedDeviceRamTier.ENTRY_2_4GB,
            DeviceCapabilityManager.resolveDeviceRamTier(totalRamMb = 3072L, availableRamMb = 1200L, thermalCode = 0)
        )
        assertEquals(
            RecommendedDeviceRamTier.MEDIUM_4_6GB,
            DeviceCapabilityManager.resolveDeviceRamTier(totalRamMb = 6144L, availableRamMb = 2500L, thermalCode = 0)
        )
        assertEquals(
            RecommendedDeviceRamTier.HIGH_8_12GB,
            DeviceCapabilityManager.resolveDeviceRamTier(totalRamMb = 8192L, availableRamMb = 4200L, thermalCode = 0)
        )
        assertEquals(
            RecommendedDeviceRamTier.ADVANCED_12_16GB,
            DeviceCapabilityManager.resolveDeviceRamTier(totalRamMb = 16384L, availableRamMb = 7200L, thermalCode = 0)
        )

        val est1024 = DeviceCapabilityManager.estimateModelHeadroom(
            modelId = "qwen3-1.7b",
            modelWeightsMb = 1350L,
            availableRamMb = 3500L,
            totalRamMb = 6144L,
            contextTokens = 1024,
            thermalCode = 0
        )
        val est4096 = DeviceCapabilityManager.estimateModelHeadroom(
            modelId = "qwen3-1.7b",
            modelWeightsMb = 1350L,
            availableRamMb = 3500L,
            totalRamMb = 6144L,
            contextTokens = 4096,
            thermalCode = 0
        )
        assertTrue(est4096.kvCacheMb > est1024.kvCacheMb)
        assertTrue(est1024.fitsSafely)

        val thermalBlocked = DeviceCapabilityManager.estimateModelHeadroom(
            modelId = "qwen3-1.7b",
            modelWeightsMb = 1350L,
            availableRamMb = 5000L,
            totalRamMb = 8192L,
            contextTokens = 2048,
            thermalCode = 3
        )
        assertFalse(thermalBlocked.thermalSafe)
        assertFalse(thermalBlocked.fitsSafely)
    }

    @Test
    fun localModelCatalog_contains8TieredOpenWeightEntries() {
        val catalog = LocalModelManager.curatedCatalog()
        assertEquals(8, catalog.size)
        assertTrue(catalog.any { it.modelId == "smollm2-360m" })
        assertTrue(catalog.any { it.modelId == "qwen2.5-1.5b-instruct" })
        assertTrue(catalog.any { it.modelId == "qwen3-4b" })
        assertTrue(catalog.any { it.modelId == "qwen3-8b" })
    }

    @Test
    fun agentProfileAndProjectsStores_persistAcrossAppPreferences() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        prefs.customAgentsJson = "[]"
        prefs.projectsWorkspaceJson = "[]"

        val agentStore = AgentProfileStore(prefs)
        assertEquals(9, agentStore.profiles.value.size)
        val created = agentStore.saveCustomAgent(
            id = null,
            name = "Kotlin Reviewer",
            roleTitle = "Static Analysis",
            description = "Audits Compose code",
            systemPrompt = "Review Compose code carefully",
            scopes = listOf("Planning", "SAF")
        )
        assertEquals(10, agentStore.profiles.value.size)

        val reloadedAgents = AgentProfileStore(prefs)
        assertTrue(reloadedAgents.profiles.value.any { it.id == created.id && !it.isBuiltIn })
        reloadedAgents.deleteCustomAgent(created.id)
        assertEquals(9, reloadedAgents.profiles.value.size)

        val projectStore = ProjectsWorkspaceStore(prefs)
        val proj = projectStore.saveProject(
            ProjectWorkspaceItem(
                name = "HEADING UI Upgrade",
                summary = "Navy precision workspace redesign",
                assignedAgentId = "agent-coding"
            )
        )
        projectStore.linkChatSession(proj.id, "sess-42")
        val reloadedProj = ProjectsWorkspaceStore(prefs).projects.value.firstOrNull { it.id == proj.id }
        assertNotNull(reloadedProj)
        assertTrue(reloadedProj!!.linkedSessionIds.contains("sess-42"))
    }

    @Test
    fun mesh3dParser_parsesObjAndAsciiStlMeshesSafely() {
        val obj = """
            v 0 0 0
            v 1 0 0
            v 0 1 0
            f 1 2 3
        """.trimIndent()
        val parsedObj = Mesh3DParser.parseObj("triangle.obj", obj)
        assertNotNull(parsedObj)
        assertEquals(3, parsedObj!!.vertices.size)
        assertEquals(1, parsedObj.faces.size)

        val stl = """
            solid demo
              facet normal 0 0 1
                outer loop
                  vertex 0 0 0
                  vertex 1 0 0
                  vertex 0 1 0
                endloop
              endfacet
            endsolid demo
        """.trimIndent()
        val parsedStl = Mesh3DParser.parseAsciiStl("tri.stl", stl)
        assertNotNull(parsedStl)
        assertEquals(3, parsedStl!!.vertices.size)
        assertEquals(1, parsedStl.faces.size)
    }

    @Test
    fun navigationDrawer_opensAllNewWorkspacesAndRendersScreens() {
        val providers = ProviderRouter.instance.getAllProviders()
        composeRule.setContent {
            HeadingAiApp(
                userName = "Veer",
                isOnline = true,
                providers = providers,
                ubuntuPairedDevices = listOf(
                    PairedDesktopDevice(
                        deviceId = "pc-1",
                        name = "Dev Workstation",
                        baseUrl = "http://192.168.1.50:8765",
                        os = "linux",
                        sessionType = "wayland",
                        pairedAtMs = 1700000000000L
                    )
                ),
                extensions = HeadingAppExtensions(
                    projectWorkspaces = listOf(
                        ProjectWorkspaceItem(id = "p-1", name = "Sample Project", summary = "Active research space")
                    )
                ),
                onboardingCompleted = true,
                reducedMotion = true
            )
        }
        composeRule.waitForIdle()

        // Open Navigation Drawer and jump to Agent Hub
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        println("DEBUG_CUSTOM_DRAWER_BEFORE_CLICK:\n" + composeRule.onRoot().printToString())
        composeRule.onNodeWithTag("drawer_nav_agents").performScrollTo().performClick()
        composeRule.waitForIdle()
        println("DEBUG_CUSTOM_DRAWER_AFTER_CLICK:\n" + composeRule.onRoot().printToString())
        composeRule.onNodeWithTag("agent_hub_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("agent_card_agent-orchestrator").performScrollTo().assertIsDisplayed()

        // Jump to Desktop Connection via Drawer and check paired vs standby separation
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_desktop_connection").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("desktop_connection_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("desktop_paired_card_pc-1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("desktop_open_agent_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("desktop_agent_screen").assertIsDisplayed()

        // Jump to 3D Viewer via Drawer and verify interactive controls
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_3d_viewer").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewer_3d_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("viewer_3d_canvas").assertIsDisplayed()
        composeRule.onNodeWithText("Cube Mesh").assertIsDisplayed()

        // Jump to Projects Workspace via Drawer
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_projects").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("projects_workspace_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("project_card_p-1").assertIsDisplayed()

        // Jump to AI Settings & Privacy Security via Drawer
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_ai_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_settings_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_privacy").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("privacy_security_screen").assertIsDisplayed()
    }
}
