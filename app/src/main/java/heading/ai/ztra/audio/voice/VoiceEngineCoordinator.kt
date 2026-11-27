package heading.ai.ztra.audio.voice

import android.content.Context
import heading.ai.ztra.audio.VoskModelManager
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Unified Voice Intelligence Coordinator managing STT, TTS, Wake-Word, and AudioSession routing.
 * Enforces network/privacy rules and reports capabilities transparently.
 */
class VoiceEngineCoordinator(
    private val context: Context,
    private val preferences: AppPreferences
) {
    val audioSessionManager = HeadingAudioSessionManager(context)
    val androidSttProvider = AndroidNativeSttProvider(context)
    val voskProvider = VoskSttAndWakeProvider()
    val androidTtsProvider = AndroidTtsProvider(context)

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun initialize() {
        androidTtsProvider.initialize()
    }

    fun activeLanguageMode(): VoiceLanguageMode {
        return VoiceLanguageMode.fromPreference(preferences.language)
    }

    fun selectSttProvider(): SpeechToTextProvider {
        val networkMode = preferences.networkMode
        val preferred = VoiceProviderKind.fromId(preferences.preferredSttProvider)
        return when {
            networkMode == NetworkMode.OFFLINE_ONLY || networkMode == NetworkMode.LAN_ONLY -> {
                if (voskProvider.isAvailable()) voskProvider else androidSttProvider
            }
            preferred == VoiceProviderKind.VOSK_OFFLINE -> {
                if (voskProvider.isAvailable()) voskProvider else androidSttProvider
            }
            preferred == VoiceProviderKind.ANDROID_NATIVE -> androidSttProvider
            else -> if (voskProvider.isAvailable()) voskProvider else androidSttProvider
        }
    }

    fun speakLocal(
        text: String,
        onCompleted: (() -> Unit)? = null
    ): Boolean {
        val ok = androidTtsProvider.speak(
            text = text,
            language = activeLanguageMode(),
            pitch = preferences.ttsPitch,
            rate = preferences.ttsSpeechRate,
            onCompleted = onCompleted
        )
        if (!ok) {
            _lastError.value = "Android TTS engine unavailable or still initializing."
        }
        return ok
    }

    fun interruptAllPlayback() {
        androidTtsProvider.stop()
    }

    fun inspectCapabilities(): VoiceCapabilityReport {
        val netMode = preferences.networkMode
        val lang = activeLanguageMode()
        val voskReady = VoskModelManager.isModelReady.value || voskProvider.isAvailable()
        val onDeviceAndroidStt = androidSttProvider.checkOnDeviceSupport()
        val sttOffline = voskReady || onDeviceAndroidStt
        val liveReady = netMode != NetworkMode.OFFLINE_ONLY &&
            netMode != NetworkMode.LAN_ONLY &&
            preferences.apiKey.isNotBlank()

        val activeStt = when {
            liveReady && VoiceProviderKind.fromId(preferences.preferredSttProvider) == VoiceProviderKind.AUTO ->
                "Gemini Live Audio (Streaming) + Vosk Standby"
            voskReady -> "Vosk Offline STT"
            onDeviceAndroidStt -> "Android On-Device SpeechRecognizer"
            androidSttProvider.isAvailable() -> "Android SpeechRecognizer (Network-backed)"
            else -> "Unavailable"
        }

        val activeTts = when {
            liveReady && VoiceProviderKind.fromId(preferences.preferredTtsProvider) == VoiceProviderKind.AUTO ->
                "Gemini Live Neural (${preferences.voice}) + Android TTS"
            VoiceProviderKind.fromId(preferences.preferredTtsProvider) == VoiceProviderKind.ELEVENLABS_BYOK &&
                preferences.getProviderApiKey("elevenlabs").isNotBlank() &&
                netMode == NetworkMode.ONLINE_ALLOWED -> "ElevenLabs BYOK + Android TTS Fallback"
            androidTtsProvider.isInitialized() -> "Android Offline TTS (${lang.displayLabel})"
            else -> "Android TTS (Initializing)"
        }

        val honestyNote = buildString {
            if (!voskReady && !onDeviceAndroidStt) {
                append("Offline STT limited until Vosk model finishes unpacking or on-device speech pack is installed. ")
            }
            if (!liveReady) {
                append("Realtime Gemini Live requires ONLINE_ALLOWED mode and a Gemini API key; local fallback remains active.")
            } else {
                append("Full bidirectional audio + barge-in ready.")
            }
        }

        return VoiceCapabilityReport(
            activeSttProvider = activeStt,
            sttOfflineSupported = sttOffline,
            activeTtsProvider = activeTts,
            ttsAvailable = androidTtsProvider.isInitialized() || liveReady,
            wakeWordReady = voskReady && preferences.wakeWordEnabled,
            realtimeLiveReady = liveReady,
            activeRoute = audioSessionManager.activeRoute.value,
            languageMode = lang,
            networkMode = netMode,
            honestyNote = honestyNote.trim()
        )
    }

    fun release() {
        androidSttProvider.cancel()
        voskProvider.cancel()
        androidTtsProvider.release()
        audioSessionManager.stopAudioSession()
    }
}
