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
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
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
import heading.ai.ztra.network.provider.LiteRtLmProvider
import heading.ai.ztra.network.provider.LocalRuntimeLoadPhase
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
import heading.ai.ztra.util.CameraCaptureBus
import heading.ai.ztra.util.CameraCaptureHelper
import heading.ai.ztra.util.PdfInspectResult
import heading.ai.ztra.util.PdfInspector
import heading.ai.ztra.util.PermissionHelper
import heading.ai.ztra.vision.ScreenIntelligenceCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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
    internal var pendingAttachmentContext by mutableStateOf<String?>(null)
    internal var pendingImageBase64 by mutableStateOf<String?>(null)
    internal var pendingImageMimeType by mutableStateOf<String?>(null)
    private var pendingCameraUri: Uri? = null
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

    internal val requestCameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        uiRefreshTick++
        if (isGranted) {
            launchCameraCaptureInternal()
        } else {
            Toast.makeText(
                this,
                "Camera permission is required to take photos for HEADING Vision.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val cameraCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { saved: Boolean ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (saved && uri != null) {
            lifecycleScope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    CameraCaptureHelper.encodeImageUriForVision(
                        context = this@MainActivity,
                        uri = uri,
                        fallbackName = "Camera Snapshot"
                    )
                }
                if (encoded != null) {
                    pendingAttachmentLabel = "Camera Photo (${encoded.width}×${encoded.height})"
                    pendingImageBase64 = encoded.base64Data
                    pendingImageMimeType = encoded.mimeType
                    pendingAttachmentContext = "[Camera Photo Captured: ${encoded.displayName}, ${encoded.width}×${encoded.height}]"
                    Toast.makeText(this@MainActivity, "Camera photo attached", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, "Could not process captured camera photo.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    internal val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val label = resolveDisplayName(uri) ?: "Selected Photo"
            pendingAttachmentLabel = label
            lifecycleScope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    CameraCaptureHelper.encodeImageUriForVision(
                        context = this@MainActivity,
                        uri = uri,
                        fallbackName = label
                    )
                }
                if (encoded != null) {
                    pendingImageBase64 = encoded.base64Data
                    pendingImageMimeType = encoded.mimeType
                    pendingAttachmentContext = "[Uploaded Photo: ${encoded.displayName}, ${encoded.width}×${encoded.height}]"
                } else {
                    pendingImageBase64 = null
                    pendingImageMimeType = null
                    pendingAttachmentContext = "[Uploaded Photo: $label]"
                }
            }
        }
    }

    internal val documentPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val inspected = PdfInspector.inspect(this, uri)
            pendingAttachmentLabel = inspected.displayName
            pendingImageBase64 = null
            pendingImageMimeType = null
            pendingAttachmentContext = buildString {
                append("[Uploaded File: ").append(inspected.displayName).append("]")
                if (inspected.extractedTextPreview.isNotBlank()) {
                    append("\nContent Summary / Excerpt:\n").append(inspected.extractedTextPreview)
                } else if (inspected.previewSummary.isNotBlank()) {
                    append("\nSummary: ").append(inspected.previewSummary)
                }
            }
            lastInspectedPdf = inspected
        }
    }

    internal val offlineModelPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            lifecycleScope.launch {
                val res = HeadingApp.instance.localModelManager.importLocalModel(uri)
                res.fold(
                    onSuccess = { entity ->
                        uiRefreshTick++
                        Toast.makeText(
                            this@MainActivity,
                            "Imported ${entity.displayName} into Offline Models",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    onFailure = { err ->
                        Toast.makeText(
                            this@MainActivity,
                            err.message ?: "Unable to import local model file",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }

    internal fun shareGeneratedImageFile(filePath: String) {
        runCatching {
            val file = File(filePath)
            require(file.exists()) { "Generated image not found." }
            val uri = androidx.core.content.FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share HEADING AI Image"))
        }.onFailure { err ->
            Toast.makeText(this, err.message ?: "Unable to share image", Toast.LENGTH_SHORT).show()
        }
    }

    internal fun clearPendingAttachment() {
        pendingAttachmentLabel = null
        pendingAttachmentContext = null
        pendingImageBase64 = null
        pendingImageMimeType = null
        lastInspectedPdf = null
    }

    internal fun launchCameraCapture() {
        if (!PermissionHelper.hasCameraPermission(this)) {
            requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        } else {
            launchCameraCaptureInternal()
        }
    }

    private fun launchCameraCaptureInternal() {
        try {
            val (uri, _) = CameraCaptureHelper.createCaptureUri(this)
            pendingCameraUri = uri
            cameraCaptureLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(this, "Unable to open camera: ${e.message ?: "error"}", Toast.LENGTH_LONG).show()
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
        val app = HeadingApp.instance
        val orchestrator = app.agentOrchestrator
        inAppTaskHudBanner = InAppTaskHudBanner(
            context = this,
            onPause = { orchestrator.pause() },
            onResume = { orchestrator.resume() },
            onCancel = { orchestrator.cancel() },
            onDismiss = { orchestrator.dismissTaskHud() },
            onPauseStore = { HeadingConversationService.pauseStoreTaskFromHud() },
            onResumeStore = { HeadingConversationService.resumeStoreTaskFromHud() },
            onCancelStore = { HeadingConversationService.cancelStoreTaskFromHud() },
            onStopSession = { HeadingConversationService.stopSessionFromHud() }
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
            bindBannerState()
        }
        HeadingConversationService.refreshTaskOverlay()
        checkUiEngineState()
    }

    private fun bindBannerState() {
        val app = HeadingApp.instance
        inAppTaskHudBanner.bindState(
            snapshot = app.agentOrchestrator.taskSnapshot.value,
            storeState = app.taskExecutionStore.stateFlow.value,
            isSessionOn = HeadingConversationService.isSessionOn.value,
            isStandby = HeadingConversationService.isStandby.value,
            conversationState = HeadingConversationService.conversationState.value,
            audioLevel = HeadingConversationService.audioLevel.value
        )
    }

    override fun onPause() {
        HeadingApp.instance.ubuntuAgentManager.stopMonitoring()
        super.onPause()
    }

    internal fun checkUiEngineState() {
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
        val cleanUrl = url.trim()
        val parsed = try {
            Uri.parse(cleanUrl)
        } catch (_: Exception) {
            null
        }
        val scheme = parsed?.scheme?.lowercase().orEmpty()
        val (policyOk, policyReason) = SafetyPolicyEngine.validateNavigationUri(cleanUrl)
        if (parsed == null || (scheme != "http" && scheme != "https") || parsed.host.isNullOrBlank() || !policyOk) {
            val msg = if (!policyOk) policyReason else "Blocked unsafe URL navigation"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, parsed))
        } catch (_: Exception) {
            Toast.makeText(this, "Cannot open: ${parsed.host}", Toast.LENGTH_SHORT).show()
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
                when {
                    profile.provider == "GEMINI_LIVE" -> {
                        prefs.voice = profile.remoteVoiceId
                        newVoice = profile.remoteVoiceId
                    }
                    profile.provider == "ELEVENLABS" && !plan.fellBackToOfflineTts -> {
                        prefs.elevenLabsVoiceId = profile.remoteVoiceId
                        prefs.preferredTtsProvider = "elevenlabs"
                    }
                    profile.provider == "ANDROID_OFFLINE" -> {
                        prefs.preferredTtsProvider = "android_native"
                    }
                }
                uiRefreshTick++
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
        val capturedImageBase64 = pendingImageBase64
        val capturedImageMime = pendingImageMimeType
        val attachmentHeader = pendingAttachmentContext?.takeIf { it.isNotBlank() }
            ?: pendingAttachmentLabel?.let { "[Attachment: $it]" }
        val userDisplayPrompt = if (!pendingAttachmentLabel.isNullOrBlank()) {
            "[Attachment: ${pendingAttachmentLabel}]\n${rawPrompt.trim()}"
        } else {
            rawPrompt.trim()
        }.trim()
        val modelPrompt = if (!attachmentHeader.isNullOrBlank()) {
            "$attachmentHeader\n\n${rawPrompt.trim()}".trim()
        } else {
            rawPrompt.trim()
        }
        clearPendingAttachment()

        if (userDisplayPrompt.isBlank() && capturedImageBase64.isNullOrBlank()) return

        val activeProvider = ProviderRouter.instance.activeProviderId.value
        val activeModel = ProviderRouter.instance.activeModelId.value

        val lowerPrompt = userDisplayPrompt.lowercase()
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
                        app.ubuntuAgentManager.tryHandleAssistantPrompt(userDisplayPrompt)
                    } ?: "Unable to dispatch Ubuntu command."
                    isChatSending = false
                    app.chatRepository.addTurn(userDisplayPrompt, ubuntuReply)
                } catch (_: CancellationException) {
                    isChatSending = false
                }
            }
            return
        }

        // Route plain text through Gemini Live only when no image/file attachment needs multimodal REST inspection
        if (activeProvider == "gemini" &&
            HeadingConversationService.isSessionOn.value &&
            capturedImageBase64.isNullOrBlank()
        ) {
            HeadingConversationService.sendTextMessage(modelPrompt)
            return
        }

        val localState = app.liteRtLmProvider.loadedState.value
        val shouldUseLocalRuntime =
            activeProvider == LiteRtLmProvider.PROVIDER_ID ||
                ((prefs.networkMode == NetworkMode.OFFLINE_ONLY || prefs.networkMode == NetworkMode.LAN_ONLY) &&
                    localState.phase == LocalRuntimeLoadPhase.READY)

        if (shouldUseLocalRuntime) {
            if (localState.phase != LocalRuntimeLoadPhase.READY) {
                app.memoryManager.learnPreferencesFromConversation(rawPrompt)
                app.chatRepository.addTurn(
                    userDisplayPrompt,
                    "No on-device .litertlm model is currently loaded. Open Hub -> AI Models -> Offline LLM to download/import and load one."
                )
                return
            }
            runOnDeviceLiteRtLmChat(
                rawPrompt = rawPrompt,
                userDisplayPrompt = userDisplayPrompt,
                modelPrompt = modelPrompt,
                localModelId = localState.modelId ?: "local"
            )
            return
        }

        if (prefs.networkMode == NetworkMode.OFFLINE_ONLY || prefs.networkMode == NetworkMode.LAN_ONLY) {
            app.memoryManager.learnPreferencesFromConversation(rawPrompt)
            app.chatRepository.addTurn(
                userDisplayPrompt,
                "${prefs.networkMode.label} is active and no offline .litertlm model is loaded. Open Hub -> AI Models -> Offline LLM to load an on-device model, or switch Cloud Consent Mode to Online Allowed in Settings."
            )
            return
        }

        val apiKey = prefs.getProviderApiKey(activeProvider)
        val proxyActive = ProviderRouter.instance.proxyConfig.value.isActive
        if (apiKey.isBlank() && !proxyActive) {
            app.memoryManager.learnPreferencesFromConversation(rawPrompt)
            app.chatRepository.addTurn(
                userDisplayPrompt,
                "No API key configured for $activeProvider. Open Settings -> AI Providers to save your encrypted key or configure an HTTPS proxy adapter."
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
                ) + historyMessages + ProviderMessage(
                    role = "user",
                    content = modelPrompt.ifBlank { "Please analyze the attached image." },
                    imageBase64 = capturedImageBase64,
                    imageMimeType = capturedImageMime
                )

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
                app.chatRepository.addTurn(userDisplayPrompt, reply)
                if (prefs.autoPlayTtsResponses && result.isSuccess) {
                    app.voiceEngineCoordinator.speakResponse(reply)
                }
                app.memoryManager.learnPreferencesFromConversation(rawPrompt)
            } catch (_: CancellationException) {
                isChatSending = false
            }
        }
    }

    private fun runOnDeviceLiteRtLmChat(
        rawPrompt: String,
        userDisplayPrompt: String,
        modelPrompt: String,
        localModelId: String
    ) {
        val app = HeadingApp.instance
        val prefs = app.preferences
        chatJob?.cancel()
        isChatSending = true
        chatJob = lifecycleScope.launch {
            try {
                val memoryContext = withContext(Dispatchers.IO) {
                    app.memoryManager.getSystemPromptContext()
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
                        "You are HEADING AI running privately on-device for ${prefs.userName.ifBlank { "Veer" }}.\n$memoryContext"
                    )
                ) + historyMessages + ProviderMessage("user", modelPrompt.ifBlank { userDisplayPrompt })

                val result = withContext(Dispatchers.IO) {
                    app.liteRtLmProvider.streamMessage(
                        model = localModelId,
                        messages = messages,
                        apiKey = ""
                    ) {}
                }
                isChatSending = false
                val reply = result.getOrElse { err ->
                    "[On-Device/$localModelId] Inference error: ${err.message ?: "Unable to run local model"}"
                }
                app.chatRepository.addTurn(userDisplayPrompt, reply)
                if (prefs.autoPlayTtsResponses && result.isSuccess) {
                    app.voiceEngineCoordinator.speakResponse(reply)
                }
                app.memoryManager.learnPreferencesFromConversation(rawPrompt)
            } catch (_: CancellationException) {
                app.liteRtLmProvider.cancelActiveGeneration()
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

            override fun onDesktopClicked() {
                startActivity(
                    Intent(this@MainActivity, HeadingHubActivity::class.java)
                        .putExtra(HeadingHubActivity.EXTRA_INITIAL_TAB, "desktop")
                )
            }

            override fun onHubClicked(initialTab: String) {
                val destination = if (initialTab == "tools") "workspace" else initialTab
                startActivity(
                    Intent(this@MainActivity, HeadingHubActivity::class.java)
                        .putExtra(HeadingHubActivity.EXTRA_INITIAL_TAB, destination)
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
                    HeadingApp.instance.agentOrchestrator.taskSnapshot.collect {
                        if (::inAppTaskHudBanner.isInitialized) bindBannerState()
                    }
                }
                launch {
                    HeadingApp.instance.taskExecutionStore.stateFlow.collect {
                        if (::inAppTaskHudBanner.isInitialized) bindBannerState()
                    }
                }
                launch {
                    HeadingConversationService.isSessionOn.collect {
                        if (::inAppTaskHudBanner.isInitialized) bindBannerState()
                    }
                }
                launch {
                    HeadingConversationService.isStandby.collect {
                        if (::inAppTaskHudBanner.isInitialized) bindBannerState()
                    }
                }
                launch {
                    HeadingConversationService.conversationState.collect {
                        if (::inAppTaskHudBanner.isInitialized) bindBannerState()
                    }
                }
                launch {
                    CameraCaptureBus.requests.collect {
                        launchCameraCapture()
                    }
                }
            }
        }
    }
}
