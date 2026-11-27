package heading.ai.ztra.audio.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import heading.ai.ztra.audio.AudioFrequencyData
import heading.ai.ztra.audio.HeadsetAudioRouter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure-logic adaptive VAD + turn-taking + barge-in detector, separated so unit tests
 * can deterministically test frame energy, noise floor adaptation, hangover frames, and barge-in.
 */
class AdaptiveVadEngine(
    private val speechMarginMultiplier: Float = 2.1f,
    private val minSpeechThreshold: Float = 0.055f,
    private val bargeInMultiplier: Float = 2.7f,
    private val hangoverFrames: Int = 14,
    private val bargeInConsecutiveRequired: Int = 3
) {
    private var noiseFloor = 0.03f
    private var isSpeaking = false
    private var remainingHangover = 0
    private var bargeInFrames = 0
    private var bargeInCount = 0

    fun snapshot(freq: AudioFrequencyData = AudioFrequencyData()): VadSnapshot {
        return VadSnapshot(
            isSpeechActive = isSpeaking,
            energyAmplitude = freq.amplitude,
            noiseFloor = noiseFloor,
            pitchHz = freq.pitchHz,
            hangoverRemainingFrames = remainingHangover,
            bargeInTriggeredCount = bargeInCount
        )
    }

    fun processFrame(
        freq: AudioFrequencyData,
        assistantCurrentlySpeaking: Boolean
    ): VadTransition {
        val amp = freq.amplitude.coerceIn(0f, 1f)
        val hasVocalBand = freq.mid >= freq.amplitude * 0.25f || freq.pitchHz in 80f..3400f
        val threshold = maxOf(minSpeechThreshold, noiseFloor * speechMarginMultiplier)
        val bargeThreshold = maxOf(minSpeechThreshold * 1.4f, noiseFloor * bargeInMultiplier)

        if (assistantCurrentlySpeaking) {
            if (amp >= bargeThreshold && hasVocalBand) {
                bargeInFrames++
                if (bargeInFrames >= bargeInConsecutiveRequired) {
                    bargeInFrames = 0
                    bargeInCount++
                    isSpeaking = true
                    remainingHangover = hangoverFrames
                    return VadTransition.BARGE_IN_DETECTED
                }
            } else {
                bargeInFrames = 0
            }
            return VadTransition.SILENCE
        }

        bargeInFrames = 0
        val voiced = amp >= threshold && hasVocalBand
        return if (voiced) {
            remainingHangover = hangoverFrames
            if (!isSpeaking) {
                isSpeaking = true
                VadTransition.SPEECH_STARTED
            } else {
                VadTransition.SPEECH_CONTINUING
            }
        } else {
            // Update slow noise floor only during quiet non-speech frames
            noiseFloor = (noiseFloor * 0.94f + amp * 0.06f).coerceIn(0.015f, 0.14f)
            if (isSpeaking) {
                if (remainingHangover > 0) {
                    remainingHangover--
                    VadTransition.SPEECH_CONTINUING
                } else {
                    isSpeaking = false
                    VadTransition.SPEECH_ENDED
                }
            } else {
                VadTransition.SILENCE
            }
        }
    }

    fun reset() {
        isSpeaking = false
        remainingHangover = 0
        bargeInFrames = 0
    }
}

/**
 * Coordinates Android AudioFocus, HeadsetAudioRouter Bluetooth/wired/speaker routing,
 * and adaptive VAD + barge-in interruption across live voice sessions.
 */
class HeadingAudioSessionManager(
    private val context: Context,
    private val vadEngine: AdaptiveVadEngine = AdaptiveVadEngine()
) : AudioSessionManager {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val headsetRouter = HeadsetAudioRouter(context)
    private var focusRequest: AudioFocusRequest? = null
    private var onBargeIn: (() -> Unit)? = null

    private val _activeRoute = MutableStateFlow(AudioRouteType.SPEAKERPHONE)
    override val activeRoute: StateFlow<AudioRouteType> = _activeRoute.asStateFlow()

    private val _vadSnapshot = MutableStateFlow(VadSnapshot())
    override val vadSnapshot: StateFlow<VadSnapshot> = _vadSnapshot.asStateFlow()

    private val _hasAudioFocus = MutableStateFlow(false)
    override val hasAudioFocus: StateFlow<Boolean> = _hasAudioFocus.asStateFlow()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> _hasAudioFocus.value = false
            AudioManager.AUDIOFOCUS_GAIN -> _hasAudioFocus.value = true
        }
    }

    override fun startAudioSession(): Boolean {
        headsetRouter.start()
        refreshRouteState()
        val granted = requestAudioFocus()
        _hasAudioFocus.value = granted
        vadEngine.reset()
        _vadSnapshot.value = vadEngine.snapshot()
        return granted
    }

    override fun stopAudioSession() {
        abandonAudioFocus()
        headsetRouter.stop()
        vadEngine.reset()
        _hasAudioFocus.value = false
        _activeRoute.value = AudioRouteType.SPEAKERPHONE
        _vadSnapshot.value = vadEngine.snapshot()
    }

    override fun processInputFrame(
        freq: AudioFrequencyData,
        assistantCurrentlySpeaking: Boolean
    ): VadTransition {
        val transition = vadEngine.processFrame(freq, assistantCurrentlySpeaking)
        _vadSnapshot.value = vadEngine.snapshot(freq)
        if (transition == VadTransition.BARGE_IN_DETECTED) {
            onBargeIn?.invoke()
        }
        return transition
    }

    override fun setBargeInListener(listener: (() -> Unit)?) {
        onBargeIn = listener
    }

    override fun resetVad() {
        vadEngine.reset()
        _vadSnapshot.value = vadEngine.snapshot()
    }

    fun refreshRouteState() {
        _activeRoute.value = if (headsetRouter.isHeadsetConnected()) {
            AudioRouteType.BLUETOOTH_HEADSET
        } else {
            AudioRouteType.SPEAKERPHONE
        }
    }

    @Suppress("DEPRECATION")
    private fun requestAudioFocus(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                focusRequest = req
                audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                audioManager.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun abandonAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                audioManager.abandonAudioFocus(focusChangeListener)
            }
        } catch (_: Exception) {
        }
    }
}
