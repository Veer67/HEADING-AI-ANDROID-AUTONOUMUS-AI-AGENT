package heading.ai.ztra

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.automation.phone.PhoneControlManager
import heading.ai.ztra.automation.safety.RiskTier
import heading.ai.ztra.data.memory.MemoryManager
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.mcp.McpHubManager
import heading.ai.ztra.mcp.McpServerHost
import heading.ai.ztra.mcp.UbuntuSecurityPolicy
import heading.ai.ztra.network.provider.GeminiProvider
import heading.ai.ztra.network.provider.ProviderMessage
import heading.ai.ztra.ui.settings.SettingsActivity
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.Socket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CloudSyncAndSecurityTest {

    @Test
    fun mcpHub_locksOutPinAfterFiveFailedAttempts_andRateLimitsIp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        val mcp = McpHubManager.getInstance(context, prefs)
        mcp.setEnabled(true)

        val generated = mcp.generatePairingPin()
        repeat(4) { idx ->
            val attempt = mcp.approvePairing("Attacker", "00000$idx", remoteIp = "10.0.0.51")
            assertTrue("Attempt ${idx + 1} should fail", attempt.isFailure)
        }
        val fifthFail = mcp.approvePairing("Attacker", "999999", remoteIp = "10.0.0.51")
        assertTrue(fifthFail.isFailure)
        assertNull("Active PIN must be invalidated after 5 failed attempts", mcp.activePin.value)

        val replayValid = mcp.approvePairing("Victim", generated.pin, remoteIp = "10.0.0.52")
        assertTrue("Replaying invalidated PIN must fail", replayValid.isFailure)

        val freshPin = mcp.generatePairingPin()
        repeat(8) {
            mcp.approvePairing("Flooder", "111111", remoteIp = "10.0.0.99")
            if (mcp.activePin.value == null) mcp.generatePairingPin()
        }
        val throttled = mcp.approvePairing("Flooder", freshPin.pin, remoteIp = "10.0.0.99")
        assertTrue("9th attempt from same IP within 60s must be throttled", throttled.isFailure)
        assertTrue(throttled.exceptionOrNull()?.message.orEmpty().contains("Too many pairing attempts"))
    }

    @Test
    fun mcpServerHost_enforcesStrictContentLengthValidation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        val mcp = McpHubManager.getInstance(context, prefs)
        mcp.setEnabled(true)
        val host = McpServerHost(mcp)
        val port = host.start(bindAddress = "127.0.0.1", port = 0).getOrThrow()
        try {
            val respNeg = sendRawHttp(
                port = port,
                raw = "POST /pair HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: -5\r\nConnection: close\r\n\r\n"
            )
            assertTrue("Expected HTTP 400 for negative Content-Length, got: $respNeg", respNeg.startsWith("HTTP/1.1 400"))

            val respBad = sendRawHttp(
                port = port,
                raw = "POST /pair HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: notanumber\r\nConnection: close\r\n\r\n"
            )
            assertTrue("Expected HTTP 400 for malformed Content-Length, got: $respBad", respBad.startsWith("HTTP/1.1 400"))

            val respLarge = sendRawHttp(
                port = port,
                raw = "POST /pair HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: 200000\r\nConnection: close\r\n\r\n"
            )
            assertTrue("Expected HTTP 413 for oversized Content-Length, got: $respLarge", respLarge.startsWith("HTTP/1.1 413"))
        } finally {
            host.stop()
        }
    }

    @Test
    fun memoryManager_blocksSensitiveCredentials() {
        assertTrue(MemoryManager.containsSensitiveCredential("my api key is AIzaSySecretKey1234567890"))
        assertTrue(MemoryManager.containsSensitiveCredential("remember otp 492811"))
        assertTrue(MemoryManager.containsSensitiveCredential("password = hunter2"))
        assertFalse(MemoryManager.containsSensitiveCredential("I prefer dark mode and concise Kotlin snippets"))
    }

    @Test
    fun settingsActivity_neverExposesPlaintextApiKeysToWebViewJson_andManifestDisablesBackup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        val rawGeminiSecret = "AIzaSyVerySecretTestKey9876543210"
        val rawElevenSecret = "sk_eleven_secret_1234567890abcdef"
        prefs.secretStorage.setProviderApiKey("gemini", rawGeminiSecret)
        prefs.secretStorage.setProviderApiKey("elevenlabs", rawElevenSecret)

        try {
            val controller = Robolectric.buildActivity(SettingsActivity::class.java).create()
            val activity = controller.get()
            val method = SettingsActivity::class.java.getDeclaredMethod("getInitialSettingsJson")
            method.isAccessible = true
            val jsonStr = method.invoke(activity) as String

            assertFalse("Raw Gemini key must never be serialized to WebView JS", jsonStr.contains(rawGeminiSecret))
            assertFalse("Raw ElevenLabs key must never be serialized to WebView JS", jsonStr.contains(rawElevenSecret))

            val parsed = JSONObject(jsonStr)
            assertTrue(parsed.getBoolean("hasGeminiKey"))
            assertTrue(parsed.getBoolean("hasElevenLabsKey"))
            assertTrue(parsed.getString("maskedGeminiKey").contains("••••"))
            assertFalse(parsed.has("apiKey"))
            assertFalse(parsed.has("elevenLabsKey"))
            assertFalse(parsed.has("youtubeApiKey"))
        } finally {
            prefs.secretStorage.clearProviderApiKey("gemini")
            prefs.secretStorage.clearProviderApiKey("elevenlabs")
        }

        val appFlags = context.applicationInfo.flags
        assertEquals(
            "Manifest must disable allowBackup for private key/memory stores",
            0,
            appFlags and ApplicationInfo.FLAG_ALLOW_BACKUP
        )
    }

    @Test
    fun ubuntuPolicy_blocksChainingBypassAndBackslashOrNullTraversal() {
        val newlineCmd = UbuntuSecurityPolicy.evaluateTerminalCommand("ls\nid")
        assertTrue(newlineCmd.requiresConfirmation)
        assertEquals(RiskTier.T2_EXTERNAL_CONFIRMABLE, newlineCmd.riskTier)

        val ampCmd = UbuntuSecurityPolicy.evaluateTerminalCommand("ls & id")
        assertTrue(ampCmd.requiresConfirmation)
        assertEquals(RiskTier.T2_EXTERNAL_CONFIRMABLE, ampCmd.riskTier)

        val findExec = UbuntuSecurityPolicy.evaluateTerminalCommand("find . -exec sh \\;")
        assertTrue(findExec.requiresConfirmation)

        val grepPre = UbuntuSecurityPolicy.evaluateTerminalCommand("grep --pre=id foo bar")
        assertTrue(grepPre.requiresConfirmation)

        val safeLs = UbuntuSecurityPolicy.evaluateTerminalCommand("ls -la")
        assertTrue(safeLs.allowed)
        assertFalse(safeLs.requiresConfirmation)
        assertEquals(RiskTier.T0_READ_ONLY, safeLs.riskTier)

        assertFalse(UbuntuSecurityPolicy.evaluateFileOperation("read", "..\\etc\\passwd").allowed)
        assertFalse(UbuntuSecurityPolicy.evaluateFileOperation("read", "notes\u0000.txt").allowed)
        assertTrue(UbuntuSecurityPolicy.evaluateFileOperation("read", "notes/todo.txt").allowed)
    }

    @Test
    fun networkMode_andPhoneControlManager_enforceSchemeAndLanIpValidation() {
        assertTrue(NetworkMode.isLanOrLoopbackUrl("http://[::1]:8765"))
        assertTrue(NetworkMode.isLanOrLoopbackUrl("http://[fd12:3456:789a::1]:8765"))
        assertTrue(NetworkMode.isLanOrLoopbackUrl("http://192.168.1.50:8765"))
        assertTrue(NetworkMode.isLanOrLoopbackUrl("http://localhost:8765"))

        assertFalse(NetworkMode.isLanOrLoopbackUrl("http://0.0.0.0:8765"))
        assertFalse(NetworkMode.isLanOrLoopbackUrl("http://169.254.169.254/latest/meta-data"))
        assertFalse(NetworkMode.isLanOrLoopbackUrl("file:///etc/passwd"))
        assertFalse(NetworkMode.isLanOrLoopbackUrl("javascript:alert(1)"))
        assertFalse(NetworkMode.isLanOrLoopbackUrl("https://evil.example.com"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val phoneControl = PhoneControlManager(context)

        assertNull(phoneControl.validateSafeWebUri("javascript:alert(1)", normalizeDomain = false).first)
        assertNull(phoneControl.validateSafeWebUri("file:///etc/passwd", normalizeDomain = false).first)
        assertNull(phoneControl.validateSafeWebUri("upi://pay?pa=evil@upi", normalizeDomain = false).first)
        assertNull(phoneControl.validateSafeWebUri("https://paytm.com/transfer", normalizeDomain = true).first)

        val valid = phoneControl.validateSafeWebUri("vercel.com", normalizeDomain = true).first
        assertNotNull(valid)
        assertEquals("https://vercel.com", valid.toString())
    }

    @Test
    fun geminiProvider_sendsApiKeyInHeaderNotUrlQueryString() = runTest {
        var capturedUrl = ""
        var capturedHeader = ""
        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedUrl = req.url.toString()
                capturedHeader = req.header("x-goog-api-key").orEmpty()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"candidates":[{"content":{"parts":[{"text":"pong"}]}}]}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val provider = GeminiProvider(mockHttp)
        val secretKey = "AIzaSyHeaderOnlyTestKey12345"
        val res = provider.sendMessage("gemini-2.5-flash", listOf(ProviderMessage("user", "ping")), secretKey)

        assertTrue(res.isSuccess)
        assertEquals("pong", res.getOrNull())
        assertEquals(secretKey, capturedHeader)
        assertFalse("API key must not appear in request URL query string", capturedUrl.contains("key="))
        assertFalse("API key must not appear in request URL", capturedUrl.contains(secretKey))
    }

    private fun sendRawHttp(port: Int, raw: String): String {
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 3000
            sock.getOutputStream().write(raw.toByteArray(Charsets.UTF_8))
            sock.getOutputStream().flush()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (true) {
                val n = sock.getInputStream().read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}
