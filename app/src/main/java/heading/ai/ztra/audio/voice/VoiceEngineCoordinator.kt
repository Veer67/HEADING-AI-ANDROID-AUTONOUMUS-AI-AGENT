package heading.ai.ztra.audio.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import heading.ai.ztra.audio.AudioPlayer
import heading.ai.ztra.audio.ElevenLabsModel
import heading.ai.ztra.audio.ElevenLabsSubscriptionStatus
import heading.ai.ztra.audio.ElevenLabsVoiceClient
import heading.ai.ztra.audio.ElevenLabsVoiceSummary
import heading.ai.ztra.audio.VoskModelManager
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Unified Voice Intelligence Coordinator managing STT, single-owner TTS playback,
 * ElevenLabs streaming PCM synthesis with offline Android TTS fallback, Wake-Word,
 * and AudioSession routing.
 */
class VoiceEngineCoordinator(
    private val context: Context,
    private val preferences: AppPreferences,
    val elevenLabsClient: ElevenLabsVoiceClient = ElevenLabsVoiceClient()
) {
    val audioSessionManager = HeadingAudioSessionManager(context)
    val androidSttProvider = AndroidNativeSttProvider(context)
    val voskProvider = VoskSttAndWakeProvider()
    val androidTtsProvider = AndroidTtsProvider(context)

    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _elevenLabsQuotaSummary = MutableStateFlow<String?>(null)
    val elevenLabsQuotaSummary: StateFlow<String?> = _elevenLabsQuotaSummary.asStateFlow()

    private val _elevenLabsSubscription = MutableStateFlow<ElevenLabsSubscriptionStatus?>(null)
    val elevenLabsSubscription: StateFlow<ElevenLabsSubscriptionStatus?> = _elevenLabsSubscription.asStateFlow()

    private val _lastElevenLabsCharsCharged = MutableStateFlow(0)
    val lastElevenLabsCharsCharged: StateFlow<Int> = _lastElevenLabsCharsCharged.asStateFlow()

    private val _elevenLabsVoices = MutableStateFlow<List<ElevenLabsVoiceSummary>>(emptyList())
    val elevenLabsVoices: StateFlow<List<ElevenLabsVoiceSummary>> = _elevenLabsVoices.asStateFlow()

    private var activeElevenLabsJob: Job? = null
    private var streamingAudioPlayer: AudioPlayer? = null
    private var previewMediaPlayer: MediaPlayer? = null

    internal var pcmChunkSinkOverride: ((ByteArray) -> Unit)? = null

    fun initialize() {
        androidTtsProvider.initialize()
        coordinatorScope.launch {
            androidTtsProvider.isSpeaking.collect { androidSpeaking ->
                val elRunning = activeElevenLabsJob?.isActive == true
                _isSpeaking.value = androidSpeaking || elRunning
            }
        }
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

    /**
     * Single exclusive TTS playback entry point across chat bubbles, auto-play, and Voice Test.
     * Always interrupts any in-flight Android TTS or ElevenLabs stream before starting new output.
     */
    fun speakResponse(
        text: String,
        onStatus: ((String) -> Unit)? = null,
        onCompleted: (() -> Unit)? = null
    ): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false

        interruptAllPlayback()

        val preferred = VoiceProviderKind.fromId(preferences.preferredTtsProvider)
        val elKey = preferences.getProviderApiKey("elevenlabs")
        val canTryElevenLabs = preferred == VoiceProviderKind.ELEVENLABS_BYOK &&
            elKey.isNotBlank() &&
            preferences.networkMode == NetworkMode.ONLINE_ALLOWED

        if (canTryElevenLabs) {
            return startElevenLabsStreamingPlayback(
                text = clean,
                apiKey = elKey,
                voiceId = preferences.elevenLabsVoiceId.ifBlank { ElevenLabsVoiceClient.DEFAULT_VOICE_ID },
                modelId = preferences.elevenLabsModelId,
                onStatus = onStatus,
                onCompleted = onCompleted
            )
        }

        if (preferred == VoiceProviderKind.ELEVENLABS_BYOK) {
            val reason = when {
                preferences.networkMode != NetworkMode.ONLINE_ALLOWED ->
                    "ElevenLabs blocked by ${preferences.networkMode.label}; using Android Offline TTS."
                else -> "ElevenLabs API key not configured; using Android Offline TTS."
            }
            onStatus?.invoke(reason)
        } else {
            onStatus?.invoke("Playing via Android Offline TTS (${activeLanguageMode().displayLabel}).")
        }
        return speakLocal(clean, onCompleted)
    }

    private fun startElevenLabsStreamingPlayback(
        text: String,
        apiKey: String,
        voiceId: String,
        modelId: String,
        onStatus: ((String) -> Unit)?,
        onCompleted: (() -> Unit)?
    ): Boolean {
        val cachedSub = _elevenLabsSubscription.value
        if (cachedSub != null && cachedSub.characterLimit > 0 && cachedSub.remainingCharacters <= 0) {
            onStatus?.invoke("ElevenLabs credits exhausted (0 / ${cachedSub.characterLimit} left); using Android Offline TTS.")
            return speakLocal(text, onCompleted)
        }

        val resolvedModel = ElevenLabsModel.fromId(modelId)
        val billedChars = text.trim().take(2500).length
        _isSpeaking.value = true
        onStatus?.invoke("Streaming ElevenLabs (${resolvedModel.label}, -$billedChars credits)...")

        activeElevenLabsJob = coordinatorScope.launch {
            var player: AudioPlayer? = null
            try {
                val useSink = pcmChunkSinkOverride
                if (useSink == null) {
                    player = obtainOrCreateAudioPlayer()
                }
                val streamResult = elevenLabsClient.streamSpeechAudio(
                    apiKey = apiKey,
                    voiceId = voiceId,
                    text = text,
                    modelId = resolvedModel.modelId,
                    networkMode = preferences.networkMode,
                    onPcmChunk = { chunk ->
                        if (useSink != null) {
                            useSink(chunk)
                        } else {
                            player?.enqueueAudio(chunk)
                        }
                    }
                )
                if (streamResult.isSuccess) {
                    _lastElevenLabsCharsCharged.value = billedChars
                    val prevSub = _elevenLabsSubscription.value
                    if (prevSub != null) {
                        val newUsed = (prevSub.characterCount + billedChars).coerceAtMost(prevSub.characterLimit.coerceAtLeast(prevSub.characterCount + billedChars))
                        val newRemaining = (prevSub.characterLimit - newUsed).coerceAtLeast(0)
                        _elevenLabsSubscription.value = prevSub.copy(
                            characterCount = newUsed,
                            statusNote = "Plan '${prevSub.tier}': $newRemaining / ${prevSub.characterLimit} credits left ($newUsed used)"
                        )
                        _elevenLabsQuotaSummary.value = _elevenLabsSubscription.value?.statusNote
                    }
                    coordinatorScope.launch { refreshElevenLabsQuota() }
                    player?.notifyTurnComplete()
                    if (player != null) {
                        var waitedMs = 0L
                        while (player.isPlaying() && waitedMs < 15_000L) {
                            delay(60L)
                            waitedMs += 60L
                        }
                    }
                    _isSpeaking.value = false
                    onCompleted?.invoke()
                } else {
                    val err = streamResult.exceptionOrNull()?.message ?: "Stream unavailable"
                    _lastError.value = err
                    _isSpeaking.value = false
                    onStatus?.invoke("ElevenLabs unavailable ($err); falling back to Android TTS.")
                    withContext(Dispatchers.Main.immediate) {
                        speakLocal(text, onCompleted)
                    }
                }
            } catch (_: CancellationException) {
                _isSpeaking.value = false
            } catch (e: Throwable) {
                _lastError.value = e.message
                _isSpeaking.value = false
                onStatus?.invoke("ElevenLabs error (${e.message ?: "failed"}); falling back to Android TTS.")
                speakLocal(text, onCompleted)
            }
        }
        return true
    }

    private fun obtainOrCreateAudioPlayer(): AudioPlayer {
        val existing = streamingAudioPlayer
        if (existing != null) return existing
        val created = AudioPlayer(
            context = context.applicationContext,
            onPlaybackStateChanged = { playing ->
                if (!playing && activeElevenLabsJob?.isActive != true) {
                    _isSpeaking.value = androidTtsProvider.isSpeaking.value
                }
            },
            onPlaybackAmplitude = {}
        )
        created.start()
        streamingAudioPlayer = created
        return created
    }

    fun speakLocal(
        text: String,
        onCompleted: (() -> Unit)? = null
    ): Boolean {
        interruptAllPlayback()
        val ok = androidTtsProvider.speak(
            text = text,
            language = activeLanguageMode(),
            pitch = preferences.ttsPitch,
            rate = preferences.ttsSpeechRate,
            onCompleted = {
                _isSpeaking.value = false
                onCompleted?.invoke()
            }
        )
        _isSpeaking.value = ok
        if (!ok) {
            _lastError.value = "Android TTS engine unavailable or still initializing."
        }
        return ok
    }

    fun interruptAllPlayback() {
        activeElevenLabsJob?.cancel()
        activeElevenLabsJob = null
        streamingAudioPlayer?.flush()
        releasePreviewPlayer()
        androidTtsProvider.stop()
        _isSpeaking.value = false
    }

    private fun releasePreviewPlayer() {
        val mp = previewMediaPlayer
        previewMediaPlayer = null
        try {
            if (mp?.isPlaying == true) mp.stop()
        } catch (_: Throwable) {
        }
        try {
            mp?.release()
        } catch (_: Throwable) {
        }
    }

    fun saveElevenLabsApiKey(apiKey: String) {
        val clean = apiKey.trim()
        if (clean.isBlank()) return
        preferences.setProviderApiKey("elevenlabs", clean)
        _elevenLabsSubscription.value = null
        _elevenLabsQuotaSummary.value = "Key saved • Tap Refresh Credits"
    }

    fun clearElevenLabsApiKey() {
        preferences.clearProviderApiKey("elevenlabs")
        _elevenLabsSubscription.value = null
        _elevenLabsQuotaSummary.value = null
        _elevenLabsVoices.value = emptyList()
        _lastElevenLabsCharsCharged.value = 0
    }

    fun setElevenLabsVoiceId(voiceId: String) {
        val clean = voiceId.trim().ifBlank { ElevenLabsVoiceClient.DEFAULT_VOICE_ID }
        preferences.elevenLabsVoiceId = clean
    }

    suspend fun lookupAndSelectElevenLabsVoice(voiceId: String): Result<ElevenLabsVoiceSummary> {
        val res = elevenLabsClient.lookupVoiceById(
            apiKey = preferences.getProviderApiKey("elevenlabs"),
            voiceId = voiceId,
            networkMode = preferences.networkMode
        )
        res.onSuccess { summary ->
            preferences.elevenLabsVoiceId = summary.voiceId
        }
        return res
    }

    fun playFreeVoicePreview(
        previewUrl: String,
        onStatus: ((String) -> Unit)? = null
    ): Result<String> {
        if (preferences.networkMode != NetworkMode.ONLINE_ALLOWED) {
            return Result.failure(IllegalStateException("Blocked by ${preferences.networkMode.label}"))
        }
        val cleanUrl = previewUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("No HTTPS preview audio URL available for this voice"))
        }
        interruptAllPlayback()
        return try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(cleanUrl)
                setOnPreparedListener { player ->
                    _isSpeaking.value = true
                    player.start()
                    onStatus?.invoke("Playing free ElevenLabs sample clip (0 credits)...")
                }
                setOnCompletionListener {
                    releasePreviewPlayer()
                    _isSpeaking.value = false
                    onStatus?.invoke("Sample finished (0 credits used).")
                }
                setOnErrorListener { _, what, extra ->
                    releasePreviewPlayer()
                    _isSpeaking.value = false
                    onStatus?.invoke("Preview playback error ($what/$extra)")
                    true
                }
                prepareAsync()
            }
            previewMediaPlayer = mp
            _isSpeaking.value = true
            Result.success("Loading free sample clip (0 credits)...")
        } catch (e: Throwable) {
            releasePreviewPlayer()
            _isSpeaking.value = false
            Result.failure(e)
        }
    }

    suspend fun refreshElevenLabsQuota(): Result<ElevenLabsSubscriptionStatus> {
        val res = elevenLabsClient.fetchSubscriptionStatus(
            apiKey = preferences.getProviderApiKey("elevenlabs"),
            networkMode = preferences.networkMode
        )
        res.onSuccess {
            _elevenLabsSubscription.value = it
            _elevenLabsQuotaSummary.value = it.statusNote
        }
        res.onFailure {
            _elevenLabsQuotaSummary.value = it.message ?: "Unable to fetch quota"
        }
        return res
    }

    suspend fun listElevenLabsVoices(): Result<List<ElevenLabsVoiceSummary>> {
        val res = elevenLabsClient.listVoices(
            apiKey = preferences.getProviderApiKey("elevenlabs"),
            networkMode = preferences.networkMode
        )
        res.onSuccess { list ->
            _elevenLabsVoices.value = list
        }
        return res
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

        val elModel = ElevenLabsModel.fromId(preferences.elevenLabsModelId)
        val activeTts = when {
            VoiceProviderKind.fromId(preferences.preferredTtsProvider) == VoiceProviderKind.ELEVENLABS_BYOK &&
                preferences.getProviderApiKey("elevenlabs").isNotBlank() &&
                netMode == NetworkMode.ONLINE_ALLOWED -> "ElevenLabs ${elModel.label} Streaming + Android TTS Fallback"
            liveReady && VoiceProviderKind.fromId(preferences.preferredTtsProvider) == VoiceProviderKind.AUTO ->
                "Gemini Live Neural (${preferences.voice}) + Android TTS"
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
        interruptAllPlayback()
        coordinatorScope.cancel()
        streamingAudioPlayer?.release()
        streamingAudioPlayer = null
        androidSttProvider.cancel()
        voskProvider.cancel()
        androidTtsProvider.release()
        audioSessionManager.stopAudioSession()
    }
}
