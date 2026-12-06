package heading.ai.ztra

import android.Manifest
import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.agent.ToolExecutor
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.network.provider.ClaudeProvider
import heading.ai.ztra.network.provider.GeminiProvider
import heading.ai.ztra.network.provider.OpenAiCompatibleProvider
import heading.ai.ztra.network.provider.ProviderCapabilities
import heading.ai.ztra.network.provider.ProviderMessage
import heading.ai.ztra.network.provider.ProviderModel
import heading.ai.ztra.ui.compose.ChatWorkspaceScreen
import heading.ai.ztra.ui.theme.HeadingMaterialTheme
import heading.ai.ztra.util.CameraCaptureBus
import heading.ai.ztra.util.CameraCaptureHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class ChatUpgradeAndCameraTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun clearFileProviderCache() {
        runCatching {
            val cacheField = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            cacheField.isAccessible = true
            (cacheField.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Test
    fun cameraCaptureHelper_createsScopedFileProviderUri_andEncodesBitmapForVision() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        clearFileProviderCache()
        try {
            val (uri, file) = CameraCaptureHelper.createCaptureUri(context)

            assertTrue(uri.toString().contains("fileprovider"))
            assertTrue(file.parentFile?.name == "shared_cache")
            assertTrue(file.name.startsWith("cam_") && file.name.endsWith(".jpg"))

            val bitmap = Bitmap.createBitmap(1400, 900, Bitmap.Config.ARGB_8888)
            val encoded = CameraCaptureHelper.encodeBitmapForVision(
                bitmap = bitmap,
                displayName = "Test Camera Frame",
                maxDimension = 800,
                maxBytes = 200_000
            )
            assertTrue(encoded.base64Data.isNotBlank())
            assertEquals("image/jpeg", encoded.mimeType)
            assertTrue(encoded.width <= 800)
            assertTrue(encoded.height <= 800)
            assertTrue(encoded.byteSize in 1..200_000)
            bitmap.recycle()
        } finally {
            clearFileProviderCache()
        }
    }

    @Test
    fun captureCameraPhotoTool_enforcesPermissionAndDispatchesWhenGranted() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = Shadows.shadowOf(app)
        val executor = ToolExecutor(app)

        // 1. Denied when CAMERA permission is missing
        shadowApp.denyPermissions(Manifest.permission.CAMERA)
        val deniedResult = executor.execute("capture_camera_photo", JSONObject().put("prompt", "Inspect desk"))
        assertFalse(deniedResult.success)
        assertTrue(deniedResult.error.contains("Camera permission", ignoreCase = true))

        // 2. Dispatches cleanly via CameraCaptureBus when CAMERA is granted
        shadowApp.grantPermissions(Manifest.permission.CAMERA)
        var capturedHint: String? = null
        val collectorJob = launch {
            capturedHint = CameraCaptureBus.requests.first().promptHint
        }
        kotlinx.coroutines.yield()

        val grantedResult = executor.execute("capture_camera_photo", JSONObject().put("prompt", "Inspect desk"))
        collectorJob.join()

        assertTrue(grantedResult.success)
        assertEquals("Inspect desk", capturedHint)
    }

    @Test
    fun multimodalProviders_serializeImageBase64IntoRequests() = runTest {
        var geminiBody = ""
        val geminiClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val buf = Buffer()
                chain.request().body?.writeTo(buf)
                geminiBody = buf.readUtf8()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """{"candidates":[{"content":{"parts":[{"text":"Gemini sees image"}]}}]}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            }
            .build()
        val geminiRes = GeminiProvider(geminiClient).sendMessage(
            model = "gemini-2.5-flash",
            messages = listOf(ProviderMessage("user", "What is in this photo?", imageBase64 = "QUJDREVGRw==", imageMimeType = "image/jpeg")),
            apiKey = "test-key"
        )
        assertEquals("Gemini sees image", geminiRes.getOrNull())
        assertTrue(geminiBody.contains("inlineData"))
        assertTrue(geminiBody.contains("QUJDREVGRw=="))

        var openAiBody = ""
        val openAiClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val buf = Buffer()
                chain.request().body?.writeTo(buf)
                openAiBody = buf.readUtf8()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """{"choices":[{"message":{"content":"OpenAI sees image"}}]}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            }
            .build()
        val openAiProvider = OpenAiCompatibleProvider(
            providerId = "openai",
            displayName = "OpenAI",
            baseUrl = "https://example.invalid/v1",
            defaultModels = listOf(
                ProviderModel("gpt-4o", "GPT-4o", "openai", supportsVision = true, contextWindow = 128000, capabilities = ProviderCapabilities())
            ),
            client = openAiClient
        )
        val openAiRes = openAiProvider.sendMessage(
            model = "gpt-4o",
            messages = listOf(ProviderMessage("user", "Describe image", imageBase64 = "QUJDREVGRw==", imageMimeType = "image/jpeg")),
            apiKey = "test-key"
        )
        assertEquals("OpenAI sees image", openAiRes.getOrNull())
        assertTrue(openAiBody.contains("image_url"))
        assertTrue(openAiBody.contains("data:image/jpeg;base64,QUJDREVGRw=="))

        var claudeBody = ""
        val claudeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val buf = Buffer()
                chain.request().body?.writeTo(buf)
                claudeBody = buf.readUtf8()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """{"content":[{"text":"Claude sees image"}]}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            }
            .build()
        val claudeRes = ClaudeProvider(claudeClient).sendMessage(
            model = "claude-3-5-sonnet-20241022",
            messages = listOf(ProviderMessage("user", "Read photo", imageBase64 = "QUJDREVGRw==", imageMimeType = "image/jpeg")),
            apiKey = "test-key"
        )
        assertEquals("Claude sees image", claudeRes.getOrNull())
        assertTrue(claudeBody.contains("\"type\":\"base64\""))
        assertTrue(claudeBody.contains("QUJDREVGRw=="))
    }

    @Test
    fun webAssets_hubHasNoNetworkModeStrip_andChatMatchesIndexHudTheme() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hubHtml = context.assets.open("hub/hub.html").bufferedReader().use { it.readText() }
        assertFalse("Hub must not contain net-strip", hubHtml.contains("class=\"net-strip\""))
        assertFalse("Hub must not contain ASK FIRST pill", hubHtml.contains("ASK FIRST"))
        assertFalse("Hub must not contain LAN ONLY pill", hubHtml.contains("LAN ONLY"))
        assertTrue("Hub preserves core tabs", hubHtml.contains("data-tab=\"tools\"") && hubHtml.contains("data-tab=\"memory\""))

        val chatHtml = context.assets.open("chat/chat.html").bufferedReader().use { it.readText() }
        assertTrue("Chat HTML uses Index HUD dark radial palette", chatHtml.contains("#02060C") && chatHtml.contains("#06314D"))
        assertTrue("Chat HTML exposes Copy Chat action", chatHtml.contains("copyFullChat()"))
        assertTrue("Chat HTML exposes Camera capture button", chatHtml.contains("captureCamera()"))
        assertTrue("Chat HTML exposes Photo upload button", chatHtml.contains("pickPhoto()"))
        assertTrue("Chat HTML exposes File upload button", chatHtml.contains("pickDocument()"))
        assertTrue("Chat HTML exposes Memory badge", chatHtml.contains("memoryBadgeBtn"))
    }

    @Test
    fun composeChatWorkspace_supportsIndexHudControls_copyChat_cameraMediaButtons_andMemory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        var cameraClicked = false
        var photoClicked = false
        var fileClicked = false
        val savedFacts = mutableListOf<String>()

        val sampleTurns = listOf(
            ChatTurn(id = "turn_1", userTranscript = "Summarize our architecture", headingResponse = "HEADING AI uses a clean MVVM + ToolExecutor pipeline.")
        )
        val sampleMemories = listOf(
            MemoryEntity(id = 10L, category = "Personal", key = "creator", value = "Veer", rawText = "Creator is Veer")
        )

        composeRule.setContent {
            heading.ai.ztra.ui.compose.HeadingAiApp(
                initialScreen = heading.ai.ztra.ui.compose.HeadingScreen.CHAT,
                userName = "Veer",
                providers = heading.ai.ztra.network.provider.ProviderRouter.instance.getAllProviders(),
                activeProviderId = "gemini",
                chatTurns = sampleTurns,
                pendingAttachmentLabel = null,
                isChatSending = false,
                onSendMessage = {},
                onClearAttachment = {},
                onPickPhoto = { photoClicked = true },
                onPickDocument = { fileClicked = true },
                onClearChat = {},
                memories = sampleMemories,
                onAddMemory = { fact ->
                    savedFacts.add(fact)
                    "Saved to Memory Core"
                },
                onboardingCompleted = true,
                reducedMotion = true,
                extensions = heading.ai.ztra.ui.compose.HeadingAppExtensions(
                    onCaptureCamera = { cameraClicked = true }
                )
            )
        }
        composeRule.waitForIdle()

        // Direct Camera, Upload Photo, Upload File, Memory chip, and Copy Full Chat controls are visible
        composeRule.onNodeWithTag("chat_camera_btn").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("chat_upload_photo_btn").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("chat_upload_file_btn").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(cameraClicked)
        assertTrue(photoClicked)
        assertTrue(fileClicked)

        // Gemini-style single-output copy
        composeRule.onNodeWithTag("chat_copy_turn_turn_1").performClick()
        composeRule.waitForIdle()
        val copiedSingle = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertEquals("HEADING AI uses a clean MVVM + ToolExecutor pipeline.", copiedSingle)

        // Copy full conversation button
        composeRule.onNodeWithTag("chat_copy_full_btn").performClick()
        composeRule.waitForIdle()
        val copiedFull = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copiedFull.contains("You: Summarize our architecture"))
        assertTrue(copiedFull.contains("HEADING AI: HEADING AI uses a clean MVVM + ToolExecutor pipeline."))

        // Per-turn Remember button saves to memory
        composeRule.onNodeWithTag("chat_save_memory_turn_1").performClick()
        composeRule.waitForIdle()
        assertTrue(savedFacts.any { it.contains("MVVM + ToolExecutor") })

        // Memory badge opens Quick Memory dialog & saves new fact
        composeRule.onNodeWithTag("chat_memory_chip").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Memory Core (1)").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_quick_memory_input").performTextReplacement("Prefer dark Index HUD theme")
        composeRule.onNodeWithTag("chat_quick_memory_save_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(savedFacts.contains("Prefer dark Index HUD theme"))
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()
    }
}
