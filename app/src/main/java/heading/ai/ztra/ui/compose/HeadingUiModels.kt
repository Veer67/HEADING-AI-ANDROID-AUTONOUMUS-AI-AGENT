package heading.ai.ztra.ui.compose

import androidx.compose.runtime.Immutable
import heading.ai.ztra.agent.AgentRunSnapshot
import heading.ai.ztra.agent.PendingConfirmationRequest
import heading.ai.ztra.agent.TaskReport
import heading.ai.ztra.ai.offline.DeviceCapabilityProfile
import heading.ai.ztra.ai.offline.LocalModelDownloadEvent
import heading.ai.ztra.audio.ElevenLabsVoiceClient
import heading.ai.ztra.audio.ElevenLabsVoiceSummary
import heading.ai.ztra.automation.accessibility.AccessibilityBridgeStatus
import heading.ai.ztra.automation.browser.HeadingBrowserController
import heading.ai.ztra.automation.task.BackgroundTaskItem
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.memory.BrowserBookmarkEntity
import heading.ai.ztra.data.memory.BrowserHistoryEntity
import heading.ai.ztra.data.memory.LocalModelEntity
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.preferences.MotionIntensity
import heading.ai.ztra.data.repository.AgentProfileItem
import heading.ai.ztra.data.repository.AgentProfileStore
import heading.ai.ztra.data.repository.ChatSession
import heading.ai.ztra.data.repository.ProjectWorkspaceItem
import heading.ai.ztra.device.HardwareCapabilityReport
import heading.ai.ztra.mcp.DiscoveredDesktopHost
import heading.ai.ztra.mcp.McpPairingPin
import heading.ai.ztra.mcp.TermuxAllowedCommand
import heading.ai.ztra.mcp.TermuxBridgeStatus
import heading.ai.ztra.network.image.GeneratedImageResult
import heading.ai.ztra.network.provider.LoadedLocalModelState
import heading.ai.ztra.network.provider.ProviderProxyConfig
import heading.ai.ztra.network.provider.ProviderUsageSnapshot
import heading.ai.ztra.util.PdfInspectResult
import java.io.File

/**
 * Bundled optional state & action callbacks for expanded 14-screen functionality
 * so HeadingAiApp and HeadingScreenRouter remain compact and readable (<500 lines).
 */
@Immutable
data class HeadingAppExtensions(
    val chatSessions: List<ChatSession> = emptyList(),
    val activeChatSessionId: String = "default",
    val onNewConversation: () -> Unit = {},
    val onSwitchChatSession: (String) -> Unit = {},
    val onStopGeneratingChat: () -> Unit = {},
    val taskHistory: List<TaskExecutionStore.TaskHistoryItem> = emptyList(),
    val onClearTaskHistory: () -> Unit = {},
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val onUpdateTtsParams: (Float, Float) -> Unit = { _, _ -> },
    val onStopVoiceSessionExplicit: () -> Unit = {},
    val preferredSttProvider: String = "auto",
    val preferredTtsProvider: String = "auto",
    val wakeWordEnabled: Boolean = true,
    val voiceCapabilitySummary: String = "",
    val onChangeSttProvider: (String) -> Unit = {},
    val onChangeTtsProvider: (String) -> Unit = {},
    val onToggleWakeWord: (Boolean) -> Unit = {},
    val disabledProviderIds: Set<String> = emptySet(),
    val providerUsageSnapshots: Map<String, ProviderUsageSnapshot> = emptyMap(),
    val onToggleProviderEnabled: (String, Boolean) -> Unit = { _, _ -> },
    val onUpdateMemory: (MemoryEntity, String, String) -> Unit = { _, _, _ -> },
    val memoryRetentionDays: Int = 0,
    val onChangeMemoryRetentionDays: (Int) -> Unit = {},
    val onPurgeExpiredMemories: suspend () -> Int = { 0 },
    val lastInspectedPdf: PdfInspectResult? = null,
    val onClearInspectedPdf: () -> Unit = {},
    val onInspectActiveScreen: suspend () -> Pair<String, List<String>> = {
        "Start a Screen Sharing session first to inspect screen context." to emptyList()
    },
    val agentSnapshot: AgentRunSnapshot? = null,
    val pendingConfirmation: PendingConfirmationRequest? = null,
    val recentTaskReports: List<TaskReport> = emptyList(),
    val onApprovePendingAction: (String) -> Unit = {},
    val onDenyPendingAction: (String) -> Unit = {},
    val onPauseAgent: () -> Unit = {},
    val onResumeAgent: () -> Unit = {},
    val onCancelAgent: () -> Unit = {},
    val mcpServerRunning: Boolean = false,
    val mcpServerPort: Int = 8765,
    val mcpLanIp: String = "",
    val mcpActivePin: McpPairingPin? = null,
    val discoveredDesktopHosts: List<DiscoveredDesktopHost> = emptyList(),
    val isScanningLanDesktops: Boolean = false,
    val onScanLanDesktops: () -> Unit = {},
    val onPairDesktopPayload: (String) -> Boolean = { false },
    val mcpRemoteConfigSnippet: String = "",
    val mcpClaudeCodeCommand: String = "",
    val onGenerateMobilePairPin: () -> Unit = {},
    val onStartMcpServer: () -> Unit = {},
    val onStopMcpServer: () -> Unit = {},
    val onUpdateMcpClientScopes: (String, Set<String>) -> Unit = { _, _ -> },
    val onToggleFavoriteSession: (String) -> Unit = {},
    val onDeleteChatSession: (String) -> Unit = {},
    val onDeleteChatTurn: (String) -> Unit = {},
    val onClearAllChatSessions: () -> Unit = {},
    val autoPlayTts: Boolean = false,
    val onToggleAutoPlayTts: (Boolean) -> Unit = {},
    val isTtsSpeaking: Boolean = false,
    val activeSpeakingTurnId: String? = null,
    val onTestVoice: (String, (Boolean, String) -> Unit) -> Unit = { _, cb ->
        cb(false, "TTS engine unavailable in isolated preview.")
    },
    val onPlayChatTurnTts: (String, String) -> Unit = { _, _ -> },
    val onStopTtsPlayback: () -> Unit = {},
    // --- Virtual Cursor, Accessibility Bridge, Background Tasks, File Sharing & Hardware Upgrade ---
    val cursorEnabled: Boolean = true,
    val cursorUseAccessibilityOverlay: Boolean = true,
    val overlayPermissionGranted: Boolean = false,
    val cursorPositionLabel: String = "Pointer inactive",
    val onToggleCursorEnabled: (Boolean) -> Unit = {},
    val onToggleCursorOverlayMode: (Boolean) -> Unit = {},
    val onRequestOverlayPermission: () -> Unit = {},
    val onCenterTestCursor: () -> Unit = {},
    val onHideCursor: () -> Unit = {},
    val accessibilityBridgeStatus: AccessibilityBridgeStatus = AccessibilityBridgeStatus(),
    val accessibilityConsentExplained: Boolean = false,
    val onMarkAccessibilityExplained: () -> Unit = {},
    val backgroundTasks: List<BackgroundTaskItem> = emptyList(),
    val onQueueBackgroundTask: (String, String, Long, Boolean) -> Unit = { _, _, _, _ -> },
    val onCancelBackgroundTask: (String) -> Unit = {},
    val onClearCompletedBackgroundTasks: () -> Unit = {},
    val shareRequireConfirmation: Boolean = true,
    val shareAllowMultipleFiles: Boolean = true,
    val shareProviderAuthority: String = "",
    val onToggleShareRequireConfirmation: (Boolean) -> Unit = {},
    val onToggleShareAllowMultiple: (Boolean) -> Unit = {},
    val onShareSampleExport: () -> Unit = {},
    val hardwareCapabilityReport: HardwareCapabilityReport? = null,
    val onRequestWriteSettingsPermission: () -> Unit = {},
    val onCaptureCamera: () -> Unit = {},
    val cameraPermissionGranted: Boolean = false,
    val quickToolsCount: Int = 0,
    val onQuickRunToolInChat: suspend (String) -> String = { "Tool unavailable in isolated preview." },
    val onOpenToolsHub: () -> Unit = {},
    val onOpenDesktopControl: () -> Unit = {},
    // --- Stage 1 Unified Compose HUD & Motion Controls ---
    val motionIntensity: MotionIntensity = MotionIntensity.BALANCED,
    val onChangeMotionIntensity: (MotionIntensity) -> Unit = {},
    val useLegacyWebViewHud: Boolean = false,
    val onToggleLegacyWebViewHud: (Boolean) -> Unit = {},
    val onEnrollElevenLabsClone: suspend (String, File, Int, Boolean) -> Result<String> = { _, _, _, _ ->
        Result.failure(IllegalStateException("ElevenLabs cloning unavailable in preview."))
    },
    val onOwnerProfileChanged: () -> Unit = {},
    // --- Stage 2 Credential & Optional HTTPS Proxy Adapter ---
    val proxyConfig: ProviderProxyConfig = ProviderProxyConfig(),
    val onSaveProxyConfig: (Boolean, String, String?) -> Result<String> = { _, _, _ ->
        Result.failure(IllegalStateException("Proxy adapter unavailable in isolated preview."))
    },
    val onClearProxyConfig: () -> Unit = {},
    // --- Stage 3 ElevenLabs Streaming TTS & Credits System ---
    val elevenLabsModelId: String = "eleven_flash_v2_5",
    val onChangeElevenLabsModel: (String) -> Unit = {},
    val elevenLabsConfigured: Boolean = false,
    val elevenLabsMaskedKey: String = "Not configured",
    val elevenLabsVoiceId: String = ElevenLabsVoiceClient.DEFAULT_VOICE_ID,
    val elevenLabsQuotaLabel: String = "",
    val elevenLabsTier: String = "",
    val elevenLabsCreditsUsed: Int = 0,
    val elevenLabsCreditsLimit: Int = 0,
    val elevenLabsLastCharsCharged: Int = 0,
    val elevenLabsAccountVoices: List<ElevenLabsVoiceSummary> = emptyList(),
    val onRefreshElevenLabsQuota: suspend () -> String = { "Configure ElevenLabs key first" },
    val onSaveElevenLabsApiKey: (String) -> Unit = {},
    val onClearElevenLabsApiKey: () -> Unit = {},
    val onSetElevenLabsVoiceId: (String) -> Unit = {},
    val onLookupElevenLabsVoice: suspend (String) -> Result<ElevenLabsVoiceSummary> = {
        Result.failure(IllegalStateException("ElevenLabs lookup unavailable in preview."))
    },
    val onLoadElevenLabsVoices: suspend () -> Result<List<ElevenLabsVoiceSummary>> = {
        Result.failure(IllegalStateException("ElevenLabs voice list unavailable in preview."))
    },
    val onPlayElevenLabsPreviewUrl: (String) -> Result<String> = {
        Result.failure(IllegalStateException("Preview playback unavailable in preview."))
    },
    // --- Stage 4 On-Device Offline AI (LiteRT-LM + DeviceCapabilityManager) ---
    val deviceCapabilityProfile: DeviceCapabilityProfile? = null,
    val localModels: List<LocalModelEntity> = emptyList(),
    val localModelDownloadEvent: LocalModelDownloadEvent = LocalModelDownloadEvent(),
    val loadedLocalModelState: LoadedLocalModelState = LoadedLocalModelState(),
    val onStartModelDownload: (String) -> Unit = {},
    val onCancelModelDownload: (String) -> Unit = {},
    val onLoadLocalModel: (LocalModelEntity) -> Unit = {},
    val onUnloadLocalModel: () -> Unit = {},
    val onDeleteLocalModel: (String) -> Unit = {},
    val onImportLocalModelFile: () -> Unit = {},
    // --- Stage 5 Integrated Safe WebView Browser ("Ask HEADING") ---
    val browserController: HeadingBrowserController? = null,
    val browserBookmarks: List<BrowserBookmarkEntity> = emptyList(),
    val browserHistory: List<BrowserHistoryEntity> = emptyList(),
    val onRecordBrowserHistory: (String, String) -> Unit = { _, _ -> },
    val onToggleBrowserBookmark: (String, String) -> Unit = { _, _ -> },
    val onDeleteBrowserBookmark: (Long) -> Unit = {},
    val onClearBrowserHistory: () -> Unit = {},
    val onOpenBrowser: () -> Unit = {},
    // --- Stage 6 Cloudflare Workers AI Image Studio ---
    val initialImagePrompt: String = "",
    val cfHasCredentials: Boolean = false,
    val cfMaskedAccountId: String = "Not configured",
    val cfMaskedToken: String = "Not configured",
    val cfNeuronsUsedToday: Long = 0L,
    val onSaveCloudflareCredentials: (String, String) -> Unit = { _, _ -> },
    val onClearCloudflareCredentials: () -> Unit = {},
    val onGenerateCloudflareImage: suspend (String, String, String, Int, Int, Int) -> Result<GeneratedImageResult> = { _, _, _, _, _, _ ->
        Result.failure(IllegalStateException("Cloudflare Image Studio unavailable in preview."))
    },
    val onSaveGeneratedImageToGallery: (String) -> String = { "MediaStore unavailable in preview." },
    val onShareGeneratedImage: (String) -> Unit = {},
    val onOpenImageStudio: (String) -> Unit = {},
    // --- Stage 7 Optional Loopback Termux / Proot Bridge ---
    val termuxStatus: TermuxBridgeStatus = TermuxBridgeStatus(),
    val onToggleTermuxEnabled: (Boolean) -> Unit = {},
    val onConfigureTermux: (String, String) -> Result<String> = { _, _ ->
        Result.failure(IllegalStateException("Termux bridge unavailable in preview."))
    },
    val onProbeTermuxHealth: suspend () -> Result<String> = {
        Result.failure(IllegalStateException("Termux bridge unavailable in preview."))
    },
    val onExecuteTermuxCommand: suspend (TermuxAllowedCommand, String, Boolean) -> Result<String> = { _, _, _ ->
        Result.failure(IllegalStateException("Termux bridge unavailable in preview."))
    },
    // --- Stage 8 Redesigned Workspaces, Routing, Cost Guardrails & Offline Context ---
    val agentProfiles: List<AgentProfileItem> = AgentProfileStore.builtInAgents(),
    val onSaveCustomAgent: (String?, String, String, String, String, List<String>) -> Unit = { _, _, _, _, _, _ -> },
    val onDeleteCustomAgent: (String) -> Unit = {},
    val onLaunchAgentTask: (String, String) -> Unit = { _, _ -> },
    val projectWorkspaces: List<ProjectWorkspaceItem> = emptyList(),
    val onSaveProjectWorkspace: (ProjectWorkspaceItem) -> Unit = {},
    val onDeleteProjectWorkspace: (String) -> Unit = {},
    val onLinkSessionToProject: (String, String) -> Unit = { _, _ -> },
    val freeTierPreferred: Boolean = true,
    val onToggleFreeTierPreferred: (Boolean) -> Unit = {},
    val paidApiWarningEnabled: Boolean = true,
    val onTogglePaidApiWarning: (Boolean) -> Unit = {},
    val routingPriorityMode: String = "AUTO",
    val onChangeRoutingPriorityMode: (String) -> Unit = {},
    val biometricAppLockEnabled: Boolean = false,
    val onToggleBiometricAppLock: (Boolean) -> Unit = {},
    val offlineContextTokens: Int = 2048,
    val onChangeOfflineContextTokens: (Int) -> Unit = {}
)
