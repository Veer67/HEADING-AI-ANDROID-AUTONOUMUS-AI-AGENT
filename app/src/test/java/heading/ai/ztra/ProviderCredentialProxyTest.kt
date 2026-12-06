package heading.ai.ztra

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.network.provider.CredentialSource
import heading.ai.ztra.network.provider.OpenAiCompatibleProvider
import heading.ai.ztra.network.provider.ProviderCredentialResolver
import heading.ai.ztra.network.provider.ProviderMessage
import heading.ai.ztra.network.provider.ProviderModel
import heading.ai.ztra.network.provider.ProviderProxyConfig
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.security.DiagnosticRedactor
import heading.ai.ztra.security.SecretStorage
import heading.ai.ztra.ui.compose.HeadingAiApp
import heading.ai.ztra.ui.compose.HeadingAppExtensions
import heading.ai.ztra.ui.compose.HeadingScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class ProviderCredentialProxyTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun proxyUrlValidation_rejectsCleartextOrEmbeddedCredentials() {
        assertTrue(ProviderProxyConfig.validateProxyBaseUrl("http://insecure.example.com").isFailure)
        assertTrue(ProviderProxyConfig.validateProxyBaseUrl("https://user:pass@proxy.example.com").isFailure)
        assertTrue(ProviderProxyConfig.validateProxyBaseUrl("https://localhost").isFailure)
        assertTrue(ProviderProxyConfig.validateProxyBaseUrl("").isFailure)

        val valid = ProviderProxyConfig.validateProxyBaseUrl("https://gateway.heading.example.com/ai/")
        assertTrue(valid.isSuccess)
        assertEquals("https://gateway.heading.example.com/ai", valid.getOrThrow())
    }

    @Test
    fun credentialResolver_defaultsToByok_andPersistsEncryptedProxyConfig() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = SecretStorage(context)
        val resolver = ProviderCredentialResolver(storage)
        resolver.clearProxyConfig()

        assertEquals(CredentialSource.KEYSTORE_BYOK, resolver.activeCredentialSource())
        assertFalse(resolver.loadProxyConfig().isActive)

        val saved = resolver.saveProxyConfig(
            enabled = true,
            baseUrl = "https://proxy.heading-app.example.com/v2/",
            newToken = "proxy_secret_123456"
        )
        assertTrue(saved.isSuccess)
        assertEquals(CredentialSource.OPTIONAL_HTTPS_PROXY, resolver.activeCredentialSource())
        assertEquals("https://proxy.heading-app.example.com/v2", saved.getOrThrow().proxyBaseUrl)
        assertTrue(saved.getOrThrow().hasToken)

        val (resolvedUrl, headers) = saved.getOrThrow().resolveEndpoint(
            directUrl = "https://api.openai.com/v1/chat/completions",
            providerId = "openai"
        )
        assertEquals("https://proxy.heading-app.example.com/v2/v1/chat/completions", resolvedUrl)
        assertEquals("openai", headers["X-Heading-Target-Provider"])
        assertEquals("https://api.openai.com/v1/chat/completions", headers["X-Heading-Target-Url"])
        assertEquals("proxy_secret_123456", headers["X-Heading-Proxy-Token"])
    }

    @Test
    fun diagnosticRedactor_masksProxyAndProviderAuthHeaders() {
        val raw = "Error x-heading-proxy-token=mySecret999 x-goog-api-key=AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz123 Bearer tok_abc123"
        val redacted = DiagnosticRedactor.redact(raw)
        assertFalse(redacted.contains("mySecret999"))
        assertFalse(redacted.contains("AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz123"))
        assertFalse(redacted.contains("tok_abc123"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun providerRouter_enforcesNetworkPolicyEvenWhenProxyIsActive_andCompletesLocalHttpRequest() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        val router = ProviderRouter.createTestInstance()
        router.updateProxyConfig(prefs, true, "https://proxy.heading-app.example.com", "tok-1")

        val blocked = router.sendMessage(
            messages = listOf(ProviderMessage("user", "Hello")),
            apiKey = "",
            mode = NetworkMode.LAN_ONLY
        )
        assertTrue(blocked.isFailure)

        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val acceptThread = thread(isDaemon = true) {
            try {
                server.accept().use { sock ->
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val body = """{"choices":[{"message":{"content":"Mock OK"}}]}"""
                    val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                    sock.getOutputStream().write(resp.toByteArray())
                    sock.getOutputStream().flush()
                }
            } catch (_: Exception) {
            }
        }
        try {
            val baseUrl = "http://127.0.0.1:${server.localPort}/v1"
            val provider = OpenAiCompatibleProvider(
                providerId = "mock_openai",
                displayName = "Mock OpenAI",
                baseUrl = baseUrl,
                defaultModels = listOf(ProviderModel("gpt-4o-mini", "GPT-4o Mini", "mock_openai"))
            )
            val res = provider.sendMessage("gpt-4o-mini", listOf(ProviderMessage("user", "Ping")), "test-key")
            assertTrue(res.isSuccess)
            assertEquals("Mock OK", res.getOrNull())
        } finally {
            server.close()
            acceptThread.join(500)
            router.clearProxyConfig(prefs)
        }
    }

    @Test
    fun streamCancellation_propagatesCancellationExceptionCleanly() = runBlocking {
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val acceptThread = thread(isDaemon = true) {
            try {
                server.accept().use { sock ->
                    Thread.sleep(2500L)
                }
            } catch (_: Exception) {
            }
        }
        try {
            val baseUrl = "http://127.0.0.1:${server.localPort}/v1"
            val provider = OpenAiCompatibleProvider(
                providerId = "slow_openai",
                displayName = "Slow OpenAI",
                baseUrl = baseUrl,
                defaultModels = listOf(ProviderModel("gpt-4o", "GPT-4o", "slow_openai"))
            )
            val job = async(Dispatchers.IO) {
                provider.sendMessage("gpt-4o", listOf(ProviderMessage("user", "Hi")), "sk-test-key-123456")
            }
            delay(100)
            job.cancel()
            val cancelled = try {
                job.await()
                false
            } catch (_: CancellationException) {
                true
            }
            assertTrue(cancelled)
        } finally {
            server.close()
            acceptThread.join(500)
        }
    }

    @Test
    fun aiProvidersScreen_rendersOptionalProxyAdapterCardAndExpandableControls() {
        val router = ProviderRouter.createTestInstance()
        composeRule.setContent {
            HeadingAiApp(
                initialScreen = HeadingScreen.PROVIDERS,
                providers = router.getAllProviders(),
                onboardingCompleted = true,
                reducedMotion = true,
                extensions = HeadingAppExtensions(proxyConfig = ProviderProxyConfig())
            )
        }

        composeRule.onNodeWithTag("provider_proxy_adapter_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_proxy_panel_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("proxy_url_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("save_proxy_config_btn").performScrollTo().assertIsDisplayed()
    }
}
