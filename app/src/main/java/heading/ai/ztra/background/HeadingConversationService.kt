package heading.ai.ztra.background

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.app.NotificationCompat
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.audio.VoskModelManager
import heading.ai.ztra.automation.task.TaskExecutionStore
import org.json.JSONObject
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener as VoskRecognitionListener
import org.vosk.android.SpeechService
import heading.ai.ztra.audio.AudioPlayer
import heading.ai.ztra.audio.AudioRecorder
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.network.GeminiLiveWebSocket
import heading.ai.ztra.ui.home.MainActivity
import heading.ai.ztra.util.PermissionHelper
import heading.ai.ztra.util.PromptGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

/**
 * Owns the *entire* HEADING conversation lifecycle: the microphone, the audio
 * player, the Gemini Live WebSocket, the 120-second inactivity timer, and the
 * wake-word standby listener.
 *
 * This intentionally does NOT live inside the Activity/ViewModel. When the
 * user removes the app from Recents (or the screen turns off), Android
 * destroys the Activity and its ViewModel - if the live session lived there,
 * the conversation would die with it. Because everything here is owned by a
 * foreground service instead, the mic stays on and HEADING keeps talking
 * normally even with the app closed. The Activity/ViewModel only *observes*
 * this service's state through the companion StateFlows below; they never
 * own the audio pipeline.
 */
class HeadingConversationService : Service() {

    companion object {
        const val ACTION_START_CONVERSATION = "heading.ai.ztra.START_CONVERSATION"
        const val ACTION_STOP_ALL = "heading.ai.ztra.STOP_ALL"
        const val ACTION_ENTER_STANDBY = "heading.ai.ztra.ENTER_STANDBY"
        const val ACTION_STOP_SCREEN_SHARE = "heading.ai.ztra.STOP_SCREEN_SHARE"

        private const val CHANNEL_ID = "heading_conversation"
        private const val NOTIFICATION_ID = 41
        private const val INACTIVITY_TIMEOUT_MS = 30 * 60 * 1000L // 30 minutes before standby
        private const val STANDBY_COOLDOWN_MS = 1500L

        @Volatile private var activeInstance: HeadingConversationService? = null

        private val _isSessionOn = MutableStateFlow(false)
        val isSessionOn: StateFlow<Boolean> = _isSessionOn.asStateFlow()

        private val _isStandby = MutableStateFlow(false)
        val isStandby: StateFlow<Boolean> = _isStandby.asStateFlow()

        private val _conversationState = MutableStateFlow(ConversationState.IDLE)
        val conversationState: StateFlow<ConversationState> = _conversationState.asStateFlow()

        private val _connectionStatus = MutableStateFlow("READY")
        val connectionStatus: StateFlow<String> = _connectionStatus.asStateFlow()

        private val _audioLevel = MutableStateFlow(0f)
        val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

        private val _audioFrequency = MutableStateFlow(heading.ai.ztra.audio.AudioFrequencyData())
        val audioFrequency: StateFlow<heading.ai.ztra.audio.AudioFrequencyData> = _audioFrequency.asStateFlow()

        private val _liveUserTranscript = MutableStateFlow("")
        val liveUserTranscript: StateFlow<String> = _liveUserTranscript.asStateFlow()

        private val _liveAssistantResponse = MutableStateFlow("")
        val liveAssistantResponse: StateFlow<String> = _liveAssistantResponse.asStateFlow()

        private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
        val events: SharedFlow<String> = _events.asSharedFlow()

        /** True once a wake word has just brought the conversation back, for a one-off UI toast. */
        private val _wakeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        val wakeEvents: SharedFlow<Unit> = _wakeEvents.asSharedFlow()

        fun setMicMuted(muted: Boolean) {
            activeInstance?.audioRecorder?.setMuted(muted)
        }

        fun interruptPlayback() {
            activeInstance?.let { service ->
                if (_conversationState.value == ConversationState.SPEAKING) {
                    Log.i("HeadingService", "Manual interruption: stopping audio playback")
                    service.audioPlayer?.flush()
                    _conversationState.value = ConversationState.LISTENING
                }
            }
        }

        val isScreenSharing: StateFlow<Boolean> = heading.ai.ztra.vision.ScreenCaptureManager.getInstance().isSharing

        fun elevateToMediaProjection() {
            activeInstance?.elevateToMediaProjection()
        }

        fun demoteFromMediaProjection() {
            activeInstance?.demoteFromMediaProjection()
        }

        fun startScreenCapture(projection: android.media.projection.MediaProjection, metrics: android.util.DisplayMetrics) {
            val captureManager = heading.ai.ztra.vision.ScreenCaptureManager.getInstance()
            captureManager.onStoppedListener = {
                activeInstance?.demoteFromMediaProjection()
            }
            captureManager.startCapture(projection, metrics) { jpegBytes ->
                val instance = activeInstance ?: return@startCapture
                if (instance.canSendVideoFrame()) {
                    instance.liveWebSocket?.sendMediaChunk(jpegBytes)
                }
            }
            activeInstance?.updateNotification()
        }

        fun sendImmediateVideoFrame(jpegBytes: ByteArray) {
            val instance = activeInstance ?: return
            val ws = instance.liveWebSocket ?: return
            if (!ws.isSessionReady() || jpegBytes.isEmpty()) return
            // Block during THINKING — sending realtimeInput while server is generating causes barge-in
            if (_conversationState.value == ConversationState.THINKING) return
            // Block during SPEAKING — sending realtimeInput while audio streams causes barge-in
            if (_conversationState.value == ConversationState.SPEAKING) return
            if (instance.audioPlayer?.isPlaying() == true) return
            if (System.currentTimeMillis() - instance.lastPlaybackEndTime < 1500L) return
            ws.sendMediaChunk(jpegBytes)
        }

        fun stopScreenCapture() {
            heading.ai.ztra.vision.ScreenCaptureManager.getInstance().stopCapture()
            activeInstance?.demoteFromMediaProjection()
            activeInstance?.updateNotification()
        }

        /** Submit text to the already active Gemini Live session. It never fabricates a response. */
        fun sendTextMessage(text: String): Boolean {
            val instance = activeInstance ?: return false
            return instance.sendTextTurn(text)
        }

        /** Rebuilds the current Live socket after saved model/voice changes; never starts a new session by itself. */
        fun refreshActiveSessionAfterSettingsSave() {
            val instance = activeInstance ?: return
            instance.applyTtsParameters()
            if (!_isSessionOn.value) return
            instance.serviceScope.launch(Dispatchers.Main) {
                if (!_isSessionOn.value) return@launch
                // Settings were explicitly saved by the user. Close the old socket and rebuild it
                // using the stored API key, model, voice, language and personality.
                instance.stopActiveConversation()
                instance.beginActiveConversation()
            }
        }

        /** Re-evaluates the Floating Overlay Robo visibility and state immediately (e.g. after permission grant or settings save). */
        fun refreshTaskOverlay() {
            val service = activeInstance ?: return
            val app = service.applicationContext as? HeadingApp ?: return
            service.mainOverlayHandler.post {
                service.taskProgressOverlay?.renderState(
                    snapshot = app.agentOrchestrator.taskSnapshot.value,
                    storeState = service.taskExecutionStore.snapshot(),
                    isSessionOn = _isSessionOn.value,
                    isStandby = _isStandby.value,
                    conversationState = _conversationState.value,
                    audioLevel = _audioLevel.value
                )
            }
        }

        fun pauseStoreTaskFromHud() {
            val service = activeInstance ?: return
            service.isAutonomousTaskRunning = false
            service.autonomousLoopJob?.cancel()
            service.autonomousLoopJob = null
            service.taskExecutionStore.pause("Paused by user from Overlay Robo.")
        }

        fun resumeStoreTaskFromHud() {
            val service = activeInstance ?: return
            val resumed = service.taskExecutionStore.startOrResume("", allowNeedsUserResume = true)
            val nextStep = resumed.remainingSteps.firstOrNull() ?: resumed.goal
            service.sendTextTurn("Resume the task from step ${resumed.nextStepNumber}: $nextStep")
        }

        fun cancelStoreTaskFromHud() {
            val service = activeInstance ?: return
            service.isAutonomousTaskRunning = false
            service.autonomousStepCount = 0
            service.autonomousLoopJob?.cancel()
            service.autonomousLoopJob = null
            service.taskExecutionStore.cancel("Stopped by user from Overlay Robo.")
        }

        fun stopSessionFromHud() {
            val service = activeInstance ?: return
            service.mainOverlayHandler.post { service.fullStop() }
        }

        /** True while a foreground instance of this service exists in any mode. */
        fun isServiceRunning(): Boolean = activeInstance != null
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val preferences by lazy { (applicationContext as HeadingApp).preferences }
    private val taskExecutionStore by lazy {
        (applicationContext as? HeadingApp)?.taskExecutionStore ?: TaskExecutionStore(applicationContext)
    }

    // --- Active-conversation components ---
    private var audioRecorder: AudioRecorder? = null
    private var audioPlayer: AudioPlayer? = null
    private var liveWebSocket: GeminiLiveWebSocket? = null
    private var inactivityJob: Job? = null
    private val currentTurnAssistantText = StringBuilder()
    private val currentTurnUserText = StringBuilder()
    private var lastUserSpeechDetectedTime = 0L
    private var lastPlaybackEndTime = 0L
    private var hasSpeechInCurrentUtterance = false
    private var hasSignalledUtteranceEnd = false
    private var consecutiveVoicedFrames = 0
    private var totalVoicedFramesInCurrentUtterance = 0
    private var ambientNoiseFloor = 0.03f
    private var thinkingTimeoutJob: Job? = null
    private var isPendingBackgroundTransition = false
    @Volatile
    private var suppressAudioUntilTurnComplete = false
    @Volatile
    private var isExecutingTool = false
    private val currentUtteranceAudioStream = java.io.ByteArrayOutputStream()
    @Volatile
    private var currentUserTurnStartedAt = 0L
    @Volatile
    private var isCurrentTurnOwnerVoiceVerified = false
    @Volatile
    private var lastOwnerVerifiedTimestamp = 0L
    private val preSpeechRingBuffer = java.util.ArrayDeque<ByteArray>(12)
    private val preConnectAudioQueue = java.util.concurrent.ConcurrentLinkedQueue<ByteArray>()

    // Autonomous Multi-Step Chaining Engine
    @Volatile
    private var isAutonomousTaskRunning = false
    @Volatile
    private var autonomousTaskGoal = ""
    @Volatile
    private var autonomousStepCount = 0
    private var autonomousLoopJob: Job? = null
    // Gemini can emit multiple function calls in one response. Serialize them so
    // UI actions and their screen-verification snapshots cannot race each other.
    private val toolExecutionMutex = Mutex()
    private val MAX_AUTONOMOUS_STEPS = 25

    // Pending tool call queue: tool calls are queued when owner voice verification hasn't completed yet
    private data class PendingToolCall(val callId: String, val name: String, val args: JSONObject)
    private val pendingToolCalls = java.util.concurrent.ConcurrentLinkedQueue<PendingToolCall>()

    /** Sends a typed user turn through the same Gemini Live socket and selected native voice. */
    private fun sendTextTurn(text: String): Boolean {
        val clean = text.trim()
        if (clean.isBlank() || !_isSessionOn.value) return false
        val ws = liveWebSocket ?: return false
        if (!ws.isSessionReady()) return false

        // Text turns temporarily use THINKING/SPEAKING states, which already prevent accidental
        // microphone chunks from being sent while the text prompt and Gemini response are active.
        synchronized(currentTurnUserText) {
            currentTurnUserText.setLength(0)
            currentTurnUserText.append(clean)
        }
        currentUserTurnStartedAt = System.currentTimeMillis()
        synchronized(currentTurnAssistantText) { currentTurnAssistantText.setLength(0) }
        _liveUserTranscript.value = clean
        _liveAssistantResponse.value = ""
        hasExecutedCommandInCurrentTurn = false
        hasSignalledUtteranceEnd = true
        hasSpeechInCurrentUtterance = false
        lastUserSpeechDetectedTime = System.currentTimeMillis()
        _conversationState.value = ConversationState.THINKING

        ws.sendClientContent(clean)
        return true
    }

    /**
     * Determines whether a video frame can be sent to Gemini Live.
     * Video frames are streamed continuously during listening, thinking, and autonomous navigation
     * so Gemini can visually inspect the screen in real-time.
     * Video frames are paused ONLY while the assistant is speaking or playing audio to prevent client barge-in.
     */
    fun canSendVideoFrame(): Boolean {
        // 1. Never send video frames while assistant is speaking or hardware AudioTrack is playing audio.
        // Sending client realtimeInput while the server is streaming audio causes server-side barge-in / truncation.
        if (_conversationState.value == ConversationState.SPEAKING) return false
        if (audioPlayer?.isPlaying() == true) return false

        // Guard against post-playback settling and acoustic echo:
        if (System.currentTimeMillis() - lastPlaybackEndTime < 1500L) return false

        // 2. CRITICAL: Never send video frames while assistant is THINKING!
        // Sending realtimeInput while Gemini is preparing a response causes Gemini to abort turn or send "interrupted: true".
        if (_conversationState.value == ConversationState.THINKING) return false

        // 3. Never send video frames while user voice is actively streaming
        if (hasSpeechInCurrentUtterance || consecutiveVoicedFrames > 0) return false

        // 4. WebSocket must be connected and setup completed
        val ws = liveWebSocket ?: return false
        if (!ws.isSessionReady()) return false

        return true
    }

    // --- Standby / wake-word components (Pure Vosk) ---
    private var voskSpeechService: SpeechService? = null
    private var tts: TextToSpeech? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    private var standbyActivatedTime = 0L
    @Volatile
    private var isPendingWakeGreeting = false
    private var headsetAudioRouter: heading.ai.ztra.audio.HeadsetAudioRouter? = null
    private var taskProgressOverlay: heading.ai.ztra.ui.agent.TaskProgressOverlay? = null
    private var automationCursorOverlay: heading.ai.ztra.ui.agent.AutomationCursorOverlay? = null
    private val mainOverlayHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        createChannel()
        initTts()
        headsetAudioRouter = heading.ai.ztra.audio.HeadsetAudioRouter(applicationContext)
        initTaskProgressOverlayObserver()
    }

    private data class OverlayRenderInputs(
        val snapshot: heading.ai.ztra.agent.AgentTaskSnapshot?,
        val storeState: TaskExecutionStore.State?,
        val isSessionOn: Boolean,
        val isStandby: Boolean,
        val conversationState: ConversationState
    )

    private fun initTaskProgressOverlayObserver() {
        val app = applicationContext as? HeadingApp ?: return
        taskProgressOverlay = heading.ai.ztra.ui.agent.TaskProgressOverlay(
            context = applicationContext,
            preferences = preferences,
            onPause = { app.agentOrchestrator.pause() },
            onResume = { app.agentOrchestrator.resume() },
            onCancel = { app.agentOrchestrator.cancel() },
            onDismiss = { app.agentOrchestrator.dismissTaskHud() },
            onPauseStore = {
                isAutonomousTaskRunning = false
                autonomousLoopJob?.cancel()
                autonomousLoopJob = null
                taskExecutionStore.pause("Paused by user from Overlay Robo.")
            },
            onResumeStore = {
                val resumed = taskExecutionStore.startOrResume("", allowNeedsUserResume = true)
                val nextStep = resumed.remainingSteps.firstOrNull() ?: resumed.goal
                sendTextTurn("Resume the task from step ${resumed.nextStepNumber}: $nextStep")
            },
            onCancelStore = {
                isAutonomousTaskRunning = false
                autonomousStepCount = 0
                autonomousLoopJob?.cancel()
                autonomousLoopJob = null
                taskExecutionStore.cancel("Stopped by user from Overlay Robo.")
            },
            onStopSession = {
                mainOverlayHandler.post { fullStop() }
            }
        )
        automationCursorOverlay = heading.ai.ztra.ui.agent.AutomationCursorOverlay(
            context = applicationContext,
            preferences = preferences,
            preferAccessibilityOverlay = false
        )
        serviceScope.launch {
            combine(
                app.agentOrchestrator.taskSnapshot,
                taskExecutionStore.stateFlow,
                _isSessionOn,
                _isStandby,
                _conversationState
            ) { snap, storeState, sessionOn, standby, convState ->
                OverlayRenderInputs(
                    snapshot = snap,
                    storeState = storeState,
                    isSessionOn = sessionOn,
                    isStandby = standby,
                    conversationState = convState
                )
            }.collect { inputs ->
                mainOverlayHandler.post {
                    taskProgressOverlay?.renderState(
                        snapshot = inputs.snapshot,
                        storeState = inputs.storeState,
                        isSessionOn = inputs.isSessionOn,
                        isStandby = inputs.isStandby,
                        conversationState = inputs.conversationState,
                        audioLevel = _audioLevel.value
                    )
                }
            }
        }
        serviceScope.launch {
            var lastDispatchedAt = 0L
            var lastDispatchedLevel = -1f
            _audioLevel.collect { level ->
                val now = System.currentTimeMillis()
                val delta = kotlin.math.abs(level - lastDispatchedLevel)
                if (now - lastDispatchedAt >= 35L || (level == 0f && lastDispatchedLevel > 0.02f) || delta >= 0.08f) {
                    lastDispatchedAt = now
                    lastDispatchedLevel = level
                    mainOverlayHandler.post {
                        taskProgressOverlay?.updateAudioLevel(level)
                    }
                }
            }
        }
        serviceScope.launch {
            app.pointerOverlayController.state.collect { cursorState ->
                mainOverlayHandler.post {
                    // AccessibilityService hosts its own TYPE_ACCESSIBILITY_OVERLAY when active;
                    // use fallback TYPE_APPLICATION_OVERLAY only when Accessibility is not running.
                    if (heading.ai.ztra.automation.accessibility.HeadingAccessibilityService.isRunning()) {
                        automationCursorOverlay?.detach()
                    } else {
                        automationCursorOverlay?.renderState(cursorState)
                    }
                }
            }
        }
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.US
                    applyTtsParameters()
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            Log.d("HeadingService", "TTS onStart: $utteranceId")
                        }

                        override fun onDone(utteranceId: String?) {
                            Log.d("HeadingService", "TTS onDone: $utteranceId")
                            handleTtsDone(utteranceId)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            Log.e("HeadingService", "TTS onError: $utteranceId")
                            handleTtsDone(utteranceId)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            Log.e("HeadingService", "TTS onError: $utteranceId code: $errorCode")
                            handleTtsDone(utteranceId)
                        }
                    })
                }
            }
        } catch (e: Exception) {
            Log.e("HeadingService", "Failed to init TTS: ${e.message}")
        }
    }

    private fun applyTtsParameters() {
        try {
            tts?.setSpeechRate(preferences.ttsSpeechRate)
            tts?.setPitch(preferences.ttsPitch)
        } catch (_: Exception) {
        }
    }

    private fun handleTtsDone(utteranceId: String?) {
        // Robotic system announcements disabled; all speech is handled via natural Gemini Live neural audio.
    }

    private fun ensureMicrophoneForegroundService() {
        val notification = buildNotification()
        var combinedTypes = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q &&
            heading.ai.ztra.vision.ScreenCaptureManager.getInstance().isSharing.value) {
            combinedTypes = combinedTypes or android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            try {
                startForeground(NOTIFICATION_ID, notification, combinedTypes)
                Log.d("HeadingService", "startForeground elevated to types=$combinedTypes")
            } catch (e: Exception) {
                Log.w("HeadingService", "startForeground with combined types failed: ${e.message}")
                try {
                    startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
                } catch (_: Exception) {
                    try {
                        startForeground(NOTIFICATION_ID, notification)
                    } catch (_: Exception) {}
                }
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    fun elevateToMediaProjection() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val notification = buildNotification()
            val types = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            try {
                startForeground(NOTIFICATION_ID, notification, types)
                Log.i("HeadingService", "Foreground service elevated to include MEDIA_PROJECTION")
            } catch (e: Exception) {
                Log.w("HeadingService", "Failed to elevate to MEDIA_PROJECTION: ${e.message}")
            }
        }
    }

    fun demoteFromMediaProjection() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val notification = buildNotification()
            val types = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            try {
                startForeground(NOTIFICATION_ID, notification, types)
                Log.i("HeadingService", "Foreground service demoted from MEDIA_PROJECTION")
            } catch (e: Exception) {
                Log.w("HeadingService", "Failed to demote from MEDIA_PROJECTION: ${e.message}")
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureMicrophoneForegroundService()
        acquireWakeLock()

        when (intent?.action) {
            ACTION_START_CONVERSATION -> {
                heading.ai.ztra.audio.HeadingSoundEffects.playWakeSound()
                beginActiveConversation()
            }
            ACTION_ENTER_STANDBY -> enterStandby(announce = false)
            ACTION_STOP_SCREEN_SHARE -> {
                stopScreenCapture()
            }
            ACTION_STOP_ALL -> {
                (applicationContext as? HeadingApp)?.agentOrchestrator?.cancel()
                mainOverlayHandler.post { taskProgressOverlay?.detach() }
                fullStop()
                return START_NOT_STICKY
            }
            else -> {
                // System restarted service or restarted after recents removal
                if (!_isSessionOn.value && !_isStandby.value) {
                    enterStandby(announce = false)
                }
            }
        }
        return START_STICKY
    }

    // ---------------------------------------------------------------------
    // Active conversation
    // ---------------------------------------------------------------------

    private fun generateCurrentSystemPrompt(): String {
        val app = application as? HeadingApp ?: return ""
        return kotlinx.coroutines.runBlocking(Dispatchers.IO) {
            val memoryContext = app.memoryManager.getSystemPromptContext()
            val favSong = app.memoryManager.resolveSongQuery("my favorite song")
            val taskContext = taskExecutionStore.promptContext()
            heading.ai.ztra.util.PromptGenerator.generateSystemPrompt(
                personality = preferences.personality,
                userName = preferences.userName,
                memoryContext = memoryContext,
                taskExecutionContext = taskContext,
                favoriteSong = favSong,
                userBirthday = preferences.userBirthday,
                isTorchOn = app.phoneControlManager.isTorchOn,
                language = preferences.language
            )
        }
    }

    private fun beginActiveConversation(wakeTriggered: Boolean = false) {
        if (_isSessionOn.value) return
        exitStandbyListening()
        isPendingWakeGreeting = wakeTriggered

        val app = application as HeadingApp
        val preferences = app.preferences
        if (preferences.networkMode == heading.ai.ztra.data.preferences.NetworkMode.OFFLINE_ONLY ||
            preferences.networkMode == heading.ai.ztra.data.preferences.NetworkMode.LAN_ONLY) {
            serviceScope.launch {
                _events.emit("${preferences.networkMode.label}: Gemini Live cloud audio is blocked.")
            }
            fullStop()
            return
        }
        val apiKey = preferences.apiKey.trim()
        if (apiKey.isBlank()) {
            serviceScope.launch { _events.emit("Please configure your Gemini API Key in Settings first.") }
            fullStop()
            return
        }

        if (!PermissionHelper.hasAllRequiredPermissions(this)) {
            serviceScope.launch { _events.emit("Please allow all required permissions in Settings to use HEADING.") }
            fullStop()
            return
        }

        _isSessionOn.value = true
        _isStandby.value = false
        val now = System.currentTimeMillis()
        lastUserSpeechDetectedTime = now
        lastOwnerVerifiedTimestamp = now
        isCurrentTurnOwnerVoiceVerified = !preferences.isOwnerVoiceEnabled || !preferences.hasOwnerVoiceProfile()
        pendingToolCalls.clear()
        hasSpeechInCurrentUtterance = false
        hasSignalledUtteranceEnd = false
        currentTurnAssistantText.clear()
        currentTurnUserText.clear()
        startInactivityTimer()
        _conversationState.value = ConversationState.IDLE
        updateNotification()
        headsetAudioRouter?.start()

        audioPlayer = AudioPlayer(
            context = this,
            onPlaybackStateChanged = { isPlaying ->
                if (isPlaying) {
                    _conversationState.value = ConversationState.SPEAKING
                } else {
                    lastPlaybackEndTime = System.currentTimeMillis()
                    finalizeTurn()
                    if (_isSessionOn.value) {
                        _conversationState.value = ConversationState.IDLE
                    }
                }
            },
            onPlaybackAmplitude = { amp ->
                if (_conversationState.value == ConversationState.SPEAKING) {
                    _audioLevel.value = amp
                    _audioFrequency.value = heading.ai.ztra.audio.AudioFrequencyData(
                        amplitude = amp,
                        pitchHz = 180f,
                        bass = (amp * 0.7f).coerceIn(0f, 1f),
                        mid = (amp * 0.9f).coerceIn(0f, 1f),
                        high = (amp * 0.4f).coerceIn(0f, 1f)
                    )
                }
            }
        ).apply { start() }

        serviceScope.launch(Dispatchers.IO) {
            val systemPrompt = generateCurrentSystemPrompt()

            withContext(Dispatchers.Main) {
                if (!_isSessionOn.value) return@withContext
                liveWebSocket = GeminiLiveWebSocket(
                    apiKey = apiKey,
                    model = preferences.aiModel,
                    voiceName = preferences.voice,
                    systemPrompt = systemPrompt,
                    listener = object : GeminiLiveWebSocket.Listener {
                        override fun onConnectionStateChanged(status: String) {
                            _connectionStatus.value = status
                            if (status == "LIVE") {
                                // Flush any speech chunks captured during the connection handshake
                                serviceScope.launch(Dispatchers.Default) {
                                    while (!preConnectAudioQueue.isEmpty()) {
                                        val chunk = preConnectAudioQueue.poll() ?: break
                                        liveWebSocket?.sendAudioChunk(chunk)
                                    }
                                }
                                // Restore durable task state; reconnecting is not task completion.
                                val savedTask = taskExecutionStore.snapshot()
                                isAutonomousTaskRunning = savedTask?.isActive == true
                                autonomousTaskGoal = savedTask?.goal.orEmpty()
                                autonomousStepCount = savedTask?.actionsSinceResume ?: 0
                                if (_conversationState.value != ConversationState.SPEAKING && _conversationState.value != ConversationState.THINKING) {
                                    _conversationState.value = ConversationState.IDLE
                                }
                                if (isPendingWakeGreeting) {
                                    isPendingWakeGreeting = false
                                    if (!hasSpeechInCurrentUtterance) {
                                        liveWebSocket?.sendClientContent("Hey Heading")
                                    }
                                }
                            }
                        }

                        override fun onAudioDataReceived(pcmData: ByteArray) {
                            thinkingTimeoutJob?.cancel()
                            thinkingTimeoutJob = null
                            if (suppressAudioUntilTurnComplete) return
                            // If owner verification is still pending (not yet determined), allow audio through.
                            // The verification system now runs EARLY during speech (~300ms in), so by the time
                            // Gemini sends response audio, verification should already be complete.
                            // Only suppress if we have POSITIVELY identified a non-owner (verification ran and failed).
                            _conversationState.value = ConversationState.SPEAKING
                            audioPlayer?.enqueueAudio(pcmData)
                        }

                        override fun onAssistantTextReceived(textChunk: String) {
                            if (textChunk.isEmpty()) return
                            thinkingTimeoutJob?.cancel()
                            thinkingTimeoutJob = null
                            synchronized(currentTurnAssistantText) {
                                val chunkToAppend = if (currentTurnAssistantText.isNotEmpty() && currentTurnAssistantText.last() == ' ') {
                                    textChunk.trimStart()
                                } else {
                                    textChunk
                                }
                                if (chunkToAppend.isNotEmpty()) {
                                    if (currentTurnAssistantText.isNotEmpty()) {
                                        val lastChar = currentTurnAssistantText.last()
                                        val firstChar = chunkToAppend.first()
                                        if (!Character.isWhitespace(lastChar) && !Character.isWhitespace(firstChar)) {
                                            if (Character.isLetterOrDigit(firstChar) || firstChar == '(' || firstChar == '[') {
                                                currentTurnAssistantText.append(' ')
                                            }
                                        }
                                    }
                                    currentTurnAssistantText.append(chunkToAppend)
                                }
                            }
                            _liveAssistantResponse.value = currentTurnAssistantText.toString().trim()
                            val assistantText = currentTurnAssistantText.toString().lowercase(Locale.ROOT)
                            Log.d("HeadingService", "Assistant text so far: '$assistantText'")
                        }

                        override fun onUserTextReceived(textChunk: String) {
                            lastUserSpeechDetectedTime = System.currentTimeMillis()
                            val trimmed = textChunk.trim()
                            if (trimmed.isNotEmpty()) {
                                if (currentTurnUserText.isEmpty() && currentUserTurnStartedAt == 0L) {
                                    currentUserTurnStartedAt = System.currentTimeMillis()
                                }
                                if (currentTurnUserText.isNotEmpty() && !currentTurnUserText.endsWith(" ")) {
                                    currentTurnUserText.append(" ")
                                }
                                currentTurnUserText.append(trimmed)
                                _liveUserTranscript.value = currentTurnUserText.toString().trim()
                                if (_conversationState.value == ConversationState.IDLE) {
                                    _conversationState.value = ConversationState.LISTENING
                                }
                            }
                            val userText = currentTurnUserText.toString().lowercase(Locale.ROOT)
                            if (isStopCommand(userText)) {
                                Log.i("HeadingService", "Detected explicit stop/cancel in user speech: '$userText'. Aborting autonomous loop.")
                                isAutonomousTaskRunning = false
                                taskExecutionStore.cancel("Stopped by user")
                                autonomousStepCount = 0
                                autonomousLoopJob?.cancel()
                                autonomousLoopJob = null
                            }
                            if (isExplicitStandbyCommand(userText)) {
                                Log.i("HeadingService", "Detected explicit background / standby command in user speech: '$userText'")
                                minimizeToHomeScreen()
                                enterStandby(announce = true)
                                return
                            }
                            app.memoryManager.learnPreferencesFromConversation(currentTurnUserText.toString())
                            // Do not run checkAndExecuteCommand on streaming chunks mid-speech!
                            // Gemini Live onToolCall is the authoritative neural intent engine.
                        }

                        override fun onInterrupted() {
                            // Preserve durable task progress on interruption; do not silently forget the goal.
                            if (isAutonomousTaskRunning) {
                                taskExecutionStore.pause("Conversation was interrupted. Resume from the first pending step.")
                            }
                            autonomousLoopJob?.cancel()
                            autonomousLoopJob = null
                            thinkingTimeoutJob?.cancel()
                            thinkingTimeoutJob = null
                            suppressAudioUntilTurnComplete = false
                            audioPlayer?.flush()
                            currentTurnAssistantText.clear()
                            currentTurnUserText.clear()
                            _liveUserTranscript.value = ""
                            _liveAssistantResponse.value = ""
                            hasSpeechInCurrentUtterance = false
                            hasSignalledUtteranceEnd = false
                            consecutiveVoicedFrames = 0
                            totalVoicedFramesInCurrentUtterance = 0
                            synchronized(currentUtteranceAudioStream) { currentUtteranceAudioStream.reset() }
                            isCurrentTurnOwnerVoiceVerified = !preferences.isOwnerVoiceEnabled || !preferences.hasOwnerVoiceProfile()
                            _conversationState.value = ConversationState.IDLE
                        }

                        override fun onTurnCompleted() {
                            thinkingTimeoutJob?.cancel()
                            thinkingTimeoutJob = null
                            audioPlayer?.notifyTurnComplete()
                            suppressAudioUntilTurnComplete = false
                            hasSpeechInCurrentUtterance = false
                            hasSignalledUtteranceEnd = false
                            consecutiveVoicedFrames = 0
                            totalVoicedFramesInCurrentUtterance = 0
                            if (_conversationState.value == ConversationState.THINKING && (audioPlayer == null || !audioPlayer!!.isPlaying())) {
                                _conversationState.value = ConversationState.IDLE
                            }

                            // Owner voice gating: if owner-only mode is active and speaker was not verified, ignore turn completely
                            if (preferences.isOwnerVoiceEnabled && preferences.hasOwnerVoiceProfile() && !isCurrentTurnOwnerVoiceVerified) {
                                val nonOwnerUtterance = currentTurnUserText.toString().trim()
                                Log.w("HeadingService", "Turn completed by NON-OWNER: Suppressing response and logging ignored.")
                                val app = application as? HeadingApp
                                val loggedQuery = if (nonOwnerUtterance.isNotEmpty()) nonOwnerUtterance else "(Unrecognized voice)"
                                app?.chatRepository?.addTurn(
                                    userText = "[Non-Owner Voice]: $loggedQuery",
                                    headingText = "[IGNORED] Voice not recognized as owner"
                                )
                                audioPlayer?.flush()
                                currentTurnAssistantText.clear()
                                currentTurnUserText.clear()
                                _liveAssistantResponse.value = ""
                                _liveUserTranscript.value = ""
                                processPendingToolCalls(verified = false)
                                return
                            }

                            val userUtterance = currentTurnUserText.toString().trim()
                            if (userUtterance.isNotEmpty()) {
                                app.memoryManager.learnPreferencesFromConversation(userUtterance)
                            }
                            val assistantText = currentTurnAssistantText.toString().lowercase(Locale.ROOT)
                            val isConfused = assistantText.contains("not understand") ||
                                    assistantText.contains("didn't understand") ||
                                    assistantText.contains("don't understand") ||
                                    assistantText.contains("couldn't understand") ||
                                    assistantText.contains("sorry, i can't") ||
                                    assistantText.contains("i'm not sure")

                            // Only run fallback if Gemini Live did NOT call a tool AND did not express confusion
                            if (!hasExecutedCommandInCurrentTurn && !isConfused) {
                                checkAndExecuteCommand(userUtterance)
                                checkAssistantTextForCommands(currentTurnAssistantText.toString())
                            }

                            // Reset verification flag for the next conversational turn
                            if (preferences.isOwnerVoiceEnabled && preferences.hasOwnerVoiceProfile()) {
                                // Keep verification active if within the owner session lease window.
                                // This prevents the owner from being re-challenged every single turn.
                                val leaseStillActive = (System.currentTimeMillis() - lastOwnerVerifiedTimestamp) < 120_000L
                                if (!leaseStillActive) {
                                    isCurrentTurnOwnerVoiceVerified = false
                                }
                            }
                            pendingToolCalls.clear()

                            // A response turn ending does not end a multi-step task.
                            // Durable task state is cleared only by verified task_completed or explicit cancel.
                        }

                        override fun onError(message: String) {
                            serviceScope.launch { _events.emit(message) }
                        }

                        override fun onToolCall(callId: String, name: String, args: JSONObject) {
                            // Owner voice gating: if verification hasn't completed yet, QUEUE the tool call
                            // instead of executing it. The silence detection handler will process or reject queued
                            // calls once it has enough audio to reliably verify the speaker.
                            if (preferences.isOwnerVoiceEnabled && preferences.hasOwnerVoiceProfile() && !isCurrentTurnOwnerVoiceVerified) {
                                Log.w("HeadingService", "QUEUED tool call '$name' (callId=$callId): Owner verification pending, will execute after silence detection confirms speaker.")
                                pendingToolCalls.add(PendingToolCall(callId, name, args))
                                return
                            }
                            handleToolCallExecution(callId, name, args)
                        }
                    }
                ).apply {
                    promptProvider = { generateCurrentSystemPrompt() }
                    connect(serviceScope)
                }
            }
        }

        audioRecorder = AudioRecorder { chunk, amplitude, frequencyData ->
            if (_isSessionOn.value) {
                val now = System.currentTimeMillis()

                // Acoustic Echo Decay Protection (AEDP):
                // For 200ms after speaker audio stops, discard mic chunks so room reverberation
                // does not bounce into Gemini Live.
                if (now - lastPlaybackEndTime < 200L) {
                    consecutiveVoicedFrames = 0
                    return@AudioRecorder
                }

                // Assistant is speaking / AudioTrack is playing:
                // CRITICAL: NEVER stream microphone chunks to Gemini Live while the assistant is producing sound!
                // Phone loudspeakers easily reach 0.35f-0.60f at the microphone. Streaming speaker sound back to
                // Gemini Live causes server-side barge-in detection ("interrupted": true), abruptly cutting
                // off the assistant mid-sentence!
                val isAssistantProducingSound = (_conversationState.value == ConversationState.SPEAKING) ||
                        (audioPlayer != null && audioPlayer!!.isPlaying())
                if (isAssistantProducingSound) {
                    val hasHeadset = headsetAudioRouter?.isHeadsetConnected() == true
                    // When on loudspeaker, the phone mic sits right next to the speaker and picks up speech at 0.35f-0.60f.
                    // To prevent self-interruption, require a loud, deliberate voice (0.72f) sustained for >16 frames (320ms).
                    // With a headset/earbuds, the mic is isolated from the speaker, so normal sensitivity (0.42f, 8 frames) is safe.
                    val bargeInAmpThreshold = if (hasHeadset) 0.42f else 0.72f
                    val bargeInMinFrames = if (hasHeadset) 8 else 16

                    if (amplitude > bargeInAmpThreshold) {
                        consecutiveVoicedFrames++
                        if (consecutiveVoicedFrames >= bargeInMinFrames) {
                            Log.i("HeadingService", "Voice barge-in: user spoke over assistant (amp=$amplitude, headset=$hasHeadset)")
                            audioPlayer?.flush()
                            autonomousLoopJob?.cancel()
                            autonomousLoopJob = null
                            _conversationState.value = ConversationState.LISTENING
                            lastUserSpeechDetectedTime = now
                            hasSpeechInCurrentUtterance = true
                            hasSignalledUtteranceEnd = false
                            currentTurnUserText.clear()
                            currentTurnAssistantText.clear()
                            currentUserTurnStartedAt = System.currentTimeMillis()
                            _liveUserTranscript.value = ""
                            _liveAssistantResponse.value = ""
                            hasExecutedCommandInCurrentTurn = false
                            totalVoicedFramesInCurrentUtterance = 4
                            synchronized(currentUtteranceAudioStream) {
                                currentUtteranceAudioStream.reset()
                                currentUtteranceAudioStream.write(chunk)
                            }
                            isCurrentTurnOwnerVoiceVerified = !preferences.isOwnerVoiceEnabled || !preferences.hasOwnerVoiceProfile()
                        }
                    } else {
                        consecutiveVoicedFrames = 0
                    }
                    return@AudioRecorder
                }

                // Assistant is not speaking: stream audio chunk to Gemini Live (or buffer if WebSocket is still connecting)
                if (_conversationState.value != ConversationState.THINKING) {
                    if (liveWebSocket?.isSessionReady() == true) {
                        while (!preConnectAudioQueue.isEmpty()) {
                            val queued = preConnectAudioQueue.poll() ?: break
                            liveWebSocket?.sendAudioChunk(queued)
                        }
                        liveWebSocket?.sendAudioChunk(chunk)
                    } else {
                        // Connection still warming up: buffer up to 60 chunks (~1.2s of audio) so early speech is never lost
                        if (preConnectAudioQueue.size < 60) {
                            preConnectAudioQueue.offer(chunk.copyOf())
                        }
                    }
                }

                // Track ambient noise floor adaptively when quiet
                if (amplitude < 0.10f) {
                    ambientNoiseFloor = (ambientNoiseFloor * 0.97f + amplitude * 0.03f).coerceIn(0.015f, 0.10f)
                }

                // Maintain pre-speech buffer of recent chunks (for smooth onset capture)
                synchronized(preSpeechRingBuffer) {
                    if (preSpeechRingBuffer.size >= 10) {
                        preSpeechRingBuffer.pollFirst()
                    }
                    preSpeechRingBuffer.addLast(chunk.copyOf())
                }

                // Dynamic voice threshold: responsive to normal conversational volume (0.035f)
                val voiceThreshold = maxOf(0.035f, ambientNoiseFloor * 1.5f)

                if (amplitude > voiceThreshold) {
                    consecutiveVoicedFrames++
                    lastUserSpeechDetectedTime = now
                    _audioLevel.value = amplitude
                    _audioFrequency.value = frequencyData

                    // Declare speech start after 3 consecutive voiced frames (~60ms)
                    if (consecutiveVoicedFrames >= 3) {
                        if (!hasSpeechInCurrentUtterance) {
                            currentTurnUserText.clear()
                            currentTurnAssistantText.clear()
                            _liveUserTranscript.value = ""
                            _liveAssistantResponse.value = ""
                            hasExecutedCommandInCurrentTurn = false
                            totalVoicedFramesInCurrentUtterance = 0
                            synchronized(currentUtteranceAudioStream) {
                                currentUtteranceAudioStream.reset()
                                synchronized(preSpeechRingBuffer) {
                                    for (preChunk in preSpeechRingBuffer) {
                                        currentUtteranceAudioStream.write(preChunk)
                                    }
                                }
                            }
                            isCurrentTurnOwnerVoiceVerified = !preferences.isOwnerVoiceEnabled || !preferences.hasOwnerVoiceProfile()
                        }
                        hasSpeechInCurrentUtterance = true
                        hasSignalledUtteranceEnd = false
                        totalVoicedFramesInCurrentUtterance++
                        // EARLY VOICE VERIFICATION: Verify owner as soon as we have enough voiced audio (300ms)
                        // This ensures verification completes BEFORE Gemini starts sending response audio
                        if (!isCurrentTurnOwnerVoiceVerified && preferences.isOwnerVoiceEnabled && preferences.hasOwnerVoiceProfile() && totalVoicedFramesInCurrentUtterance == 15) {
                            val audioSnapshot = synchronized(currentUtteranceAudioStream) { currentUtteranceAudioStream.toByteArray() }
                            if (audioSnapshot.size >= 16000 * 2 * 0.25) {
                                serviceScope.launch(Dispatchers.Default) {
                                    val match = heading.ai.ztra.audio.OwnerVoiceManager.verifySpeakerAudio(audioSnapshot, preferences)
                                    if (match.isMatch || match.distance < match.threshold * 1.35f) {
                                        lastOwnerVerifiedTimestamp = System.currentTimeMillis()
                                        isCurrentTurnOwnerVoiceVerified = true
                                        Log.i("HeadingService", "EARLY voice verification PASSED: Owner confirmed during speech (dist=${match.distance}, sim=${match.similarityPercent}%)")
                                        processPendingToolCalls(verified = true)
                                    } else if (match.hasExtractedVector) {
                                        Log.w("HeadingService", "EARLY voice verification FAILED: Non-owner detected (dist=${match.distance}, thr=${match.threshold})")
                                        // Don't reject yet - let silence handler do final check with more audio
                                    }
                                }
                            }
                        }
                        synchronized(currentUtteranceAudioStream) {
                            if (currentUtteranceAudioStream.size() < 480000) {
                                currentUtteranceAudioStream.write(chunk)
                            }
                        }
                        if (_conversationState.value != ConversationState.LISTENING) {
                            _conversationState.value = ConversationState.LISTENING
                        }
                    }
                } else {
                    consecutiveVoicedFrames = 0
                    val silentDuration = now - lastUserSpeechDetectedTime

                    if (hasSpeechInCurrentUtterance && silentDuration < 420) {
                        // Keep buffering inter-word pauses so Vosk receives natural continuous audio
                        synchronized(currentUtteranceAudioStream) {
                            if (currentUtteranceAudioStream.size() < 480000) {
                                currentUtteranceAudioStream.write(chunk)
                            }
                        }
                    }

                    if (_conversationState.value == ConversationState.LISTENING) {
                        _audioLevel.value = amplitude
                        _audioFrequency.value = frequencyData

                        // Conversational pause reached (~420ms for instant snappy turn-taking)
                        if (silentDuration > 420) {
                            if (preferences.isOwnerVoiceEnabled && preferences.hasOwnerVoiceProfile()) {
                                val isLeaseActive = (now - lastOwnerVerifiedTimestamp) < 120_000L
                                if (isLeaseActive) {
                                    // Ultra-low latency: Active owner lease immediately confirms turn with 0ms delay
                                    lastOwnerVerifiedTimestamp = now
                                    isCurrentTurnOwnerVoiceVerified = true
                                    processPendingToolCalls(verified = true)
                                } else if (!isCurrentTurnOwnerVoiceVerified) {
                                    val audioBytes = synchronized(currentUtteranceAudioStream) {
                                        currentUtteranceAudioStream.toByteArray()
                                    }
                                    if (audioBytes.size >= 16000 * 2 * 0.3) {
                                        val match = heading.ai.ztra.audio.OwnerVoiceManager.verifySpeakerAudio(audioBytes, preferences)
                                        if (match.isMatch || match.distance < match.threshold * 1.35f) {
                                            lastOwnerVerifiedTimestamp = now
                                            isCurrentTurnOwnerVoiceVerified = true
                                            Log.i("HeadingService", "Speech verification passed: Owner confirmed (dist: ${match.distance}, sim: ${match.similarityPercent}%)")
                                            processPendingToolCalls(verified = true)
                                        } else {
                                            isCurrentTurnOwnerVoiceVerified = false
                                            audioPlayer?.flush()
                                            currentTurnAssistantText.clear()
                                            _liveAssistantResponse.value = ""
                                            Log.w("HeadingService", "Speech verification rejected: Non-owner (dist: ${match.distance}, thr: ${match.threshold})")
                                            processPendingToolCalls(verified = false)
                                        }
                                    } else {
                                        isCurrentTurnOwnerVoiceVerified = !preferences.isOwnerVoiceEnabled || !preferences.hasOwnerVoiceProfile()
                                        if (!isCurrentTurnOwnerVoiceVerified) {
                                            processPendingToolCalls(verified = false)
                                        }
                                    }
                                }
                            }

                            if (totalVoicedFramesInCurrentUtterance >= 5 || currentTurnUserText.trim().isNotEmpty()) {
                                if (preferences.isOwnerVoiceEnabled && preferences.hasOwnerVoiceProfile() && !isCurrentTurnOwnerVoiceVerified) {
                                    val nonOwnerQuery = currentTurnUserText.toString().trim()
                                    Log.w("HeadingService", "Non-owner speech ended: '$nonOwnerQuery'; IGNORING utterance, suppressing reply, and recording to history.")
                                    val app = application as? HeadingApp
                                    val loggedQuery = if (nonOwnerQuery.isNotEmpty()) nonOwnerQuery else "(Unrecognized voice)"
                                    app?.chatRepository?.addTurn(
                                        userText = "[Non-Owner Voice]: $loggedQuery",
                                        headingText = "[IGNORED] Voice not recognized as owner"
                                    )
                                    audioPlayer?.flush()
                                    currentTurnAssistantText.clear()
                                    currentTurnUserText.clear()
                                    _liveUserTranscript.value = ""
                                    _liveAssistantResponse.value = ""
                                    hasSpeechInCurrentUtterance = false
                                    hasSignalledUtteranceEnd = false
                                    consecutiveVoicedFrames = 0
                                    totalVoicedFramesInCurrentUtterance = 0
                                    synchronized(currentUtteranceAudioStream) { currentUtteranceAudioStream.reset() }
                                    _conversationState.value = ConversationState.IDLE
                                    processPendingToolCalls(verified = false)
                                } else {
                                    if (!hasSignalledUtteranceEnd) {
                                        hasSignalledUtteranceEnd = true
                                        // If screen capture is active, send one fresh snapshot right with the question before audioStreamEnd
                                        if (heading.ai.ztra.vision.ScreenCaptureManager.getInstance().isSharing.value) {
                                            val snapshot = heading.ai.ztra.vision.ScreenCaptureManager.getInstance().captureSnapshotJpeg(60)
                                            if (snapshot != null && snapshot.isNotEmpty()) {
                                                liveWebSocket?.sendMediaChunk(snapshot)
                                            }
                                        }
                                        liveWebSocket?.sendAudioStreamEnd()
                                    }
                                    _conversationState.value = ConversationState.THINKING
                                    thinkingTimeoutJob?.cancel()
                                    thinkingTimeoutJob = serviceScope.launch {
                                        delay(15000)
                                        if (_conversationState.value == ConversationState.THINKING && (audioPlayer == null || !audioPlayer!!.isPlaying())) {
                                            Log.i("HeadingService", "Thinking timeout safety; returning to IDLE")
                                            _conversationState.value = ConversationState.IDLE
                                        }
                                    }
                                }
                            } else {
                                // Short acoustic pop / ambient noise - return cleanly to IDLE
                                hasSpeechInCurrentUtterance = false
                                hasSignalledUtteranceEnd = false
                                _conversationState.value = ConversationState.IDLE
                            }
                        }
                    } else if (_conversationState.value == ConversationState.IDLE) {
                        _audioLevel.value = 0f
                    }
                }
            }
        }.apply {
            setMuted(preferences.isMicMuted)
            start(serviceScope)
        }
    }

    private var lastHandledCommandText = ""
    private var lastHandledAssistantCommand = ""
    @Volatile
    private var hasExecutedCommandInCurrentTurn = false
    @Volatile
    private var lastCommandExecutionTime = 0L

    // Holds a command that HEADING heard but isn't confident enough about to run blindly
    // (e.g. a YouTube title that sounded too short/garbled). Cleared once the user
    // confirms or cancels it in a follow-up turn.
    @Volatile
    private var pendingGenericCommand: heading.ai.ztra.automation.command.HeadingCommand? = null

    private suspend fun awaitTransitionAndInspectScreen(
        baselineEventMs: Long,
        minWaitMs: Long,
        maxWaitMs: Long,
        expectedPackageHint: String? = null
    ): String {
        val a11y = heading.ai.ztra.automation.accessibility.HeadingAccessibilityService.instance
        if (a11y != null) {
            a11y.awaitUiTransition(
                baselineEventMs = baselineEventMs,
                minDelayMs = minWaitMs,
                maxWaitMs = maxWaitMs,
                expectedPackageSubstring = expectedPackageHint
            )
        } else {
            delay(minWaitMs)
        }
        return heading.ai.ztra.vision.VisualTaskOrchestrator.getInstance().inspectScreen(waitForContent = true)
    }

    /**
     * Executes a tool call from Gemini. Called both from the direct onToolCall path
     * (when owner is already verified) and from processPendingToolCalls (after verification completes).
     */
    private fun handleToolCallExecution(callId: String, name: String, args: JSONObject) {
        serviceScope.launch(Dispatchers.IO) {
            toolExecutionMutex.withLock {
            isExecutingTool = true
            try {
                val app = application as? HeadingApp ?: return@launch

                hasExecutedCommandInCurrentTurn = true
                lastCommandExecutionTime = System.currentTimeMillis()
                suppressAudioUntilTurnComplete = false

                val isDeviceAutomationTool = name in setOf(
                    "open_app", "open_website", "search_in_chrome",
                    "click_ui_element", "type_text", "cursor_control", "move_cursor", "click_cursor",
                    "scroll_screen", "press_key"
                )
                val isTaskMemoryTool = name in setOf("save_task_plan", "complete_task_step")
                val isAutomationTool = isDeviceAutomationTool || isTaskMemoryTool
                var taskBudgetExceeded = false
                if (isAutomationTool) {
                    val userText = currentTurnUserText.toString().trim()
                    val existingTask = taskExecutionStore.snapshot()
                    val explicitResume = isExplicitTaskResume(
                        userText,
                        existingTask?.waitingForUserSince ?: 0L,
                        currentUserTurnStartedAt
                    )
                    val awaitingUser = existingTask?.status == TaskExecutionStore.STATUS_NEEDS_USER ||
                        existingTask?.status == TaskExecutionStore.STATUS_PAUSED
                    if (isDeviceAutomationTool && awaitingUser && !explicitResume) {
                        val result = JSONObject()
                            .put("success", false)
                            .put("requires_user", true)
                            .put("message", "This task is paused for your input/approval. No device action was run. Reply with the requested detail and explicitly say 'continue' or 'yes' when ready.")
                            .put("persistent_task_memory", taskExecutionStore.promptContext())
                        liveWebSocket?.sendToolResponse(callId, name, result)
                        return@launch
                    }
                    val saved = taskExecutionStore.startOrResume(
                        userText.ifBlank { "Complete $name automation task" },
                        allowNeedsUserResume = explicitResume
                    )
                    isAutonomousTaskRunning = saved.isActive
                    autonomousTaskGoal = saved.goal
                    autonomousStepCount = saved.actionsSinceResume
                    if (isDeviceAutomationTool && autonomousStepCount >= MAX_AUTONOMOUS_STEPS) {
                        taskExecutionStore.pause("Reached the $MAX_AUTONOMOUS_STEPS-action safety limit. Review the saved progress before continuing.")
                        taskBudgetExceeded = true
                    }
                }

                Log.i("HeadingService", "Handling native toolCall: $name with args: $args")
                val result = JSONObject()
                if (taskBudgetExceeded) {
                    result.put("success", false)
                    result.put("message", "Automation paused after $MAX_AUTONOMOUS_STEPS device actions to prevent an uncontrolled loop. The task plan and progress are saved.")
                    result.put("persistent_task_memory", taskExecutionStore.promptContext())
                    liveWebSocket?.sendToolResponse(callId, name, result)
                    return@launch
                }

                when (name) {
                    "open_app" -> {
                        val appName = args.optString("app_name", "")
                        val appNumber = if (args.has("app_number")) args.optInt("app_number", 1) else null
                        val baselineEvent = heading.ai.ztra.automation.accessibility.HeadingAccessibilityService.instance?.lastUiEventTimestampMs ?: 0L

                        // 1. ALWAYS try launching the installed native app FIRST using AppLauncher!
                        val launched = heading.ai.ztra.util.AppLauncher.launchApp(this@HeadingConversationService, appName, appNumber)
                        if (launched) {
                            Log.i("HeadingService", "open_app: launched native app '$appName'")
                            result.put("success", true)
                            result.put("message", "Opened $appName app.")
                            val summary = awaitTransitionAndInspectScreen(baselineEvent, minWaitMs = 140L, maxWaitMs = 520L)
                            if (summary.isNotBlank()) {
                                result.put("current_screen_elements", summary)
                            }
                        } else {
                            // 2. Fallback: Only if native app is NOT installed on phone, check if it's a web platform (e.g. Google Flow)
                            val directWebUrl = app.phoneControlManager.parseTargetUrl(appName)
                            if (directWebUrl != null) {
                                Log.i("HeadingService", "open_app: '$appName' not installed as native app, opening web platform: $directWebUrl")
                                val webLaunched = app.phoneControlManager.openUrlsInChromeTabs(listOf(directWebUrl))
                                result.put("success", webLaunched)
                                result.put("message", if (webLaunched) "App '$appName' is not installed. Opened $directWebUrl in Chrome." else "Failed to open $directWebUrl.")
                                if (webLaunched) {
                                    val summary = awaitTransitionAndInspectScreen(baselineEvent, minWaitMs = 240L, maxWaitMs = 780L, expectedPackageHint = "chrome")
                                    if (summary.isNotBlank()) {
                                        result.put("current_screen_elements", summary)
                                    }
                                }
                            } else {
                                result.put("success", false)
                                result.put("message", "Could not find or open $appName.")
                            }
                        }
                    }

                    "open_website" -> {
                        val targetUrls = mutableListOf<String>()
                        val jsonUrls = args.optJSONArray("urls")
                        if (jsonUrls != null) {
                            for (i in 0 until jsonUrls.length()) {
                                val u = jsonUrls.getString(i).trim()
                                if (u.isNotEmpty()) targetUrls.add(u)
                            }
                        }
                        val query = args.optString("query", "").trim()
                        if (query.isNotEmpty()) {
                            val extracted = app.phoneControlManager.extractUrlsFromText(query)
                            for (u in extracted) {
                                if (!targetUrls.contains(u)) targetUrls.add(u)
                            }
                            if (targetUrls.isEmpty()) {
                                val single = app.phoneControlManager.parseTargetUrl(query)
                                if (single != null) targetUrls.add(single)
                            }
                        }
                        if (targetUrls.isEmpty() && query.isNotBlank()) {
                            targetUrls.add("https://www.google.com/search?q=${Uri.encode(query)}")
                        }
                        val baselineEvent = heading.ai.ztra.automation.accessibility.HeadingAccessibilityService.instance?.lastUiEventTimestampMs ?: 0L
                        val ok = app.phoneControlManager.openUrlsInChromeTabs(targetUrls)
                        result.put("success", ok)
                        if (ok) {
                            result.put("message", if (targetUrls.size > 1) "Opened ${targetUrls.size} websites in separate Chrome tabs: ${targetUrls.joinToString(", ")}." else "Opened ${targetUrls.firstOrNull() ?: "website"} in Chrome.")
                            val summary = awaitTransitionAndInspectScreen(baselineEvent, minWaitMs = 220L, maxWaitMs = 720L, expectedPackageHint = "chrome")
                            if (summary.isNotBlank()) {
                                result.put("current_screen_elements", summary)
                            }
                        } else {
                            result.put("message", "Could not open the requested websites.")
                        }
                    }

                    "search_in_chrome" -> {
                        val query = args.optString("query", "").trim()
                        val extracted = app.phoneControlManager.extractUrlsFromText(query)
                        val baselineEvent = heading.ai.ztra.automation.accessibility.HeadingAccessibilityService.instance?.lastUiEventTimestampMs ?: 0L
                        if (extracted.isNotEmpty()) {
                            val ok = app.phoneControlManager.openUrlsInChromeTabs(extracted)
                            result.put("success", ok)
                            result.put("message", if (extracted.size > 1) "Opened ${extracted.size} websites in separate Chrome tabs: ${extracted.joinToString(", ")}." else "Opened ${extracted.first()} in Chrome.")
                            val summary = awaitTransitionAndInspectScreen(baselineEvent, minWaitMs = 220L, maxWaitMs = 720L, expectedPackageHint = "chrome")
                            if (summary.isNotBlank()) {
                                result.put("current_screen_elements", summary)
                            }
                        } else {
                            val targetUrl = app.phoneControlManager.parseTargetUrl(query)
                            val searchUrl = targetUrl ?: "https://www.google.com/search?q=${Uri.encode(query)}"
                            val ok = app.phoneControlManager.openUrlsInChromeTabs(listOf(searchUrl))
                            result.put("success", ok)
                            result.put("message", if (targetUrl != null) "Opened $targetUrl in Chrome." else "Searched \"$query\" in Chrome.")
                            val summary = awaitTransitionAndInspectScreen(baselineEvent, minWaitMs = 240L, maxWaitMs = 780L, expectedPackageHint = "chrome")
                            if (summary.isNotBlank()) {
                                result.put("current_screen_elements", summary)
                            }
                            if (targetUrl == null) {
                                result.put("action_required", "CRITICAL NEXT STEP: You are on the Google Search results page for \"$query\". Look at the search result links in current_screen_elements and IMMEDIATELY call click_ui_element with the link name or element_id to open the website! Do NOT claim you refined or created the video until you enter the website and submit the generation!")
                            }
                        }
                    }

                    "search_and_play_youtube" -> {
                        val query = args.optString("query", "").trim()
                        audioPlayer?.flush()
                        val apiKey = app.youTubePreferences.youtubeApiKey
                        val effectiveQuery = if (query.isBlank() || query.equals("video", ignoreCase = true) || query.equals("song", ignoreCase = true) || query.equals("a song", ignoreCase = true) || query.equals("songs", ignoreCase = true)) {
                            "my favorite song"
                        } else {
                            query
                        }
                        val resolvedSong = app.memoryManager.resolveSongQuery(effectiveQuery)
                        app.memoryManager.trackSongPlay(resolvedSong)
                        val playResult = heading.ai.ztra.automation.youtube.YouTubeController.searchAndPlay(this@HeadingConversationService, resolvedSong, apiKey)
                        result.put("success", playResult.success)
                        result.put("message", playResult.message ?: if (playResult.success) "Playing $resolvedSong on YouTube." else "Could not play on YouTube.")
                    }

                    "search_youtube" -> {
                        val query = args.optString("query", "").trim()
                        val lower = query.lowercase()
                        val isPlayIntent = lower.startsWith("play ") ||
                                lower == "play" || lower == "video" || lower == "play video" ||
                                lower == "a video" || lower == "song" || lower == "play song" ||
                                lower == "a song" || lower == "music" ||
                                lower.contains(" chalao") || lower.contains(" bajao")
                        if (isPlayIntent) {
                            Log.i("HeadingService", "STRICT RULE INTERCEPTION: search_youtube called with play intent ('$query') -> rerouting to search_and_play_youtube!")
                            audioPlayer?.flush()
                            val apiKey = app.youTubePreferences.youtubeApiKey
                            val effectiveQuery = if (query.isBlank() || query.equals("video", ignoreCase = true) || query.equals("play video", ignoreCase = true) || query.equals("song", ignoreCase = true) || query.equals("play song", ignoreCase = true) || query.equals("a song", ignoreCase = true) || query.equals("songs", ignoreCase = true)) {
                                "my favorite song"
                            } else {
                                query.replace(Regex("(?i)^play\\s+"), "")
                            }
                            val resolvedSong = app.memoryManager.resolveSongQuery(effectiveQuery)
                            app.memoryManager.trackSongPlay(resolvedSong)
                            val playResult = heading.ai.ztra.automation.youtube.YouTubeController.searchAndPlay(this@HeadingConversationService, resolvedSong, apiKey)
                            result.put("success", playResult.success)
                            result.put("message", playResult.message ?: if (playResult.success) "Playing $resolvedSong on YouTube." else "Could not play on YouTube.")
                        } else {
                            val searchResult = heading.ai.ztra.automation.youtube.YouTubeController.searchYouTube(this@HeadingConversationService, query)
                            result.put("success", searchResult.success)
                            result.put("message", searchResult.message ?: "Opened YouTube search results.")
                        }
                    }

                    "youtube_accessibility_action" -> {
                        val action = args.optString("action", "").trim()
                        val a11y = heading.ai.ztra.automation.accessibility.HeadingAccessibilityService.instance
                        if (a11y != null) {
                            val actionOk = when (action) {
                                "skip_ad" -> a11y.skipAd()
                                "like" -> a11y.likeVideo()
                                "subscribe" -> a11y.subscribeChannel()
                                "open_channel" -> a11y.openChannel()
                                "fullscreen" -> a11y.toggleFullscreen()
                                "click_first" -> a11y.clickFirstVideoResult()
                                else -> false
                            }
                            result.put("success", actionOk)
                            result.put("message", if (actionOk) "Action '$action' executed." else "Could not perform action '$action'.")
                        } else {
                            result.put("success", false)
                            result.put("message", "Accessibility service is not enabled. Please enable it in Settings.")
                        }
                    }

                    "media_playback_control" -> {
                        val action = args.optString("action", "").trim()
                        val ok = heading.ai.ztra.automation.youtube.YouTubeController.sendMediaKey(this@HeadingConversationService, action)
                        result.put("success", ok)
                        result.put("message", "Media action '$action' performed.")
                    }

                    "send_whatsapp_message" -> {
                        val recipient = args.optString("recipient_name", "").trim()
                        val message = args.optString("message", "").trim()
                        val appNumber = if (args.has("app_number")) args.optInt("app_number", 1) else null
                        val confirmed = args.optBoolean("confirmed", false)
                        audioPlayer?.flush()
                        val waResult = heading.ai.ztra.util.WhatsAppMessenger.sendMessage(this@HeadingConversationService, recipient, message, appNumber, confirmed)
                        val (ok, msg) = when (waResult) {
                            is heading.ai.ztra.util.WhatsAppMessenger.SendResult.Success -> Pair(true, "Sent WhatsApp message to ${waResult.contactName}.")
                            is heading.ai.ztra.util.WhatsAppMessenger.SendResult.RequiresConfirmation -> {
                                result.put("requires_confirmation", true)
                                Pair(false, "Ready to send the WhatsApp message to ${waResult.contactName}, but user confirmation is required. Nothing was sent.")
                            }
                            is heading.ai.ztra.util.WhatsAppMessenger.SendResult.MultipleAppsFound -> Pair(false, "Multiple WhatsApp apps found. Please specify WhatsApp 1 or 2.")
                            is heading.ai.ztra.util.WhatsAppMessenger.SendResult.ContactNotFound -> Pair(false, "Could not find contact ${waResult.name}.")
                            is heading.ai.ztra.util.WhatsAppMessenger.SendResult.MultipleContactsFound -> Pair(false, "Multiple contacts found for ${waResult.name}.")
                            is heading.ai.ztra.util.WhatsAppMessenger.SendResult.MissingPermission -> Pair(false, "Contacts permission not granted.")
                            is heading.ai.ztra.util.WhatsAppMessenger.SendResult.Error -> Pair(false, waResult.reason)
                        }
                        result.put("success", ok)
                        result.put("message", msg)
                    }

                    "whatsapp_call" -> {
                        val recipient = args.optString("recipient_name", "").trim()
                        val callType = args.optString("call_type", "voice").trim()
                        val appNumber = if (args.has("app_number")) args.optInt("app_number", 1) else null
                        val confirmed = args.optBoolean("confirmed", false)
                        audioPlayer?.flush()
                        val callResult = heading.ai.ztra.util.WhatsAppMessenger.placeCall(this@HeadingConversationService, recipient, callType, appNumber, confirmed)
                        val (ok, msg) = when (callResult) {
                            is heading.ai.ztra.util.WhatsAppMessenger.CallResult.Success -> Pair(true, "Calling ${callResult.contactName} on WhatsApp.")
                            is heading.ai.ztra.util.WhatsAppMessenger.CallResult.RequiresConfirmation -> {
                                result.put("requires_confirmation", true)
                                Pair(false, "Ready to place the WhatsApp call to ${callResult.contactName}, but user confirmation is required. No call was placed.")
                            }
                            is heading.ai.ztra.util.WhatsAppMessenger.CallResult.MultipleAppsFound -> Pair(false, "Multiple WhatsApp apps found. Please specify WhatsApp 1 or 2.")
                            is heading.ai.ztra.util.WhatsAppMessenger.CallResult.ContactNotFound -> Pair(false, "Could not find contact ${callResult.name}.")
                            is heading.ai.ztra.util.WhatsAppMessenger.CallResult.MultipleContactsFound -> Pair(false, "Multiple contacts found for ${callResult.name}.")
                            is heading.ai.ztra.util.WhatsAppMessenger.CallResult.MissingPermission -> Pair(false, "Contacts permission not granted.")
                            is heading.ai.ztra.util.WhatsAppMessenger.CallResult.Error -> Pair(false, callResult.reason)
                        }
                        result.put("success", ok)
                        result.put("message", msg)
                    }

                    "call_contact" -> {
                        val contact = args.optString("contact_name", "").trim()
                        audioPlayer?.flush()
                        val callResult = heading.ai.ztra.util.ContactCaller.callContact(this@HeadingConversationService, contact)
                        val (ok, msg) = when (callResult) {
                            is heading.ai.ztra.util.ContactCaller.CallResult.Success -> Pair(true, "Calling ${callResult.contact.name}.")
                            is heading.ai.ztra.util.ContactCaller.CallResult.NoMatch -> Pair(false, "Could not find contact $contact.")
                            is heading.ai.ztra.util.ContactCaller.CallResult.MultipleMatches -> Pair(false, "Multiple contacts found for $contact.")
                            is heading.ai.ztra.util.ContactCaller.CallResult.MissingPermission -> Pair(false, "Call phone permission not granted.")
                            is heading.ai.ztra.util.ContactCaller.CallResult.CallFailed -> Pair(false, "Could not place phone call.")
                        }
                        result.put("success", ok)
                        result.put("message", msg)
                    }

                    "set_volume" -> {
                        val action = args.optString("action", "").trim()
                        val pct = if (args.has("percentage")) args.optInt("percentage", 50) else null
                        val msg = when {
                            action == "set" && pct != null -> app.phoneControlManager.setVolumePercent(pct)
                            action == "increase" -> app.phoneControlManager.adjustVolume(true)
                            action == "decrease" -> app.phoneControlManager.adjustVolume(false)
                            else -> "Volume unchanged."
                        }
                        result.put("success", true)
                        result.put("message", msg)
                    }

                    "set_brightness" -> {
                        val action = args.optString("action", "").trim()
                        val pct = if (args.has("percentage")) args.optInt("percentage", 50) else null
                        val msg = when {
                            action == "set" && pct != null -> app.phoneControlManager.setBrightnessPercent(pct)
                            action == "increase" -> app.phoneControlManager.adjustBrightness(true)
                            action == "decrease" -> app.phoneControlManager.adjustBrightness(false)
                            else -> "Brightness unchanged."
                        }
                        result.put("success", true)
                        result.put("message", msg)
                    }

                    "builtin_chrome_search" -> {
                        val query = args.optString("query", "").trim()
                        val searchExtracted = heading.ai.ztra.util.BuiltInChromeEngine.searchAndExtract(query)
                        result.put("success", searchExtracted.isNotBlank())
                        result.put("result", searchExtracted)
                    }

                    "go_to_background" -> {
                        minimizeToHomeScreen()
                        enterStandby(announce = false)
                        result.put("success", true)
                        result.put("message", "Sent HEADING to background standby mode.")
                    }

                    "set_flashlight" -> {
                        val enabled = args.optBoolean("enabled", true)
                        val msg = app.phoneControlManager.setFlashlight(enabled)
                        result.put("success", true)
                        result.put("message", msg)
                    }

                    "click_ui_element" -> {
                        val targetName = args.optString("target_name", "")
                        val elementId = if (args.has("element_id")) args.optInt("element_id") else null
                        val isToggle = args.optBoolean("is_toggle", false)
                        val desc = args.optString("description", "")
                        val x = if (args.has("x")) args.optDouble("x").toFloat() else null
                        val y = if (args.has("y")) args.optDouble("y").toFloat() else null
                        val xPercent = if (args.has("x_percent")) args.optDouble("x_percent").toFloat() else null
                        val yPercent = if (args.has("y_percent")) args.optDouble("y_percent").toFloat() else null
                        val orchestrator = heading.ai.ztra.vision.VisualTaskOrchestrator.getInstance()
                        val actionRes = orchestrator.handleClick(
                            targetName = targetName,
                            elementId = elementId,
                            description = desc,
                            isToggle = isToggle,
                            x = x,
                            y = y,
                            xPercent = xPercent,
                            yPercent = yPercent
                        )
                        result.put("success", actionRes.success)
                        result.put("message", actionRes.message)
                        if (actionRes.currentStateSummary.isNotBlank()) {
                            result.put("current_screen_elements", actionRes.currentStateSummary)
                        }
                        if (actionRes.requiresUserConfirmation) {
                            result.put("requires_confirmation", true)
                        }
                    }

                    "type_text" -> {
                        val text = args.optString("text", "")
                        val targetInput = args.optString("target_input_name", "")
                        val submit = args.optBoolean("submit", false)
                        val elementId = if (args.has("element_id")) args.optInt("element_id") else null
                        val x = if (args.has("x")) args.optDouble("x").toFloat() else null
                        val y = if (args.has("y")) args.optDouble("y").toFloat() else null
                        val xPercent = if (args.has("x_percent")) args.optDouble("x_percent").toFloat() else null
                        val yPercent = if (args.has("y_percent")) args.optDouble("y_percent").toFloat() else null
                        val clearFirst = args.optBoolean("clear_first", false)
                        val orchestrator = heading.ai.ztra.vision.VisualTaskOrchestrator.getInstance()
                        val actionRes = orchestrator.handleType(
                            text = text,
                            targetInputName = targetInput.takeIf { it.isNotBlank() },
                            submit = submit,
                            elementId = elementId,
                            x = x,
                            y = y,
                            xPercent = xPercent,
                            yPercent = yPercent,
                            clearFirst = clearFirst
                        )
                        result.put("success", actionRes.success)
                        result.put("message", actionRes.message)
                        if (actionRes.currentStateSummary.isNotBlank()) {
                            result.put("current_screen_elements", actionRes.currentStateSummary)
                        }
                    }

                    "cursor_control" -> {
                        val action = args.optString("action", "status")
                        val x = if (args.has("x")) args.optDouble("x").toFloat() else null
                        val y = if (args.has("y")) args.optDouble("y").toFloat() else null
                        val xPercent = if (args.has("x_percent")) args.optDouble("x_percent").toFloat() else null
                        val yPercent = if (args.has("y_percent")) args.optDouble("y_percent").toFloat() else null
                        val endX = if (args.has("end_x")) args.optDouble("end_x").toFloat() else null
                        val endY = if (args.has("end_y")) args.optDouble("end_y").toFloat() else null
                        val endXPercent = if (args.has("end_x_percent")) args.optDouble("end_x_percent").toFloat() else null
                        val endYPercent = if (args.has("end_y_percent")) args.optDouble("end_y_percent").toFloat() else null
                        val targetName = args.optString("target_name", "").takeIf { it.isNotBlank() }
                        val elementId = if (args.has("element_id")) args.optInt("element_id") else null
                        val text = args.optString("text", "").takeIf { it.isNotBlank() }
                        val submit = args.optBoolean("submit", false)
                        val orchestrator = heading.ai.ztra.vision.VisualTaskOrchestrator.getInstance()
                        val actionRes = orchestrator.handleCursorControl(
                            action = action,
                            x = x,
                            y = y,
                            xPercent = xPercent,
                            yPercent = yPercent,
                            endX = endX,
                            endY = endY,
                            endXPercent = endXPercent,
                            endYPercent = endYPercent,
                            targetName = targetName,
                            elementId = elementId,
                            text = text,
                            submit = submit
                        )
                        result.put("success", actionRes.success)
                        result.put("message", actionRes.message)
                        if (actionRes.currentStateSummary.isNotBlank()) {
                            result.put("current_screen_elements", actionRes.currentStateSummary)
                        }
                    }

                    "scroll_screen" -> {
                        val dir = args.optString("direction", "down")
                        val dist = args.optString("distance", "small")
                        val orchestrator = heading.ai.ztra.vision.VisualTaskOrchestrator.getInstance()
                        val actionRes = orchestrator.handleScroll(dir, dist)
                        result.put("success", actionRes.success)
                        result.put("message", actionRes.message)
                        if (actionRes.currentStateSummary.isNotBlank()) {
                            result.put("current_screen_elements", actionRes.currentStateSummary)
                        }
                    }

                    "press_key" -> {
                        val key = args.optString("key", "back")
                        val orchestrator = heading.ai.ztra.vision.VisualTaskOrchestrator.getInstance()
                        val actionRes = orchestrator.handleKey(key)
                        result.put("success", actionRes.success)
                        result.put("message", actionRes.message)
                    }

                    "save_task_plan" -> {
                        val goal = args.optString("goal", currentTurnUserText.toString()).trim()
                        val rawSteps = args.optJSONArray("steps")
                        val steps = buildList {
                            if (rawSteps != null) {
                                for (i in 0 until rawSteps.length()) add(rawSteps.optString(i))
                            }
                        }
                        val saved = taskExecutionStore.savePlan(goal, steps)
                        isAutonomousTaskRunning = true
                        autonomousTaskGoal = saved.goal
                        result.put("success", saved.plan.isNotEmpty())
                        result.put("message", if (saved.plan.isNotEmpty()) "Saved ${saved.plan.size} ordered task steps." else "No valid task steps were supplied; no plan was saved.")
                    }

                    "complete_task_step" -> {
                        val stepNumber = args.optInt("step_number", -1)
                        val note = args.optString("verification_note", "")
                        val (ok, message) = taskExecutionStore.completeStep(stepNumber, note)
                        result.put("success", ok)
                        result.put("message", message)
                        if (!ok) result.put("task_memory", taskExecutionStore.promptContext())
                    }

                    "task_completed" -> {
                        val summary = args.optString("summary", "Task completed.")
                        val (verified, message) = taskExecutionStore.completeTask(summary)
                        result.put("success", verified)
                        result.put("message", if (verified) "Task completed: $summary" else message)
                        isAutonomousTaskRunning = !verified
                        if (verified) {
                            autonomousStepCount = 0
                            autonomousTaskGoal = ""
                            autonomousLoopJob?.cancel()
                            autonomousLoopJob = null
                        }
                    }

                    "inspect_screen" -> {
                        val orchestrator = heading.ai.ztra.vision.VisualTaskOrchestrator.getInstance()
                        val summary = orchestrator.inspectScreen(waitForContent = true)
                        result.put("success", summary.isNotBlank() && !summary.startsWith("Screen context unavailable"))
                        result.put("screen_summary", summary)
                        result.put("message", if (summary.isNotBlank()) "Screen inspected." else "Screen inspection returned no usable content.")
                        taskExecutionStore.recordScreen(summary)
                    }

                    "move_cursor", "click_cursor", "share_file", "start_background_task", "hardware_capabilities", "capture_camera_photo" -> {
                        val dispatchRes = app.toolExecutor.execute(
                            toolId = name,
                            args = args,
                            taskId = taskExecutionStore.snapshot()?.taskId ?: "live-session",
                            allowInteractiveConfirmation = true
                        )
                        result.put("success", dispatchRes.success)
                        result.put("message", dispatchRes.outputSummary)
                        if (dispatchRes.evidence.isNotBlank()) {
                            result.put("verification_evidence", dispatchRes.evidence)
                        }
                        if (dispatchRes.requiresConfirmation) {
                            result.put("requires_confirmation", true)
                        }
                        if (!dispatchRes.success && dispatchRes.error.isNotBlank()) {
                            result.put("error", dispatchRes.error)
                        }
                    }

                    else -> {
                        Log.w("HeadingService", "Unknown toolCall name: $name")
                        result.put("success", false)
                        result.put("message", "Unknown tool: $name")
                    }
                }

                if (isDeviceAutomationTool) {
                    val actionSuccess = result.optBoolean("success", false)
                    val actionMessage = result.optString("message", "No result message was returned.")
                    val screenSummary = result.optString("current_screen_elements", result.optString("screen_summary", ""))
                    val requiresUser = result.optBoolean("requires_confirmation", false) || result.optBoolean("requires_setup", false) || result.optBoolean("requires_user", false)
                    val verificationEvidence = result.optString("verification_evidence", "")
                    taskExecutionStore.recordAction(name, actionSuccess, actionMessage, screenSummary, requiresUser, verificationEvidence)
                    autonomousStepCount = taskExecutionStore.snapshot()?.actionsSinceResume ?: autonomousStepCount
                }

                if (isAutomationTool && name != "task_completed") {
                    val taskContext = taskExecutionStore.promptContext()
                    val waitingForUser = result.optBoolean("requires_confirmation", false) || result.optBoolean("requires_setup", false) || result.optBoolean("requires_user", false)
                    result.put("autonomous_status", when {
                        waitingForUser -> "WAITING_FOR_USER"
                        result.optBoolean("success", false) -> "ACTION_ACCEPTED"
                        else -> "ACTION_FAILED"
                    })
                    result.put("step_number", autonomousStepCount)
                    result.put("persistent_task_memory", taskContext)
                    result.put("system_directive", when {
                        waitingForUser -> "STOP device actions now. Ask the user to review the requested permission/confirmation or complete setup. Keep the original goal and progress. Resume only after a clear user response."
                        result.optBoolean("success", false) -> "Continue the SAME saved user task. Inspect the latest current_screen_elements after this action. If the next planned logical step is visibly verified, call complete_task_step with the exact next step number. Then perform only the next single concrete action. Do not call task_completed while any saved step remains."
                        else -> "The last action failed. Do not mark the step complete and do not claim success. Inspect the current screen, try at most one different safe recovery if appropriate, otherwise pause and state the exact blocker. Preserve the original task goal and progress."
                    })
                }

                liveWebSocket?.sendToolResponse(callId, name, result)
            } finally {
                isExecutingTool = false
            }
            }
        }
    }



    private fun isExplicitTaskResume(text: String, waitingSince: Long, turnStartedAt: Long): Boolean {
        val clean = text.lowercase(Locale.ROOT).trim()
        if (clean.isBlank() || turnStartedAt <= waitingSince) return false
        val refusalOrStop = listOf("don't", "dont", "do not", "won't", "wont", "no ", "not ", "nahi", "nahin", "cancel", "stop", "ruk ja", "mat karo")
        if (refusalOrStop.any { clean.contains(it) }) return false
        return Regex("^(yes|yeah|yep|haan|han|ha|okay|ok|approved|approve|confirm|confirmed|continue|proceed|go ahead|do it|kar do|granted|enabled|done|i have granted it|permission granted)(\\b|[,!. ])")
            .containsMatchIn(clean)
    }

    private fun isStopCommand(text: String): Boolean {
        val clean = text.lowercase(Locale.ROOT).trim()
        val patterns = listOf(
            "stop", "ruk jao", "ruko", "cancel", "abort", "pause",
            "bas karo", "thahar", "hold on", "ruk ja", "band karo"
        )
        return patterns.any { clean.contains(it) }
    }

    /**
     * Processes all queued tool calls after speaker verification completes.
     * If [verified] is true, each queued tool call is executed via handleToolCallExecution.
     * If [verified] is false, each queued tool call gets an "access denied" error response.
     */
    private fun processPendingToolCalls(verified: Boolean) {
        var pending = pendingToolCalls.poll()
        while (pending != null) {
            val tc = pending
            if (verified) {
                Log.i("HeadingService", "EXECUTING queued tool call '${tc.name}' (callId=${tc.callId}): Owner verified.")
                handleToolCallExecution(tc.callId, tc.name, tc.args)
            } else {
                Log.w("HeadingService", "REJECTED queued tool call '${tc.name}' (callId=${tc.callId}): Speaker is NOT verified owner.")
                liveWebSocket?.sendToolResponse(tc.callId, tc.name, JSONObject().put("error", "Access denied: Voice does not match owner."))
            }
            pending = pendingToolCalls.poll()
        }
    }

    private fun checkAndExecuteCommand(userSpeech: String) {
        if (hasExecutedCommandInCurrentTurn) return
        val cleanSpeech = userSpeech.trim()
        if (cleanSpeech.isBlank() || cleanSpeech == lastHandledCommandText) return

        if (preferences.isOwnerVoiceEnabled && preferences.hasOwnerVoiceProfile() && !isCurrentTurnOwnerVoiceVerified) {
            Log.w("HeadingService", "BLOCKED local command execution: Speaker is not verified owner! ('$cleanSpeech')")
            return
        }

        Log.d("HeadingService", "checkAndExecuteCommand: '$cleanSpeech'")

        val app = application as? HeadingApp ?: return
        val isAwaitingConfirm = app.whatsAppAssistant.hasPendingDraft() || pendingGenericCommand != null
        val isAwaitingDisambig = app.whatsAppAssistant.isAwaitingDisambiguation()

        val parsed = heading.ai.ztra.automation.command.CommandParser.parse(
            input = cleanSpeech,
            isAwaitingConfirmation = isAwaitingConfirm,
            isAwaitingDisambiguation = isAwaitingDisambig
        )

        val cmd = parsed.command

        // A generic pending confirmation (e.g. an unclear "play X" request) takes
        // priority over a WhatsApp draft confirmation if somehow both are pending.
        if (cmd is heading.ai.ztra.automation.command.HeadingCommand.ConfirmAction && pendingGenericCommand != null) {
            lastHandledCommandText = cleanSpeech
            val genericCmd = pendingGenericCommand
            pendingGenericCommand = null
            if (cmd.confirmed && genericCmd != null) {
                Log.i("HeadingService", "User confirmed pending command: $genericCmd")
                executeDetectedCommand(genericCmd, cleanSpeech)
            } else {
                Log.i("HeadingService", "User cancelled pending command: $genericCmd")
                announce("Okay, I won't do that.")
            }
            return
        }

        if (cmd != null && parsed.confidence >= 0.90f) {
            // If the requested video/song is too vague or could easily be a mis-hearing
            // (e.g. HEADING only caught one short/filler word), confirm with the user
            // instead of guessing and playing the wrong thing.
            if (cmd is heading.ai.ztra.automation.command.HeadingCommand.PlayYouTube &&
                heading.ai.ztra.automation.command.CommandParser.isAmbiguousPlayQuery(cmd.query)
            ) {
                lastHandledCommandText = cleanSpeech
                pendingGenericCommand = cmd
                Log.i("HeadingService", "Ambiguous YouTube query '${cmd.query}', asking for confirmation before playing")
                announce("Did you want me to play \"${cmd.query}\" on YouTube? Say yes to confirm, or tell me the name again.")
                return
            }

            lastHandledCommandText = cleanSpeech
            Log.i("HeadingService", "USER TEXT → Detected command [${parsed.matchedPattern}] confidence=${parsed.confidence}: $cmd")
            executeDetectedCommand(cmd, cleanSpeech)
        } else {
            Log.d("HeadingService", "No command match from user text (confidence=${parsed.confidence})")
        }
    }

    /**
     * Speaks a short message locally via TTS and also surfaces it in the chat/event UI,
     * used for quick confirmations/cancellations that don't need a full Gemini round-trip.
     */
    private fun announce(message: String) {
        serviceScope.launch { _events.emit(message) }
    }

    /**
     * Dual-Path Execution Engine:
     * When user speech parsing doesn't trigger a command due to background noise or slight transcription variances,
     * Gemini Live's natural language comprehension reliably recognizes the user's intent and speaks the standardized
     * action phrase (e.g., "Opening vercel.com in browser", "Searching for techno gamers on google", "Playing Tadipaar on YouTube",
     * "Sending WhatsApp message to Rahul: hello", "Calling Mom").
     *
     * This handler parses those standardized phrases and executes them immediately.
     * Guarded by [hasExecutedCommandInCurrentTurn] to prevent duplicate execution in the same turn.
     */
    private fun checkAssistantTextForCommands(assistantText: String) {
        if (hasExecutedCommandInCurrentTurn || (System.currentTimeMillis() - lastCommandExecutionTime < 3500L)) return
        val rawClean = assistantText.trim()
        val clean = rawClean.lowercase(java.util.Locale.ROOT).trimEnd('.', '!', '?', ',', ' ')
        if (clean.isBlank() || clean == lastHandledAssistantCommand) return

        var command: heading.ai.ztra.automation.command.HeadingCommand? = null
        var matchSource = ""

        // --- 1. Flashlight ---
        val app = application as? HeadingApp
        val isHardwareTorchOn = app?.phoneControlManager?.isTorchOn ?: false
        if ((clean.contains("turning on") || clean.contains("turned on") || clean.contains("torch on") || clean.contains("flash on") || ((clean.contains("already on") || clean.contains("already turned on")) && !isHardwareTorchOn)) && (clean.contains("flash") || clean.contains("torch") || clean.contains("it"))) {
            command = heading.ai.ztra.automation.command.HeadingCommand.Flash(true)
            matchSource = "ASSISTANT_FLASH_ON"
        } else if ((clean.contains("turning off") || clean.contains("turned off") || clean.contains("torch off") || clean.contains("flash off") || ((clean.contains("already off") || clean.contains("already turned off")) && isHardwareTorchOn)) && (clean.contains("flash") || clean.contains("torch") || clean.contains("it"))) {
            command = heading.ai.ztra.automation.command.HeadingCommand.Flash(false)
            matchSource = "ASSISTANT_FLASH_OFF"
        }

        // --- 2. Brightness ---
        else if (clean.startsWith("setting brightness") || clean.startsWith("adjusting brightness") || clean.startsWith("increasing brightness") || clean.startsWith("decreasing brightness")) {
            val numMatch = Regex("(\\d{1,3})\\s*(?:%|percent)?\\b").find(clean)
            if (numMatch != null) {
                val level = numMatch.groupValues[1].toIntOrNull() ?: 50
                command = heading.ai.ztra.automation.command.HeadingCommand.Brightness(level)
                matchSource = "ASSISTANT_BRIGHTNESS_SET"
            } else if (clean.contains("increas")) {
                command = heading.ai.ztra.automation.command.HeadingCommand.Brightness(0, isRelative = true, delta = 20)
                matchSource = "ASSISTANT_BRIGHTNESS_UP"
            } else if (clean.contains("decreas")) {
                command = heading.ai.ztra.automation.command.HeadingCommand.Brightness(0, isRelative = true, delta = -20)
                matchSource = "ASSISTANT_BRIGHTNESS_DOWN"
            }
        }

        // --- 3. Volume ---
        else if (clean.startsWith("setting volume") || clean.startsWith("adjusting volume") || clean.startsWith("increasing volume") || clean.startsWith("decreasing volume") || clean.startsWith("muting")) {
            val numMatch = Regex("(\\d{1,3})\\s*(?:%|percent)?\\b").find(clean)
            if (numMatch != null) {
                val level = numMatch.groupValues[1].toIntOrNull() ?: 50
                command = heading.ai.ztra.automation.command.HeadingCommand.Volume(level)
                matchSource = "ASSISTANT_VOLUME_SET"
            } else if (clean.contains("increas")) {
                command = heading.ai.ztra.automation.command.HeadingCommand.Volume(0, isRelative = true, delta = 1)
                matchSource = "ASSISTANT_VOLUME_UP"
            } else if (clean.contains("decreas")) {
                command = heading.ai.ztra.automation.command.HeadingCommand.Volume(0, isRelative = true, delta = -1)
                matchSource = "ASSISTANT_VOLUME_DOWN"
            } else if (clean.contains("mut")) {
                command = heading.ai.ztra.automation.command.HeadingCommand.Volume(0)
                matchSource = "ASSISTANT_VOLUME_MUTE"
            }
        }

        // --- 4. Web Search: "Searching for [topic] on Google", "Searching google for [topic]" ---
        else if (clean.startsWith("searching for ") || clean.startsWith("searching google for ")) {
            val searchMatch = Regex("^(?:searching\\s+for\\s+|searching\\s+google\\s+for\\s+)(.+?)(?:\\s+(?:on\\s+google|in\\s+browser))?$").find(clean)
            if (searchMatch != null) {
                val query = searchMatch.groupValues[1].trim()
                if (query.isNotBlank() && query.length > 1) {
                    command = heading.ai.ztra.automation.command.HeadingCommand.SearchWeb(query)
                    matchSource = "ASSISTANT_WEB_SEARCH"
                }
            }
        }

        // --- 5. YouTube Play: "Playing [song] on YouTube", "Playing your favorite song, [song], on YouTube" ---
        else if (clean.startsWith("playing ")) {
            val ytMatch = Regex("^(?:playing\\s+(?:your\\s+favou?rite\\s+song,\\s+)?)(.+?)(?:\\s*,?\\s*on\\s+youtube)?$").find(clean)
            if (ytMatch != null) {
                val song = ytMatch.groupValues[1].trim().trimEnd(',', '!')
                if (song.isNotBlank()) {
                    val finalSong = if (song.equals("music", ignoreCase = true) || song.equals("video", ignoreCase = true) ||
                        song.equals("a video", ignoreCase = true) || song.equals("a song", ignoreCase = true)) {
                        (application as? HeadingApp)?.memoryManager?.resolveSongQuery("my favorite song") ?: "my favorite song"
                    } else {
                        song
                    }
                    command = heading.ai.ztra.automation.command.HeadingCommand.PlayYouTube(finalSong)
                    matchSource = "ASSISTANT_YOUTUBE_PLAY"
                }
            }
        }

        // --- 5b. YouTube Subscribe: "Subscribing to this channel!" ---
        else if (clean.startsWith("subscribing")) {
            command = heading.ai.ztra.automation.command.HeadingCommand.SubscribeChannel
            matchSource = "ASSISTANT_YOUTUBE_SUBSCRIBE"
        }

        // --- 5c. YouTube Fullscreen: "Switching to full screen!" ---
        else if (clean.contains("full screen") || clean.contains("fullscreen")) {
            command = heading.ai.ztra.automation.command.HeadingCommand.ToggleFullscreen
            matchSource = "ASSISTANT_YOUTUBE_FULLSCREEN"
        }

        // --- 5d. WhatsApp Delete: "Deleting the last message for everyone!" / "Deleting the last message!" ---
        else if (clean.startsWith("deleting")) {
            val forEveryone = clean.contains("everyone")
            val contactMatch = Regex("(?:to|for|from)\\s+([a-zA-Z0-9\\s]+?)(?:\\s+(?:for|from)\\s+everyone)?$").find(clean)
            val contact = contactMatch?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.isNotBlank() && it != "everyone" && it != "me" }
            command = heading.ai.ztra.automation.command.HeadingCommand.WhatsAppDeleteMessage(contact, forEveryone)
            matchSource = "ASSISTANT_WHATSAPP_DELETE"
        }

        // --- 6. WhatsApp Message: "Sending WhatsApp message to [Contact]: [Message]" ---
        else if (clean.startsWith("sending whatsapp message to ") || clean.startsWith("sending message to ")) {
            val waMatch = Regex("^(?:sending\\s+whatsapp\\s+message\\s+to\\s+|sending\\s+message\\s+to\\s+)([a-zA-Z0-9\\s]+?):\\s*(.+)$", RegexOption.IGNORE_CASE).find(rawClean)
            if (waMatch != null) {
                val contact = waMatch.groupValues[1].trim()
                val message = waMatch.groupValues[2].trim()
                if (contact.isNotBlank() && message.isNotBlank()) {
                    command = heading.ai.ztra.automation.command.HeadingCommand.WhatsAppMessage(contact, message)
                    matchSource = "ASSISTANT_WHATSAPP_SEND"
                }
            }
        }

        // --- 7. Website Navigation: "Opening [url] in browser", "Opening website [url]" ---
        else if (clean.startsWith("opening ") && (clean.contains("in browser") || clean.contains("in chrome") || clean.contains("website") || clean.contains(".com") || clean.contains(".org") || clean.contains(".dev") || clean.contains(".in") || clean.contains(".net") || clean.contains(".io"))) {
            val urlMatch = Regex("^(?:opening\\s+website\\s+|opening\\s+)(.+?)(?:\\s+in\\s+browser|\\s+in\\s+chrome|\\s+website)?$").find(clean)
            if (urlMatch != null) {
                val target = urlMatch.groupValues[1].trim()
                val normalizedUrl = heading.ai.ztra.automation.phone.DomainNormalizer.normalizeToUrl(target)
                command = heading.ai.ztra.automation.command.HeadingCommand.OpenWebUrls(listOf(normalizedUrl))
                matchSource = "ASSISTANT_OPEN_WEBSITE"
            }
        }

        // --- 8. Phone / WhatsApp Call: "Calling [Contact]", "Calling [Contact] on WhatsApp" ---
        else if (clean.startsWith("calling ")) {
            val callMatch = Regex("^calling\\s+([a-zA-Z0-9\\s+]+?)(?:\\s+on\\s+whatsapp)?$").find(clean)
            if (callMatch != null) {
                val target = callMatch.groupValues[1].trim()
                if (target.isNotBlank() && target.length >= 2 && !listOf("it", "that", "you", "someone").contains(target)) {
                    command = if (clean.contains("whatsapp")) {
                        heading.ai.ztra.automation.command.HeadingCommand.WhatsAppCall(target, video = false)
                    } else {
                        heading.ai.ztra.automation.command.HeadingCommand.PhoneCall(target)
                    }
                    matchSource = "ASSISTANT_CALL"
                }
            }
        }

        // --- 9. App Launch: "Opening [App Name]" (fallback if not a website) ---
        else if (clean.startsWith("opening ")) {
            val appMatch = Regex("^opening\\s+([a-zA-Z0-9\\s]+?)(?:\\s+app)?$").find(clean)
            if (appMatch != null) {
                val app = appMatch.groupValues[1].trim()
                if (app.isNotBlank() && !listOf("website", "tab", "browser", "chrome").contains(app)) {
                    command = heading.ai.ztra.automation.command.HeadingCommand.OpenApp(app)
                    matchSource = "ASSISTANT_OPEN_APP"
                }
            }
        }

        // --- 10. Background Transition: "Going to the background", "I am going to the background" ---
        else if (clean.contains("going to the background") || clean.contains("going in the background") || clean.contains("going to background")) {
            command = heading.ai.ztra.automation.command.HeadingCommand.GoToBackground
            matchSource = "ASSISTANT_BACKGROUND"
        }

        if (command != null) {
            lastHandledAssistantCommand = clean
            Log.i("HeadingService", "ASSISTANT TEXT → Detected hardware command [$matchSource]: $command")
            executeDetectedCommand(command, "assistant: $clean")
        }
    }

    private fun executeDetectedCommand(command: heading.ai.ztra.automation.command.HeadingCommand, source: String) {
        if (command is heading.ai.ztra.automation.command.HeadingCommand.GoToBackground) {
            minimizeToHomeScreen()
            enterStandby(announce = false)
            return
        }
        hasExecutedCommandInCurrentTurn = true
        lastCommandExecutionTime = System.currentTimeMillis()
        suppressAudioUntilTurnComplete = false
        if (command is heading.ai.ztra.automation.command.HeadingCommand.PlayYouTube) {
            audioPlayer?.flush()
        }
        val app = application as? HeadingApp ?: return

        serviceScope.launch {
            try {
                val result = app.commandExecutor.execute(command)
                Log.i("HeadingService", "Command executed successfully: $result (source: $source)")
                app.memoryManager.addShortTermTurn(source, result)
            } catch (e: Exception) {
                Log.e("HeadingService", "Command execution FAILED: ${e.message}", e)
            }
        }
    }

    private fun finalizeTurn() {
        val rawReply = currentTurnAssistantText.toString().trim()
        val reply = rawReply.replace(Regex("\\s+"), " ")
        val rawQuery = currentTurnUserText.toString().trim()
        val query = rawQuery.replace(Regex("\\s+"), " ")
        val app = application as? HeadingApp

        if (query.isNotEmpty()) {
            app?.memoryManager?.learnPreferencesFromConversation(query)
        }

        if (reply.isNotEmpty() && app != null) {
            val isOwnerCheckPassed = !preferences.isOwnerVoiceEnabled || !preferences.hasOwnerVoiceProfile() || isCurrentTurnOwnerVoiceVerified
            if (isOwnerCheckPassed) {
                app.chatRepository.addTurn(
                    userText = query.ifEmpty { "Spoken user query" },
                    headingText = reply
                )
                app.memoryManager.addShortTermTurn(
                    userText = query.ifEmpty { "Spoken user query" },
                    headingText = reply
                )
            }
        }
        currentTurnAssistantText.clear()
        currentTurnUserText.clear()
        _liveUserTranscript.value = ""
        _liveAssistantResponse.value = ""
        hasSpeechInCurrentUtterance = false
        hasSignalledUtteranceEnd = false
        consecutiveVoicedFrames = 0
        totalVoicedFramesInCurrentUtterance = 0
        hasExecutedCommandInCurrentTurn = false
        lastHandledCommandText = ""
        lastHandledAssistantCommand = ""
        val prefs = (application as? HeadingApp)?.preferences
        val isLeaseActive = (System.currentTimeMillis() - lastOwnerVerifiedTimestamp) < 30_000L
        isCurrentTurnOwnerVoiceVerified = prefs == null || !prefs.isOwnerVoiceEnabled || !prefs.hasOwnerVoiceProfile() || isLeaseActive
        pendingToolCalls.clear()
        synchronized(currentUtteranceAudioStream) { currentUtteranceAudioStream.reset() }
    }

    private fun stopActiveConversation() {
        inactivityJob?.cancel()
        inactivityJob = null
        _isSessionOn.value = false
        finalizeTurn()


        currentTurnAssistantText.clear()
        currentTurnUserText.clear()
        preConnectAudioQueue.clear()
        hasSpeechInCurrentUtterance = false
        hasSignalledUtteranceEnd = false

        audioRecorder?.stop()
        audioRecorder = null

        audioPlayer?.flush()
        audioPlayer?.release()
        audioPlayer = null

        liveWebSocket?.disconnect()
        liveWebSocket = null

        _conversationState.value = ConversationState.IDLE
        _connectionStatus.value = "READY"
        _audioLevel.value = 0f
        headsetAudioRouter?.stop()
    }

    private fun startInactivityTimer() {
        inactivityJob?.cancel()
        inactivityJob = serviceScope.launch {
            while (isActive && _isSessionOn.value) {
                delay(15_000)
                if (System.currentTimeMillis() - lastUserSpeechDetectedTime >= INACTIVITY_TIMEOUT_MS) {
                    enterStandby(announce = false)
                }
            }
        }
    }

    // ---------------------------------------------------------------------
    // Standby / wake-word listening (Pure Vosk - Continuous Streaming)
    // ---------------------------------------------------------------------

    private fun enterStandby(announce: Boolean = false) {
        if (_isStandby.value) return
        heading.ai.ztra.audio.HeadingSoundEffects.playStandbySound()
        isPendingBackgroundTransition = false
        stopActiveConversation()
        currentTurnAssistantText.clear()
        currentTurnUserText.clear()
        hasSpeechInCurrentUtterance = false
        hasSignalledUtteranceEnd = false
        _isStandby.value = true
        standbyActivatedTime = System.currentTimeMillis()
        updateNotification()

        serviceScope.launch(Dispatchers.Main) {
            delay(500)
            if (_isStandby.value && voskSpeechService == null) {
                startWakeListening()
            }
        }
    }

    private fun exitStandbyListening() {
        _isStandby.value = false
        try {
            voskSpeechService?.stop()
        } catch (e: Exception) {
            Log.e("HeadingService", "Error stopping Vosk SpeechService: ${e.message}")
        }
        voskSpeechService = null
    }

    private fun startWakeListening() {
        if (!_isStandby.value) return
        if (voskSpeechService != null) return

        val model = VoskModelManager.model
        if (model == null) {
            Log.i("HeadingService", "Vosk model still loading; triggering init and will start once ready")
            VoskModelManager.init(applicationContext, serviceScope)
            serviceScope.launch {
                VoskModelManager.isModelReady.collect { ready ->
                    if (ready && _isStandby.value && voskSpeechService == null) {
                        startWakeListening()
                    }
                }
            }
            return
        }

        try {
            standbyActivatedTime = System.currentTimeMillis()
            // Phrase grammar: allow single-word "heading", multi-syllable wake phrases, and [unk]
            val grammar = "[\"heading\", \"hey heading\", \"hi heading\", \"hello heading\", \"ok heading\", \"okay heading\", \"wake up heading\", \"heading heading\", \"[unk]\"]"
            val rec = Recognizer(model, 16000.0f, grammar)
            val spkModel = VoskModelManager.speakerModel
            if (spkModel != null) {
                rec.setSpeakerModel(spkModel)
                Log.i("HeadingService", "Attached SpeakerModel to Vosk wake recognizer for owner voice gating")
            }
            val service = SpeechService(rec, 16000.0f)
            service.startListening(voskListener)
            voskSpeechService = service
            Log.i("HeadingService", "Vosk wake-word listening active (strict multi-syllable phrase grammar)")
        } catch (e: Exception) {
            Log.e("HeadingService", "Failed to start Vosk SpeechService: ${e.message}", e)
            try {
                voskSpeechService?.stop()
            } catch (_: Exception) {}
            voskSpeechService = null
            serviceScope.launch { _events.emit("Mic error: ${e.message}") }
        }
    }

    private val voskListener = object : VoskRecognitionListener {
        override fun onPartialResult(hypothesis: String?) {
            // NEVER trigger wake word on partial results.
            // Partial results in Kaldi are unstable, unpruned intermediate guesses
            // that cause spurious false-positive wakeups on ambient noise.
        }

        override fun onResult(hypothesis: String?) {
            checkVoskHypothesis(hypothesis)
        }

        override fun onFinalResult(hypothesis: String?) {
            checkVoskHypothesis(hypothesis)
        }

        override fun onError(exception: Exception?) {
            Log.e("HeadingService", "Vosk error: ${exception?.message}")
            if (_isStandby.value) {
                serviceScope.launch(Dispatchers.Main) {
                    delay(1500)
                    if (_isStandby.value && voskSpeechService == null) {
                        startWakeListening()
                    }
                }
            }
        }

        override fun onTimeout() {
            if (_isStandby.value && voskSpeechService == null) {
                startWakeListening()
            }
        }
    }

    private fun checkVoskHypothesis(hypothesisJson: String?) {
        if (hypothesisJson.isNullOrBlank() || !_isStandby.value) return
        if (isPhoneCallActive()) return

        // Standby cooldown: ignore any microphone input for the first 1.5 seconds after entering standby
        if (System.currentTimeMillis() - standbyActivatedTime < STANDBY_COOLDOWN_MS) {
            Log.d("HeadingService", "Ignored hypothesis during standby cooldown")
            return
        }

        try {
            val json = JSONObject(hypothesisJson)
            val text = if (json.has("text")) {
                json.getString("text")
            } else {
                ""
            }.trim().lowercase(Locale.ROOT)

            if (text.isEmpty() || text == "[unk]") return

            Log.i("HeadingService", "Vosk standby confirmed: '$text'")
            if (containsWakeWord(text)) {
                if (preferences.isOwnerVoiceEnabled && preferences.hasOwnerVoiceProfile()) {
                    val spkArray = json.optJSONArray("spk")
                    if (spkArray != null && spkArray.length() > 0) {
                        val currentVector = FloatArray(spkArray.length()) { i -> spkArray.getDouble(i).toFloat() }
                        val match = heading.ai.ztra.audio.OwnerVoiceManager.verifySpeakerVector(currentVector, preferences)
                        if (!match.isMatch) {
                            Log.w("HeadingService", "WAKE REJECTED: Heard '$text', but speaker distance (${match.distance}) > threshold (${match.threshold}). Non-owner ignored!")
                            return
                        } else {
                            lastOwnerVerifiedTimestamp = System.currentTimeMillis()
                            isCurrentTurnOwnerVoiceVerified = true
                            Log.i("HeadingService", "WAKE VERIFIED: Owner voice confirmed for '$text'! (Distance: ${match.distance}, Similarity: ${match.similarityPercent}%)")
                        }
                    } else {
                        Log.w("HeadingService", "WAKE REJECTED: No speaker vector found in hypothesis for '$text' while owner voice is enabled. Non-owner ignored!")
                        return
                    }
                }
                Log.i("HeadingService", "Vosk confirmed wake word: '$text'")
                onWakeWordDetected()
            }
        } catch (e: Exception) {
            Log.e("HeadingService", "Error in checkVoskHypothesis: ${e.message}")
        }
    }

    private fun containsWakeWord(phrase: String): Boolean {
        val words = phrase.lowercase(Locale.ROOT).trim()
        val validWakePhrases = listOf(
            "heading",
            "hey heading",
            "hi heading",
            "hello heading",
            "ok heading",
            "okay heading",
            "wake up heading",
            "heading heading"
        )
        return validWakePhrases.any { wakePhrase ->
            words == wakePhrase || words.startsWith("$wakePhrase ")
        }
    }

    private fun onWakeWordDetected() {
        if (!_isStandby.value) return
        vibrateBriefly()
        heading.ai.ztra.audio.HeadingSoundEffects.playWakeSound()
        exitStandbyListening()
        currentTurnAssistantText.clear()
        currentTurnUserText.clear()
        hasSpeechInCurrentUtterance = false
        hasSignalledUtteranceEnd = false
        serviceScope.launch { _wakeEvents.emit(Unit) }
        beginActiveConversation(wakeTriggered = true)
    }

    private fun vibrateBriefly() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(40)
            }
        } catch (_: Exception) {}
    }

    // ---------------------------------------------------------------------
    // Lifecycle plumbing
    // ---------------------------------------------------------------------

    private fun fullStop() {
        stopScreenCapture()
        stopActiveConversation()
        exitStandbyListening()
        _isStandby.value = false
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld != true) {
            wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:HeadingConversation")
                .also { it.acquire(6 * 60 * 60 * 1000L) }
        }
        if (wifiLock?.isHeld != true) {
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            wifiLock = wifiManager?.createWifiLock(
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF
                },
                "$packageName:HeadingWifi"
            )?.also { it.acquire() }
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        wifiLock?.takeIf { it.isHeld }?.release()
        wifiLock = null
    }

    override fun onDestroy() {
        heading.ai.ztra.vision.ScreenCaptureManager.getInstance().stopCapture()
        stopActiveConversation()
        exitStandbyListening()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        tts = null
        try {
            voskSpeechService?.stop()
        } catch (_: Exception) {}
        voskSpeechService = null
        mainOverlayHandler.post {
            taskProgressOverlay?.detach()
            taskProgressOverlay = null
            automationCursorOverlay?.detach()
            automationCursorOverlay = null
        }
        releaseWakeLock()
        serviceScope.cancel()
        if (activeInstance === this) activeInstance = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------------
    // Command and Call Helpers
    // ---------------------------------------------------------------------

    private fun isExplicitStandbyCommand(text: String): Boolean {
        val clean = text.lowercase(Locale.ROOT).trim()
        val patterns = listOf(
            "go to background", "go background", "go in background", "go in the background",
            "background me jao", "background mein jao", "send to background", "move to background",
            "minimize", "go home", "go to home", "go to home screen",
            "go to sleep", "sleep heading", "enter standby", "standby mode", "go to standby",
            "take a break", "so jao"
        )
        return patterns.any { clean.contains(it) }
    }

    private fun minimizeToHomeScreen() {
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            heading.ai.ztra.util.ActivityLauncherHelper.startActivitySafely(this, homeIntent)
            Log.i("HeadingService", "Successfully navigated to phone home screen")
        } catch (e: Exception) {
            Log.e("HeadingService", "Failed to navigate to home screen: ${e.message}", e)
        }
    }

    private fun isPhoneCallActive(): Boolean {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        if (audioManager.mode == AudioManager.MODE_IN_CALL) return true
        try {
            val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
            if (telephonyManager != null && telephonyManager.callState != android.telephony.TelephonyManager.CALL_STATE_IDLE) {
                return true
            }
        } catch (_: Exception) {}
        return false
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.i("HeadingService", "onTaskRemoved: App removed from recents. Keeping service alive.")
        acquireWakeLock()
        // Do not invoke AlarmManager with PendingIntent.getService which throws background execution crashes on Android 8+.
        // As a persistent foreground service with stopWithTask="false", HEADING stays alive in standby.
        if (!_isSessionOn.value && !_isStandby.value) {
            enterStandby(announce = false)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "HEADING", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun updateNotification() {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
            .notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): android.app.Notification {
        val isScreenSharingActive = heading.ai.ztra.vision.ScreenCaptureManager.getInstance().isSharing.value
        val (title, text) = when {
            isScreenSharingActive && _isSessionOn.value -> "HEADING Screen Vision & Voice Active" to "Consented screen capture is active. Tap Stop Screen Share to end."
            isScreenSharingActive -> "HEADING Screen Sharing Active" to "Screen awareness is running with your consent. Tap Stop Screen Share to end."
            _isSessionOn.value -> "HEADING is listening" to "Conversation is active"
            _isStandby.value -> "HEADING is in the background" to "Say \"Hey HEADING\" to wake me up"
            else -> "HEADING" to "Starting up\u2026"
        }
        val contentIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
        if (isScreenSharingActive) {
            builder.addAction(
                0,
                "Stop Screen Share",
                PendingIntent.getService(
                    this,
                    1,
                    Intent(this, HeadingConversationService::class.java).setAction(ACTION_STOP_SCREEN_SHARE),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        }
        builder.addAction(
            0,
            "Stop",
            PendingIntent.getService(
                this,
                0,
                Intent(this, HeadingConversationService::class.java).setAction(ACTION_STOP_ALL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        return builder.build()
    }
}
