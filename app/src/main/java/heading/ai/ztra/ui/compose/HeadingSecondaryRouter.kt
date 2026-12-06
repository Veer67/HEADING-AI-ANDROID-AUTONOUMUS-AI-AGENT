package heading.ai.ztra.ui.compose

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import heading.ai.ztra.automation.browser.BrowserSessionSnapshot
import heading.ai.ztra.automation.browser.HeadingBrowserController
import heading.ai.ztra.automation.device.AutoClickerState
import heading.ai.ztra.automation.skills.SkillExecutionReport
import heading.ai.ztra.automation.skills.SkillValidationResult
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.automation.tools.ToolInspectRecord
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.memory.SkillEntity
import heading.ai.ztra.data.memory.SkillVersionEntity
import heading.ai.ztra.data.memory.VoiceProfileEntity
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.device.BatteryMetrics
import heading.ai.ztra.device.HardwareMetrics
import heading.ai.ztra.device.NetworkMetrics
import heading.ai.ztra.device.UsbDeviceInfo
import heading.ai.ztra.mcp.McpAuditEntry
import heading.ai.ztra.mcp.McpPairedClient
import heading.ai.ztra.mcp.McpPairingPin
import heading.ai.ztra.mcp.PairedDesktopDevice
import heading.ai.ztra.mcp.UbuntuAuditEntry
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.mcp.UbuntuDirectoryListing
import heading.ai.ztra.mcp.UbuntuFileContent
import heading.ai.ztra.mcp.UbuntuProcessInfo
import heading.ai.ztra.mcp.UbuntuSystemResources
import heading.ai.ztra.mcp.UbuntuTerminalEntry
import heading.ai.ztra.network.provider.AiProvider
import heading.ai.ztra.network.provider.ProviderHealth
import heading.ai.ztra.ui.theme.HeadingUiStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun HeadingSecondaryRouter(
    currentScreen: HeadingScreen,
    onNavigate: (HeadingScreen) -> Unit,
    providerFocusId: String?,
    onFocusProvider: (String?) -> Unit,
    onChatDraftChange: (String) -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    onOpenStyleSelector: () -> Unit,
    userName: String,
    isOnline: Boolean,
    isSessionActive: Boolean,
    isScreenSharing: Boolean,
    conversationState: ConversationState,
    audioLevel: Float,
    liveUserTranscript: String,
    liveAssistantResponse: String,
    activeProviderLabel: String,
    configuredProviderCount: Int,
    reducedMotion: Boolean,
    networkMode: NetworkMode,
    uiStyle: HeadingUiStyle,
    onChangeUiStyle: (HeadingUiStyle) -> Unit,
    activeTaskState: TaskExecutionStore.State?,
    providers: List<AiProvider>,
    activeProviderId: String,
    activeModelId: String,
    providerHealthStates: Map<String, ProviderHealth>,
    maskedKeyProvider: (String) -> String,
    hasKeyProvider: (String) -> Boolean,
    selectedVoice: String,
    selectedLanguage: String,
    selectedPersonality: String,
    ownerVoiceEnabled: Boolean,
    memories: List<MemoryEntity>,
    batteryMetrics: BatteryMetrics?,
    hardwareMetrics: HardwareMetrics?,
    networkMetrics: NetworkMetrics?,
    usbDeviceInfo: UsbDeviceInfo?,
    accessibilityEnabled: Boolean,
    notificationsGranted: Boolean,
    mcpEnabled: Boolean,
    mcpLanIp: String,
    mcpActivePin: McpPairingPin?,
    mcpPairedClients: List<McpPairedClient>,
    mcpAuditLog: List<McpAuditEntry>,
    permissionsList: List<PermissionStatusItem>,
    redactedDiagnostics: String,
    onMicTriggered: () -> Unit,
    onInterruptVoice: () -> Unit,
    onStopVoiceSession: () -> Unit,
    onStartScreenSharing: () -> Unit,
    onStopScreenSharing: () -> Unit,
    onRequestNotifications: () -> Unit,
    onSendMessage: (String) -> Unit,
    onPickDocument: () -> Unit,
    onSelectProvider: (String, String) -> Unit,
    onSaveProviderKey: (String, String) -> Unit,
    onClearProviderKey: (String) -> Unit,
    onTestProvider: suspend (String) -> ProviderHealth,
    onSaveVoiceProfile: (String, String, String, String) -> Unit,
    onOpenVoiceEnrollment: () -> Unit,
    onSearchMemories: (String) -> Unit,
    onAddMemory: suspend (String) -> String,
    onDeleteMemory: (Long) -> Unit,
    onExportMemoriesJson: suspend () -> String,
    onClearAllMemories: () -> Unit,
    onResumeTask: () -> Unit,
    onCancelTask: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onMeasurePing: suspend () -> Long?,
    onToggleMcpEnabled: (Boolean) -> Unit,
    onGenerateMcpPin: () -> Unit,
    onRevokeMcpClient: (String) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onChangeNetworkMode: (NetworkMode) -> Unit,
    toolRecords: List<ToolInspectRecord>,
    autoClickerState: AutoClickerState,
    browserSession: BrowserSessionSnapshot,
    onEmergencyStopAutoClicker: () -> Unit,
    onResumeBrowserHandoff: () -> Unit,
    skills: List<SkillEntity>,
    skillDraftValidation: SkillValidationResult?,
    lastSkillExecutionReport: SkillExecutionReport?,
    onGenerateSkillDraft: (String) -> Unit,
    onSaveSkillMarkdown: (String, String) -> Unit,
    onDiscardSkillDraft: () -> Unit,
    onToggleSkillEnabled: (String, Boolean) -> Unit,
    onRunSkill: (String) -> Unit,
    onDuplicateSkill: (String, String) -> Unit,
    onDeleteSkill: (String) -> Unit,
    onLoadSkillVersions: suspend (String) -> List<SkillVersionEntity>,
    onRestoreSkillVersion: (String, Long) -> Unit,
    voiceProfiles: List<VoiceProfileEntity>,
    activeVoiceProfileId: String,
    onDeviceSpeechAvailable: Boolean,
    voskReady: Boolean,
    elevenLabsConfigured: Boolean,
    elevenLabsMaskedKey: String,
    lastVoiceNotice: String,
    onSelectVoiceProfile: (VoiceProfileEntity) -> Unit,
    onDeleteVoiceProfile: (String) -> Unit,
    ubuntuConnectionState: UbuntuConnectionState,
    ubuntuPairedDevices: List<PairedDesktopDevice>,
    ubuntuResources: UbuntuSystemResources?,
    ubuntuDirectoryListing: UbuntuDirectoryListing?,
    ubuntuOpenedFile: UbuntuFileContent?,
    ubuntuProcesses: List<UbuntuProcessInfo>,
    ubuntuTerminalHistory: List<UbuntuTerminalEntry>,
    ubuntuAuditLog: List<UbuntuAuditEntry>,
    ubuntuBusy: Boolean,
    onPairUbuntuHost: (String, String) -> Unit,
    onSelectUbuntuDevice: (String) -> Unit,
    onRevokeUbuntuDevice: (String) -> Unit,
    onRefreshUbuntuConnection: () -> Unit,
    onRefreshUbuntuResources: () -> Unit,
    onBrowseUbuntuDirectory: (String) -> Unit,
    onReadUbuntuFile: (String) -> Unit,
    onWriteUbuntuFile: (String, String) -> Unit,
    onDeleteUbuntuFile: (String) -> Unit,
    onExecuteUbuntuCommand: (String) -> Unit,
    onRefreshUbuntuProcesses: (String) -> Unit,
    onSignalUbuntuProcess: (UbuntuProcessInfo, String) -> Unit,
    extensions: HeadingAppExtensions,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope
) {
    val micPermItem = permissionsList.firstOrNull { it.iconKey == "mic" }
    val micGranted = micPermItem?.granted ?: true

    when (currentScreen) {
        HeadingScreen.AI_MODELS -> AiModelsScreen(
            hardware = hardwareMetrics,
            providers = providers,
            activeProviderId = activeProviderId,
            healthStates = providerHealthStates,
            hasKeyProvider = hasKeyProvider,
            onSelectProvider = onSelectProvider,
            onManageProvider = { pid -> onFocusProvider(pid); onNavigate(HeadingScreen.PROVIDERS) },
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.PROVIDERS -> ProvidersRouterScreen(
            providers = providers,
            activeProviderId = activeProviderId,
            activeModelId = activeModelId,
            healthStates = providerHealthStates,
            maskedKeyProvider = maskedKeyProvider,
            hasKeyProvider = hasKeyProvider,
            initialFocusProviderId = providerFocusId,
            onSelectProvider = onSelectProvider,
            onSaveProviderKey = onSaveProviderKey,
            onClearProviderKey = onClearProviderKey,
            onTestProvider = onTestProvider,
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.VOICE -> VoicePersonalityScreen(
            userName = userName,
            selectedVoice = selectedVoice,
            selectedLanguage = selectedLanguage,
            selectedPersonality = selectedPersonality,
            isSessionActive = isSessionActive,
            conversationState = conversationState,
            audioLevel = audioLevel,
            ownerVoiceEnabled = ownerVoiceEnabled,
            onToggleLiveConversation = onMicTriggered,
            onSaveProfile = { n, v, l, p ->
                onSaveVoiceProfile(n, v, l, p)
                scope.launch { snackbarHostState.showSnackbar("Voice & personality saved") }
            },
            onOpenVoiceLibrary = { onNavigate(HeadingScreen.VOICE_LIBRARY) },
            onOpenVoiceEnrollment = { onNavigate(HeadingScreen.VOICE_ENROLLMENT) },
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.VOICE_ENROLLMENT -> VoiceEnrollmentComposeScreen(
            elevenLabsConfigured = elevenLabsConfigured,
            elevenLabsMaskedKey = elevenLabsMaskedKey,
            onEnrollElevenLabsClone = extensions.onEnrollElevenLabsClone,
            onBack = { onNavigate(HeadingScreen.VOICE) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            onOwnerProfileChanged = extensions.onOwnerProfileChanged
        )

        HeadingScreen.VOICE_ASSISTANT -> VoiceAssistantScreen(
            isOnline = isOnline && networkMode != NetworkMode.OFFLINE_ONLY,
            networkMode = networkMode,
            activeProviderLabel = activeProviderLabel,
            isSessionActive = isSessionActive,
            conversationState = conversationState,
            audioLevel = audioLevel,
            liveUserTranscript = liveUserTranscript,
            liveAssistantResponse = liveAssistantResponse,
            micPermissionGranted = micGranted,
            reducedMotion = reducedMotion,
            onToggleMicOrSession = onMicTriggered,
            onStopVoiceSession = onStopVoiceSession,
            onInterruptVoice = onInterruptVoice,
            onRequestMicPermission = { micPermItem?.onAction?.invoke() ?: onMicTriggered() },
            onSendFallbackPrompt = { prompt ->
                onSendMessage(prompt)
                onNavigate(HeadingScreen.CHAT)
            },
            onOpenVoiceSettings = { onNavigate(HeadingScreen.VOICE) },
            onBack = { onNavigate(HeadingScreen.HOME) }
        )

        HeadingScreen.TOOLS_HUB -> ToolsSkillsHubScreen(
            onOpenToolsRegistry = { onNavigate(HeadingScreen.TOOLS) },
            onOpenSkillsManager = { onNavigate(HeadingScreen.SKILLS) },
            onOpenTasks = { onNavigate(HeadingScreen.TASKS) },
            onPickDocument = onPickDocument,
            onPrefillChat = { prefill -> onChatDraftChange(prefill); onNavigate(HeadingScreen.CHAT) },
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.MEMORY -> MemoryCenterScreen(
            memories = memories,
            onSearchChanged = onSearchMemories,
            onAddMemory = onAddMemory,
            onDeleteMemory = onDeleteMemory,
            onExportJson = onExportMemoriesJson,
            onClearAll = onClearAllMemories,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.TASKS -> TasksAndSafetyScreen(
            activeTaskState = activeTaskState,
            accessibilityEnabled = accessibilityEnabled,
            networkMode = networkMode,
            onChangeNetworkMode = onChangeNetworkMode,
            onResumeTask = onResumeTask,
            onCancelTask = onCancelTask,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onNavigate = onNavigate,
            onLaunchTaskPrompt = { prompt -> onChatDraftChange(prompt); onNavigate(HeadingScreen.CHAT) },
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.DEVICE_INTEL -> DeviceIntelligenceScreen(
            battery = batteryMetrics,
            hardware = hardwareMetrics,
            network = networkMetrics,
            usb = usbDeviceInfo,
            voskReady = voskReady,
            onMeasurePing = onMeasurePing,
            onOpenDiagnostics = { onNavigate(HeadingScreen.DIAGNOSTICS) },
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.PERMISSIONS -> PermissionsPrivacyScreen(
            permissions = permissionsList,
            isScreenSharing = isScreenSharing,
            reducedMotion = reducedMotion,
            offlineOnlyMode = networkMode == NetworkMode.OFFLINE_ONLY,
            onStopScreenSharing = onStopScreenSharing,
            onToggleReducedMotion = onToggleReducedMotion,
            onToggleOfflineOnly = { offline -> onChangeNetworkMode(if (offline) NetworkMode.OFFLINE_ONLY else NetworkMode.ONLINE_ALLOWED) },
            onOpenScreenAwareness = { onNavigate(HeadingScreen.SCREEN_AWARENESS) },
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.SCREEN_AWARENESS -> ScreenAwarenessScreen(
            isScreenSharing = isScreenSharing,
            onStartSession = onStartScreenSharing,
            onStopSession = onStopScreenSharing,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.DIAGNOSTICS -> DiagnosticsScreen(
            redactedDiagnostics = redactedDiagnostics,
            hardware = hardwareMetrics,
            configuredProviderCount = configuredProviderCount,
            providerHealthStates = providerHealthStates,
            voskReady = voskReady,
            onOpenProviders = { onNavigate(HeadingScreen.PROVIDERS) },
            onOpenDeviceIntel = { onNavigate(HeadingScreen.DEVICE_INTEL) },
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.MCP_HUB -> McpHubScreen(
            isEnabled = mcpEnabled,
            lanIp = mcpLanIp,
            activePin = mcpActivePin,
            pairedClients = mcpPairedClients,
            auditLog = mcpAuditLog,
            onToggleEnabled = onToggleMcpEnabled,
            onGeneratePin = onGenerateMcpPin,
            onRevokeClient = onRevokeMcpClient,
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            ubuntuConnectionState = ubuntuConnectionState,
            onOpenUbuntuControl = { onNavigate(HeadingScreen.UBUNTU_CONTROL) },
            extensions = extensions
        )

        HeadingScreen.UBUNTU_CONTROL -> UbuntuControlScreen(
            connectionState = ubuntuConnectionState,
            pairedDevices = ubuntuPairedDevices,
            resources = ubuntuResources,
            directoryListing = ubuntuDirectoryListing,
            openedFile = ubuntuOpenedFile,
            processes = ubuntuProcesses,
            terminalHistory = ubuntuTerminalHistory,
            auditEntries = ubuntuAuditLog,
            busyAction = ubuntuBusy,
            onPairHost = onPairUbuntuHost,
            onSelectDevice = onSelectUbuntuDevice,
            onRevokeDevice = onRevokeUbuntuDevice,
            onRefreshConnection = onRefreshUbuntuConnection,
            onRefreshResources = onRefreshUbuntuResources,
            onBrowseDirectory = onBrowseUbuntuDirectory,
            onReadFile = onReadUbuntuFile,
            onWriteFile = onWriteUbuntuFile,
            onDeleteFile = onDeleteUbuntuFile,
            onExecuteCommand = onExecuteUbuntuCommand,
            onRefreshProcesses = onRefreshUbuntuProcesses,
            onSignalProcess = onSignalUbuntuProcess,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.TOOLS -> ToolsScreen(
            records = toolRecords,
            autoClickerState = autoClickerState,
            browserSession = browserSession,
            onEmergencyStopAutoClicker = onEmergencyStopAutoClicker,
            onResumeBrowserHandoff = onResumeBrowserHandoff,
            onBack = { onNavigate(HeadingScreen.TOOLS_HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.SKILLS -> SkillsManagerScreen(
            skills = skills,
            draftValidation = skillDraftValidation,
            lastExecutionReport = lastSkillExecutionReport,
            onGenerateDraft = onGenerateSkillDraft,
            onSaveSkillMarkdown = onSaveSkillMarkdown,
            onDiscardDraft = onDiscardSkillDraft,
            onToggleSkillEnabled = onToggleSkillEnabled,
            onRunSkill = onRunSkill,
            onDuplicateSkill = onDuplicateSkill,
            onDeleteSkill = onDeleteSkill,
            onLoadVersions = onLoadSkillVersions,
            onRestoreVersion = onRestoreSkillVersion,
            onBack = { onNavigate(HeadingScreen.TOOLS_HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.VOICE_LIBRARY -> VoiceLibraryComposeScreen(
            profiles = voiceProfiles,
            activeProfileId = activeVoiceProfileId,
            onDeviceSpeechAvailable = onDeviceSpeechAvailable,
            voskReady = voskReady,
            elevenLabsConfigured = elevenLabsConfigured,
            elevenLabsMaskedKey = elevenLabsMaskedKey,
            lastVoiceNotice = lastVoiceNotice,
            onSelectVoiceProfile = onSelectVoiceProfile,
            onDeleteVoiceProfile = onDeleteVoiceProfile,
            onOpenVoiceEnrollment = { onNavigate(HeadingScreen.VOICE_ENROLLMENT) },
            onOpenProvidersOrVoiceSettings = { onNavigate(HeadingScreen.VOICE) },
            onBack = { onNavigate(HeadingScreen.VOICE) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.APPEARANCE -> AppearanceSettingsScreen(
            currentUiStyle = uiStyle,
            reducedMotion = reducedMotion,
            motionIntensity = extensions.motionIntensity,
            useLegacyWebViewHud = extensions.useLegacyWebViewHud,
            onChangeUiStyle = onChangeUiStyle,
            onToggleReducedMotion = onToggleReducedMotion,
            onChangeMotionIntensity = extensions.onChangeMotionIntensity,
            onToggleLegacyWebViewHud = extensions.onToggleLegacyWebViewHud,
            onOpenStyleSelector = onOpenStyleSelector,
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceAssistant = { onNavigate(HeadingScreen.VOICE_ASSISTANT) }
        )

        HeadingScreen.CHAT_DATA -> ChatDataSettingsScreen(
            sessionCount = extensions.chatSessions.size,
            turnCount = extensions.chatSessions.sumOf { it.turns.size },
            memoryCount = memories.size,
            onOpenMemoryCenter = { onNavigate(HeadingScreen.MEMORY) },
            onClearAllSessions = extensions.onClearAllChatSessions,
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceAssistant = { onNavigate(HeadingScreen.VOICE_ASSISTANT) }
        )

        HeadingScreen.NOTIFICATIONS -> NotificationsSettingsScreen(
            notificationsGranted = notificationsGranted,
            wakeWordEnabled = extensions.wakeWordEnabled,
            onRequestNotifications = onRequestNotifications,
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceAssistant = { onNavigate(HeadingScreen.VOICE_ASSISTANT) }
        )

        HeadingScreen.APP_INFO -> AppInfoScreen(
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.BROWSER -> BrowserScreen(
            browserController = extensions.browserController ?: HeadingBrowserController(),
            browserSession = browserSession,
            networkMode = networkMode,
            bookmarks = extensions.browserBookmarks,
            history = extensions.browserHistory,
            onRecordHistory = extensions.onRecordBrowserHistory,
            onToggleBookmark = extensions.onToggleBrowserBookmark,
            onDeleteBookmark = extensions.onDeleteBrowserBookmark,
            onClearHistory = extensions.onClearBrowserHistory,
            onSendToChat = { prompt ->
                onChatDraftChange(prompt)
                onNavigate(HeadingScreen.CHAT)
            },
            onSaveToMemory = onAddMemory,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.IMAGE_STUDIO -> ImageStudioScreen(
            initialPrompt = extensions.initialImagePrompt,
            hasCredentials = extensions.cfHasCredentials,
            maskedAccountId = extensions.cfMaskedAccountId,
            maskedToken = extensions.cfMaskedToken,
            neuronsUsedToday = extensions.cfNeuronsUsedToday,
            onSaveCredentials = extensions.onSaveCloudflareCredentials,
            onClearCredentials = extensions.onClearCloudflareCredentials,
            onGenerateImage = extensions.onGenerateCloudflareImage,
            onSaveToGallery = extensions.onSaveGeneratedImageToGallery,
            onShareGeneratedImage = extensions.onShareGeneratedImage,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.TERMUX_BRIDGE -> TermuxBridgeScreen(
            status = extensions.termuxStatus,
            onToggleEnabled = extensions.onToggleTermuxEnabled,
            onConfigure = extensions.onConfigureTermux,
            onProbeHealth = extensions.onProbeTermuxHealth,
            onExecuteAllowlisted = extensions.onExecuteTermuxCommand,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        else -> HeadingWorkspaceRouter(
            currentScreen = currentScreen,
            onNavigate = onNavigate,
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            onOpenStyleSelector = onOpenStyleSelector,
            isScreenSharing = isScreenSharing,
            reducedMotion = reducedMotion,
            networkMode = networkMode,
            uiStyle = uiStyle,
            onChangeUiStyle = onChangeUiStyle,
            providers = providers,
            hasKeyProvider = hasKeyProvider,
            mcpEnabled = mcpEnabled,
            mcpPairedClients = mcpPairedClients,
            onStopScreenSharing = onStopScreenSharing,
            onExportMemoriesJson = onExportMemoriesJson,
            onClearAllMemories = onClearAllMemories,
            onToggleReducedMotion = onToggleReducedMotion,
            onChangeNetworkMode = onChangeNetworkMode,
            skills = skills,
            lastSkillExecutionReport = lastSkillExecutionReport,
            onRunSkill = onRunSkill,
            ubuntuConnectionState = ubuntuConnectionState,
            ubuntuPairedDevices = ubuntuPairedDevices,
            ubuntuResources = ubuntuResources,
            ubuntuAuditLog = ubuntuAuditLog,
            ubuntuBusy = ubuntuBusy,
            onPairUbuntuHost = onPairUbuntuHost,
            onSelectUbuntuDevice = onSelectUbuntuDevice,
            onRevokeUbuntuDevice = onRevokeUbuntuDevice,
            onRefreshUbuntuConnection = onRefreshUbuntuConnection,
            onRefreshUbuntuResources = onRefreshUbuntuResources,
            onExecuteUbuntuCommand = onExecuteUbuntuCommand,
            extensions = extensions,
            snackbarHostState = snackbarHostState,
            scope = scope
        )
    }
}
