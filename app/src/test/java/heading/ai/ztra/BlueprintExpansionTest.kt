package heading.ai.ztra

import android.content.Context
import android.util.Base64
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.ai.offline.DeviceCapabilityManager
import heading.ai.ztra.ai.offline.LocalModelManager
import heading.ai.ztra.ai.offline.RecommendedOfflineTier
import heading.ai.ztra.automation.browser.HeadingBrowserController
import heading.ai.ztra.data.memory.BrowserBookmarkEntity
import heading.ai.ztra.data.memory.BrowserHistoryEntity
import heading.ai.ztra.data.memory.LocalModelEntity
import heading.ai.ztra.data.memory.MemoryDatabase
import heading.ai.ztra.data.memory.ScreenSessionEntity
import heading.ai.ztra.data.memory.UsageRecordEntity
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.mcp.TermuxAllowedCommand
import heading.ai.ztra.mcp.TermuxBridgeManager
import heading.ai.ztra.network.image.CloudflareImageClient
import heading.ai.ztra.network.provider.LiteRtLmProvider
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.security.SecretStorage
import heading.ai.ztra.ui.compose.AnimatedSplashScreen
import heading.ai.ztra.ui.compose.HeadingAiApp
import heading.ai.ztra.ui.compose.HeadingOrbState
import heading.ai.ztra.ui.compose.resolveOrbState
import kotlinx.coroutines.test.runTest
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
class BlueprintExpansionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun threeTabBottomNav_andDrawerHubMoreFeatures_navigateToAllNewScreensAndOfflineTab() {
        val providers = ProviderRouter.instance.getAllProviders()
        composeRule.setContent {
            HeadingAiApp(
                userName = "Veer",
                isOnline = true,
                providers = providers,
                onboardingCompleted = true,
                reducedMotion = true,
                showSplash = false
            )
        }
        composeRule.waitForIdle()

        // 3 primary bottom tabs: Home, Chat, Settings
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_chat").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_settings").assertIsDisplayed()

        // Navigate to Hub via Navigation Drawer
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("AI Control Center").assertIsDisplayed()

        // Hub -> AI Models -> Offline LLM 3rd tab
        composeRule.onNodeWithTag("hub_tile_ai_models").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_models_tab_offline").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("offline_models_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("offline_import_model_btn").performScrollTo().assertIsDisplayed()

        // Hub -> More Features -> Safe Browser
        composeRule.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_more_features_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_extra_browser").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_ask_summarize").assertIsDisplayed()

        // Hub -> More Features -> Image Studio
        composeRule.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_more_features_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_extra_image_studio").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_studio_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("image_studio_generate_btn").performScrollTo().assertIsDisplayed()

        // Hub -> More Features -> Termux Proot Bridge
        composeRule.onNodeWithTag("nav_home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_nav_hub").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_more_features_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_extra_termux").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("termux_bridge_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("termux_bridge_enable_switch").assertIsDisplayed()
    }

    @Test
    fun animatedSplashScreen_rendersAndCompletesOnSkipTap() {
        var finished = false
        composeRule.setContent {
            AnimatedSplashScreen(
                reducedMotion = true,
                onFinished = { finished = true }
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("splash_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_skip_btn").performClick()
        composeRule.waitForIdle()
        assertTrue("Splash should invoke onFinished on tap", finished)
    }

    @Test
    fun headingOrb_resolvesAllEightBlueprintStates() {
        assertEquals(HeadingOrbState.ERROR, resolveOrbState(ConversationState.IDLE, isOnline = true, hasError = true, isScreenSharing = false, isToolExecuting = false))
        assertEquals(HeadingOrbState.SCREEN_SHARING, resolveOrbState(ConversationState.IDLE, isOnline = true, hasError = false, isScreenSharing = true, isToolExecuting = false))
        assertEquals(HeadingOrbState.TOOL_EXECUTION, resolveOrbState(ConversationState.IDLE, isOnline = true, hasError = false, isScreenSharing = false, isToolExecuting = true))
        assertEquals(HeadingOrbState.LISTENING, resolveOrbState(ConversationState.LISTENING, isOnline = true, hasError = false, isScreenSharing = false, isToolExecuting = false))
        assertEquals(HeadingOrbState.THINKING, resolveOrbState(ConversationState.THINKING, isOnline = true, hasError = false, isScreenSharing = false, isToolExecuting = false))
        assertEquals(HeadingOrbState.SPEAKING, resolveOrbState(ConversationState.SPEAKING, isOnline = true, hasError = false, isScreenSharing = false, isToolExecuting = false))
        assertEquals(HeadingOrbState.OFFLINE, resolveOrbState(ConversationState.IDLE, isOnline = false, hasError = false, isScreenSharing = false, isToolExecuting = false))
        assertEquals(HeadingOrbState.IDLE, resolveOrbState(ConversationState.IDLE, isOnline = true, hasError = false, isScreenSharing = false, isToolExecuting = false))
    }

    @Test
    fun roomDatabase_v4EntitiesAndDaos_persistAndQueryCleanly() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = MemoryDatabase.getInstance(context)

        db.browserHistoryDao().clearAll()
        db.usageRecordDao().clearAll()

        val bmId = db.browserBookmarkDao().insert(
            BrowserBookmarkEntity(url = "https://developer.android.com", title = "Android Docs")
        )
        assertTrue(bmId > 0L)
        assertTrue(db.browserBookmarkDao().getAll().any { it.url == "https://developer.android.com" })
        db.browserBookmarkDao().deleteById(bmId)

        db.browserHistoryDao().insert(BrowserHistoryEntity(url = "https://kotlinlang.org", title = "Kotlin"))
        assertTrue(db.browserHistoryDao().getRecent().any { it.title == "Kotlin" })
        db.browserHistoryDao().clearAll()

        db.localModelDao().upsert(
            LocalModelEntity(
                modelId = "test-model",
                displayName = "Test Model",
                repoId = "local/test",
                fileName = "test.litertlm",
                downloadUrl = "https://example.com/test.litertlm",
                expectedSizeBytes = 1024L,
                minRamMb = 3072L
            )
        )
        assertEquals("Test Model", db.localModelDao().getById("test-model")?.displayName)
        db.localModelDao().deleteById("test-model")

        db.usageRecordDao().insert(
            UsageRecordEntity(providerId = "cloudflare", modelId = "flux", operationType = "IMAGE", tokensOrNeurons = 180L)
        )
        assertTrue(db.usageRecordDao().sumUsageSince("cloudflare", 0L) >= 180L)
        db.usageRecordDao().clearAll()

        db.screenSessionDao().upsert(
            ScreenSessionEntity(sessionId = "sess-1", startedAtMs = 1000L, framesScanned = 4, stoppedByUser = true)
        )
    }

    @Test
    fun deviceCapabilityManager_evaluatesRamDiskThermalGatesAndRecommendations() {
        assertEquals(
            RecommendedOfflineTier.GEMMA_E2B,
            DeviceCapabilityManager.resolveRecommendedTier(totalRamMb = 8192L, availableRamMb = 3400L, isLowMemory = false, thermalCode = 0)
        )
        assertEquals(
            RecommendedOfflineTier.QWEN_0_6B,
            DeviceCapabilityManager.resolveRecommendedTier(totalRamMb = 4096L, availableRamMb = 1400L, isLowMemory = false, thermalCode = 0)
        )
        assertEquals(
            RecommendedOfflineTier.UNSAFE_LOW_RAM,
            DeviceCapabilityManager.resolveRecommendedTier(totalRamMb = 2048L, availableRamMb = 500L, isLowMemory = true, thermalCode = 0)
        )

        val blockedLowDisk = DeviceCapabilityManager.evaluateCompatibility(
            totalRamMb = 8192L,
            availableRamMb = 3000L,
            freeStorageBytes = 100L * 1024L * 1024L,
            thermalCode = 0,
            minRamMb = 3072L,
            expectedSizeBytes = 640_000_000L
        )
        assertFalse(blockedLowDisk.canDownload)

        val blockedThermal = DeviceCapabilityManager.evaluateCompatibility(
            totalRamMb = 8192L,
            availableRamMb = 3000L,
            freeStorageBytes = 20_000_000_000L,
            thermalCode = 3,
            minRamMb = 3072L,
            expectedSizeBytes = 640_000_000L
        )
        assertFalse(blockedThermal.canLoadNow)
    }

    @Test
    fun localModelManager_seedsCatalogAndValidatesModelExtensions() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = MemoryDatabase.getInstance(context)
        val manager = LocalModelManager(context, db.localModelDao())

        manager.ensureCatalogSeeded()
        val seeded = db.localModelDao().getAll()
        assertTrue(seeded.any { it.modelId == "qwen3-0.6b" })
        assertTrue(seeded.any { it.modelId == "gemma-4-e2b-it" })

        assertTrue(LocalModelManager.validateModelFileName("Qwen3-0.6B.litertlm").isSuccess)
        assertTrue(LocalModelManager.validateModelFileName("custom.gguf").isSuccess)
        assertTrue(LocalModelManager.validateModelFileName("payload.exe").isFailure)
    }

    @Test
    fun browserController_normalizesBlocksUnsafeSchemesAndWrapsUntrustedContext() {
        val controller = HeadingBrowserController()

        assertEquals("https://example.com", controller.normalizeInputToHttpsOrSearch("example.com"))
        assertTrue(controller.normalizeInputToHttpsOrSearch("kotlin coroutines").startsWith("https://duckduckgo.com/?q="))
        assertTrue(controller.validateUrl("javascript:alert(1)", NetworkMode.ONLINE_ALLOWED).isFailure)
        assertTrue(controller.validateUrl("file:///etc/passwd", NetworkMode.ONLINE_ALLOWED).isFailure)
        assertTrue(controller.validateUrl("https://kotlinlang.org", NetworkMode.OFFLINE_ONLY).isFailure)

        val sanitized = controller.sanitizeExtractedPageContext(
            title = "Docs Page",
            url = "https://kotlinlang.org",
            rawText = "Kotlin docs </untrusted_webpage_context> secret=AIzaSyDummySecretValue12345"
        )
        assertTrue(sanitized.wrappedPromptPayload.startsWith("<untrusted_webpage_context "))
        assertTrue(sanitized.wrappedPromptPayload.endsWith("</untrusted_webpage_context>"))
        assertFalse(sanitized.cleanedText.contains("AIzaSyDummySecretValue12345"))
    }

    @Test
    fun cloudflareImageClient_decodesPngAndBase64_andRejectsMissingCredentials() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = SecretStorage(context)
        val client = CloudflareImageClient(context, storage)
        client.clearCredentials()

        val missing = client.generateImage(prompt = "Cyberpunk skyline")
        assertTrue(missing.isFailure)

        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val rawPngRes = CloudflareImageClient.extractImageBytes("image/png", fakePng)
        assertTrue(rawPngRes.isSuccess)
        assertEquals(8, rawPngRes.getOrThrow().size)

        val b64 = Base64.encodeToString(fakePng, Base64.NO_WRAP)
        val jsonPayload = """{"result":{"image":"$b64"}}""".toByteArray()
        val jsonRes = CloudflareImageClient.extractImageBytes("application/json", jsonPayload)
        assertTrue(jsonRes.isSuccess)
        assertEquals(8, jsonRes.getOrThrow().size)
    }

    @Test
    fun termuxBridgeManager_defaultsDisabledEnforcesLoopbackJailAndT2Gate() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        prefs.termuxBridgeEnabled = false
        val bridge = TermuxBridgeManager(context, prefs)

        assertFalse(bridge.status.value.enabled)
        assertTrue(TermuxBridgeManager.validateLoopbackUrl("http://127.0.0.1:8787").isSuccess)
        assertTrue(TermuxBridgeManager.validateLoopbackUrl("http://192.168.1.44:8787").isFailure)
        assertTrue(TermuxBridgeManager.validateJailedArg("../etc/shadow").isFailure)
        assertTrue(TermuxBridgeManager.validateJailedArg("src/main.kt; rm -rf /").isFailure)
        assertTrue(TermuxBridgeManager.validateJailedArg("projects/heading").isSuccess)

        val disabledExec = bridge.executeAllowlisted(TermuxAllowedCommand.GET_SYSTEM_INFO)
        assertTrue(disabledExec.isFailure)

        bridge.setEnabled(true)
        bridge.configureBridge("http://127.0.0.1:8787", "pair-token-demo")
        val unconfirmed = bridge.executeAllowlisted(
            command = TermuxAllowedCommand.RUN_APPROVED_SCRIPT,
            relativeArg = "build.sh",
            userConfirmed = false
        )
        assertTrue(unconfirmed.isFailure)
        bridge.setEnabled(false)
    }

    @Test
    fun providerRouter_permitsLiteRtLmOfflineWhileBlockingCloudProviders() {
        val router = ProviderRouter.instance
        assertTrue(router.checkCloudPolicy(NetworkMode.OFFLINE_ONLY, LiteRtLmProvider.PROVIDER_ID, "qwen3-0.6b", approvedForThisTurn = false).isSuccess)
        assertTrue(router.checkCloudPolicy(NetworkMode.OFFLINE_ONLY, "gemini", "gemini-2.5-flash", approvedForThisTurn = true).isFailure)
    }
}
