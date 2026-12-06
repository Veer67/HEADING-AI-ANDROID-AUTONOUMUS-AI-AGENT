package heading.desktop

import com.sun.net.httpserver.HttpServer
import heading.desktop.network.DesktopAiClient
import heading.desktop.network.DesktopPhoneClient
import heading.desktop.storage.DesktopChatTurn
import heading.desktop.storage.DesktopSettings
import heading.desktop.storage.DesktopStorage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.prefs.Preferences

class DesktopCoreTest {

    @Test
    fun storage_jailsWorkspaceTraversal_andPersistsChats() {
        val tempRoot = Files.createTempDirectory("heading_desktop_test").toFile()
        val workspaceDir = File(tempRoot, "workspace").apply { mkdirs() }
        val prefs = Preferences.userRoot().node("heading-desktop-test-${System.nanoTime()}")
        val storage = DesktopStorage(prefs = prefs, appDataDir = File(tempRoot, "appdata"))

        try {
            val blocked = storage.resolveSafeWorkspaceFile(workspaceDir.absolutePath, "../outside.txt")
            assertTrue(blocked.isFailure)

            val saved = storage.writeWorkspaceText(workspaceDir.absolutePath, "hello.txt", "HEADING Linux")
            assertTrue(saved.isSuccess)
            assertEquals("HEADING Linux", storage.readWorkspaceText(workspaceDir.absolutePath, "hello.txt").getOrNull())

            val turns = listOf(DesktopChatTurn("1", "user", "Hi", "user", 123L))
            storage.saveChats(turns)
            assertEquals(1, storage.loadChats().size)
            assertEquals("Hi", storage.loadChats().first().text)
        } finally {
            prefs.removeNode()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun aiClient_parsesElevenLabsCredits_voiceLookup_andGeminiReply() = runBlocking {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        server.createContext("/v1/user/subscription") { ex ->
            val body = """{"tier":"starter","character_count":450,"character_limit":30000}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/v1/voices/v123") { ex ->
            val body = """{"voice_id":"v123","name":"VeerVoice","category":"cloned","preview_url":"https://cdn.example/p.mp3"}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        var capturedGeminiKeyHeader: String? = null
        var capturedGeminiQuery: String? = null
        server.createContext("/v1beta/models/gemini-2.5-flash:generateContent") { ex ->
            ex.requestBody.use { it.readBytes() }
            capturedGeminiKeyHeader = ex.requestHeaders.getFirst("x-goog-api-key")
            capturedGeminiQuery = ex.requestURI.rawQuery
            val body = """{"candidates":[{"content":{"parts":[{"text":"Desktop reply ok"}]}}]}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val client = DesktopAiClient(
                geminiBaseUrl = "$base/v1beta",
                elevenLabsBaseUrl = "$base/v1"
            )

            val credits = client.fetchElevenLabsCredits("sk_test").getOrThrow()
            assertEquals(29550, credits.remaining)
            assertEquals("starter", credits.tier)

            val voice = client.lookupElevenLabsVoice("sk_test", "v123").getOrThrow()
            assertEquals("VeerVoice", voice.name)
            assertEquals("https://cdn.example/p.mp3", voice.previewUrl)

            assertTrue(client.lookupElevenLabsVoice("sk_test", "../etc/passwd").isFailure)

            val reply = client.sendPrompt(
                settings = DesktopSettings(geminiApiKey = "gem_test", onlineMode = true),
                prompt = "Test",
                historyPairs = emptyList()
            ).getOrThrow()
            assertEquals("Desktop reply ok", reply)
            assertEquals("gem_test", capturedGeminiKeyHeader)
            assertEquals(null, capturedGeminiQuery)

            assertTrue(
                client.sendPrompt(
                    settings = DesktopSettings(geminiApiKey = "gem_test", activeModelId = "../../bad", onlineMode = true),
                    prompt = "Test",
                    historyPairs = emptyList()
                ).isFailure
            )
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun phoneClient_parsesPairingUri_pairsAndInvokesMcpTools() = runBlocking {
        val phoneServer = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        phoneServer.createContext("/health") { ex ->
            val body = """{"server":"HEADING-AI-MCP","status":"ok","serverRunning":true,"protocol":"2024-11-05","port":8765,"pairedClients":1}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        phoneServer.createContext("/pair") { ex ->
            ex.requestBody.use { it.readBytes() }
            val body = """{"clientId":"desk_1","token":"secret_tok_99","scopes":["device_status","perceive_screen"],"endpointUrl":"http://127.0.0.1:8765/mcp"}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        var capturedAuth: String? = null
        phoneServer.createContext("/mcp") { ex ->
            capturedAuth = ex.requestHeaders.getFirst("Authorization")
            val reqBody = String(ex.requestBody.use { it.readBytes() }, Charsets.UTF_8)
            val respBody = if (reqBody.contains("tools/list")) {
                """{"jsonrpc":"2.0","id":1,"result":{"tools":[{"name":"device_status","description":"Read device stats","riskTier":"T0","requiresConfirmation":false}]}}"""
            } else {
                """{"jsonrpc":"2.0","id":2,"result":{"status":"executed","tool":"device_status","riskTier":"T0","verified":true,"output":"Battery 88%"}}"""
            }.toByteArray()
            ex.sendResponseHeaders(200, respBody.size.toLong())
            ex.responseBody.use { it.write(respBody) }
        }
        phoneServer.start()

        try {
            val phoneClient = DesktopPhoneClient()
            val base = "http://127.0.0.1:${phoneServer.address.port}"
            val parsed = phoneClient.parsePairingInput("heading-pair://v1?url=$base&pin=654321&type=phone-mcp")
            assertEquals(base, parsed?.url)
            assertEquals("654321", parsed?.pin)

            val health = phoneClient.probeHealth(base).getOrThrow()
            assertTrue(health.serverRunning)
            assertEquals("ok", health.status)

            val paired = phoneClient.pairWithPin(base, "654321", "Linux Laptop").getOrThrow()
            assertEquals("desk_1", paired.clientId)
            assertEquals("secret_tok_99", paired.token)

            val tools = phoneClient.listTools(base, paired.token, paired.clientId).getOrThrow()
            assertEquals(1, tools.size)
            assertEquals("device_status", tools.first().name)

            val call = phoneClient.callTool(base, paired.token, paired.clientId, "device_status", "{}").getOrThrow()
            assertEquals("executed", call.status)
            assertEquals("Battery 88%", call.output)
            assertEquals("Bearer secret_tok_99", capturedAuth)
        } finally {
            phoneServer.stop(0)
        }
    }
}
