package heading.ai.ztra.audio.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Android SpeechRecognizer STT adapter with explicit English/Hindi/Hinglish locale support.
 * Reports offline availability truthfully via SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
 * on API 31+ rather than assuming cloud speech services work offline.
 */
class AndroidNativeSttProvider(
    private val context: Context
) : SpeechToTextProvider {

    override val providerId: String = VoiceProviderKind.ANDROID_NATIVE.id
    override val displayName: String = "Android SpeechRecognizer"

    override val isOfflineCapable: Boolean
        get() = checkOnDeviceSupport()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(SttSessionState.IDLE)
    override val state: StateFlow<SttSessionState> = _state.asStateFlow()

    override fun isAvailable(): Boolean {
        return try {
            SpeechRecognizer.isRecognitionAvailable(context) || checkOnDeviceSupport()
        } catch (_: Exception) {
            false
        }
    }

    fun checkOnDeviceSupport(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
    }

    override fun startListening(
        language: VoiceLanguageMode,
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        if (!isAvailable()) {
            _state.value = SttSessionState.ERROR
            onError("Android speech recognition is unavailable on this device.")
            return false
        }

        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                val useOnDevice = checkOnDeviceSupport()
                val recognizer = if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = SttSessionState.LISTENING
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _state.value = SttSessionState.PROCESSING
                    }

                    override fun onError(error: Int) {
                        _state.value = SttSessionState.ERROR
                        onError("Android STT error code $error")
                    }

                    override fun onResults(results: Bundle?) {
                        _state.value = SttSessionState.IDLE
                        val text = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                            .trim()
                        if (text.isNotEmpty()) {
                            onFinalResult(text)
                        } else {
                            onError("No speech recognized.")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                            .trim()
                        if (partial.isNotEmpty()) {
                            onPartialResult(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    if (language == VoiceLanguageMode.HINGLISH) {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
                    }
                    if (useOnDevice) {
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    }
                }
                speechRecognizer = recognizer
                recognizer.startListening(intent)
                _state.value = SttSessionState.LISTENING
            } catch (e: Exception) {
                _state.value = SttSessionState.ERROR
                onError(e.message ?: "Failed starting Android STT")
            }
        }
        return true
    }

    override fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                _state.value = SttSessionState.IDLE
            } catch (_: Exception) {
            }
        }
    }

    override fun cancel() {
        mainHandler.post {
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
                speechRecognizer = null
                _state.value = SttSessionState.IDLE
            } catch (_: Exception) {
            }
        }
    }
}
