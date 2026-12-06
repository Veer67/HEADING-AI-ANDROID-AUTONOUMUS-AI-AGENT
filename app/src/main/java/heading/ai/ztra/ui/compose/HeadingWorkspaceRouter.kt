package heading.ai.ztra.ui.compose

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import heading.ai.ztra.automation.skills.SkillExecutionReport
import heading.ai.ztra.data.memory.SkillEntity
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.mcp.McpPairedClient
import heading.ai.ztra.mcp.PairedDesktopDevice
import heading.ai.ztra.mcp.UbuntuAuditEntry
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.mcp.UbuntuSystemResources
import heading.ai.ztra.network.provider.AiProvider
import heading.ai.ztra.ui.theme.HeadingUiStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun HeadingWorkspaceRouter(
    currentScreen: HeadingScreen,
    onNavigate: (HeadingScreen) -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    onOpenStyleSelector: () -> Unit,
    isScreenSharing: Boolean,
    reducedMotion: Boolean,
    networkMode: NetworkMode,
    uiStyle: HeadingUiStyle,
    onChangeUiStyle: (HeadingUiStyle) -> Unit,
    providers: List<AiProvider>,
    hasKeyProvider: (String) -> Boolean,
    mcpEnabled: Boolean,
    mcpPairedClients: List<McpPairedClient>,
    onStopScreenSharing: () -> Unit,
    onExportMemoriesJson: suspend () -> String,
    onClearAllMemories: () -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onChangeNetworkMode: (NetworkMode) -> Unit,
    skills: List<SkillEntity>,
    lastSkillExecutionReport: SkillExecutionReport?,
    onRunSkill: (String) -> Unit,
    ubuntuConnectionState: UbuntuConnectionState,
    ubuntuPairedDevices: List<PairedDesktopDevice>,
    ubuntuResources: UbuntuSystemResources?,
    ubuntuAuditLog: List<UbuntuAuditEntry>,
    ubuntuBusy: Boolean,
    onPairUbuntuHost: (String, String) -> Unit,
    onSelectUbuntuDevice: (String) -> Unit,
    onRevokeUbuntuDevice: (String) -> Unit,
    onRefreshUbuntuConnection: () -> Unit,
    onRefreshUbuntuResources: () -> Unit,
    onExecuteUbuntuCommand: (String) -> Unit,
    extensions: HeadingAppExtensions,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope
) {
    when (currentScreen) {
        HeadingScreen.AGENT_HUB -> AgentHubScreen(
            extensions = extensions,
            onNavigate = onNavigate,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.WORKFLOW_STUDIO -> WorkflowStudioScreen(
            skills = skills,
            lastExecutionReport = lastSkillExecutionReport,
            extensions = extensions,
            onRunWorkflow = onRunSkill,
            onNavigate = onNavigate,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.OFFLINE_AI -> OfflineAiCenterScreen(
            extensions = extensions,
            onChangeNetworkMode = onChangeNetworkMode,
            onLaunchOfflineChat = { onNavigate(HeadingScreen.CHAT) },
            onBack = { onNavigate(HeadingScreen.AI_MODELS) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.DESKTOP_CONNECTION -> DesktopConnectionScreen(
            connectionState = ubuntuConnectionState,
            pairedDevices = ubuntuPairedDevices,
            busyAction = ubuntuBusy,
            onPairHost = onPairUbuntuHost,
            onSelectDevice = onSelectUbuntuDevice,
            onRevokeDevice = onRevokeUbuntuDevice,
            onRefreshConnection = onRefreshUbuntuConnection,
            onNavigate = onNavigate,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            extensions = extensions
        )

        HeadingScreen.DESKTOP_AGENT -> DesktopAgentScreen(
            connectionState = ubuntuConnectionState,
            resources = ubuntuResources,
            auditEntries = ubuntuAuditLog,
            busyAction = ubuntuBusy,
            onRefreshResources = onRefreshUbuntuResources,
            onExecuteCommand = onExecuteUbuntuCommand,
            onNavigate = onNavigate,
            onBack = { onNavigate(HeadingScreen.DESKTOP_CONNECTION) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.VIEWER_3D -> Viewer3DScreen(
            reducedMotion = reducedMotion,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.PROJECTS -> ProjectsWorkspaceScreen(
            extensions = extensions,
            onOpenLinkedChat = { sessionId ->
                extensions.onSwitchChatSession(sessionId)
                onNavigate(HeadingScreen.CHAT)
            },
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.AUTOMATION_SCHEDULE -> AutomationScheduleScreen(
            extensions = extensions,
            onBack = { onNavigate(HeadingScreen.HUB) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.AI_SETTINGS -> AiSettingsScreen(
            networkMode = networkMode,
            extensions = extensions,
            onChangeNetworkMode = { mode ->
                onChangeNetworkMode(mode)
                scope.launch { snackbarHostState.showSnackbar("Policy updated: ${mode.label}") }
            },
            onNavigate = onNavigate,
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.DEVICE_SETTINGS -> DeviceSettingsScreen(
            currentUiStyle = uiStyle,
            reducedMotion = reducedMotion,
            extensions = extensions,
            onChangeUiStyle = onChangeUiStyle,
            onToggleReducedMotion = onToggleReducedMotion,
            onOpenStyleSelector = onOpenStyleSelector,
            onNavigate = onNavigate,
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )

        HeadingScreen.PRIVACY_SECURITY -> PrivacySecuritySettingsScreen(
            providers = providers,
            hasKeyProvider = hasKeyProvider,
            isScreenSharing = isScreenSharing,
            mcpEnabled = mcpEnabled,
            mcpClients = mcpPairedClients,
            pairedDesktops = ubuntuPairedDevices,
            extensions = extensions,
            onStopScreenSharing = onStopScreenSharing,
            onExportMemoriesJson = onExportMemoriesJson,
            onClearAllMemories = onClearAllMemories,
            onNavigate = onNavigate,
            onBack = { onNavigate(HeadingScreen.SETTINGS) },
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            scope = scope
        )

        else -> Unit
    }
}
