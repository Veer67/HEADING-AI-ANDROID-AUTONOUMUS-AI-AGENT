package heading.ai.ztra.ui.home

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.audio.VoskModelManager
import heading.ai.ztra.automation.accessibility.AccessibilityCommandBridge
import heading.ai.ztra.automation.skills.SkillExecutionReport
import heading.ai.ztra.automation.skills.SkillValidationResult
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.background.HeadingConversationService
import heading.ai.ztra.data.memory.BrowserBookmarkEntity
import heading.ai.ztra.data.memory.BrowserHistoryEntity
import heading.ai.ztra.data.preferences.MotionIntensity
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.device.HardwareMetrics
import heading.ai.ztra.mcp.DiscoveredDesktopHost
import heading.ai.ztra.mcp.LanDesktopDiscovery
import heading.ai.ztra.mcp.PairedDesktopDevice
import heading.ai.ztra.network.image.CloudflareImageClient
import heading.ai.ztra.network.provider.ProviderHealth
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.network.provider.ProviderUsageSnapshot
import heading.ai.ztra.security.DiagnosticRedactor
import heading.ai.ztra.ui.compose.HeadingAiApp
import heading.ai.ztra.ui.compose.HeadingAppExtensions
import heading.ai.ztra.ui.compose.PermissionStatusItem
import heading.ai.ztra.ui.voice.VoiceEnrollmentActivity
import heading.ai.ztra.util.PermissionHelper
import heading.ai.ztra.vision.ScreenIntelligenceCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun HeadingComposeContent(activity: MainActivity) {
    val app = HeadingApp.instance
    val prefs = app.preferences
    val refreshTick = activity.uiRefreshTick

    val isSessionActive by HeadingConversationService.isSessionOn.collectAsStateWithLifecycle()
    val isScreenSharing by HeadingConversationService.isScreenSharing.collectAsStateWithLifecycle()
    val conversationState by HeadingConversationService.conversationState.collectAsStateWithLifecycle()
    val audioLevel by HeadingConversationService.audioLevel.collectAsStateWithLifecycle()
    val liveTranscript by HeadingConversationService.liveUserTranscript.collectAsStateWithLifecycle()
    val liveResponse by HeadingConversationService.liveAssistantResponse.collectAsStateWithLifecycle()
    val chatTurns by app.chatRepository.turns.collectAsStateWithLifecycle()
    val connStatus by HeadingConversationService.connectionStatus.collectAsStateWithLifecycle()

    val activeProviderId by ProviderRouter.instance.activeProviderId.collectAsStateWithLifecycle()
    val activeModelId by ProviderRouter.instance.activeModelId.collectAsStateWithLifecycle()
    val providerHealth by ProviderRouter.instance.healthStates.collectAsStateWithLifecycle()
    val usageSnapshots by ProviderRouter.instance.usageSnapshots.collectAsStateWithLifecycle()

    val memories by app.memoryRepository.getAllMemoriesFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val skills by app.memoryDatabase.skillDao().getAllSkillsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val voiceProfiles by app.memoryDatabase.voiceProfileDao().getAllProfilesFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val autoClickerState by app.controlledAutoClicker.state.collectAsStateWithLifecycle()
    val browserSession by app.headingBrowserController.session.collectAsStateWithLifecycle()
    val voskReady by VoskModelManager.isModelReady.collectAsStateWithLifecycle()
    val mcpEnabled by activity.mcpHub.isEnabled.collectAsStateWithLifecycle()
    val mcpActivePin by activity.mcpHub.activePin.collectAsStateWithLifecycle()
    val mcpClients by activity.mcpHub.pairedClients.collectAsStateWithLifecycle()
    val mcpAudit by activity.mcpHub.auditLog.collectAsStateWithLifecycle()
    val mcpServerRunning by activity.mcpHub.isServerRunning.collectAsStateWithLifecycle()
    val mcpServerPort by activity.mcpHub.serverPort.collectAsStateWithLifecycle()
    val agentSnapshot by app.agentOrchestrator.state.collectAsStateWithLifecycle()
    val recentTaskReports by app.taskReportGenerator.recentReports.collectAsStateWithLifecycle()

    val ubuntuConnectionState by app.ubuntuAgentManager.connectionState.collectAsStateWithLifecycle()
    val ubuntuPairedDevices by app.ubuntuAgentManager.pairedDevices.collectAsStateWithLifecycle()
    val ubuntuResources by app.ubuntuAgentManager.resources.collectAsStateWithLifecycle()
    val ubuntuDirectoryListing by app.ubuntuAgentManager.directoryListing.collectAsStateWithLifecycle()
    val ubuntuOpenedFile by app.ubuntuAgentManager.openedFile.collectAsStateWithLifecycle()
    val ubuntuProcesses by app.ubuntuAgentManager.processes.collectAsStateWithLifecycle()
    val ubuntuTerminalHistory by app.ubuntuAgentManager.terminalHistory.collectAsStateWithLifecycle()
    val ubuntuAuditLog by app.ubuntuAgentManager.auditLog.collectAsStateWithLifecycle()
    val ubuntuPendingAction by app.ubuntuAgentManager.pendingAction.collectAsStateWithLifecycle()
    val ubuntuBusy by app.ubuntuAgentManager.busyAction.collectAsStateWithLifecycle()

    var skillDraftValidation by remember { mutableStateOf<SkillValidationResult?>(null) }
    var lastSkillExecutionReport by remember { mutableStateOf<SkillExecutionReport?>(null) }
    var lastVoiceNotice by remember { mutableStateOf("") }
    val toolRecords = remember(refreshTick) { HeadingToolRegistry.inspectAll(activity) }

    var userName by remember(refreshTick) { mutableStateOf(prefs.userName) }
    var selectedVoice by remember(refreshTick) { mutableStateOf(prefs.voice) }
    var selectedLanguage by remember(refreshTick) { mutableStateOf(prefs.language) }
    var selectedPersonality by remember(refreshTick) { mutableStateOf(prefs.personality) }
    var reducedMotion by remember(refreshTick) { mutableStateOf(prefs.reducedMotion) }
    var networkMode by remember(refreshTick) { mutableStateOf(prefs.networkMode) }
    var uiStyle by remember(refreshTick) { mutableStateOf(prefs.uiStyle) }
    var onboardingDone by remember(refreshTick) { mutableStateOf(prefs.onboardingCompleted) }

    val batteryMetrics = remember(refreshTick) { activity.telemetryManager.getBatteryMetrics() }
    val hardwareMetrics = remember(refreshTick) { activity.telemetryManager.getHardwareMetrics() }
    val networkMetrics = remember(refreshTick) { activity.telemetryManager.getNetworkMetrics() }
    val usbDevices = remember(refreshTick) { activity.telemetryManager.getUsbDevices() }
    val activeTaskState = remember(refreshTick) { activity.taskStore.snapshot() }
    val accessibilityEnabled = remember(refreshTick) { PermissionHelper.isAccessibilityServiceEnabled(activity) }
    val notificationsGranted = remember(refreshTick) { PermissionHelper.hasNotificationPermission(activity) }

    val permissionsList = remember(refreshTick, isScreenSharing) {
        buildMainPermissionsList(activity, isScreenSharing)
    }

    val redactedDiagnostics = remember(
        activeProviderId, activeModelId, hardwareMetrics, memories.size,
        mcpEnabled, mcpServerRunning, mcpServerPort, agentSnapshot.status,
        ubuntuConnectionState, providerHealth, usageSnapshots, refreshTick
    ) {
        buildMainRedactedDiagnostics(
            activeProviderId = activeProviderId,
            activeModelId = activeModelId,
            hardwareMetrics = hardwareMetrics,
            memoryCount = memories.size,
            mcpEnabled = mcpEnabled,
            mcpClientCount = mcpClients.size,
            mcpServerRunning = mcpServerRunning,
            mcpServerPort = mcpServerPort,
            agentStatusLabel = agentSnapshot.status.label,
            verifiedReportCount = recentTaskReports.size,
            voskReady = voskReady,
            ubuntuLabel = "${ubuntuConnectionState.status.label} (${ubuntuConnectionState.activeDevice?.name ?: "Unpaired"})",
            ubuntuAuditCount = ubuntuAuditLog.size,
            providerHealth = providerHealth,
            usageSnapshots = usageSnapshots
        )
    }

    val extensions = rememberMainAppExtensions(
        activity = activity,
        isSessionActive = isSessionActive,
        refreshTick = refreshTick
    )

    HeadingAiApp(
        userName = userName,
        isOnline = connStatus.equals("LIVE", ignoreCase = true) ||
            connStatus.equals("CONNECTED", ignoreCase = true) ||
            isSessionActive || networkMetrics.isConnected,
        isSessionActive = isSessionActive,
        isScreenSharing = isScreenSharing,
        hasOrbError = connStatus.contains("ERROR", ignoreCase = true) || connStatus.contains("FAIL", ignoreCase = true),
        conversationState = conversationState,
        audioLevel = audioLevel,
        liveUserTranscript = liveTranscript,
        liveAssistantResponse = liveResponse,
        chatTurns = chatTurns,
        isChatSending = activity.isChatSending,
        pendingAttachmentLabel = activity.pendingAttachmentLabel,
        providers = ProviderRouter.instance.getAllProviders(),
        activeProviderId = activeProviderId,
        activeModelId = activeModelId,
        providerHealthStates = providerHealth,
        maskedKeyProvider = { pid -> prefs.secretStorage.maskedKey(pid) },
        hasKeyProvider = { pid -> prefs.secretStorage.hasProviderApiKey(pid) },
        selectedVoice = selectedVoice,
        selectedLanguage = selectedLanguage,
        selectedPersonality = selectedPersonality,
        ownerVoiceEnabled = prefs.isOwnerVoiceEnabled,
        memories = memories,
        batteryMetrics = batteryMetrics,
        hardwareMetrics = hardwareMetrics,
        networkMetrics = networkMetrics,
        usbDeviceInfo = usbDevices,
        activeTaskState = activeTaskState,
        accessibilityEnabled = accessibilityEnabled,
        notificationsGranted = notificationsGranted,
        mcpEnabled = mcpEnabled,
        mcpLanIp = activity.mcpHub.getLocalLanIp(),
        mcpActivePin = mcpActivePin,
        mcpPairedClients = mcpClients,
        mcpAuditLog = mcpAudit,
        permissionsList = permissionsList,
        redactedDiagnostics = redactedDiagnostics,
        onboardingCompleted = onboardingDone,
        reducedMotion = reducedMotion,
        networkMode = networkMode,
        uiStyle = uiStyle,
        onChangeUiStyle = { style ->
            prefs.uiStyle = style
            uiStyle = style
            activity.lifecycleScope.launch { activity.headingDataStore.saveUiStyle(style) }
            activity.bumpRefreshTick()
        },
        onMicTriggered = { activity.handleMicOrOrbClick() },
        onInterruptVoice = { HeadingConversationService.interruptPlayback() },
        onStopVoiceSession = { if (isSessionActive) activity.viewModel.toggleSession() },
        onStartScreenSharing = { activity.handleScreenShareToggle() },
        onStopScreenSharing = {
            HeadingConversationService.stopScreenCapture()
            activity.updateOrbScreenShare(false)
            Toast.makeText(activity, "Screen Vision Stopped", Toast.LENGTH_SHORT).show()
        },
        onRequestNotifications = { activity.requestNotificationsIfNeeded() },
        onSendMessage = { rawPrompt -> activity.handleChatPromptSubmit(rawPrompt) },
        onClearChat = {
            app.chatRepository.clearHistory()
            Toast.makeText(activity, "Chat history cleared", Toast.LENGTH_SHORT).show()
        },
        onPickPhoto = {
            activity.photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onPickDocument = {
            activity.documentPickerLauncher.launch(arrayOf("application/pdf", "text/*", "*/*"))
        },
        onClearAttachment = { activity.clearPendingAttachment() },
        onSelectProvider = { providerId, modelId ->
            ProviderRouter.instance.setActiveProvider(providerId, modelId, prefs)
            Toast.makeText(activity, "Active Engine: $providerId ($modelId)", Toast.LENGTH_SHORT).show()
        },
        onSaveProviderKey = { providerId, key ->
            prefs.setProviderApiKey(providerId, key)
            activity.bumpRefreshTick()
            Toast.makeText(activity, "Encrypted $providerId API key saved in Keystore", Toast.LENGTH_SHORT).show()
        },
        onClearProviderKey = { providerId ->
            prefs.clearProviderApiKey(providerId)
            activity.bumpRefreshTick()
            Toast.makeText(activity, "Cleared $providerId API key", Toast.LENGTH_SHORT).show()
        },
        onTestProvider = { providerId ->
            ProviderRouter.instance.testConnection(providerId, prefs.getProviderApiKey(providerId), prefs.networkMode)
        },
        onSaveVoiceProfile = { name, voice, language, personality ->
            prefs.userName = name
            prefs.voice = voice
            prefs.language = language
            prefs.personality = personality
            userName = name
            selectedVoice = voice
            selectedLanguage = language
            selectedPersonality = personality
            activity.viewModel.refreshSettings()
            HeadingConversationService.refreshActiveSessionAfterSettingsSave()
        },
        onChangeLanguage = { language ->
            prefs.language = language
            selectedLanguage = language
            activity.viewModel.refreshSettings()
            HeadingConversationService.refreshActiveSessionAfterSettingsSave()
        },
        onOpenVoiceEnrollment = { activity.startActivity(Intent(activity, VoiceEnrollmentActivity::class.java)) },
        onSearchMemories = { },
        onAddMemory = { fact -> app.memoryManager.rememberFact(fact) },
        onDeleteMemory = { id -> activity.lifecycleScope.launch(Dispatchers.IO) { app.memoryRepository.deleteMemoryById(id) } },
        onExportMemoriesJson = { app.memoryManager.exportRedactedMemoriesJson() },
        onClearAllMemories = { activity.lifecycleScope.launch(Dispatchers.IO) { app.memoryRepository.clearAll() } },
        onResumeTask = {
            activity.taskStore.startOrResume("Resume active task", allowNeedsUserResume = true)
            activity.bumpRefreshTick()
            Toast.makeText(activity, "Task resumed", Toast.LENGTH_SHORT).show()
        },
        onCancelTask = {
            activity.taskStore.cancel()
            activity.bumpRefreshTick()
            Toast.makeText(activity, "Task cancelled", Toast.LENGTH_SHORT).show()
        },
        onOpenAccessibilitySettings = { PermissionHelper.openAccessibilitySettings(activity) },
        onMeasurePing = { activity.telemetryManager.measurePingLatency() },
        onToggleMcpEnabled = { enabled -> activity.mcpHub.setEnabled(enabled) },
        onGenerateMcpPin = {
            if (!activity.mcpHub.isServerRunning.value) {
                activity.mcpHub.enableAndStartServer()
            }
            activity.mcpHub.generatePairingPin()
            activity.bumpRefreshTick()
        },
        onRevokeMcpClient = { clientId -> activity.mcpHub.revokeClient(clientId) },
        onToggleReducedMotion = { enabled ->
            prefs.motionIntensity = if (enabled) MotionIntensity.LOW else MotionIntensity.BALANCED
            reducedMotion = prefs.reducedMotion
            activity.lifecycleScope.launch {
                activity.headingDataStore.saveReducedMotion(enabled)
                activity.headingDataStore.saveMotionIntensity(prefs.motionIntensity)
            }
            activity.bumpRefreshTick()
        },
        onChangeNetworkMode = { mode ->
            prefs.networkMode = mode
            networkMode = mode
            activity.lifecycleScope.launch { activity.headingDataStore.saveNetworkMode(mode) }
            activity.bumpRefreshTick()
            app.ubuntuAgentManager.syncDevicesFromStorage()
            activity.lifecycleScope.launch { app.ubuntuAgentManager.refreshConnectionNow() }
        },
        onCompleteOnboarding = {
            prefs.onboardingCompleted = true
            onboardingDone = true
        },
        onGrantMicFromOnboarding = {
            prefs.onboardingCompleted = true
            onboardingDone = true
            if (!PermissionHelper.hasRecordAudioPermission(activity)) {
                activity.requestAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onLaunchUrl = { url -> activity.launchExternalUrl(url) },
        toolRecords = toolRecords,
        autoClickerState = autoClickerState,
        browserSession = browserSession,
        onEmergencyStopAutoClicker = {
            app.controlledAutoClicker.emergencyStop()
            Toast.makeText(activity, "Auto-Clicker emergency stopped", Toast.LENGTH_SHORT).show()
        },
        onResumeBrowserHandoff = { app.headingBrowserController.clearUserHandoff() },
        skills = skills,
        skillDraftValidation = skillDraftValidation,
        lastSkillExecutionReport = lastSkillExecutionReport,
        onGenerateSkillDraft = { goal -> skillDraftValidation = app.skillManager.generateDraftFromNaturalLanguage(goal) },
        onSaveSkillMarkdown = { markdown, note ->
            activity.saveSkillMarkdownAsync(markdown, note) { skillDraftValidation = null }
        },
        onDiscardSkillDraft = { skillDraftValidation = null },
        onToggleSkillEnabled = { slug, enabled ->
            activity.lifecycleScope.launch(Dispatchers.IO) { app.skillManager.toggleSkillEnabled(slug, enabled) }
        },
        onRunSkill = { slug ->
            activity.runSkillAsync(slug) { report -> lastSkillExecutionReport = report }
        },
        onDuplicateSkill = { slug, newName ->
            activity.lifecycleScope.launch(Dispatchers.IO) { app.skillManager.duplicateSkill(slug, newName) }
        },
        onDeleteSkill = { slug ->
            activity.lifecycleScope.launch(Dispatchers.IO) { app.skillManager.deleteSkill(slug, userConfirmed = true) }
        },
        onLoadSkillVersions = { slug -> app.skillManager.getVersionHistory(slug) },
        onRestoreSkillVersion = { slug, vid ->
            activity.lifecycleScope.launch(Dispatchers.IO) { app.skillManager.restoreSkillVersion(slug, vid) }
        },
        voiceProfiles = voiceProfiles,
        activeVoiceProfileId = selectedVoice,
        onDeviceSpeechAvailable = app.voiceLibraryManager.isOnDeviceSpeechRecognizerAvailable(),
        voskReady = voskReady,
        elevenLabsConfigured = prefs.secretStorage.hasProviderApiKey("elevenlabs"),
        elevenLabsMaskedKey = prefs.secretStorage.maskedKey("elevenlabs"),
        lastVoiceNotice = lastVoiceNotice,
        onSelectVoiceProfile = { profile ->
            activity.selectVoiceProfileAsync(profile) { notice, newVoice ->
                lastVoiceNotice = notice
                if (newVoice != null) selectedVoice = newVoice
            }
        },
        onDeleteVoiceProfile = { profileId ->
            activity.lifecycleScope.launch(Dispatchers.IO) { app.voiceLibraryManager.deleteVoiceProfile(profileId) }
        },
        ubuntuConnectionState = ubuntuConnectionState,
        ubuntuPairedDevices = ubuntuPairedDevices,
        ubuntuResources = ubuntuResources,
        ubuntuDirectoryListing = ubuntuDirectoryListing,
        ubuntuOpenedFile = ubuntuOpenedFile,
        ubuntuProcesses = ubuntuProcesses,
        ubuntuTerminalHistory = ubuntuTerminalHistory,
        ubuntuAuditLog = ubuntuAuditLog,
        ubuntuPendingAction = ubuntuPendingAction,
        ubuntuBusy = ubuntuBusy,
        onPairUbuntuHost = { url, pin -> activity.pairUbuntuHostAsync(url, pin) },
        onSelectUbuntuDevice = { id -> app.ubuntuAgentManager.selectDevice(id) },
        onRevokeUbuntuDevice = { id -> activity.revokeUbuntuDeviceAsync(id) },
        onRefreshUbuntuConnection = { activity.lifecycleScope.launch { app.ubuntuAgentManager.refreshConnectionNow() } },
        onRefreshUbuntuResources = { activity.refreshUbuntuResourcesAsync() },
        onBrowseUbuntuDirectory = { path -> activity.browseUbuntuDirAsync(path) },
        onReadUbuntuFile = { path -> activity.readUbuntuFileAsync(path) },
        onWriteUbuntuFile = { path, content -> app.ubuntuAgentManager.requestWriteFile(path, content) },
        onDeleteUbuntuFile = { path -> app.ubuntuAgentManager.requestDeleteFile(path) },
        onExecuteUbuntuCommand = { cmd -> activity.executeUbuntuCmdAsync(cmd) },
        onRefreshUbuntuProcesses = { query -> activity.refreshUbuntuProcessesAsync(query) },
        onSignalUbuntuProcess = { proc, signal -> app.ubuntuAgentManager.requestManageProcess(proc, signal) },
        onApproveUbuntuAction = { app.ubuntuAgentManager.approvePendingAction() },
        onDenyUbuntuAction = { app.ubuntuAgentManager.denyPendingAction() },
        showSplash = true,
        extensions = extensions
    )
}

@Composable
internal fun rememberMainAppExtensions(
    activity: MainActivity,
    isSessionActive: Boolean,
    refreshTick: Int
): HeadingAppExtensions {
    val app = HeadingApp.instance
    val prefs = app.preferences

    val chatSessions by app.chatRepository.sessions.collectAsStateWithLifecycle()
    val activeSessionId by app.chatRepository.activeSessionId.collectAsStateWithLifecycle()
    val disabledProviders by ProviderRouter.instance.disabledProviderIds.collectAsStateWithLifecycle()
    val usageSnapshots by ProviderRouter.instance.usageSnapshots.collectAsStateWithLifecycle()
    val proxyConfig by ProviderRouter.instance.proxyConfig.collectAsStateWithLifecycle()
    val mcpServerRunning by activity.mcpHub.isServerRunning.collectAsStateWithLifecycle()
    val mcpServerPort by activity.mcpHub.serverPort.collectAsStateWithLifecycle()
    val mcpActivePin by activity.mcpHub.activePin.collectAsStateWithLifecycle()
    val agentSnapshot by app.agentOrchestrator.state.collectAsStateWithLifecycle()
    val pendingConfirmation by app.userConfirmationManager.pendingConfirmation.collectAsStateWithLifecycle()
    val recentTaskReports by app.taskReportGenerator.recentReports.collectAsStateWithLifecycle()
    val isTtsSpeaking by app.voiceEngineCoordinator.isSpeaking.collectAsStateWithLifecycle()
    val elQuotaSummary by app.voiceEngineCoordinator.elevenLabsQuotaSummary.collectAsStateWithLifecycle()
    val elSubscription by app.voiceEngineCoordinator.elevenLabsSubscription.collectAsStateWithLifecycle()
    val elLastCharsCharged by app.voiceEngineCoordinator.lastElevenLabsCharsCharged.collectAsStateWithLifecycle()
    val elAccountVoices by app.voiceEngineCoordinator.elevenLabsVoices.collectAsStateWithLifecycle()
    val pointerState by app.pointerOverlayController.state.collectAsStateWithLifecycle()
    val bridgeStatus by AccessibilityCommandBridge.status.collectAsStateWithLifecycle()
    val bgTasks by app.backgroundTaskManager.tasks.collectAsStateWithLifecycle()
    val localModels by app.localModelManager.modelsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val localDownloadEvent by app.localModelManager.downloadEvent.collectAsStateWithLifecycle()
    val loadedLocalState by app.liteRtLmProvider.loadedState.collectAsStateWithLifecycle()
    val browserBookmarks by app.memoryDatabase.browserBookmarkDao().getAllFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val browserHistory by app.memoryDatabase.browserHistoryDao().getRecentFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val termuxStatus by app.termuxBridgeManager.status.collectAsStateWithLifecycle()
    val capabilityProfile = remember(refreshTick) { app.deviceCapabilityManager.inspect() }
    var cfNeuronsToday by remember { mutableStateOf(0L) }
    LaunchedEffect(refreshTick) {
        cfNeuronsToday = app.cloudflareImageClient.getNeuronsUsedLast24Hours()
    }

    var ttsRate by remember(refreshTick) { mutableStateOf(prefs.ttsSpeechRate) }
    var ttsPitch by remember(refreshTick) { mutableStateOf(prefs.ttsPitch) }
    var preferredSttProvider by remember(refreshTick) { mutableStateOf(prefs.preferredSttProvider) }
    var preferredTtsProvider by remember(refreshTick) { mutableStateOf(prefs.preferredTtsProvider) }
    var elevenLabsModelId by remember(refreshTick) { mutableStateOf(prefs.elevenLabsModelId) }
    var elevenLabsVoiceId by remember(refreshTick) { mutableStateOf(prefs.elevenLabsVoiceId) }
    var wakeWordEnabled by remember(refreshTick) { mutableStateOf(prefs.wakeWordEnabled) }
    var memoryRetentionDays by remember(refreshTick) { mutableStateOf(prefs.memoryRetentionDays) }
    var autoPlayTts by remember(refreshTick) { mutableStateOf(prefs.autoPlayTtsResponses) }
    var cursorEnabled by remember(refreshTick) { mutableStateOf(prefs.automationCursorEnabled) }
    var cursorUseA11yOverlay by remember(refreshTick) { mutableStateOf(prefs.cursorUseAccessibilityOverlay) }
    var a11yExplained by remember(refreshTick) { mutableStateOf(prefs.accessibilityConsentExplained) }
    var shareRequireConfirm by remember(refreshTick) { mutableStateOf(prefs.shareRequireConfirmation) }
    var shareAllowMulti by remember(refreshTick) { mutableStateOf(prefs.shareAllowMultipleFiles) }
    var motionIntensity by remember(refreshTick) { mutableStateOf(prefs.motionIntensity) }
    var useLegacyWebView by remember(refreshTick) { mutableStateOf(!prefs.useComposeUi) }
    var activeSpeakingTurnId by remember { mutableStateOf<String?>(null) }
    var discoveredDesktopHosts by remember { mutableStateOf<List<DiscoveredDesktopHost>>(emptyList()) }
    var isScanningLanDesktops by remember { mutableStateOf(false) }

    val taskHistoryList = remember(refreshTick) { activity.taskStore.getTaskHistory() }
    val hwCapabilities = remember(refreshTick) { app.hardwareCapabilityRegistry.inspectCapabilities() }
    val overlayGranted = remember(refreshTick) { PermissionHelper.hasOverlayPermission(activity) }

    LaunchedEffect(isTtsSpeaking) {
        if (!isTtsSpeaking) activeSpeakingTurnId = null
    }

    val baseExtensions = HeadingAppExtensions(
        chatSessions = chatSessions,
        activeChatSessionId = activeSessionId,
        onNewConversation = {
            activity.cancelActiveChatJob()
            app.chatRepository.startNewConversation()
            Toast.makeText(activity, "Started new conversation", Toast.LENGTH_SHORT).show()
        },
        onSwitchChatSession = { id ->
            activity.cancelActiveChatJob()
            app.chatRepository.switchSession(id)
        },
        onStopGeneratingChat = {
            activity.cancelActiveChatJob()
            Toast.makeText(activity, "Generation stopped", Toast.LENGTH_SHORT).show()
        },
        taskHistory = taskHistoryList,
        onClearTaskHistory = {
            activity.taskStore.clearTaskHistory()
            activity.bumpRefreshTick()
        },
        ttsSpeechRate = ttsRate,
        ttsPitch = ttsPitch,
        onUpdateTtsParams = { rate, pitch ->
            prefs.ttsSpeechRate = rate
            prefs.ttsPitch = pitch
            ttsRate = rate
            ttsPitch = pitch
            activity.lifecycleScope.launch { activity.headingDataStore.saveTtsParams(rate, pitch) }
            HeadingConversationService.refreshActiveSessionAfterSettingsSave()
        },
        onStopVoiceSessionExplicit = {
            if (isSessionActive) activity.viewModel.toggleSession()
        },
        disabledProviderIds = disabledProviders,
        providerUsageSnapshots = usageSnapshots,
        onToggleProviderEnabled = { pid, enabled ->
            ProviderRouter.instance.setProviderEnabled(pid, enabled, prefs)
            activity.lifecycleScope.launch {
                activity.headingDataStore.saveDisabledProviders(ProviderRouter.instance.disabledProviderIds.value)
            }
            activity.bumpRefreshTick()
        },
        onUpdateMemory = { memory, newText, newCategory ->
            activity.lifecycleScope.launch(Dispatchers.IO) {
                app.memoryRepository.updateMemory(
                    memory.copy(rawText = newText, value = newText, key = newText.take(30).trim(), category = newCategory)
                )
            }
        },
        lastInspectedPdf = activity.lastInspectedPdf,
        onClearInspectedPdf = { activity.lastInspectedPdf = null },
        preferredSttProvider = preferredSttProvider,
        preferredTtsProvider = preferredTtsProvider,
        wakeWordEnabled = wakeWordEnabled,
        voiceCapabilitySummary = app.voiceEngineCoordinator.inspectCapabilities().let { cap ->
            "${cap.activeSttProvider} • ${cap.activeTtsProvider} • Audio: ${cap.activeRoute.name}"
        },
        onChangeSttProvider = { id ->
            prefs.preferredSttProvider = id
            preferredSttProvider = id
            activity.bumpRefreshTick()
        },
        onChangeTtsProvider = { id ->
            prefs.preferredTtsProvider = id
            preferredTtsProvider = id
            activity.bumpRefreshTick()
        },
        onToggleWakeWord = { enabled ->
            prefs.wakeWordEnabled = enabled
            wakeWordEnabled = enabled
            activity.bumpRefreshTick()
        },
        memoryRetentionDays = memoryRetentionDays,
        onChangeMemoryRetentionDays = { days ->
            app.memoryManager.setRetentionDays(days)
            memoryRetentionDays = app.memoryManager.getRetentionDays()
            activity.bumpRefreshTick()
        },
        onPurgeExpiredMemories = {
            val removed = withContext(Dispatchers.IO) { app.memoryManager.purgeExpiredMemories() }
            activity.bumpRefreshTick()
            removed
        },
        onInspectActiveScreen = {
            val snap = ScreenIntelligenceCoordinator.getInstance().inspectCurrentContext(runOcrIfSharing = true)
            snap.summaryText to snap.suggestedFollowUps
        },
        agentSnapshot = agentSnapshot,
        pendingConfirmation = pendingConfirmation,
        recentTaskReports = recentTaskReports,
        onApprovePendingAction = { _ -> app.userConfirmationManager.respond(true) },
        onDenyPendingAction = { _ -> app.userConfirmationManager.respond(false) },
        onPauseAgent = { app.agentOrchestrator.pause() },
        onResumeAgent = { app.agentOrchestrator.resume() },
        onCancelAgent = { app.agentOrchestrator.cancel() },
        mcpServerRunning = mcpServerRunning,
        mcpServerPort = mcpServerPort,
        mcpLanIp = activity.mcpHub.getLocalLanIp(),
        mcpActivePin = mcpActivePin,
        discoveredDesktopHosts = discoveredDesktopHosts,
        isScanningLanDesktops = isScanningLanDesktops,
        onScanLanDesktops = {
            if (prefs.networkMode == NetworkMode.OFFLINE_ONLY) {
                Toast.makeText(activity, "Offline-Only Mode blocks LAN scanning. Switch to Online or LAN mode.", Toast.LENGTH_SHORT).show()
            } else if (!isScanningLanDesktops) {
                isScanningLanDesktops = true
                activity.lifecycleScope.launch {
                    val found = withContext(Dispatchers.IO) {
                        LanDesktopDiscovery.discoverLocalHosts(activity, prefs.networkMode)
                    }
                    discoveredDesktopHosts = found
                    isScanningLanDesktops = false
                    Toast.makeText(
                        activity,
                        if (found.isEmpty()) "No HEADING Desktop hosts found on Wi-Fi LAN" else "Found ${found.size} HEADING Desktop host(s)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        },
        onPairDesktopPayload = { rawPayload ->
            val parsed = LanDesktopDiscovery.parsePairingPayload(rawPayload)
            if (parsed == null) {
                Toast.makeText(activity, "Invalid pairing URI/JSON. Use heading-pair://v1?url=...&pin=...", Toast.LENGTH_SHORT).show()
                false
            } else if (parsed.pin.length == 6) {
                activity.pairUbuntuHostAsync(parsed.url, parsed.pin)
                true
            } else {
                Toast.makeText(activity, "Loaded URL ${parsed.url}. Enter its 6-digit PIN to pair.", Toast.LENGTH_SHORT).show()
                false
            }
        },
        mcpRemoteConfigSnippet = activity.mcpHub.buildMcpRemoteConfigSnippet(),
        mcpClaudeCodeCommand = activity.mcpHub.buildClaudeCodeCommand(),
        onGenerateMobilePairPin = {
            if (!activity.mcpHub.isServerRunning.value) {
                activity.mcpHub.enableAndStartServer()
            }
            val pin = activity.mcpHub.generatePairingPin()
            activity.bumpRefreshTick()
            Toast.makeText(activity, "Phone PIN ${pin.pin} ready for Windows/Ubuntu app", Toast.LENGTH_SHORT).show()
        },
        onStartMcpServer = {
            activity.mcpHub.setEnabled(true)
            activity.mcpHub.startServer()
            activity.bumpRefreshTick()
        },
        onStopMcpServer = {
            activity.mcpHub.stopServer()
            activity.bumpRefreshTick()
        },
        onUpdateMcpClientScopes = { clientId, scopes ->
            activity.mcpHub.updateClientScopes(clientId, scopes)
            activity.bumpRefreshTick()
        },
        onToggleFavoriteSession = { sessionId -> app.chatRepository.toggleFavoriteSession(sessionId) },
        onDeleteChatSession = { sessionId ->
            activity.cancelActiveChatJob()
            app.chatRepository.deleteSession(sessionId)
            Toast.makeText(activity, "Conversation deleted", Toast.LENGTH_SHORT).show()
        },
        onDeleteChatTurn = { turnId -> app.chatRepository.deleteTurn(turnId) },
        onClearAllChatSessions = {
            activity.cancelActiveChatJob()
            app.chatRepository.clearAllSessions()
            Toast.makeText(activity, "All conversations cleared", Toast.LENGTH_SHORT).show()
        },
        autoPlayTts = autoPlayTts,
        onToggleAutoPlayTts = { enabled ->
            prefs.autoPlayTtsResponses = enabled
            autoPlayTts = enabled
            activity.bumpRefreshTick()
        },
        isTtsSpeaking = isTtsSpeaking,
        activeSpeakingTurnId = activeSpeakingTurnId,
        onTestVoice = { sampleText, onResult ->
            var lastStatus = ""
            val ok = app.voiceEngineCoordinator.speakResponse(
                text = sampleText,
                onStatus = { status -> lastStatus = status }
            )
            if (ok) onResult(true, lastStatus.ifBlank { "Playing voice sample." })
            else onResult(false, "TTS engine is still initializing or unavailable on this device.")
        },
        onPlayChatTurnTts = { turnId, text ->
            if (isTtsSpeaking && activeSpeakingTurnId == turnId) {
                app.voiceEngineCoordinator.interruptAllPlayback()
                activeSpeakingTurnId = null
            } else {
                activeSpeakingTurnId = turnId
                val ok = app.voiceEngineCoordinator.speakResponse(
                    text = text,
                    onCompleted = {
                        activity.runOnUiThread { if (activeSpeakingTurnId == turnId) activeSpeakingTurnId = null }
                    }
                )
                if (!ok) {
                    activeSpeakingTurnId = null
                    Toast.makeText(activity, "TTS engine unavailable on this device", Toast.LENGTH_SHORT).show()
                }
            }
        },
        onStopTtsPlayback = {
            app.voiceEngineCoordinator.interruptAllPlayback()
            activeSpeakingTurnId = null
        },
        cursorEnabled = cursorEnabled,
        cursorUseAccessibilityOverlay = cursorUseA11yOverlay,
        overlayPermissionGranted = overlayGranted,
        cursorPositionLabel = pointerState.lastActionNote.ifBlank { "Pointer at (${pointerState.x.toInt()}, ${pointerState.y.toInt()})" },
        onToggleCursorEnabled = { enabled ->
            prefs.automationCursorEnabled = enabled
            cursorEnabled = enabled
            app.pointerOverlayController.setCursorEnabled(enabled)
            activity.bumpRefreshTick()
        },
        onToggleCursorOverlayMode = { useA11y ->
            prefs.cursorUseAccessibilityOverlay = useA11y
            cursorUseA11yOverlay = useA11y
            activity.bumpRefreshTick()
        },
        onRequestOverlayPermission = {
            PermissionHelper.requestOverlayPermission(activity)
        },
        onCenterTestCursor = {
            if (!cursorEnabled) {
                prefs.automationCursorEnabled = true
                cursorEnabled = true
                app.pointerOverlayController.setCursorEnabled(true)
            }
            val dm = activity.resources.displayMetrics
            app.pointerOverlayController.showPointer(dm.widthPixels * 0.5f, dm.heightPixels * 0.45f, "CURSOR")
            activity.bumpRefreshTick()
        },
        onHideCursor = {
            app.pointerOverlayController.hidePointer()
        },
        accessibilityBridgeStatus = bridgeStatus,
        accessibilityConsentExplained = a11yExplained,
        onMarkAccessibilityExplained = {
            prefs.accessibilityConsentExplained = true
            a11yExplained = true
            activity.bumpRefreshTick()
        },
        backgroundTasks = bgTasks,
        onQueueBackgroundTask = { title, taskType, delaySeconds, timed ->
            val created = if (timed && delaySeconds > 0L) {
                app.backgroundTaskManager.scheduleTimedTask(
                    title = title,
                    taskType = taskType,
                    triggerDelayMs = delaySeconds * 1000L
                )
            } else {
                app.backgroundTaskManager.enqueueWorkManagerTask(
                    title = title,
                    taskType = taskType,
                    delaySeconds = delaySeconds
                )
            }
            Toast.makeText(activity, "${created.scheduler}: ${created.summary}", Toast.LENGTH_SHORT).show()
        },
        onCancelBackgroundTask = { taskId ->
            app.backgroundTaskManager.cancelBackgroundTask(taskId)
            Toast.makeText(activity, "Cancelled background task $taskId", Toast.LENGTH_SHORT).show()
        },
        onClearCompletedBackgroundTasks = {
            val removed = app.backgroundTaskManager.clearCompletedOrCancelled()
            Toast.makeText(activity, "Cleared $removed completed/cancelled tasks", Toast.LENGTH_SHORT).show()
        },
        shareRequireConfirmation = shareRequireConfirm,
        shareAllowMultipleFiles = shareAllowMulti,
        shareProviderAuthority = app.fileShareManager.getFileProviderAuthority(),
        onToggleShareRequireConfirmation = { enabled ->
            prefs.shareRequireConfirmation = enabled
            shareRequireConfirm = enabled
            activity.bumpRefreshTick()
        },
        onToggleShareAllowMultiple = { enabled ->
            prefs.shareAllowMultipleFiles = enabled
            shareAllowMulti = enabled
            activity.bumpRefreshTick()
        },
        onShareSampleExport = {
            val res = app.fileShareManager.launchShareSheet(
                generatedFileName = "heading_ai_session_summary.txt",
                generatedContent = buildMainRedactedDiagnostics(
                    activeProviderId = ProviderRouter.instance.activeProviderId.value,
                    activeModelId = ProviderRouter.instance.activeModelId.value,
                    hardwareMetrics = activity.telemetryManager.getHardwareMetrics(),
                    memoryCount = 0,
                    mcpEnabled = activity.mcpHub.isEnabled.value,
                    mcpClientCount = activity.mcpHub.pairedClients.value.size,
                    mcpServerRunning = activity.mcpHub.isServerRunning.value,
                    mcpServerPort = activity.mcpHub.serverPort.value,
                    agentStatusLabel = app.agentOrchestrator.state.value.status.label,
                    verifiedReportCount = app.taskReportGenerator.recentReports.value.size,
                    voskReady = VoskModelManager.isModelReady.value,
                    ubuntuLabel = app.ubuntuAgentManager.connectionState.value.status.label,
                    ubuntuAuditCount = app.ubuntuAgentManager.auditLog.value.size,
                    providerHealth = ProviderRouter.instance.healthStates.value,
                    usageSnapshots = ProviderRouter.instance.usageSnapshots.value
                ),
                subject = "HEADING AI Diagnostic Export"
            )
            Toast.makeText(activity, res.message, Toast.LENGTH_SHORT).show()
        },
        hardwareCapabilityReport = hwCapabilities,
        onRequestWriteSettingsPermission = {
            PermissionHelper.requestWriteSettings(activity)
        },
        onCaptureCamera = { activity.launchCameraCapture() },
        cameraPermissionGranted = PermissionHelper.hasCameraPermission(activity),
        quickToolsCount = heading.ai.ztra.automation.tools.HeadingToolRegistry.getDynamicToolCount(),
        onQuickRunToolInChat = { toolId ->
            if (toolId == "capture_camera_photo") {
                activity.launchCameraCapture()
                "Camera capture triggered"
            } else {
                val res = app.toolExecutor.execute(
                    toolId = toolId,
                    args = org.json.JSONObject(),
                    taskId = "compose-chat-tool-${System.currentTimeMillis()}",
                    allowInteractiveConfirmation = true
                )
                val summary = res.outputSummary.ifBlank { res.error }
                val evidence = if (res.evidence.isNotBlank()) "\nEvidence: ${res.evidence}" else ""
                app.chatRepository.addTurn("Run tool: $toolId", "$summary$evidence")
                summary
            }
        },
        motionIntensity = motionIntensity,
        onChangeMotionIntensity = { intensity ->
            prefs.motionIntensity = intensity
            motionIntensity = intensity
            activity.lifecycleScope.launch {
                activity.headingDataStore.saveMotionIntensity(intensity)
                activity.headingDataStore.saveReducedMotion(intensity == MotionIntensity.LOW)
            }
            activity.bumpRefreshTick()
        },
        useLegacyWebViewHud = useLegacyWebView,
        onToggleLegacyWebViewHud = { legacy ->
            prefs.useComposeUi = !legacy
            useLegacyWebView = legacy
            activity.bumpRefreshTick()
            activity.checkUiEngineState()
        },
        onEnrollElevenLabsClone = { displayName, sampleFile, durationSec, consentConfirmed ->
            withContext(Dispatchers.IO) {
                app.voiceLibraryManager.enrollConsentedElevenLabsVoice(
                    displayName = displayName,
                    sampleFile = sampleFile,
                    durationSec = durationSec,
                    explicitConsentConfirmed = consentConfirmed,
                    languageTag = prefs.language
                ).map { it.displayName }
            }
        },
        onOwnerProfileChanged = { activity.bumpRefreshTick() },
        proxyConfig = proxyConfig,
        onSaveProxyConfig = { enabled, baseUrl, token ->
            ProviderRouter.instance.updateProxyConfig(prefs, enabled, baseUrl, token).map { saved ->
                activity.bumpRefreshTick()
                if (saved.isActive) "Saved HTTPS proxy (${saved.proxyBaseUrl})"
                else "Proxy config saved (Direct BYOK active)"
            }
        },
        onClearProxyConfig = {
            ProviderRouter.instance.clearProxyConfig(prefs)
            activity.bumpRefreshTick()
        },
        elevenLabsModelId = elevenLabsModelId,
        onChangeElevenLabsModel = { modelId ->
            prefs.elevenLabsModelId = modelId
            elevenLabsModelId = modelId
            activity.bumpRefreshTick()
        },
        elevenLabsConfigured = prefs.secretStorage.hasProviderApiKey("elevenlabs"),
        elevenLabsMaskedKey = prefs.secretStorage.maskedKey("elevenlabs"),
        elevenLabsVoiceId = elevenLabsVoiceId,
        elevenLabsQuotaLabel = elQuotaSummary.orEmpty(),
        elevenLabsTier = elSubscription?.tier.orEmpty(),
        elevenLabsCreditsUsed = elSubscription?.characterCount ?: 0,
        elevenLabsCreditsLimit = elSubscription?.characterLimit ?: 0,
        elevenLabsLastCharsCharged = elLastCharsCharged,
        elevenLabsAccountVoices = elAccountVoices,
        onRefreshElevenLabsQuota = {
            app.voiceEngineCoordinator.refreshElevenLabsQuota().fold(
                onSuccess = { it.statusNote },
                onFailure = { it.message ?: "Unable to fetch quota" }
            )
        },
        onSaveElevenLabsApiKey = { key ->
            app.voiceEngineCoordinator.saveElevenLabsApiKey(key)
            activity.bumpRefreshTick()
        },
        onClearElevenLabsApiKey = {
            app.voiceEngineCoordinator.clearElevenLabsApiKey()
            activity.bumpRefreshTick()
        },
        onSetElevenLabsVoiceId = { voiceId ->
            app.voiceEngineCoordinator.setElevenLabsVoiceId(voiceId)
            elevenLabsVoiceId = prefs.elevenLabsVoiceId
            activity.bumpRefreshTick()
        },
        onLookupElevenLabsVoice = { voiceId ->
            app.voiceEngineCoordinator.lookupAndSelectElevenLabsVoice(voiceId).also {
                elevenLabsVoiceId = prefs.elevenLabsVoiceId
                activity.bumpRefreshTick()
            }
        },
        onLoadElevenLabsVoices = {
            app.voiceEngineCoordinator.listElevenLabsVoices()
        },
        onPlayElevenLabsPreviewUrl = { url ->
            app.voiceEngineCoordinator.playFreeVoicePreview(url)
        },
        deviceCapabilityProfile = capabilityProfile,
        localModels = localModels,
        localModelDownloadEvent = localDownloadEvent,
        loadedLocalModelState = loadedLocalState,
        onStartModelDownload = { modelId -> app.localModelManager.startDownload(modelId) },
        onCancelModelDownload = { modelId -> app.localModelManager.cancelDownload(modelId) },
        onLoadLocalModel = { entity ->
            activity.lifecycleScope.launch {
                val res = app.liteRtLmProvider.loadModel(entity)
                res.fold(
                    onSuccess = { st ->
                        app.localModelManager.markModelLoaded(st.modelId, st.backendLabel)
                        Toast.makeText(activity, st.statusNote, Toast.LENGTH_SHORT).show()
                    },
                    onFailure = { err ->
                        Toast.makeText(activity, err.message ?: "Failed to load local model", Toast.LENGTH_LONG).show()
                    }
                )
            }
        },
        onUnloadLocalModel = {
            activity.lifecycleScope.launch {
                app.liteRtLmProvider.unloadModel()
                app.localModelManager.markModelLoaded(null)
                Toast.makeText(activity, "On-device model unloaded", Toast.LENGTH_SHORT).show()
            }
        },
        onDeleteLocalModel = { modelId ->
            activity.lifecycleScope.launch {
                if (app.liteRtLmProvider.loadedState.value.modelId == modelId) {
                    app.liteRtLmProvider.unloadModel()
                }
                app.localModelManager.deleteLocalModel(modelId)
            }
        },
        onImportLocalModelFile = {
            activity.offlineModelPickerLauncher.launch(arrayOf("*/*"))
        },
        browserController = app.headingBrowserController,
        browserBookmarks = browserBookmarks,
        browserHistory = browserHistory,
        onRecordBrowserHistory = { url, title ->
            activity.lifecycleScope.launch(Dispatchers.IO) {
                app.memoryDatabase.browserHistoryDao().insert(
                    BrowserHistoryEntity(url = url, title = title)
                )
            }
        },
        onToggleBrowserBookmark = { url, title ->
            activity.lifecycleScope.launch(Dispatchers.IO) {
                val dao = app.memoryDatabase.browserBookmarkDao()
                val existing = dao.getAll().firstOrNull { it.url.equals(url, ignoreCase = true) }
                if (existing != null) {
                    dao.deleteById(existing.id)
                } else {
                    dao.insert(BrowserBookmarkEntity(url = url, title = title))
                }
            }
        },
        onDeleteBrowserBookmark = { id ->
            activity.lifecycleScope.launch(Dispatchers.IO) {
                app.memoryDatabase.browserBookmarkDao().deleteById(id)
            }
        },
        onClearBrowserHistory = {
            activity.lifecycleScope.launch(Dispatchers.IO) {
                app.memoryDatabase.browserHistoryDao().clearAll()
            }
        },
        cfHasCredentials = app.cloudflareImageClient.hasCredentials(),
        cfMaskedAccountId = prefs.secretStorage.maskedKey(CloudflareImageClient.KEY_ACCOUNT_ID),
        cfMaskedToken = prefs.secretStorage.maskedKey(CloudflareImageClient.KEY_API_TOKEN),
        cfNeuronsUsedToday = cfNeuronsToday,
        onSaveCloudflareCredentials = { accountId, token ->
            app.cloudflareImageClient.saveCredentials(accountId, token)
            activity.bumpRefreshTick()
        },
        onClearCloudflareCredentials = {
            app.cloudflareImageClient.clearCredentials()
            activity.bumpRefreshTick()
        },
        onGenerateCloudflareImage = { prompt, negPrompt, modelId, w, h, steps ->
            val result = app.cloudflareImageClient.generateImage(
                prompt = prompt,
                negativePrompt = negPrompt,
                modelId = modelId,
                width = w,
                height = h,
                steps = steps
            )
            activity.bumpRefreshTick()
            result
        },
        onSaveGeneratedImageToGallery = { path ->
            app.cloudflareImageClient.saveToGallery(path).fold(
                onSuccess = { "Saved PNG to Pictures/HEADING_AI gallery" },
                onFailure = { it.message ?: "Unable to save to gallery" }
            )
        },
        onShareGeneratedImage = { path -> activity.shareGeneratedImageFile(path) },
        termuxStatus = termuxStatus,
        onToggleTermuxEnabled = { enabled ->
            app.termuxBridgeManager.setEnabled(enabled)
            activity.bumpRefreshTick()
        },
        onConfigureTermux = { url, token ->
            app.termuxBridgeManager.configureBridge(url, token).map { "Saved loopback config (${it.bridgeUrl})" }
        },
        onProbeTermuxHealth = { app.termuxBridgeManager.probeHealth() },
        onExecuteTermuxCommand = { cmd, arg, confirmed ->
            app.termuxBridgeManager.executeAllowlisted(cmd, arg, confirmed)
        }
    )
    return enrichWorkspaceExtensions(activity = activity, base = baseExtensions, refreshTick = refreshTick)
}

internal fun buildMainPermissionsList(
    activity: MainActivity,
    isScreenSharing: Boolean
): List<PermissionStatusItem> = listOf(
    PermissionStatusItem(
        title = "Microphone",
        subtitle = "For voice input",
        granted = PermissionHelper.hasRecordAudioPermission(activity),
        enables = "Live Gemini audio conversation & offline Vosk wake word",
        doesNotEnable = "Background phone calls without explicit confirmation",
        iconKey = "mic",
        actionLabel = "Grant Mic",
        onAction = { activity.requestAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    ),
    PermissionStatusItem(
        title = "Camera",
        subtitle = "For photo capture & vision",
        granted = PermissionHelper.hasCameraPermission(activity),
        enables = "On-demand camera photo capture via FileProvider for multimodal AI vision",
        doesNotEnable = "Silent background camera recording",
        iconKey = "screen",
        actionLabel = "Allow Camera",
        onAction = { activity.requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
    ),
    PermissionStatusItem(
        title = "Accessibility",
        subtitle = "For better control",
        granted = PermissionHelper.isAccessibilityServiceEnabled(activity),
        enables = "Optional hands-free step automation & direct text entry (blocked in banking/password fields)",
        doesNotEnable = "Password/OTP capture or silent financial actions",
        iconKey = "accessibility",
        actionLabel = "Open Accessibility",
        onAction = { PermissionHelper.openAccessibilitySettings(activity) }
    ),
    PermissionStatusItem(
        title = "Display Over Apps",
        subtitle = "For floating Virtual Cursor overlay",
        granted = PermissionHelper.hasOverlayPermission(activity),
        enables = "Optional visual cursor overlay & HUD status badge outside HEADING",
        doesNotEnable = "Hidden taps or background touch interception when disabled",
        iconKey = "overlay",
        actionLabel = "Allow Overlay",
        onAction = { PermissionHelper.requestOverlayPermission(activity) }
    ),
    PermissionStatusItem(
        title = "Notifications",
        subtitle = "For important updates",
        granted = PermissionHelper.hasNotificationPermission(activity),
        enables = "Visible foreground status & active Screen Vision stop control",
        doesNotEnable = "Reading notifications from other apps",
        iconKey = "notifications",
        actionLabel = "Allow Alerts",
        onAction = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    ),
    PermissionStatusItem(
        title = "Screen Capture",
        subtitle = "For screen awareness",
        granted = isScreenSharing,
        enables = "Explicit consent-based Screen Awareness frames while session is active",
        doesNotEnable = "Covert background screen capture",
        iconKey = "screen",
        actionLabel = "Open Consent",
        onAction = { activity.handleScreenShareToggle() }
    ),
    PermissionStatusItem(
        title = "Unrestricted Battery",
        subtitle = "For continuous wake standby",
        granted = PermissionHelper.hasBatteryOptimizationPermission(activity),
        enables = "Continuous standby wake-word detection when screen is off",
        doesNotEnable = "Always-on camera or background tracking",
        iconKey = "battery",
        actionLabel = "Allow Unrestricted",
        onAction = { PermissionHelper.requestBatteryOptimization(activity) }
    )
)

internal fun buildMainRedactedDiagnostics(
    activeProviderId: String,
    activeModelId: String,
    hardwareMetrics: HardwareMetrics,
    memoryCount: Int,
    mcpEnabled: Boolean,
    mcpClientCount: Int,
    mcpServerRunning: Boolean,
    mcpServerPort: Int,
    agentStatusLabel: String,
    verifiedReportCount: Int,
    voskReady: Boolean,
    ubuntuLabel: String,
    ubuntuAuditCount: Int,
    providerHealth: Map<String, ProviderHealth>,
    usageSnapshots: Map<String, ProviderUsageSnapshot>
): String {
    val app = HeadingApp.instance
    val prefs = app.preferences
    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
    val voiceCap = app.voiceEngineCoordinator.inspectCapabilities()
    val providerErrors = buildList {
        providerHealth.forEach { (pid, h) ->
            if (!h.reachable && !h.errorMessage.isNullOrBlank()) add("$pid -> ${h.errorMessage}")
        }
        usageSnapshots.forEach { (pid, u) ->
            if (!u.lastError.isNullOrBlank()) add("$pid (${u.failureCount} fails) -> ${u.lastError}")
        }
    }.distinct()

    return DiagnosticRedactor.redact(
        buildString {
            appendLine("HEADING AI Diagnostic Snapshot (Redacted)")
            appendLine("Timestamp: $stamp | App Version: v1.9.15")
            appendLine("Device: ${hardwareMetrics.brand} ${hardwareMetrics.model} | ${hardwareMetrics.androidVersion} | ABI ${hardwareMetrics.abi}")
            appendLine("RAM: ${hardwareMetrics.availableRamMb}/${hardwareMetrics.totalRamMb} MB | Free Disk: ${hardwareMetrics.freeStorageGb} GB | Thermal: ${hardwareMetrics.thermalStatus}")
            appendLine("Active Provider: $activeProviderId ($activeModelId) | Policy: ${prefs.networkMode.label}")
            appendLine("Key Configured For Active Provider: ${prefs.secretStorage.hasProviderApiKey(activeProviderId)}")
            appendLine("Runtime: VoskWakeWordReady=$voskReady | LiteRT-LM=${app.liteRtLmProvider.loadedState.value.phase.label} (${app.liteRtLmProvider.loadedState.value.modelId ?: "none"}) | TermuxOptIn=${app.termuxBridgeManager.status.value.enabled}")
            appendLine("CloudflareImageBYOK=${app.cloudflareImageClient.hasCredentials()} | VoiceRouting: STT=${voiceCap.activeSttProvider} | TTS=${voiceCap.activeTtsProvider} | WakeWord=${prefs.wakeWordEnabled}")
            appendLine("Memory Core Count: $memoryCount (TTL=${if (prefs.memoryRetentionDays == 0) "Never" else "${prefs.memoryRetentionDays}d"}) | MCP Hub Enabled: $mcpEnabled ($mcpClientCount clients, HTTP=$mcpServerRunning:$mcpServerPort)")
            appendLine("Agent Orchestrator: $agentStatusLabel | Verified Reports: $verifiedReportCount")
            appendLine("Ubuntu Agent: $ubuntuLabel | Audit Events: $ubuntuAuditCount")
            appendLine("Recorded Provider Errors: ${if (providerErrors.isEmpty()) "None" else providerErrors.joinToString("; ")}")
        }
    )
}
