package heading.ai.ztra.ui.compose

import androidx.compose.runtime.Immutable
import heading.ai.ztra.agent.AgentRunSnapshot
import heading.ai.ztra.agent.PendingConfirmationRequest
import heading.ai.ztra.agent.TaskReport
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.repository.ChatSession
import heading.ai.ztra.network.provider.ProviderUsageSnapshot
import heading.ai.ztra.util.PdfInspectResult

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
    val onStopTtsPlayback: () -> Unit = {}
)
