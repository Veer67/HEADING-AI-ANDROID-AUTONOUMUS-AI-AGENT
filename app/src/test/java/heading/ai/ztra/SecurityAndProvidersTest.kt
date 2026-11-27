package heading.ai.ztra

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.data.model.GeminiConstants
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.mcp.DesktopCompanionClient
import heading.ai.ztra.network.provider.CloudBlockedByNetworkModeException
import heading.ai.ztra.network.provider.CloudConsentRequiredException
import heading.ai.ztra.network.provider.ProviderMessage
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.security.DiagnosticRedactor
import heading.ai.ztra.security.SecretStorage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecurityAndProvidersTest {

    @Test
    fun secretStorage_migratesLegacyKey_masksAndClearsCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val legacyPrefs = context.getSharedPreferences("test_legacy_prefs", Context.MODE_PRIVATE)
        legacyPrefs.edit().putString("key_api_key", "AIzaSyTestExampleKey1234567890").commit()

        val secrets = SecretStorage(context)
        secrets.migrateLegacyApiKey(legacyPrefs, "key_api_key")

        assertFalse("Legacy plaintext key should be removed", legacyPrefs.contains("key_api_key"))
        assertEquals("AIzaSyTestExampleKey1234567890", secrets.getProviderApiKey("gemini"))
        assertEquals("AIza••••7890", secrets.maskedKey("gemini"))

        secrets.setProviderApiKey("openai", "sk-testOpenAiKey9876543210")
        assertTrue(secrets.hasProviderApiKey("openai"))
        assertEquals("sk-t••••3210", secrets.maskedKey("openai"))

        secrets.clearProviderApiKey("openai")
        assertFalse(secrets.hasProviderApiKey("openai"))
        assertEquals("Not configured", secrets.maskedKey("openai"))
    }

    @Test
    fun diagnosticRedactor_stripsAllSecretFormats() {
        val raw = "Crash with Gemini key=AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz123 " +
            "OpenAI sk-proj-1234567890abcdef1234567890 " +
            "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9 " +
            "otp=449911"
        val clean = DiagnosticRedactor.redact(raw)

        assertFalse(clean.contains("AIzaSy"))
        assertFalse(clean.contains("sk-proj"))
        assertFalse(clean.contains("eyJhbGci"))
        assertFalse(clean.contains("449911"))
        assertTrue(clean.contains("[REDACTED]"))
    }

    @Test
    fun providerRouter_exposesAllSevenProviders_andSwitchesActiveState() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        val router = ProviderRouter.instance

        val ids = router.getAllProviders().map { it.providerId }
        assertEquals(
            listOf("gemini", "openai", "claude", "deepseek", "qwen", "mistral", "openrouter"),
            ids
        )

        router.setActiveProvider("deepseek", "deepseek-chat", prefs)
        assertEquals("deepseek", router.activeProviderId.value)
        assertEquals("deepseek-chat", router.activeModelId.value)
        assertEquals("deepseek", prefs.activeProviderId)

        val missingKeyHealth = router.testConnection("openai", "", NetworkMode.ONLINE_ALLOWED)
        assertFalse(missingKeyHealth.reachable)
        assertEquals("Missing API Key", missingKeyHealth.statusLabel)

        val blockedHealth = router.testConnection("openai", "sk-test", NetworkMode.OFFLINE_ONLY)
        assertFalse(blockedHealth.reachable)
        assertTrue(blockedHealth.statusLabel.contains("Blocked"))
    }

    @Test
    fun networkMode_enforcesOfflineLanAndAskConsent_withNoSilentFallback() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        val router = ProviderRouter.instance
        router.setActiveProvider("openai", "gpt-4o", prefs)

        val msgs = listOf(ProviderMessage("user", "Hello"))

        // OFFLINE_ONLY blocks cloud
        val offlineRes = router.sendMessage(msgs, "sk-test", mode = NetworkMode.OFFLINE_ONLY)
        assertTrue(offlineRes.isFailure)
        assertTrue(offlineRes.exceptionOrNull() is CloudBlockedByNetworkModeException)

        // LAN_ONLY blocks public cloud
        val lanRes = router.sendMessage(msgs, "sk-test", mode = NetworkMode.LAN_ONLY)
        assertTrue(lanRes.isFailure)
        assertTrue(lanRes.exceptionOrNull() is CloudBlockedByNetworkModeException)

        // ASK_BEFORE_CLOUD requires per-turn consent
        val askRes = router.sendMessage(msgs, "sk-test", mode = NetworkMode.ASK_BEFORE_CLOUD, approvedForThisTurn = false)
        assertTrue(askRes.isFailure)
        assertTrue(askRes.exceptionOrNull() is CloudConsentRequiredException)

        // Non-Gemini provider with missing key and allowExplicitFallback=false fails directly without silent Gemini fallback
        val directErr = router.sendMessage(
            messages = msgs,
            apiKey = "",
            mode = NetworkMode.ONLINE_ALLOWED,
            allowExplicitFallback = false,
            explicitFallbackProviderId = "gemini",
            explicitFallbackApiKey = "AIzaSyFakeFallbackKey"
        )
        assertTrue(directErr.isFailure)
        assertFalse(directErr.exceptionOrNull()?.message.orEmpty().contains("Consented fallback"))

        // Live models catalog excludes non-existent gemini-3.8-live
        assertFalse(GeminiConstants.SUPPORTED_MODELS.contains("models/gemini-3.8-live"))
        assertTrue(GeminiConstants.SUPPORTED_MODELS.contains(GeminiConstants.DEFAULT_MODEL))

        // DesktopCompanionClient enforces LAN_ONLY vs OFFLINE_ONLY URLs
        val companion = DesktopCompanionClient(prefs)
        assertFalse(companion.isEndpointAllowed("http://192.168.1.25:8765", NetworkMode.OFFLINE_ONLY).first)
        assertTrue(companion.isEndpointAllowed("http://192.168.1.25:8765", NetworkMode.LAN_ONLY).first)
        assertFalse(companion.isEndpointAllowed("https://evil.example.com:8765", NetworkMode.LAN_ONLY).first)
    }
}
