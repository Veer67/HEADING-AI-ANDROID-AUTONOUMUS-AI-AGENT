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
import heading.ai.ztra.automation.skills.SkillExecutionReport
import heading.ai.ztra.automation.skills.SkillValidationResult
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.background.HeadingConversationService
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.device.HardwareMetrics
import heading.ai.ztra.mcp.PairedDesktopDevice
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
        onClearAttachment = { activity.pendingAttachmentLabel = null },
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
            ProviderRouter.instance.testConnection(providerId, prefs.getProviderApiKey(providerId))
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
        onGenerateMcpPin = { activity.mcpHub.generatePairingPin() },
        onRevokeMcpClient = { clientId -> activity.mcpHub.revokeClient(clientId) },
        onToggleReducedMotion = { enabled ->
            prefs.reducedMotion = enabled
            reducedMotion = enabled
            activity.lifecycleScope.launch { activity.headingDataStore.saveReducedMotion(enabled) }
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
    val mcpServerRunning by activity.mcpHub.isServerRunning.collectAsStateWithLifecycle()
    val mcpServerPort by activity.mcpHub.serverPort.collectAsStateWithLifecycle()
    val agentSnapshot by app.agentOrchestrator.state.collectAsStateWithLifecycle()
    val pendingConfirmation by app.userConfirmationManager.pendingConfirmation.collectAsStateWithLifecycle()
    val recentTaskReports by app.taskReportGenerator.recentReports.collectAsStateWithLifecycle()
    val isTtsSpeaking by app.voiceEngineCoordinator.androidTtsProvider.isSpeaking.collectAsStateWithLifecycle()

    var ttsRate by remember(refreshTick) { mutableStateOf(prefs.ttsSpeechRate) }
    var ttsPitch by remember(refreshTick) { mutableStateOf(prefs.ttsPitch) }
    var preferredSttProvider by remember(refreshTick) { mutableStateOf(prefs.preferredSttProvider) }
    var preferredTtsProvider by remember(refreshTick) { mutableStateOf(prefs.preferredTtsProvider) }
    var wakeWordEnabled by remember(refreshTick) { mutableStateOf(prefs.wakeWordEnabled) }
    var memoryRetentionDays by remember(refreshTick) { mutableStateOf(prefs.memoryRetentionDays) }
    var autoPlayTts by remember(refreshTick) { mutableStateOf(prefs.autoPlayTtsResponses) }
    var activeSpeakingTurnId by remember { mutableStateOf<String?>(null) }

    val taskHistoryList = remember(refreshTick) { activity.taskStore.getTaskHistory() }

    LaunchedEffect(isTtsSpeaking) {
        if (!isTtsSpeaking) activeSpeakingTurnId = null
    }

    return HeadingAppExtensions(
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
            val ok = app.voiceEngineCoordinator.speakLocal(sampleText)
            if (ok) onResult(true, "Playing voice sample via Android TTS.")
            else onResult(false, "TTS engine is still initializing or unavailable on this device.")
        },
        onPlayChatTurnTts = { turnId, text ->
            if (isTtsSpeaking && activeSpeakingTurnId == turnId) {
                app.voiceEngineCoordinator.interruptAllPlayback()
                activeSpeakingTurnId = null
            } else {
                activeSpeakingTurnId = turnId
                val ok = app.voiceEngineCoordinator.speakLocal(text) {
                    activity.runOnUiThread { if (activeSpeakingTurnId == turnId) activeSpeakingTurnId = null }
                }
                if (!ok) {
                    activeSpeakingTurnId = null
                    Toast.makeText(activity, "TTS engine unavailable on this device", Toast.LENGTH_SHORT).show()
                }
            }
        },
        onStopTtsPlayback = {
            app.voiceEngineCoordinator.interruptAllPlayback()
            activeSpeakingTurnId = null
        }
    )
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
        title = "Accessibility",
        subtitle = "For better control",
        granted = PermissionHelper.isAccessibilityServiceEnabled(activity),
        enables = "Optional hands-free step automation (blocked in banking/UPI apps)",
        doesNotEnable = "Password/OTP capture or silent financial actions",
        iconKey = "accessibility",
        actionLabel = "Open Accessibility",
        onAction = { PermissionHelper.openAccessibilitySettings(activity) }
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
            appendLine("Runtime: VoskWakeWordReady=$voskReady | Online AI Providers Active")
            appendLine("Voice Routing: STT=${voiceCap.activeSttProvider} | TTS=${voiceCap.activeTtsProvider} | WakeWord=${prefs.wakeWordEnabled}")
            appendLine("Memory Core Count: $memoryCount (TTL=${if (prefs.memoryRetentionDays == 0) "Never" else "${prefs.memoryRetentionDays}d"}) | MCP Hub Enabled: $mcpEnabled ($mcpClientCount clients, HTTP=$mcpServerRunning:$mcpServerPort)")
            appendLine("Agent Orchestrator: $agentStatusLabel | Verified Reports: $verifiedReportCount")
            appendLine("Ubuntu Agent: $ubuntuLabel | Audit Events: $ubuntuAuditCount")
            appendLine("Recorded Provider Errors: ${if (providerErrors.isEmpty()) "None" else providerErrors.joinToString("; ")}")
        }
    )
}
