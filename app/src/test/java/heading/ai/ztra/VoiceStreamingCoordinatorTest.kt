package heading.ai.ztra

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.audio.ElevenLabsModel
import heading.ai.ztra.audio.ElevenLabsVoiceClient
import heading.ai.ztra.audio.voice.VoiceEngineCoordinator
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.ui.compose.HeadingAiApp
import heading.ai.ztra.ui.compose.HeadingAppExtensions
import heading.ai.ztra.ui.compose.HeadingScreen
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
class VoiceStreamingCoordinatorTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun startLoopbackServer(handler: (requestLine: String) -> Pair<String, ByteArray>): ServerSocket {
        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) {
                try {
                    server.accept().use { sock ->
                        val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                        val firstLine = reader.readLine() ?: ""
                        var contentLen = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                contentLen = line.substringAfter(":").trim().toIntOrNull() ?: 0
                            }
                        }
                        if (contentLen > 0) {
                            val skipBuf = CharArray(contentLen)
                            reader.read(skipBuf, 0, contentLen)
                        }
                        val (contentType, body) = handler(firstLine)
                        val headers = "HTTP/1.1 200 OK\r\nContent-Type: $contentType\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                        sock.getOutputStream().write(headers.toByteArray())
                        sock.getOutputStream().write(body)
                        sock.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                }
            }
        }
        return server
    }

    @Test
    fun elevenLabsClient_streamsPcmChunks_andChecksSubscriptionQuota() = runBlocking {
        val fakePcm = ByteArray(1024) { (it % 127).toByte() }
        val server = startLoopbackServer { reqLine ->
            if (reqLine.contains("/user/subscription")) {
                "application/json" to """{"tier":"starter","character_count":1200,"character_limit":30000}""".toByteArray()
            } else {
                "audio/pcm" to fakePcm
            }
        }
        try {
            val base = "http://127.0.0.1:${server.localPort}/v1"
            val client = ElevenLabsVoiceClient(baseUrl = base)

            val receivedChunks = mutableListOf<ByteArray>()
            val streamRes = client.streamSpeechAudio(
                apiKey = "el_test_key_12345",
                voiceId = "voice123",
                text = "Hello HEADING AI",
                modelId = ElevenLabsModel.FLASH_V2_5.modelId,
                networkMode = NetworkMode.ONLINE_ALLOWED,
                onPcmChunk = { chunk -> receivedChunks.add(chunk) }
            )
            assertTrue(streamRes.isSuccess)
            assertEquals(1024, streamRes.getOrNull())
            assertEquals(1024, receivedChunks.sumOf { it.size })

            val quota = client.fetchSubscriptionStatus("el_test_key_12345", NetworkMode.ONLINE_ALLOWED)
            assertTrue(quota.isSuccess)
            assertEquals("starter", quota.getOrNull()?.tier)
            assertTrue(quota.getOrNull()?.canUseInstantVoiceCloning == true)
        } finally {
            server.close()
        }
    }

    @Test
    fun coordinator_routesThroughElevenLabs_andFallsBackInOfflineMode() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        prefs.setProviderApiKey("elevenlabs", "el_test_key_987654")
        prefs.preferredTtsProvider = "elevenlabs"
        prefs.elevenLabsVoiceId = "voice_custom_1"
        prefs.networkMode = NetworkMode.OFFLINE_ONLY

        val coordinator = VoiceEngineCoordinator(context, prefs)
        var statusMessage = ""
        coordinator.speakResponse("Offline check", onStatus = { status -> statusMessage = status })
        assertTrue(statusMessage.contains("Offline-Only", ignoreCase = true) || statusMessage.contains("Android Offline", ignoreCase = true))

        val pcmPayload = ByteArray(2048) { 42 }
        val server = startLoopbackServer { "audio/pcm" to pcmPayload }
        try {
            prefs.networkMode = NetworkMode.ONLINE_ALLOWED
            val onlineCoordinator = VoiceEngineCoordinator(
                context = context,
                preferences = prefs,
                elevenLabsClient = ElevenLabsVoiceClient(baseUrl = "http://127.0.0.1:${server.localPort}/v1")
            )
            var streamedBytes = 0
            onlineCoordinator.pcmChunkSinkOverride = { chunk -> streamedBytes += chunk.size }
            val started = onlineCoordinator.speakResponse("Streaming check")
            assertTrue(started)
            delay(300)
            assertEquals(2048, streamedBytes)
            onlineCoordinator.interruptAllPlayback()
            assertFalse(onlineCoordinator.isSpeaking.value)
            onlineCoordinator.release()
        } finally {
            server.close()
            coordinator.release()
            prefs.clearProviderApiKey("elevenlabs")
            prefs.preferredTtsProvider = "auto"
        }
    }

    @Test
    fun elevenLabsClient_looksUpVoiceIdPreviewUrl_andRejectsTraversal() = runBlocking {
        val server = startLoopbackServer { reqLine ->
            if (reqLine.contains("/voices/customVoice99")) {
                "application/json" to """{"voice_id":"customVoice99","name":"Veer Studio","category":"cloned","preview_url":"https://cdn.elevenlabs.io/demo.mp3"}""".toByteArray()
            } else {
                "application/json" to """{"voices":[{"voice_id":"21m00Tcm4TlvDq8ikWAM","name":"Rachel","category":"premade","preview_url":"https://cdn.elevenlabs.io/rachel.mp3"}]}""".toByteArray()
            }
        }
        try {
            val client = ElevenLabsVoiceClient(baseUrl = "http://127.0.0.1:${server.localPort}/v1")
            val lookedUp = client.lookupVoiceById("el_test_key_12345", "customVoice99", NetworkMode.ONLINE_ALLOWED)
            assertTrue(lookedUp.isSuccess)
            assertEquals("Veer Studio", lookedUp.getOrNull()?.name)
            assertEquals("https://cdn.elevenlabs.io/demo.mp3", lookedUp.getOrNull()?.previewUrl)

            val badId = client.lookupVoiceById("el_test_key_12345", "../secret", NetworkMode.ONLINE_ALLOWED)
            assertTrue(badId.isFailure)

            val listed = client.listVoices("el_test_key_12345", NetworkMode.ONLINE_ALLOWED)
            assertTrue(listed.isSuccess)
            assertEquals("https://cdn.elevenlabs.io/rachel.mp3", listed.getOrNull()?.firstOrNull()?.previewUrl)
        } finally {
            server.close()
        }
    }

    @Test
    fun coordinator_tracksCreditsDeducted_andFallsBackWhenExhausted() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        prefs.preferredTtsProvider = "elevenlabs"
        prefs.networkMode = NetworkMode.ONLINE_ALLOWED

        val pcmPayload = ByteArray(1024) { 7 }
        var subscriptionPayload = """{"tier":"free","character_count":9900,"character_limit":10000}"""
        val server = startLoopbackServer { reqLine ->
            if (reqLine.contains("/user/subscription")) {
                "application/json" to subscriptionPayload.toByteArray()
            } else {
                "audio/pcm" to pcmPayload
            }
        }
        val coordinator = VoiceEngineCoordinator(
            context = context,
            preferences = prefs,
            elevenLabsClient = ElevenLabsVoiceClient(baseUrl = "http://127.0.0.1:${server.localPort}/v1")
        )
        try {
            coordinator.saveElevenLabsApiKey("el_credit_key_12345")
            val initialQuota = coordinator.refreshElevenLabsQuota()
            assertTrue(initialQuota.isSuccess)
            assertEquals(100, coordinator.elevenLabsSubscription.value?.remainingCharacters)

            coordinator.pcmChunkSinkOverride = { }
            val text = "Hello credit meter"
            coordinator.speakResponse(text)
            delay(350)
            assertEquals(text.length, coordinator.lastElevenLabsCharsCharged.value)

            subscriptionPayload = """{"tier":"free","character_count":10000,"character_limit":10000}"""
            val exhaustedQuota = coordinator.refreshElevenLabsQuota()
            assertTrue(exhaustedQuota.isSuccess)
            assertEquals(0, coordinator.elevenLabsSubscription.value?.remainingCharacters)

            var statusMsg = ""
            coordinator.speakResponse("Should fall back", onStatus = { statusMsg = it })
            assertTrue(statusMsg.contains("credits exhausted", ignoreCase = true))

            coordinator.clearElevenLabsApiKey()
            assertEquals(0, coordinator.lastElevenLabsCharsCharged.value)
        } finally {
            server.close()
            coordinator.release()
            prefs.clearProviderApiKey("elevenlabs")
            prefs.preferredTtsProvider = "auto"
        }
    }

    @Test
    fun voiceCenterScreen_rendersElevenLabsTtsChipAndCreditPanel() {
        composeRule.setContent {
            HeadingAiApp(
                initialScreen = HeadingScreen.VOICE,
                providers = ProviderRouter.instance.getAllProviders(),
                onboardingCompleted = true,
                reducedMotion = true,
                extensions = HeadingAppExtensions(
                    preferredTtsProvider = "elevenlabs",
                    elevenLabsConfigured = true,
                    elevenLabsMaskedKey = "sk_***99",
                    elevenLabsModelId = ElevenLabsModel.FLASH_V2_5.modelId,
                    elevenLabsTier = "starter",
                    elevenLabsCreditsUsed = 2500,
                    elevenLabsCreditsLimit = 30000,
                    elevenLabsLastCharsCharged = 42
                )
            )
        }

        composeRule.onNodeWithTag("tts_provider_chip_elevenlabs").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("elevenlabs_credit_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("elevenlabs_api_key_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("elevenlabs_credits_progress").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("elevenlabs_last_charge_label").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("elevenlabs_model_chip_eleven_flash_v2_5").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("elevenlabs_model_chip_eleven_multilingual_v2").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("elevenlabs_voice_id_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("elevenlabs_check_quota_btn").performScrollTo().assertIsDisplayed()
    }
}
