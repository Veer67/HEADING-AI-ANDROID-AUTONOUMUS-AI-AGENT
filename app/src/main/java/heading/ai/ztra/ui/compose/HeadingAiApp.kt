package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import heading.ai.ztra.automation.browser.BrowserSessionSnapshot
import heading.ai.ztra.automation.device.AutoClickerState
import heading.ai.ztra.automation.skills.SkillExecutionReport
import heading.ai.ztra.automation.skills.SkillValidationResult
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.automation.tools.ToolInspectRecord
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.memory.SkillEntity
import heading.ai.ztra.data.memory.SkillVersionEntity
import heading.ai.ztra.data.memory.VoiceProfileEntity
import heading.ai.ztra.data.model.ChatTurn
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
import heading.ai.ztra.mcp.PendingUbuntuAction
import heading.ai.ztra.mcp.UbuntuAuditEntry
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.mcp.UbuntuDirectoryListing
import heading.ai.ztra.mcp.UbuntuFileContent
import heading.ai.ztra.mcp.UbuntuProcessInfo
import heading.ai.ztra.mcp.UbuntuSystemResources
import heading.ai.ztra.mcp.UbuntuTerminalEntry
import heading.ai.ztra.network.provider.AiProvider
import heading.ai.ztra.network.provider.ProviderHealth
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingMaterialTheme
import heading.ai.ztra.ui.theme.HeadingUiStyle
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec
import heading.ai.ztra.ui.theme.LocalHeadingPerformanceProfile
import heading.ai.ztra.ui.theme.rememberHeadingLayoutSpec
import heading.ai.ztra.ui.theme.rememberHeadingPerformanceProfile

@Composable
fun HeadingAiApp(
    initialScreen: HeadingScreen = HeadingScreen.HOME,
    userName: String = "Veer",
    isOnline: Boolean = true,
    isSessionActive: Boolean = false,
    isScreenSharing: Boolean = false,
    hasOrbError: Boolean = false,
    conversationState: ConversationState = ConversationState.IDLE,
    audioLevel: Float = 0f,
    liveUserTranscript: String = "",
    liveAssistantResponse: String = "",
    chatTurns: List<ChatTurn> = emptyList(),
    isChatSending: Boolean = false,
    pendingAttachmentLabel: String? = null,
    providers: List<AiProvider> = emptyList(),
    activeProviderId: String = "gemini",
    activeModelId: String = "gemini-2.5-flash",
    providerHealthStates: Map<String, ProviderHealth> = emptyMap(),
    maskedKeyProvider: (String) -> String = { "Not configured" },
    hasKeyProvider: (String) -> Boolean = { false },
    selectedVoice: String = "Puck",
    selectedLanguage: String = "Auto (All Indian Languages)",
    selectedPersonality: String = "Assistant Mode",
    ownerVoiceEnabled: Boolean = false,
    memories: List<MemoryEntity> = emptyList(),
    batteryMetrics: BatteryMetrics? = null,
    hardwareMetrics: HardwareMetrics? = null,
    networkMetrics: NetworkMetrics? = null,
    usbDeviceInfo: UsbDeviceInfo? = null,
    activeTaskState: TaskExecutionStore.State? = null,
    accessibilityEnabled: Boolean = false,
    notificationsGranted: Boolean = false,
    mcpEnabled: Boolean = false,
    mcpLanIp: String = "Unavailable",
    mcpActivePin: McpPairingPin? = null,
    mcpPairedClients: List<McpPairedClient> = emptyList(),
    mcpAuditLog: List<McpAuditEntry> = emptyList(),
    permissionsList: List<PermissionStatusItem> = emptyList(),
    redactedDiagnostics: String = "",
    onboardingCompleted: Boolean = true,
    reducedMotion: Boolean = false,
    networkMode: NetworkMode = NetworkMode.ONLINE_ALLOWED,
    uiStyle: HeadingUiStyle = HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL,
    onChangeUiStyle: (HeadingUiStyle) -> Unit = {},
    onMicTriggered: () -> Unit = {},
    onInterruptVoice: () -> Unit = {},
    onStopVoiceSession: () -> Unit = {},
    onStartScreenSharing: () -> Unit = {},
    onStopScreenSharing: () -> Unit = {},
    onRequestNotifications: () -> Unit = {},
    onSendMessage: (String) -> Unit = {},
    onClearChat: () -> Unit = {},
    onPickPhoto: () -> Unit = {},
    onPickDocument: () -> Unit = {},
    onClearAttachment: () -> Unit = {},
    onSelectProvider: (String, String) -> Unit = { _, _ -> },
    onSaveProviderKey: (String, String) -> Unit = { _, _ -> },
    onClearProviderKey: (String) -> Unit = {},
    onTestProvider: suspend (String) -> ProviderHealth = { ProviderHealth(it, false, "Not wired") },
    onSaveVoiceProfile: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onChangeLanguage: (String) -> Unit = {},
    onOpenVoiceEnrollment: () -> Unit = {},
    onSearchMemories: (String) -> Unit = {},
    onAddMemory: suspend (String) -> String = { "Saved" },
    onDeleteMemory: (Long) -> Unit = {},
    onExportMemoriesJson: suspend () -> String = { "{}" },
    onClearAllMemories: () -> Unit = {},
    onResumeTask: () -> Unit = {},
    onCancelTask: () -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {},
    onMeasurePing: suspend () -> Long? = { null },
    onToggleMcpEnabled: (Boolean) -> Unit = {},
    onGenerateMcpPin: () -> Unit = {},
    onRevokeMcpClient: (String) -> Unit = {},
    onToggleReducedMotion: (Boolean) -> Unit = {},
    onChangeNetworkMode: (NetworkMode) -> Unit = {},
    onCompleteOnboarding: () -> Unit = {},
    onGrantMicFromOnboarding: () -> Unit = {},
    onLaunchUrl: (String) -> Unit = {},
    toolRecords: List<ToolInspectRecord> = emptyList(),
    autoClickerState: AutoClickerState = AutoClickerState(),
    browserSession: BrowserSessionSnapshot = BrowserSessionSnapshot(),
    onEmergencyStopAutoClicker: () -> Unit = {},
    onResumeBrowserHandoff: () -> Unit = {},
    skills: List<SkillEntity> = emptyList(),
    skillDraftValidation: SkillValidationResult? = null,
    lastSkillExecutionReport: SkillExecutionReport? = null,
    onGenerateSkillDraft: (String) -> Unit = {},
    onSaveSkillMarkdown: (String, String) -> Unit = { _, _ -> },
    onDiscardSkillDraft: () -> Unit = {},
    onToggleSkillEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onRunSkill: (String) -> Unit = {},
    onDuplicateSkill: (String, String) -> Unit = { _, _ -> },
    onDeleteSkill: (String) -> Unit = {},
    onLoadSkillVersions: suspend (String) -> List<SkillVersionEntity> = { emptyList() },
    onRestoreSkillVersion: (String, Long) -> Unit = { _, _ -> },
    voiceProfiles: List<VoiceProfileEntity> = emptyList(),
    activeVoiceProfileId: String = "gemini-puck",
    onDeviceSpeechAvailable: Boolean = false,
    voskReady: Boolean = false,
    elevenLabsConfigured: Boolean = false,
    elevenLabsMaskedKey: String = "Not configured",
    lastVoiceNotice: String = "",
    onSelectVoiceProfile: (VoiceProfileEntity) -> Unit = {},
    onDeleteVoiceProfile: (String) -> Unit = {},
    ubuntuConnectionState: UbuntuConnectionState = UbuntuConnectionState(),
    ubuntuPairedDevices: List<PairedDesktopDevice> = emptyList(),
    ubuntuResources: UbuntuSystemResources? = null,
    ubuntuDirectoryListing: UbuntuDirectoryListing? = null,
    ubuntuOpenedFile: UbuntuFileContent? = null,
    ubuntuProcesses: List<UbuntuProcessInfo> = emptyList(),
    ubuntuTerminalHistory: List<UbuntuTerminalEntry> = emptyList(),
    ubuntuAuditLog: List<UbuntuAuditEntry> = emptyList(),
    ubuntuPendingAction: PendingUbuntuAction? = null,
    ubuntuBusy: Boolean = false,
    onPairUbuntuHost: (String, String) -> Unit = { _, _ -> },
    onSelectUbuntuDevice: (String) -> Unit = {},
    onRevokeUbuntuDevice: (String) -> Unit = {},
    onRefreshUbuntuConnection: () -> Unit = {},
    onRefreshUbuntuResources: () -> Unit = {},
    onBrowseUbuntuDirectory: (String) -> Unit = {},
    onReadUbuntuFile: (String) -> Unit = {},
    onWriteUbuntuFile: (String, String) -> Unit = { _, _ -> },
    onDeleteUbuntuFile: (String) -> Unit = {},
    onExecuteUbuntuCommand: (String) -> Unit = {},
    onRefreshUbuntuProcesses: (String) -> Unit = {},
    onSignalUbuntuProcess: (UbuntuProcessInfo, String) -> Unit = { _, _ -> },
    onApproveUbuntuAction: () -> Unit = {},
    onDenyUbuntuAction: () -> Unit = {},
    showSplash: Boolean = false,
    extensions: HeadingAppExtensions = HeadingAppExtensions()
) {
    val perfProfile = rememberHeadingPerformanceProfile(
        reducedMotion = reducedMotion,
        motionIntensity = extensions.motionIntensity
    )

    HeadingMaterialTheme(uiStyle = uiStyle) {
        var currentScreen by remember { mutableStateOf(initialScreen) }
        var providerFocusId by remember { mutableStateOf<String?>(null) }
        var chatDraft by remember { mutableStateOf("") }
        var showQuickTools by remember { mutableStateOf(false) }
        var showVoiceOverlay by remember { mutableStateOf(false) }
        var showUiStyleStudio by remember { mutableStateOf(false) }
        var showOnboarding by remember(onboardingCompleted) { mutableStateOf(!onboardingCompleted) }
        var splashVisible by remember(showSplash) { mutableStateOf(showSplash) }
        var imageStudioPrompt by remember { mutableStateOf(extensions.initialImagePrompt) }
        val snackbarHostState = remember { SnackbarHostState() }
        var isDrawerOpen by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        BackHandler(
            enabled = splashVisible || isDrawerOpen || showQuickTools || showVoiceOverlay || showUiStyleStudio || currentScreen != HeadingScreen.HOME
        ) {
            when {
                splashVisible -> splashVisible = false
                isDrawerOpen -> isDrawerOpen = false
                showUiStyleStudio -> showUiStyleStudio = false
                showQuickTools -> showQuickTools = false
                showVoiceOverlay -> showVoiceOverlay = false
                currentScreen == HeadingScreen.TOOLS || currentScreen == HeadingScreen.SKILLS -> currentScreen = HeadingScreen.TOOLS_HUB
                currentScreen == HeadingScreen.VOICE_LIBRARY || currentScreen == HeadingScreen.VOICE_ENROLLMENT -> currentScreen = HeadingScreen.VOICE
                currentScreen == HeadingScreen.CHAT -> currentScreen = HeadingScreen.CHAT_LANDING
                currentScreen == HeadingScreen.DESKTOP_AGENT -> currentScreen = HeadingScreen.DESKTOP_CONNECTION
                currentScreen == HeadingScreen.OFFLINE_AI -> currentScreen = HeadingScreen.AI_MODELS
                currentScreen in setOf(
                    HeadingScreen.APP_INFO, HeadingScreen.MCP_HUB, HeadingScreen.APPEARANCE,
                    HeadingScreen.CHAT_DATA, HeadingScreen.NOTIFICATIONS,
                    HeadingScreen.AI_MODELS, HeadingScreen.PROVIDERS, HeadingScreen.VOICE, HeadingScreen.PERMISSIONS,
                    HeadingScreen.AI_SETTINGS, HeadingScreen.DEVICE_SETTINGS, HeadingScreen.PRIVACY_SECURITY
                ) -> currentScreen = HeadingScreen.SETTINGS
                currentScreen in setOf(
                    HeadingScreen.TOOLS_HUB, HeadingScreen.MEMORY, HeadingScreen.TASKS,
                    HeadingScreen.DEVICE_INTEL, HeadingScreen.SCREEN_AWARENESS,
                    HeadingScreen.DIAGNOSTICS, HeadingScreen.UBUNTU_CONTROL,
                    HeadingScreen.BROWSER, HeadingScreen.IMAGE_STUDIO, HeadingScreen.TERMUX_BRIDGE,
                    HeadingScreen.AGENT_HUB, HeadingScreen.WORKFLOW_STUDIO,
                    HeadingScreen.DESKTOP_CONNECTION, HeadingScreen.VIEWER_3D,
                    HeadingScreen.PROJECTS, HeadingScreen.AUTOMATION_SCHEDULE
                ) -> currentScreen = HeadingScreen.HUB
                else -> currentScreen = HeadingScreen.HOME
            }
        }

        val activeProviderName = providers.find { it.providerId == activeProviderId }?.displayName ?: activeProviderId.uppercase()
        val activeProviderLabel = "$activeProviderName • $activeModelId"
        val configuredProviderCount = remember(providers, hasKeyProvider) {
            providers.count { hasKeyProvider(it.providerId) }
        }

        CompositionLocalProvider(LocalHeadingPerformanceProfile provides perfProfile) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                        .then(
                            if (uiStyle == HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL) {
                                Modifier.background(HeadingColors.VoidBackground)
                            } else {
                                Modifier.background(
                                    Brush.radialGradient(
                                        colors = listOf(HeadingColors.RadialCenter, HeadingColors.DeepNavy, HeadingColors.VoidBackground),
                                        center = Offset(500f, 360f),
                                        radius = 1200f
                                    )
                                )
                            }
                        )
                ) {
                    HeadingCyberGridBackground()

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    val layoutSpec = rememberHeadingLayoutSpec(maxWidth = maxWidth, maxHeight = maxHeight)
                    val isWideScreen = layoutSpec.useNavigationRail
                    CompositionLocalProvider(LocalHeadingLayoutSpec provides layoutSpec) {
                        val mainPane: @Composable (Modifier) -> Unit = { paneModifier ->
                            Box(modifier = paneModifier) {
                        HeadingScreenRouter(
                            currentScreen = currentScreen,
                            onNavigate = { currentScreen = it },
                            onOpenDrawer = { isDrawerOpen = true },
                            providerFocusId = providerFocusId,
                            onFocusProvider = { providerFocusId = it },
                            chatDraft = chatDraft,
                            onChatDraftChange = { chatDraft = it },
                            onOpenQuickTools = { showQuickTools = true },
                            onOpenVoiceOverlay = { showVoiceOverlay = true },
                            userName = userName,
                            isOnline = isOnline,
                            isSessionActive = isSessionActive,
                            isScreenSharing = isScreenSharing,
                            hasOrbError = hasOrbError,
                            conversationState = conversationState,
                            audioLevel = audioLevel,
                            liveUserTranscript = liveUserTranscript,
                            liveAssistantResponse = liveAssistantResponse,
                            activeProviderLabel = activeProviderLabel,
                            configuredProviderCount = configuredProviderCount,
                            reducedMotion = reducedMotion,
                            networkMode = networkMode,
                            uiStyle = uiStyle,
                            onChangeUiStyle = onChangeUiStyle,
                            onOpenStyleSelector = { showUiStyleStudio = true },
                            activeTaskState = activeTaskState,
                            chatTurns = chatTurns,
                            pendingAttachmentLabel = pendingAttachmentLabel,
                            isChatSending = isChatSending,
                            providers = providers,
                            activeProviderId = activeProviderId,
                            activeModelId = activeModelId,
                            providerHealthStates = providerHealthStates,
                            maskedKeyProvider = maskedKeyProvider,
                            hasKeyProvider = hasKeyProvider,
                            selectedVoice = selectedVoice,
                            selectedLanguage = selectedLanguage,
                            selectedPersonality = selectedPersonality,
                            ownerVoiceEnabled = ownerVoiceEnabled,
                            memories = memories,
                            batteryMetrics = batteryMetrics,
                            hardwareMetrics = hardwareMetrics,
                            networkMetrics = networkMetrics,
                            usbDeviceInfo = usbDeviceInfo,
                            accessibilityEnabled = accessibilityEnabled,
                            notificationsGranted = notificationsGranted,
                            mcpEnabled = mcpEnabled,
                            mcpLanIp = mcpLanIp,
                            mcpActivePin = mcpActivePin,
                            mcpPairedClients = mcpPairedClients,
                            mcpAuditLog = mcpAuditLog,
                            permissionsList = permissionsList,
                            redactedDiagnostics = redactedDiagnostics,
                            onMicTriggered = onMicTriggered,
                            onInterruptVoice = onInterruptVoice,
                            onStopVoiceSession = onStopVoiceSession,
                            onStartScreenSharing = onStartScreenSharing,
                            onStopScreenSharing = onStopScreenSharing,
                            onRequestNotifications = onRequestNotifications,
                            onSendMessage = onSendMessage,
                            onClearChat = onClearChat,
                            onPickPhoto = onPickPhoto,
                            onPickDocument = onPickDocument,
                            onClearAttachment = onClearAttachment,
                            onSelectProvider = onSelectProvider,
                            onSaveProviderKey = onSaveProviderKey,
                            onClearProviderKey = onClearProviderKey,
                            onTestProvider = onTestProvider,
                            onSaveVoiceProfile = onSaveVoiceProfile,
                            onChangeLanguage = onChangeLanguage,
                            onOpenVoiceEnrollment = onOpenVoiceEnrollment,
                            onSearchMemories = onSearchMemories,
                            onAddMemory = onAddMemory,
                            onDeleteMemory = onDeleteMemory,
                            onExportMemoriesJson = onExportMemoriesJson,
                            onClearAllMemories = onClearAllMemories,
                            onResumeTask = onResumeTask,
                            onCancelTask = onCancelTask,
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                            onMeasurePing = onMeasurePing,
                            onToggleMcpEnabled = onToggleMcpEnabled,
                            onGenerateMcpPin = onGenerateMcpPin,
                            onRevokeMcpClient = onRevokeMcpClient,
                            onToggleReducedMotion = onToggleReducedMotion,
                            onChangeNetworkMode = onChangeNetworkMode,
                            onLaunchUrl = onLaunchUrl,
                            toolRecords = toolRecords,
                            autoClickerState = autoClickerState,
                            browserSession = browserSession,
                            onEmergencyStopAutoClicker = onEmergencyStopAutoClicker,
                            onResumeBrowserHandoff = onResumeBrowserHandoff,
                            skills = skills,
                            skillDraftValidation = skillDraftValidation,
                            lastSkillExecutionReport = lastSkillExecutionReport,
                            onGenerateSkillDraft = onGenerateSkillDraft,
                            onSaveSkillMarkdown = onSaveSkillMarkdown,
                            onDiscardSkillDraft = onDiscardSkillDraft,
                            onToggleSkillEnabled = onToggleSkillEnabled,
                            onRunSkill = onRunSkill,
                            onDuplicateSkill = onDuplicateSkill,
                            onDeleteSkill = onDeleteSkill,
                            onLoadSkillVersions = onLoadSkillVersions,
                            onRestoreSkillVersion = onRestoreSkillVersion,
                            voiceProfiles = voiceProfiles,
                            activeVoiceProfileId = activeVoiceProfileId,
                            onDeviceSpeechAvailable = onDeviceSpeechAvailable,
                            voskReady = voskReady,
                            elevenLabsConfigured = elevenLabsConfigured,
                            elevenLabsMaskedKey = elevenLabsMaskedKey,
                            lastVoiceNotice = lastVoiceNotice,
                            onSelectVoiceProfile = onSelectVoiceProfile,
                            onDeleteVoiceProfile = onDeleteVoiceProfile,
                            ubuntuConnectionState = ubuntuConnectionState,
                            ubuntuPairedDevices = ubuntuPairedDevices,
                            ubuntuResources = ubuntuResources,
                            ubuntuDirectoryListing = ubuntuDirectoryListing,
                            ubuntuOpenedFile = ubuntuOpenedFile,
                            ubuntuProcesses = ubuntuProcesses,
                            ubuntuTerminalHistory = ubuntuTerminalHistory,
                            ubuntuAuditLog = ubuntuAuditLog,
                            ubuntuBusy = ubuntuBusy,
                            onPairUbuntuHost = onPairUbuntuHost,
                            onSelectUbuntuDevice = onSelectUbuntuDevice,
                            onRevokeUbuntuDevice = onRevokeUbuntuDevice,
                            onRefreshUbuntuConnection = onRefreshUbuntuConnection,
                            onRefreshUbuntuResources = onRefreshUbuntuResources,
                            onBrowseUbuntuDirectory = onBrowseUbuntuDirectory,
                            onReadUbuntuFile = onReadUbuntuFile,
                            onWriteUbuntuFile = onWriteUbuntuFile,
                            onDeleteUbuntuFile = onDeleteUbuntuFile,
                            onExecuteUbuntuCommand = onExecuteUbuntuCommand,
                            onRefreshUbuntuProcesses = onRefreshUbuntuProcesses,
                            onSignalUbuntuProcess = onSignalUbuntuProcess,
                            extensions = extensions.copy(
                                initialImagePrompt = imageStudioPrompt,
                                onOpenBrowser = { currentScreen = HeadingScreen.BROWSER },
                                onOpenImageStudio = { prompt ->
                                    imageStudioPrompt = prompt
                                    currentScreen = HeadingScreen.IMAGE_STUDIO
                                }
                            ),
                            snackbarHostState = snackbarHostState,
                            scope = scope
                        )

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }

                        if (isWideScreen) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                HeadingNavigationRail(currentScreen = currentScreen, onSelectScreen = { currentScreen = it })
                                mainPane(Modifier.weight(1f).fillMaxHeight())
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                mainPane(Modifier.weight(1f).fillMaxWidth())
                                HeadingBottomDock(
                                    currentScreen = currentScreen,
                                    onSelectScreen = { currentScreen = it },
                                    onCenterMicClick = { showVoiceOverlay = true }
                                )
                            }
                        }

                        if (showQuickTools) {
                            QuickToolsModal(
                                onDismiss = { showQuickTools = false },
                                onToolSelected = { action ->
                                    handleQuickToolSelection(
                                        action = action,
                                        onPickDocument = onPickDocument,
                                        onPrefillChat = { chatDraft = it; currentScreen = HeadingScreen.CHAT },
                                        onNavigate = { currentScreen = it }
                                    )
                                }
                            )
                        }

                        if (showVoiceOverlay) {
                            VoiceAssistantOverlay(
                                isSessionActive = isSessionActive, conversationState = conversationState,
                                audioLevel = audioLevel, liveUserTranscript = liveUserTranscript,
                                liveAssistantResponse = liveAssistantResponse, reducedMotion = reducedMotion,
                                onToggleMicOrSession = onMicTriggered, onInterrupt = onInterruptVoice,
                                onStopSession = onStopVoiceSession, onDismiss = { showVoiceOverlay = false }
                            )
                        }

                        if (showUiStyleStudio) {
                            UiStyleSelectorModal(
                                currentStyle = uiStyle, reducedMotion = reducedMotion, networkMode = networkMode,
                                onSelectStyle = onChangeUiStyle, onToggleReducedMotion = onToggleReducedMotion,
                                onChangeNetworkMode = onChangeNetworkMode, onDismiss = { showUiStyleStudio = false }
                            )
                        }

                        if (showOnboarding) {
                            MultiStepOnboardingModal(
                                onGrantMicPermission = { onGrantMicFromOnboarding(); showOnboarding = false; onCompleteOnboarding() },
                                onContinue = { showOnboarding = false; onCompleteOnboarding() }
                            )
                        }

                        if (ubuntuPendingAction != null) {
                            UbuntuSecurityConfirmationDialog(
                                pending = ubuntuPendingAction,
                                onApprove = onApproveUbuntuAction,
                                onDeny = onDenyUbuntuAction
                            )
                        }

                        AnimatedVisibility(
                            visible = isDrawerOpen,
                            enter = if (reducedMotion) fadeIn(tween(1)) else fadeIn(tween(180)) + slideInHorizontally(tween(200)) { -it },
                            exit = if (reducedMotion) fadeOut(tween(1)) else fadeOut(tween(150)) + slideOutHorizontally(tween(180)) { -it }
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                HeadingDrawerSheetContent(
                                    currentScreen = currentScreen,
                                    userName = userName,
                                    isOnline = isOnline && networkMode != NetworkMode.OFFLINE_ONLY,
                                    onNavigate = { target ->
                                        println("DEBUG_DRAWER_NAVIGATE: $target")
                                        currentScreen = target
                                    },
                                    onClose = {
                                        println("DEBUG_DRAWER_ON_CLOSE")
                                        isDrawerOpen = false
                                    }
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(Color.Black.copy(alpha = 0.56f))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClickLabel = "Close navigation menu",
                                            onClick = {
                                                println("DEBUG_SCRIM_CLICKED")
                                                isDrawerOpen = false
                                            }
                                        )
                                )
                            }
                        }

                        if (splashVisible) {
                            AnimatedSplashScreen(
                                reducedMotion = reducedMotion,
                                onFinished = { splashVisible = false }
                            )
                        }
                    }
                }
            }
        }
    }
}
