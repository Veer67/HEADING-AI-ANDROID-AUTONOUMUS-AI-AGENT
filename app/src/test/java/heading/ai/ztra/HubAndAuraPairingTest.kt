package heading.ai.ztra

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.mcp.LanDesktopDiscovery
import heading.ai.ztra.mcp.McpHubManager
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HubAndAuraPairingTest {

    private lateinit var context: Context
    private lateinit var prefs: AppPreferences
    private lateinit var mcpHub: McpHubManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = AppPreferences(context)
        mcpHub = McpHubManager.getInstance(context, prefs)
        mcpHub.setEnabled(false)
    }

    @After
    fun tearDown() {
        mcpHub.pairedClients.value.forEach { mcpHub.revokeClient(it.clientId) }
        mcpHub.setEnabled(false)
    }

    @Test
    fun lanDesktopDiscovery_parsesPairingUrisJsonAndRejectsInvalidPayloads() {
        val uriTarget = LanDesktopDiscovery.parsePairingPayload(
            "heading-pair://v1?url=http%3A%2F%2F192.168.1.42%3A8765&pin=948271&type=desktop"
        )
        assertNotNull(uriTarget)
        assertEquals("http://192.168.1.42:8765", uriTarget!!.url)
        assertEquals("948271", uriTarget.pin)
        assertEquals("desktop", uriTarget.type)

        val jsonTarget = LanDesktopDiscovery.parsePairingPayload(
            """{"url":"http://10.0.0.5:8765/","pin":"123456","type":"ubuntu"}"""
        )
        assertNotNull(jsonTarget)
        assertEquals("http://10.0.0.5:8765", jsonTarget!!.url)
        assertEquals("123456", jsonTarget.pin)

        val freeformTarget = LanDesktopDiscovery.parsePairingPayload(
            "Connect http://192.168.50.10:8765 PIN 654321"
        )
        assertNotNull(freeformTarget)
        assertEquals("http://192.168.50.10:8765", freeformTarget!!.url)
        assertEquals("654321", freeformTarget.pin)

        assertNull(LanDesktopDiscovery.parsePairingPayload("heading-pair://v1?pin=123456"))
        assertNull(LanDesktopDiscovery.parsePairingPayload("javascript:alert(1)"))
    }

    @Test
    fun lanDesktopDiscovery_discoversLiveLoopbackDesktopAndRespectsOfflineOnly() = runBlocking {
        val mockAgent = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val running = AtomicBoolean(true)
        val body = """
            {
              "service": "heading-desktop-agent",
              "version": "2.6.0",
              "hostname": "veer-ubuntu-box",
              "platform": {"os": "Linux", "version": "Ubuntu 24.04"},
              "pairing_pin_active": true
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val acceptThread = thread(isDaemon = true) {
            while (running.get()) {
                try {
                    mockAgent.accept().use { socket ->
                        val reader = socket.getInputStream().bufferedReader()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val header = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().apply {
                            write(header.toByteArray(Charsets.US_ASCII))
                            write(body)
                            flush()
                        }
                    }
                } catch (_: Exception) {
                    if (!running.get()) break
                }
            }
        }
        val candidateUrl = "http://127.0.0.1:${mockAgent.localPort}"
        try {
            val offlineResult = LanDesktopDiscovery.discoverLocalHosts(
                context = context,
                networkMode = NetworkMode.OFFLINE_ONLY,
                extraCandidateUrls = listOf(candidateUrl)
            )
            assertTrue("OFFLINE_ONLY must block LAN host discovery", offlineResult.isEmpty())

            val lanResult = LanDesktopDiscovery.discoverLocalHosts(
                context = context,
                networkMode = NetworkMode.LAN_ONLY,
                extraCandidateUrls = listOf(candidateUrl)
            )
            assertTrue("Live desktop candidate must be discovered", lanResult.any { it.baseUrl == candidateUrl && it.name == "veer-ubuntu-box" })
        } finally {
            running.set(false)
            runCatching { mockAgent.close() }
            acceptThread.join(1000L)
        }
    }

    @Test
    fun mcpHub_enableAndStartServer_servesHttpPairAndRpc_andNeverLeaksSecretTokenInSnippet() {
        val port = mcpHub.enableAndStartServer(bindAddress = "127.0.0.1", port = 0).getOrThrow()
        assertTrue(port > 0)
        assertTrue(mcpHub.isServerRunning.value)

        val pin = mcpHub.generatePairingPin()
        val bundle = mcpHub.buildPairingBundle(useLoopbackForAdb = true)
        assertTrue(bundle.getString("pairingUri").startsWith("heading-pair://v1?"))
        assertTrue(bundle.getString("cliPairCommand").contains("--pair-phone http://127.0.0.1:$port"))
        assertTrue(bundle.getString("adbCommand").contains("adb forward tcp:$port tcp:$port"))

        val client = OkHttpClient()
        val healthReq = Request.Builder().url("http://127.0.0.1:$port/health").get().build()
        client.newCall(healthReq).execute().use { resp ->
            assertEquals(200, resp.code)
            val json = JSONObject(resp.body!!.string())
            assertTrue(json.getBoolean("serverRunning"))
        }

        val pairBody = JSONObject()
            .put("clientName", "Cursor Test")
            .put("pin", pin.pin)
            .toString()
            .toRequestBody("application/json".toMediaType())
        val pairReq = Request.Builder().url("http://127.0.0.1:$port/pair").post(pairBody).build()
        var pairedClientId = ""
        var issuedToken = ""
        client.newCall(pairReq).execute().use { resp ->
            assertEquals(200, resp.code)
            val json = JSONObject(resp.body!!.string())
            pairedClientId = json.getString("clientId")
            issuedToken = json.getString("token")
        }
        assertTrue(issuedToken.isNotBlank())

        // Config snippets must use placeholder, NEVER leaking issuedToken back into UI DOM
        val snippet = mcpHub.buildClientConfigSnippet("http://127.0.0.1:$port")
        assertTrue(snippet.contains("<TOKEN_FROM_PAIR_COMMAND>"))
        assertFalse("Issued secret token must NEVER appear in Hub config snippet", snippet.contains(issuedToken))

        val mcpRemoteSnippet = mcpHub.buildMcpRemoteConfigSnippet("http://127.0.0.1:$port")
        assertTrue(mcpRemoteSnippet.contains("mcp-remote"))
        assertTrue(mcpRemoteSnippet.contains("<TOKEN_FROM_PAIR_COMMAND>"))
        assertFalse(mcpRemoteSnippet.contains(issuedToken))

        val claudeCmd = mcpHub.buildClaudeCodeCommand("http://127.0.0.1:$port")
        assertTrue(claudeCmd.contains("claude mcp add"))
        assertFalse(claudeCmd.contains(issuedToken))

        // GET /mcp metadata probe for mcp-remote
        val mcpInfoReq = Request.Builder().url("http://127.0.0.1:$port/mcp").get().build()
        client.newCall(mcpInfoReq).execute().use { resp ->
            assertEquals(200, resp.code)
            val info = JSONObject(resp.body!!.string())
            assertEquals("HEADING-AI-MCP", info.getString("name"))
        }

        // Live authenticated tools/list call using ONLY Authorization: Bearer <token> (no X-Heading-Client-Id)
        val rpcBody = """{"jsonrpc":"2.0","id":7,"method":"tools/list"}"""
            .toRequestBody("application/json".toMediaType())
        val rpcReq = Request.Builder()
            .url("http://127.0.0.1:$port/mcp")
            .addHeader("Authorization", "Bearer $issuedToken")
            .post(rpcBody)
            .build()
        client.newCall(rpcReq).execute().use { resp ->
            assertEquals(200, resp.code)
            val rpcJson = JSONObject(resp.body!!.string())
            assertTrue(rpcJson.has("result"))
        }

        val trackedClient = mcpHub.pairedClients.value.first { it.clientId == pairedClientId }
        assertTrue("lastSeenMs must update on live JSON-RPC call", trackedClient.lastSeenMs > 0L)
    }

    @Test
    fun hubHtml_containsLogicalOverviewAuraPairingAndUbuntuWorkspaceWithoutRemoteDesktop() {
        val hubHtml = context.assets.open("hub/hub.html").bufferedReader().use { it.readText() }
        assertTrue(hubHtml.contains("grid-bg"))
        assertTrue(hubHtml.contains("hubReadinessStrip"))
        assertTrue(hubHtml.contains("mcpModePhoneHostBtn"))
        assertTrue(hubHtml.contains("mcpModeDesktopLinkBtn"))
        assertTrue(hubHtml.contains("scanLanDesktops()"))
        assertTrue(hubHtml.contains("ubuntuSubtabBar"))
        assertTrue(hubHtml.contains("double_tap"))
        assertTrue(hubHtml.contains("long_press"))
        assertTrue(hubHtml.contains("hubDialogModal"))
        assertFalse("Remote Desktop must remain absent from hub.html", hubHtml.contains("Remote Desktop"))
        assertFalse("Third-party AURA branding must remain absent from hub.html", hubHtml.contains("AURA", ignoreCase = true))
        assertFalse("Legacy browser confirm() must not be used in hub.html", hubHtml.contains("confirm("))
        assertFalse("Legacy browser prompt() must not be used in hub.html", hubHtml.contains("prompt("))

        listOf("tools", "skills", "voice", "offline", "tasks", "memory", "device", "mcp", "diagnostics").forEach { tab ->
            assertTrue("Missing data-tab=\"$tab\"", hubHtml.contains("data-tab=\"$tab\""))
            assertTrue("Missing id=\"panel-$tab\"", hubHtml.contains("id=\"panel-$tab\""))
        }
    }
}
