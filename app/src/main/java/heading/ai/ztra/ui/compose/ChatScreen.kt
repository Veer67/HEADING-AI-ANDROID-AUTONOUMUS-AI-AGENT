package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.ui.components.HeadingAdaptiveGrid
import heading.ai.ztra.ui.components.LoadingIndicator
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Screen 2: Index-HUD themed Chat Workspace featuring Gemini-style output & full-chat copy,
 * integrated Room Memory controls, and direct Camera / Photo / File upload buttons.
 */
@Composable
fun ChatWorkspaceScreen(
    userName: String,
    activeProviderLabel: String,
    chatTurns: List<ChatTurn>,
    pendingAttachmentLabel: String?,
    isSending: Boolean,
    draftInput: String,
    onDraftChange: (String) -> Unit,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onClearAttachment: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickDocument: () -> Unit,
    onClearChat: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenScreenAwareness: () -> Unit = {},
    onOpenVoiceOverlay: () -> Unit,
    onOpenLanding: () -> Unit = {},
    memories: List<MemoryEntity> = emptyList(),
    onAddMemory: suspend (String) -> String = { "Saved" },
    onDeleteMemory: (Long) -> Unit = {},
    onOpenMemoryCenter: () -> Unit = {},
    extensions: HeadingAppExtensions = HeadingAppExtensions(),
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var showToolsDialog by remember { mutableStateOf(false) }
    var copiedFullChat by remember { mutableStateOf(false) }
    var statusBannerMsg by remember { mutableStateOf<String?>(null) }

    val displayUser = userName.ifBlank { "Veer" }
    val layout = LocalHeadingLayoutSpec.current

    LaunchedEffect(chatTurns.size) {
        if (chatTurns.isNotEmpty()) {
            listState.animateScrollToItem(chatTurns.size - 1)
        }
    }
    LaunchedEffect(copiedFullChat) {
        if (copiedFullChat) {
            delay(2000L)
            copiedFullChat = false
        }
    }
    LaunchedEffect(statusBannerMsg) {
        if (statusBannerMsg != null) {
            delay(2200L)
            statusBannerMsg = null
        }
    }

    val copyFullConversation: () -> Unit = {
        if (chatTurns.isNotEmpty()) {
            val formatted = buildString {
                appendLine("HEADING AI Conversation")
                chatTurns.forEach { t ->
                    if (t.userTranscript.isNotBlank()) appendLine("You: ${t.userTranscript}")
                    if (t.headingResponse.isNotBlank()) appendLine("HEADING AI: ${t.headingResponse}")
                    appendLine()
                }
            }.trim()
            clipboard.setText(AnnotatedString(formatted))
            copiedFullChat = true
            statusBannerMsg = "Full conversation copied to clipboard"
        } else {
            statusBannerMsg = "No messages to copy yet"
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ChatTopHeaderBar(
            copiedFullChat = copiedFullChat,
            memoriesCount = memories.size,
            onBack = onBack,
            onOpenVoiceOverlay = onOpenVoiceOverlay,
            onCopyFullChat = copyFullConversation,
            onNewConversation = { extensions.onNewConversation() },
            onOpenHistory = { showHistoryDialog = true },
            onOpenMemory = { showMemoryDialog = true },
            onOpenLanding = onOpenLanding,
            onOpenProviders = onOpenProviders,
            onOpenScreenAwareness = onOpenScreenAwareness,
            onRequestClearChat = { showClearConfirm = true }
        )

        // Compact Chat Status Strip: Tap provider to switch AI, or Memory chip to manage facts
        HudCard(
            chamferDp = 12,
            verticalPadding = 6.dp,
            horizontalPadding = 12.dp,
            modifier = Modifier
                .widthIn(max = 820.dp)
                .padding(horizontal = layout.horizontalPadding, vertical = 4.dp)
                .testTag("chat_tactical_header_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = onOpenProviders,
                    color = HeadingColors.SurfaceElevated.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        HeadingMiniOrb(size = 28.dp)
                        Column(modifier = Modifier.padding(start = 8.dp)) {
                            Text(
                                text = activeProviderLabel.substringBefore("•").trim().ifBlank { "HEADING AI" },
                                color = HeadingColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tap to switch AI • Tools active",
                                color = HeadingColors.CyanGlow,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { showMemoryDialog = true },
                        color = HeadingColors.CyanCore.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("chat_memory_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.Memory, contentDescription = "Memory Core", tint = HeadingColors.CyanBright, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Memory (${memories.size})",
                                color = HeadingColors.CyanBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    HeadingStatusPill(
                        text = if (isSending) "SYNC" else "READY",
                        accent = if (isSending) HeadingColors.CyanGlow else HeadingColors.NeonGreen
                    )
                }
            }
        }

        if (statusBannerMsg != null) {
            Surface(
                color = HeadingColors.NeonGreen.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, HeadingColors.NeonGreen),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .padding(horizontal = layout.horizontalPadding, vertical = 2.dp)
            ) {
                Text(
                    text = statusBannerMsg.orEmpty(),
                    color = HeadingColors.NeonGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        if (isSending) {
            Row(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .padding(horizontal = layout.horizontalPadding, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinearProgressIndicator(
                    color = HeadingColors.CyanGlow,
                    trackColor = HeadingColors.DeepNavy,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { extensions.onStopGeneratingChat() },
                    border = BorderStroke(1.dp, HeadingColors.NeonRed),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("chat_stop_btn")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop generating", tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                    Text("Stop", color = HeadingColors.NeonRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 820.dp)
                .fillMaxWidth()
                .padding(horizontal = layout.horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (chatTurns.isEmpty()) {
                item { ChatWelcomeBubble(displayUser = displayUser) }
                item {
                    HeadingAdaptiveGrid(
                        items = DEFAULT_CHAT_STARTERS,
                        columns = layout.starterGridColumns,
                        horizontalSpacing = 10.dp,
                        verticalSpacing = 10.dp
                    ) { chip, cellModifier ->
                        ChatStarterCard(
                            chip = chip,
                            onSelectPrefill = onDraftChange,
                            modifier = cellModifier
                        )
                    }
                }
            } else {
                items(chatTurns, key = { it.id }) { turn ->
                    ChatTurnItem(
                        turn = turn,
                        onCopy = { text ->
                            clipboard.setText(AnnotatedString(text))
                            statusBannerMsg = "Response copied to clipboard"
                        },
                        onRetry = onSendMessage,
                        isSpeaking = extensions.isTtsSpeaking && extensions.activeSpeakingTurnId == turn.id,
                        onPlayTts = extensions.onPlayChatTurnTts,
                        onStopTts = extensions.onStopTtsPlayback,
                        onDeleteTurn = extensions.onDeleteChatTurn,
                        onSaveMemory = { text ->
                            scope.launch {
                                val res = onAddMemory(text.take(280))
                                statusBannerMsg = res
                            }
                        }
                    )
                }
            }
            if (isSending) {
                item {
                    LoadingIndicator(
                        label = "HEADING ($activeProviderLabel) is generating...",
                        modifier = Modifier.testTag("chat_typing_indicator")
                    )
                }
            }
        }

        ChatMediaActionDock(
            horizontalPadding = layout.horizontalPadding,
            copiedFullChat = copiedFullChat,
            pendingAttachmentLabel = pendingAttachmentLabel,
            onClearAttachment = onClearAttachment,
            onCaptureCamera = extensions.onCaptureCamera,
            onPickPhoto = onPickPhoto,
            onPickDocument = onPickDocument,
            onOpenTools = { showToolsDialog = true },
            onCopyFullChat = copyFullConversation
        )

        ChatInputComposerBar(
            horizontalPadding = layout.horizontalPadding,
            draftInput = draftInput,
            pendingAttachmentLabel = pendingAttachmentLabel,
            onDraftChange = onDraftChange,
            onSendMessage = onSendMessage,
            onCaptureCamera = extensions.onCaptureCamera,
            onPickPhoto = onPickPhoto,
            onPickDocument = onPickDocument,
            onOpenVoiceOverlay = onOpenVoiceOverlay
        )
    }

    if (showMemoryDialog) {
        ChatMemoryQuickDialog(
            memories = memories,
            onSaveFact = { fact ->
                scope.launch {
                    statusBannerMsg = onAddMemory(fact)
                }
            },
            onDeleteMemory = onDeleteMemory,
            onOpenFullMemoryCore = onOpenMemoryCenter,
            onDismiss = { showMemoryDialog = false }
        )
    }

    if (showHistoryDialog) {
        ChatHistoryDialog(
            turnCount = chatTurns.size,
            chatTurns = chatTurns,
            chatSessions = extensions.chatSessions,
            activeSessionId = extensions.activeChatSessionId,
            onSwitchSession = extensions.onSwitchChatSession,
            onNewConversation = extensions.onNewConversation,
            onDismiss = { showHistoryDialog = false },
            onToggleFavoriteSession = extensions.onToggleFavoriteSession,
            onDeleteSession = extensions.onDeleteChatSession
        )
    }

    if (showToolsDialog) {
        ChatToolsQuickDialog(
            toolsCount = extensions.quickToolsCount,
            cursorEnabled = extensions.cursorEnabled,
            onToggleCursor = extensions.onToggleCursorEnabled,
            onRunTool = { toolId ->
                scope.launch {
                    statusBannerMsg = extensions.onQuickRunToolInChat(toolId)
                }
            },
            onOpenToolsHub = extensions.onOpenToolsHub,
            onOpenDesktopPairing = extensions.onOpenDesktopControl,
            onDismiss = { showToolsDialog = false }
        )
    }

    if (showClearConfirm) {
        ChatClearConfirmDialog(
            onConfirmClear = onClearChat,
            onDismiss = { showClearConfirm = false }
        )
    }
    }
}
