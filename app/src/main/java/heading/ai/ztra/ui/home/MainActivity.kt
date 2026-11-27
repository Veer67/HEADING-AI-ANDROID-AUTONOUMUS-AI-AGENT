package heading.ai.ztra.ui.home

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.audio.VoskModelManager
import heading.ai.ztra.automation.skills.SkillExecutionReport
import heading.ai.ztra.automation.skills.SkillValidationResult
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.background.HeadingConversationService
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.preferences.HeadingDataStore
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.databinding.ActivityMainBinding
import heading.ai.ztra.device.DeviceTelemetryManager
import heading.ai.ztra.mcp.McpHubManager
import heading.ai.ztra.network.provider.ProviderMessage
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.security.DiagnosticRedactor
import heading.ai.ztra.ui.agent.InAppTaskHudBanner
import heading.ai.ztra.ui.chat.ChatActivity
import heading.ai.ztra.ui.chat.ChatHistoryBottomSheet
import heading.ai.ztra.ui.compose.HeadingAiApp
import heading.ai.ztra.ui.compose.HeadingAppExtensions
import heading.ai.ztra.ui.compose.PermissionStatusItem
import heading.ai.ztra.ui.hub.HeadingHubActivity
import heading.ai.ztra.ui.orb.OrbHelper
import heading.ai.ztra.ui.settings.SettingsActivity
import heading.ai.ztra.ui.voice.VoiceEnrollmentActivity
import heading.ai.ztra.ui.webview.HeadingWebViewHelper
import heading.ai.ztra.util.PdfInspectResult
import heading.ai.ztra.util.PdfInspector
import heading.ai.ztra.util.PermissionHelper
import heading.ai.ztra.vision.ScreenIntelligenceCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import heading.ai.ztra.data.memory.VoiceProfileEntity

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    internal val viewModel: MainViewModel by viewModels()
    private lateinit var orbHelper: OrbHelper

    internal val telemetryManager by lazy { DeviceTelemetryManager(this) }
    internal val headingDataStore by lazy { HeadingDataStore(this) }
    internal val taskStore by lazy { TaskExecutionStore(this) }
    internal val mcpHub by lazy { McpHubManager.getInstance(this, HeadingApp.instance.preferences) }
    private lateinit var inAppTaskHudBanner: InAppTaskHudBanner

    internal var pendingAttachmentLabel by mutableStateOf<String?>(null)
    internal var lastInspectedPdf by mutableStateOf<PdfInspectResult?>(null)
    internal var isChatSending by mutableStateOf(false)
    internal var uiRefreshTick by mutableIntStateOf(0)
    private var chatJob: Job? = null

    internal val requestAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        uiRefreshTick++
        if (isGranted) {
            checkPermissionsAndStart()
        } else {
            Toast.makeText(
                this,
                "Microphone permission is required for voice conversation.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    internal val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        uiRefreshTick++
        if (isGranted) {
            checkPermissionsAndStart()
        } else {
            Toast.makeText(
                this,
                "Notification permission is required to run in the background.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    internal val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingAttachmentLabel = resolveDisplayName(uri) ?: "Selected Photo"
        }
    }

    internal val documentPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val inspected = PdfInspector.inspect(this, uri)
            pendingAttachmentLabel = inspected.displayName
            lastInspectedPdf = inspected
        }
    }

    private val mediaProjectionManager by lazy {
        getSystemService(MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            try {
                HeadingConversationService.elevateToMediaProjection()
                val projection = mediaProjectionManager.getMediaProjection(result.resultCode, result.data!!)
                val metrics = resources.displayMetrics
                HeadingConversationService.startScreenCapture(projection, metrics)
                Toast.makeText(this, "HEADING Screen Vision Active", Toast.LENGTH_SHORT).show()
                orbHelper.updateScreenShareState(true)
            } catch (e: Exception) {
                android.util.Log.e("MainActivity", "Error starting MediaProjection: ${e.message}", e)
                Toast.makeText(this, "Screen capture failed: ${e.message}", Toast.LENGTH_LONG).show()
                orbHelper.updateScreenShareState(false)
            }
        } else {
            Toast.makeText(this, "Screen capture permission denied.", Toast.LENGTH_SHORT).show()
            orbHelper.updateScreenShareState(false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        HeadingWebViewHelper.applySystemAndImeInsets(binding.rootLayout)

        taskStore.reconcileInterruptedTask()
        ProviderRouter.instance.syncFromPreferences(HeadingApp.instance.preferences)
        lifecycleScope.launch { headingDataStore.syncFromAppPreferences(HeadingApp.instance.preferences) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.webViewOrb.visibility == View.VISIBLE) {
                    binding.webViewOrb.evaluateJavascript(
                        "window.handleAndroidBack ? window.handleAndroidBack() : false"
                    ) { handled ->
                        if (handled != "true") {
                            finish()
                        }
                    }
                } else {
                    finish()
                }
            }
        })

        setupInAppTaskHudBanner()
        setupUiEngine()
        observeViewModel()
    }

    private fun setupInAppTaskHudBanner() {
        val orchestrator = HeadingApp.instance.agentOrchestrator
        inAppTaskHudBanner = InAppTaskHudBanner(
            context = this,
            onPause = { orchestrator.pause() },
            onResume = { orchestrator.resume() },
            onCancel = { orchestrator.cancel() },
            onDismiss = { orchestrator.dismissTaskHud() }
        )
        binding.inAppTaskHudContainer.removeAllViews()
        binding.inAppTaskHudContainer.addView(inAppTaskHudBanner)
    }

    override fun onResume() {
        super.onResume()
        uiRefreshTick++
        viewModel.refreshSettings()
        val prefs = HeadingApp.instance.preferences
        ProviderRouter.instance.syncFromPreferences(prefs)
        HeadingApp.instance.ubuntuAgentManager.startMonitoring()
        if (::orbHelper.isInitialized) {
            orbHelper.updateNetworkMode(prefs.networkMode)
            orbHelper.updateReducedMotion(prefs.reducedMotion)
        }
        if (::inAppTaskHudBanner.isInitialized) {
            inAppTaskHudBanner.bind(HeadingApp.instance.agentOrchestrator.taskSnapshot.value)
        }
        checkUiEngineState()
    }

    override fun onPause() {
        HeadingApp.instance.ubuntuAgentManager.stopMonitoring()
        super.onPause()
    }

    private fun checkUiEngineState() {
        val prefs = HeadingApp.instance.preferences
        if (prefs.useComposeUi && binding.composeView.visibility != View.VISIBLE) {
            setupUiEngine()
        } else if (!prefs.useComposeUi && binding.webViewOrb.visibility != View.VISIBLE) {
            setupUiEngine()
        }
    }

    private fun setupUiEngine() {
        val prefs = HeadingApp.instance.preferences
        if (prefs.useComposeUi) {
            setupOrb()
            binding.composeView.visibility = View.VISIBLE
            binding.webViewOrb.visibility = View.GONE
            setupComposeView()
        } else {
            binding.composeView.visibility = View.GONE
            binding.webViewOrb.visibility = View.VISIBLE
            setupOrb()
            orbHelper.updateNetworkMode(prefs.networkMode)
            orbHelper.updateReducedMotion(prefs.reducedMotion)
        }
    }

    private fun setupComposeView() {
        binding.composeView.setContent {
            HeadingComposeContent(this)
        }
    }

    internal fun bumpRefreshTick() {
        uiRefreshTick++
    }

    internal fun cancelActiveChatJob() {
        chatJob?.cancel()
        chatJob = null
        isChatSending = false
    }

    internal fun updateOrbScreenShare(active: Boolean) {
        if (::orbHelper.isInitialized) orbHelper.updateScreenShareState(active)
    }

    internal fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !PermissionHelper.hasNotificationPermission(this)) {
            requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            Toast.makeText(this, "Notifications are already active", Toast.LENGTH_SHORT).show()
        }
    }

    internal fun launchExternalUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "Cannot open: $url", Toast.LENGTH_SHORT).show()
        }
    }

    internal fun saveSkillMarkdownAsync(markdown: String, note: String, onSaved: () -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) {
            val res = HeadingApp.instance.skillManager.saveSkillMarkdown(markdown, changeNote = note, userApprovedSave = true)
            withContext(Dispatchers.Main) {
                if (res.isSuccess) {
                    onSaved()
                    Toast.makeText(this@MainActivity, "Saved skill '${res.getOrNull()?.name}'", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, res.exceptionOrNull()?.message ?: "Save failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    internal fun runSkillAsync(slug: String, onReport: (SkillExecutionReport) -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) {
            val report = HeadingApp.instance.skillManager.executeSkill(slug, userConfirmedExecution = true)
            withContext(Dispatchers.Main) {
                onReport(report)
                uiRefreshTick++
            }
        }
    }

    internal fun selectVoiceProfileAsync(profile: VoiceProfileEntity, onResolved: (String, String?) -> Unit) {
        val app = HeadingApp.instance
        val prefs = app.preferences
        val connected = telemetryManager.getNetworkMetrics().isConnected
        lifecycleScope.launch(Dispatchers.IO) {
            val plan = app.voiceLibraryManager.resolvePlaybackPlan(profile.profileId, prefs.networkMode, connected)
            withContext(Dispatchers.Main) {
                var newVoice: String? = null
                if (profile.provider == "GEMINI_LIVE") {
                    prefs.voice = profile.remoteVoiceId
                    newVoice = profile.remoteVoiceId
                }
                onResolved(plan.notice, newVoice)
                Toast.makeText(this@MainActivity, plan.notice, Toast.LENGTH_SHORT).show()
            }
        }
    }

    internal fun pairUbuntuHostAsync(url: String, pin: String) {
        lifecycleScope.launch {
            val res = HeadingApp.instance.ubuntuAgentManager.pairUbuntuHost(url, pin)
            val msg = res.fold(onSuccess = { "Paired Ubuntu host: ${it.name}" }, onFailure = { it.message ?: "Ubuntu pairing failed" })
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
        }
    }

    internal fun revokeUbuntuDeviceAsync(id: String) {
        lifecycleScope.launch {
            HeadingApp.instance.ubuntuAgentManager.revokeDevice(id)
            Toast.makeText(this@MainActivity, "Revoked Ubuntu companion host", Toast.LENGTH_SHORT).show()
        }
    }

    internal fun refreshUbuntuResourcesAsync() {
        lifecycleScope.launch {
            HeadingApp.instance.ubuntuAgentManager.refreshResources().onFailure {
                Toast.makeText(this@MainActivity, it.message ?: "Resource check failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    internal fun browseUbuntuDirAsync(path: String) {
        lifecycleScope.launch {
            HeadingApp.instance.ubuntuAgentManager.browseDirectory(path).onFailure {
                Toast.makeText(this@MainActivity, it.message ?: "Directory listing failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    internal fun readUbuntuFileAsync(path: String) {
        lifecycleScope.launch {
            HeadingApp.instance.ubuntuAgentManager.readFile(path).onFailure {
                Toast.makeText(this@MainActivity, it.message ?: "Read failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    internal fun executeUbuntuCmdAsync(cmd: String) {
        lifecycleScope.launch {
            HeadingApp.instance.ubuntuAgentManager.submitTerminalCommand(cmd).onFailure {
                Toast.makeText(this@MainActivity, it.message ?: "Blocked/Failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    internal fun refreshUbuntuProcessesAsync(query: String) {
        lifecycleScope.launch {
            HeadingApp.instance.ubuntuAgentManager.refreshProcesses(query).onFailure {
                Toast.makeText(this@MainActivity, it.message ?: "Process check failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    internal fun handleChatPromptSubmit(rawPrompt: String) {
        val app = HeadingApp.instance
        val prefs = app.preferences
        val attachmentPrefix = pendingAttachmentLabel?.let { "[Attachment: $it]\n" }.orEmpty()
        val finalPrompt = (attachmentPrefix + rawPrompt).trim()
        pendingAttachmentLabel = null

        val activeProvider = ProviderRouter.instance.activeProviderId.value
        val activeModel = ProviderRouter.instance.activeModelId.value

        val lowerPrompt = finalPrompt.lowercase()
        val isUbuntuPrompt = lowerPrompt.startsWith("/ubuntu") ||
            lowerPrompt.startsWith("ubuntu ") ||
            lowerPrompt.contains("ubuntu resources") ||
            lowerPrompt.contains("ubuntu status") ||
            lowerPrompt.contains("ubuntu processes")

        if (isUbuntuPrompt) {
            chatJob?.cancel()
            isChatSending = true
            chatJob = lifecycleScope.launch {
                try {
                    val ubuntuReply = withContext(Dispatchers.IO) {
                        app.ubuntuAgentManager.tryHandleAssistantPrompt(finalPrompt)
                    } ?: "Unable to dispatch Ubuntu command."
                    isChatSending = false
                    app.chatRepository.addTurn(finalPrompt, ubuntuReply)
                } catch (_: CancellationException) {
                    isChatSending = false
                }
            }
            return
        }

        // If Gemini is selected and live session is active, route through existing Gemini Live session
        if (activeProvider == "gemini" && HeadingConversationService.isSessionOn.value) {
            HeadingConversationService.sendTextMessage(finalPrompt)
            return
        }

        if (prefs.networkMode == NetworkMode.OFFLINE_ONLY || prefs.networkMode == NetworkMode.LAN_ONLY) {
            app.chatRepository.addTurn(
                finalPrompt,
                "${prefs.networkMode.label} is active. Switch Cloud Consent Mode to Online Allowed or Ask Before Cloud in Settings -> Advanced Settings to chat with online AI providers."
            )
            return
        }

        val apiKey = prefs.getProviderApiKey(activeProvider)
        if (apiKey.isBlank()) {
            app.chatRepository.addTurn(
                finalPrompt,
                "No API key configured for $activeProvider. Open Settings -> AI Providers to save your encrypted key and test the connection."
            )
            return
        }

        val fallbackKey = if (prefs.explicitFallbackConsent) prefs.getProviderApiKey("gemini") else ""
        chatJob?.cancel()
        isChatSending = true
        chatJob = lifecycleScope.launch {
            try {
                val memoryContext = withContext(Dispatchers.IO) {
                    app.memoryManager.getSystemPromptContext()
                }
                val ubuntuStatusNote = app.ubuntuAgentManager.connectionState.value.let { st ->
                    "Ubuntu Companion Status: ${st.status.label} (${st.activeDevice?.name ?: "not paired"}). Use /ubuntu <cmd> or Hub -> Ubuntu System Agent when connected."
                }
                val historyMessages = app.chatRepository.turns.value.takeLast(8).flatMap { turn ->
                    buildList {
                        if (turn.userTranscript.isNotBlank() && turn.userTranscript != "(Audio query)") {
                            add(ProviderMessage("user", turn.userTranscript))
                        }
                        if (turn.headingResponse.isNotBlank() && turn.headingResponse != "(Audio response)") {
                            add(ProviderMessage("assistant", turn.headingResponse))
                        }
                    }
                }
                val messages = listOf(
                    ProviderMessage(
                        "system",
                        "You are HEADING AI (JARVIS mode), an Android assistant built for ${prefs.userName.ifBlank { "Veer" }}.\n$ubuntuStatusNote\n$memoryContext"
                    )
                ) + historyMessages + ProviderMessage("user", finalPrompt)

                val result = withContext(Dispatchers.IO) {
                    ProviderRouter.instance.sendMessage(
                        messages = messages,
                        apiKey = apiKey,
                        mode = prefs.networkMode,
                        approvedForThisTurn = true,
                        allowExplicitFallback = prefs.explicitFallbackConsent,
                        explicitFallbackProviderId = if (prefs.explicitFallbackConsent) "gemini" else null,
                        explicitFallbackApiKey = fallbackKey
                    )
                }
                isChatSending = false

                val reply = result.getOrElse { err ->
                    "[$activeProvider/$activeModel] Request error: ${err.message ?: "Unable to reach provider"}"
                }
                app.chatRepository.addTurn(finalPrompt, reply)
                if (prefs.autoPlayTtsResponses && result.isSuccess) {
                    app.voiceEngineCoordinator.speakLocal(reply)
                }
                app.memoryManager.learnPreferencesFromConversation(finalPrompt)
            } catch (_: CancellationException) {
                isChatSending = false
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun setupOrb() {
        orbHelper = OrbHelper(binding.webViewOrb, object : OrbHelper.OrbListener {
            override fun onOrbClicked() {
                handleMicOrOrbClick()
            }

            override fun onMicClicked() {
                handleMicOrOrbClick()
            }

            override fun onPowerClicked() {
                handlePowerClick()
            }

            override fun onSettingsClicked() {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }

            override fun onHistoryClicked() {
                showChatHistory()
            }

            override fun onChatClicked() {
                startActivity(Intent(this@MainActivity, ChatActivity::class.java))
            }

            override fun onScreenShareClicked() {
                handleScreenShareToggle()
            }

            override fun onHubClicked(initialTab: String) {
                startActivity(
                    Intent(this@MainActivity, HeadingHubActivity::class.java)
                        .putExtra(HeadingHubActivity.EXTRA_INITIAL_TAB, initialTab)
                )
            }
        })
        orbHelper.setup()
    }

    private var lastScreenShareToggleTime = 0L

    internal fun handleScreenShareToggle() {
        val now = System.currentTimeMillis()
        if (now - lastScreenShareToggleTime < 800L) return
        lastScreenShareToggleTime = now

        val prefs = HeadingApp.instance.preferences
        if (HeadingConversationService.isScreenSharing.value) {
            HeadingConversationService.stopScreenCapture()
            orbHelper.updateScreenShareState(false)
            Toast.makeText(this, "Screen Vision Disabled", Toast.LENGTH_SHORT).show()
        } else {
            if (prefs.networkMode == NetworkMode.OFFLINE_ONLY || prefs.networkMode == NetworkMode.LAN_ONLY) {
                Toast.makeText(
                    this,
                    "${prefs.networkMode.label} active: cloud screen vision is disabled.",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            if (!HeadingConversationService.isSessionOn.value) {
                checkPermissionsAndStart()
            }
            screenCaptureLauncher.launch(mediaProjectionManager.createScreenCaptureIntent())
        }
    }

    private fun handlePowerClick() {
        if (HeadingConversationService.isSessionOn.value) {
            viewModel.toggleSession()
        } else {
            checkPermissionsAndStart()
        }
    }

    internal fun handleMicOrOrbClick() {
        if (!HeadingConversationService.isSessionOn.value) {
            checkPermissionsAndStart()
        } else if (HeadingConversationService.conversationState.value == ConversationState.SPEAKING) {
            HeadingConversationService.interruptPlayback()
        } else {
            viewModel.toggleMicMute()
        }
    }

    private fun showChatHistory() {
        ChatHistoryBottomSheet.newInstance().show(
            supportFragmentManager,
            ChatHistoryBottomSheet.TAG
        )
    }

    private fun checkPermissionsAndStart() {
        val prefs = HeadingApp.instance.preferences
        if (prefs.networkMode == NetworkMode.OFFLINE_ONLY || prefs.networkMode == NetworkMode.LAN_ONLY) {
            Toast.makeText(
                this,
                "${prefs.networkMode.label}: online voice session is disabled. Switch to Online Allowed in Settings.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        if (!PermissionHelper.hasRecordAudioPermission(this)) {
            requestAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }

        if (!PermissionHelper.hasNotificationPermission(this)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        if (!PermissionHelper.hasBatteryOptimizationPermission(this)) {
            showBatteryPermissionDialog()
            return
        }

        if (prefs.networkMode == NetworkMode.ASK_BEFORE_CLOUD && !HeadingConversationService.isSessionOn.value) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Start Gemini Live Cloud Session?")
                .setMessage("Ask Before Cloud is active. Starting Gemini Live will stream microphone audio to Google's generativelanguage.googleapis.com endpoint.")
                .setPositiveButton("ALLOW SESSION") { _, _ ->
                    viewModel.toggleSession()
                }
                .setNeutralButton("OPEN CHAT") { _, _ ->
                    startActivity(Intent(this, ChatActivity::class.java))
                }
                .setNegativeButton("CANCEL", null)
                .show()
            return
        }

        viewModel.toggleSession()
    }

    private fun showBatteryPermissionDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Unrestricted Battery Required")
            .setMessage("HEADING requires Unrestricted Battery access so it can stay active in the background and respond to wake words for 5+ hours.\n\nPlease allow it or open Settings.")
            .setPositiveButton("ALLOW") { _, _ ->
                PermissionHelper.requestBatteryOptimization(this)
            }
            .setNeutralButton("OPEN SETTINGS") { _, _ ->
                startActivity(Intent(this, SettingsActivity::class.java))
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.liveTime.collect { time ->
                        orbHelper.updateLiveTime(time)
                    }
                }
                launch {
                    viewModel.isSessionOn.collect { isOn ->
                        orbHelper.updatePowerState(isOn)
                    }
                }
                launch {
                    viewModel.isMicMuted.collect { isMuted ->
                        orbHelper.updateMicMuted(isMuted)
                    }
                }
                launch {
                    HeadingConversationService.isScreenSharing.collect { isSharing ->
                        orbHelper.updateScreenShareState(isSharing)
                    }
                }
                launch {
                    viewModel.conversationState.collect { state ->
                        orbHelper.updateState(state)
                    }
                }
                launch {
                    viewModel.audioLevel.collect { level ->
                        orbHelper.updateAudioLevel(level)
                    }
                }
                launch {
                    viewModel.audioFrequency.collect { freq ->
                        orbHelper.updateAudioFrequency(freq.amplitude, freq.pitchHz, freq.bass, freq.mid, freq.high)
                    }
                }
                launch {
                    viewModel.connectionStatus.collect { status ->
                        orbHelper.updateConnectionStatus(status)
                    }
                }
                launch {
                    viewModel.chatTurns.collect { turns ->
                        orbHelper.updateChatTurns(turns)
                    }
                }
                launch {
                    viewModel.liveUserTranscript.collect { transcript ->
                        if (transcript.isNotEmpty()) {
                            orbHelper.updateLiveUserTranscript(transcript)
                        }
                    }
                }
                launch {
                    viewModel.liveAssistantResponse.collect { response ->
                        if (response.isNotEmpty()) {
                            orbHelper.updateLiveAssistantResponse(response)
                        }
                    }
                }
                launch {
                    viewModel.eventFlow.collect { message ->
                        Snackbar.make(binding.rootLayout, message, Snackbar.LENGTH_LONG).show()
                    }
                }
                launch {
                    HeadingApp.instance.controlledAutoClicker.state.collect { acState ->
                        if (::orbHelper.isInitialized) {
                            orbHelper.updateAutoClickerBadge(
                                acState.activeIndicatorVisible,
                                acState.completedTaps,
                                acState.maxRepeats
                            )
                        }
                    }
                }
                launch {
                    HeadingApp.instance.agentOrchestrator.taskSnapshot.collect { snap ->
                        if (::inAppTaskHudBanner.isInitialized) {
                            inAppTaskHudBanner.bind(snap)
                        }
                    }
                }
            }
        }
    }
}
