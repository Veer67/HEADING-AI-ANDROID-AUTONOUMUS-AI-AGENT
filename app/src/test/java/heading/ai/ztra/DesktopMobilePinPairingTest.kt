package heading.ai.ztra

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.mcp.McpHubManager
import heading.ai.ztra.mcp.McpPairingPin
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.ui.compose.HeadingAppExtensions
import heading.ai.ztra.ui.compose.UbuntuControlScreen
import heading.ai.ztra.ui.theme.HeadingMaterialTheme
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DesktopMobilePinPairingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var app: HeadingApp
    private lateinit var prefs: AppPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        app = HeadingApp.instance
        prefs = app.preferences
        prefs.networkMode = NetworkMode.LAN_ONLY
        app.ubuntuAgentManager.pairedDevices.value.forEach { dev ->
            app.desktopCompanionClient.revokePairedDevice(dev.deviceId)
        }
        app.ubuntuAgentManager.syncDevicesFromStorage()
    }

    @Test
    fun phonePinDesktopClaimRegistersWindowsAndUbuntuCompanionOverHttp() {
        val hub = McpHubManager.getInstance(context, prefs)
        val portRes = hub.enableAndStartServer(bindAddress = "127.0.0.1", port = 0)
        assertTrue("Expected MCP HTTP server to start on loopback", portRes.isSuccess)
        val port = portRes.getOrThrow()

        try {
            val generated = hub.generatePairingPin()
            val client = OkHttpClient()

            // 1. Wrong PIN must be rejected with HTTP 403 and NOT register desktop
            val badPayload = JSONObject()
                .put("pin", "000000")
                .put("device_id", "win11-wrong")
                .put("device_name", "Workstation-Bad")
                .put("os_name", "Windows 11")
                .put("session_type", "windows-desktop")
                .put("companion_url", "http://127.0.0.1:8765")
                .put("desktop_token", "hdt_bad_token_1234567890abcdef")
                .toString()
            val badReq = Request.Builder()
                .url("http://127.0.0.1:$port/pair/desktop-claim")
                .post(badPayload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(badReq).execute().use { resp ->
                assertEquals(403, resp.code)
            }
            assertTrue(app.desktopCompanionClient.listPairedDevices().none { it.deviceId == "win11-wrong" })

            // 2. Valid 6-digit Phone PIN registers desktop in DesktopCompanionClient + UbuntuAgentManager
            val validDesktopToken = "hdt_windows11_bearer_token_abcdef123456"
            val goodPayload = JSONObject()
                .put("pin", generated.pin)
                .put("device_id", "win11-host-01")
                .put("device_name", "Veer-Windows-Workstation")
                .put("os_name", "Windows 11 Pro")
                .put("session_type", "windows-desktop")
                .put("companion_url", "http://127.0.0.1:8765")
                .put("desktop_token", validDesktopToken)
                .put("capabilities", JSONArray(listOf("files_workspace", "cursor_keyboard", "ubuntu_terminal")))
                .toString()
            val goodReq = Request.Builder()
                .url("http://127.0.0.1:$port/pair/desktop-claim")
                .post(goodPayload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(goodReq).execute().use { resp ->
                assertEquals(200, resp.code)
                val json = JSONObject(resp.body?.string().orEmpty())
                assertTrue(json.optBoolean("ok"))
                assertEquals("win11-host-01", json.optString("deviceId"))
                assertTrue(json.optString("token").isNotBlank())
                assertTrue(json.optString("clientId").startsWith("mcp-"))
            }

            // 3. Desktop is persisted + bearer token stored securely in SecretStorage
            val paired = app.desktopCompanionClient.listPairedDevices().firstOrNull { it.deviceId == "win11-host-01" }
            assertNotNull(paired)
            assertEquals("Veer-Windows-Workstation", paired!!.name)
            assertEquals("Windows 11 Pro", paired.os)
            assertEquals(validDesktopToken, prefs.secretStorage.getMcpSecret("desktop_win11-host-01"))
            assertFalse(app.ubuntuAgentManager.pairedDevices.value.isEmpty())

            // 4. Single-use PIN cannot be replayed
            val replayReq = Request.Builder()
                .url("http://127.0.0.1:$port/pair/desktop-claim")
                .post(goodPayload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(replayReq).execute().use { resp ->
                assertEquals(403, resp.code)
            }
        } finally {
            hub.stopServer()
            hub.setEnabled(false)
        }
    }

    @Test
    fun ubuntuControlScreenShowsPhonePinPairingCardAndTriggersGenerate() {
        var generateClicked = false
        composeRule.setContent {
            HeadingMaterialTheme {
                UbuntuControlScreen(
                    connectionState = UbuntuConnectionState(),
                    pairedDevices = emptyList(),
                    resources = null,
                    directoryListing = null,
                    openedFile = null,
                    processes = emptyList(),
                    terminalHistory = emptyList(),
                    auditEntries = emptyList(),
                    busyAction = false,
                    onPairHost = { _, _ -> },
                    onSelectDevice = {},
                    onRevokeDevice = {},
                    onRefreshConnection = {},
                    onRefreshResources = {},
                    onBrowseDirectory = {},
                    onReadFile = {},
                    onWriteFile = { _, _ -> },
                    onDeleteFile = {},
                    onExecuteCommand = {},
                    onRefreshProcesses = {},
                    onSignalProcess = { _, _ -> },
                    onBack = {},
                    onOpenVoiceOverlay = {},
                    extensions = HeadingAppExtensions(
                        mcpServerRunning = true,
                        mcpServerPort = 8765,
                        mcpLanIp = "192.168.1.44",
                        mcpActivePin = McpPairingPin("829410", System.currentTimeMillis() + 90_000L),
                        onGenerateMobilePairPin = { generateClicked = true }
                    )
                )
            }
        }

        composeRule.onNodeWithTag("ubuntu_mobile_pin_card").assertIsDisplayed()
        composeRule.onNodeWithText("Phone URL: http://192.168.1.44:8765").assertIsDisplayed()
        composeRule.onNodeWithTag("ubuntu_mobile_pin_value").assertIsDisplayed()
        composeRule.onNodeWithTag("ubuntu_generate_mobile_pin_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(generateClicked)
    }
}
