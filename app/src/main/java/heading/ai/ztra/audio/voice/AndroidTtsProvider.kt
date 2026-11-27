package heading.ai.ztra.audio.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android on-device Text-To-Speech adapter with Hindi/English/Hinglish locale routing,
 * pitch/rate tuning, utterance completion callbacks, and immediate cancellation for barge-in.
 */
class AndroidTtsProvider(
    private val context: Context
) : TextToSpeechProvider {

    override val providerId: String = VoiceProviderKind.ANDROID_TTS.id
    override val displayName: String = "Android Offline TTS"
    override val isOfflineCapable: Boolean = true

    private val _isSpeaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var tts: TextToSpeech? = null
    private val isReady = AtomicBoolean(false)
    private val completionCallbacks = ConcurrentHashMap<String, () -> Unit>()

    override fun initialize(onReady: (Boolean) -> Unit) {
        if (tts != null && isReady.get()) {
            onReady(true)
            return
        }
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                val ok = status == TextToSpeech.SUCCESS
                isReady.set(ok)
                if (ok) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            utteranceId?.let { id -> completionCallbacks.remove(id)?.invoke() }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            utteranceId?.let { id -> completionCallbacks.remove(id)?.invoke() }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _isSpeaking.value = false
                            utteranceId?.let { id -> completionCallbacks.remove(id)?.invoke() }
                        }
                    })
                }
                onReady(ok)
            }
        } catch (_: Exception) {
            isReady.set(false)
            onReady(false)
        }
    }

    fun isInitialized(): Boolean = isReady.get()

    override fun speak(
        text: String,
        language: VoiceLanguageMode,
        pitch: Float,
        rate: Float,
        onCompleted: (() -> Unit)?
    ): Boolean {
        val clean = text.trim()
        val engine = tts ?: return false
        if (clean.isEmpty() || !isReady.get()) return false

        val locale = resolveLocale(language)
        val langResult = engine.setLanguage(locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }
        engine.setPitch(pitch.coerceIn(0.5f, 1.5f))
        engine.setSpeechRate(rate.coerceIn(0.5f, 2.0f))

        val utteranceId = "heading_tts_${System.nanoTime()}"
        if (onCompleted != null) {
            completionCallbacks[utteranceId] = onCompleted
        }
        val queued = engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (queued == TextToSpeech.SUCCESS) {
            _isSpeaking.value = true
            return true
        }
        completionCallbacks.remove(utteranceId)
        return false
    }

    override fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
        completionCallbacks.clear()
    }

    override fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        isReady.set(false)
    }

    private fun resolveLocale(language: VoiceLanguageMode): Locale {
        return when (language) {
            VoiceLanguageMode.HINDI -> Locale("hi", "IN")
            VoiceLanguageMode.ENGLISH_IN, VoiceLanguageMode.HINGLISH -> Locale("en", "IN")
            VoiceLanguageMode.ENGLISH_US -> Locale.US
        }
    }
}
