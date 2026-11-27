package heading.ai.ztra.audio.voice

import heading.ai.ztra.audio.AudioFrequencyData
import heading.ai.ztra.data.preferences.NetworkMode
import kotlinx.coroutines.flow.StateFlow

enum class VoiceLanguageMode(val localeTag: String, val displayLabel: String) {
    ENGLISH_IN("en-IN", "English (India)"),
    ENGLISH_US("en-US", "English (US)"),
    HINDI("hi-IN", "Hindi"),
    HINGLISH("en-IN", "Hinglish (Hindi + English)");

    companion object {
        fun fromPreference(raw: String?): VoiceLanguageMode {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return when {
                clean.contains("hinglish") || (clean.contains("hindi") && clean.contains("english")) -> HINGLISH
                clean.contains("hindi") || clean == "hi" || clean == "hi-in" -> HINDI
                clean.contains("india") || clean == "en-in" -> ENGLISH_IN
                else -> ENGLISH_US
            }
        }
    }
}

enum class VoiceProviderKind(val id: String, val displayName: String) {
    AUTO("auto", "Auto (Smart Fallback)"),
    GEMINI_LIVE("gemini_live", "Gemini Live Native"),
    VOSK_OFFLINE("vosk_offline", "Vosk Offline"),
    ANDROID_NATIVE("android_native", "Android Speech Engine"),
    ANDROID_TTS("android_tts", "Android Offline TTS"),
    ELEVENLABS_BYOK("elevenlabs", "ElevenLabs (BYOK)");

    companion object {
        fun fromId(raw: String?): VoiceProviderKind {
            return entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
        }
    }
}

enum class AudioRouteType(val label: String) {
    SPEAKERPHONE("Loudspeaker"),
    BLUETOOTH_HEADSET("Bluetooth Headset"),
    WIRED_HEADSET("Wired Headset"),
    USB_HEADSET("USB Audio")
}

enum class SttSessionState {
    IDLE,
    LISTENING,
    PROCESSING,
    ERROR
}

data class VadSnapshot(
    val isSpeechActive: Boolean = false,
    val energyAmplitude: Float = 0f,
    val noiseFloor: Float = 0.03f,
    val pitchHz: Float = 0f,
    val hangoverRemainingFrames: Int = 0,
    val bargeInTriggeredCount: Int = 0
)

enum class VadTransition {
    SILENCE,
    SPEECH_STARTED,
    SPEECH_CONTINUING,
    SPEECH_ENDED,
    BARGE_IN_DETECTED
}

data class VoiceCapabilityReport(
    val activeSttProvider: String,
    val sttOfflineSupported: Boolean,
    val activeTtsProvider: String,
    val ttsAvailable: Boolean,
    val wakeWordReady: Boolean,
    val realtimeLiveReady: Boolean,
    val activeRoute: AudioRouteType,
    val languageMode: VoiceLanguageMode,
    val networkMode: NetworkMode,
    val honestyNote: String
)

interface SpeechToTextProvider {
    val providerId: String
    val displayName: String
    val isOfflineCapable: Boolean
    val state: StateFlow<SttSessionState>

    fun isAvailable(): Boolean

    fun startListening(
        language: VoiceLanguageMode,
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit
    ): Boolean

    fun stopListening()
    fun cancel()
}

interface TextToSpeechProvider {
    val providerId: String
    val displayName: String
    val isOfflineCapable: Boolean
    val isSpeaking: StateFlow<Boolean>

    fun initialize(onReady: (Boolean) -> Unit = {})
    fun speak(
        text: String,
        language: VoiceLanguageMode,
        pitch: Float = 1.0f,
        rate: Float = 1.0f,
        onCompleted: (() -> Unit)? = null
    ): Boolean

    fun stop()
    fun release()
}

interface WakeWordProvider {
    val providerId: String
    val isListening: StateFlow<Boolean>

    fun isModelAvailable(): Boolean
    fun startWakeDetection(
        wakePhrases: List<String>,
        onWakeDetected: (String) -> Unit,
        onError: (String) -> Unit
    ): Boolean

    fun stopWakeDetection()
}

interface RealtimeVoiceProvider {
    val providerId: String
    val isConnected: StateFlow<Boolean>

    fun setMuted(muted: Boolean)
    fun interruptPlayback()
}

interface AudioSessionManager {
    val activeRoute: StateFlow<AudioRouteType>
    val vadSnapshot: StateFlow<VadSnapshot>
    val hasAudioFocus: StateFlow<Boolean>

    fun startAudioSession(): Boolean
    fun stopAudioSession()
    fun processInputFrame(
        freq: AudioFrequencyData,
        assistantCurrentlySpeaking: Boolean
    ): VadTransition

    fun setBargeInListener(listener: (() -> Unit)?)
    fun resetVad()
}
