package heading.ai.ztra.audio.voice

import heading.ai.ztra.audio.VoskModelManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService

/**
 * Pure offline Vosk adapter implementing both WakeWordProvider (standby wake phrase spotting)
 * and SpeechToTextProvider (offline 16kHz dictation when cloud is disabled or unavailable).
 */
class VoskSttAndWakeProvider : SpeechToTextProvider, WakeWordProvider {

    override val providerId: String = VoiceProviderKind.VOSK_OFFLINE.id
    override val displayName: String = "Vosk Offline Engine"
    override val isOfflineCapable: Boolean = true

    private val _state = MutableStateFlow(SttSessionState.IDLE)
    override val state: StateFlow<SttSessionState> = _state.asStateFlow()

    private val _isListeningWake = MutableStateFlow(false)
    override val isListening: StateFlow<Boolean> = _isListeningWake.asStateFlow()

    private var activeService: SpeechService? = null

    override fun isAvailable(): Boolean = VoskModelManager.model != null
    override fun isModelAvailable(): Boolean = VoskModelManager.model != null

    override fun startListening(
        language: VoiceLanguageMode,
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        val model = VoskModelManager.model
        if (model == null) {
            _state.value = SttSessionState.ERROR
            onError("Vosk offline model not loaded yet.")
            return false
        }
        stopAll()
        return try {
            val recognizer = Recognizer(model, 16000.0f)
            val service = SpeechService(recognizer, 16000.0f)
            activeService = service
            _state.value = SttSessionState.LISTENING
            service.startListening(object : RecognitionListener {
                override fun onPartialResult(hypothesis: String?) {
                    val text = extractField(hypothesis, "partial")
                    if (text.isNotBlank()) onPartialResult(text)
                }

                override fun onResult(hypothesis: String?) {
                    val text = extractField(hypothesis, "text")
                    if (text.isNotBlank()) {
                        _state.value = SttSessionState.IDLE
                        onFinalResult(text)
                    }
                }

                override fun onFinalResult(hypothesis: String?) {
                    val text = extractField(hypothesis, "text")
                    _state.value = SttSessionState.IDLE
                    if (text.isNotBlank()) onFinalResult(text)
                }

                override fun onError(exception: Exception?) {
                    _state.value = SttSessionState.ERROR
                    onError(exception?.message ?: "Vosk STT error")
                }

                override fun onTimeout() {
                    _state.value = SttSessionState.IDLE
                }
            })
            true
        } catch (e: Exception) {
            _state.value = SttSessionState.ERROR
            onError(e.message ?: "Failed starting Vosk STT")
            false
        }
    }

    override fun stopListening() {
        stopAll()
        _state.value = SttSessionState.IDLE
    }

    override fun cancel() {
        stopAll()
        _state.value = SttSessionState.IDLE
    }

    override fun startWakeDetection(
        wakePhrases: List<String>,
        onWakeDetected: (String) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        val model = VoskModelManager.model
        if (model == null) {
            onError("Vosk offline model not loaded yet.")
            return false
        }
        stopAll()
        val normalizedPhrases = wakePhrases.map { it.trim().lowercase() }.filter { it.isNotBlank() }
        return try {
            val recognizer = Recognizer(model, 16000.0f)
            val service = SpeechService(recognizer, 16000.0f)
            activeService = service
            _isListeningWake.value = true
            service.startListening(object : RecognitionListener {
                override fun onPartialResult(hypothesis: String?) {
                    val partial = extractField(hypothesis, "partial").lowercase()
                    val matched = normalizedPhrases.firstOrNull { partial.contains(it) }
                    if (matched != null) onWakeDetected(matched)
                }

                override fun onResult(hypothesis: String?) {
                    val text = extractField(hypothesis, "text").lowercase()
                    val matched = normalizedPhrases.firstOrNull { text.contains(it) }
                    if (matched != null) onWakeDetected(matched)
                }

                override fun onFinalResult(hypothesis: String?) {}

                override fun onError(exception: Exception?) {
                    _isListeningWake.value = false
                    onError(exception?.message ?: "Wake word listener error")
                }

                override fun onTimeout() {}
            })
            true
        } catch (e: Exception) {
            _isListeningWake.value = false
            onError(e.message ?: "Failed starting wake word detection")
            false
        }
    }

    override fun stopWakeDetection() {
        stopAll()
        _isListeningWake.value = false
    }

    private fun stopAll() {
        try {
            activeService?.stop()
            activeService?.shutdown()
        } catch (_: Exception) {
        }
        activeService = null
        _isListeningWake.value = false
    }

    private fun extractField(json: String?, key: String): String {
        if (json.isNullOrBlank()) return ""
        return try {
            JSONObject(json).optString(key, "").trim()
        } catch (_: Exception) {
            ""
        }
    }
}
