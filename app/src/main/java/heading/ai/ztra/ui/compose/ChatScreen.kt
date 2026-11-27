package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.ui.components.HeadingAdaptiveGrid
import heading.ai.ztra.ui.components.LoadingIndicator
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec
import heading.ai.ztra.ui.theme.LocalHeadingUiStyle

/**
 * Screen 2: Chat workspace matching Reference Image 1 (col 2 row 1) + Image 2 (Panel 2).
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
    extensions: HeadingAppExtensions = HeadingAppExtensions(),
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    var showMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val displayUser = userName.ifBlank { "Veer" }
    val layout = LocalHeadingLayoutSpec.current

    LaunchedEffect(chatTurns.size) {
        if (chatTurns.isNotEmpty()) {
            listState.animateScrollToItem(chatTurns.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HeadingTopBar(
            title = "Chat",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(
                    onClick = { extensions.onNewConversation() },
                    modifier = Modifier.size(48.dp).testTag("chat_new_btn")
                ) {
                    Icon(Icons.Default.NoteAdd, contentDescription = "New conversation", tint = HeadingColors.CyanGlow)
                }
                IconButton(
                    onClick = { showHistoryDialog = true },
                    modifier = Modifier.size(48.dp).testTag("chat_history_btn")
                ) {
                    Icon(Icons.Default.History, contentDescription = "Conversation history", tint = HeadingColors.CyanBright)
                }
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(48.dp).testTag("chat_overflow_btn")
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Chat options", tint = HeadingColors.CyanBright)
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        containerColor = HeadingColors.DeepNavy
                    ) {
                        DropdownMenuItem(
                            text = { Text("All Conversations", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.History, null, tint = HeadingColors.CyanGlow) },
                            onClick = {
                                showMenu = false
                                onOpenLanding()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("New Conversation", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.NoteAdd, null, tint = HeadingColors.CyanGlow) },
                            onClick = {
                                showMenu = false
                                extensions.onNewConversation()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Switch AI Provider", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.SettingsApplications, null, tint = HeadingColors.CyanGlow) },
                            onClick = {
                                showMenu = false
                                onOpenProviders()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Screen Awareness", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Visibility, null, tint = HeadingColors.CyanGlow) },
                            onClick = {
                                showMenu = false
                                onOpenScreenAwareness()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear Chat History", color = HeadingColors.NeonRed) },
                            leadingIcon = { Icon(Icons.Default.DeleteSweep, null, tint = HeadingColors.NeonRed) },
                            onClick = {
                                showMenu = false
                                showClearConfirm = true
                            }
                        )
                    }
                }
            }
        )

        if (!LocalHeadingUiStyle.current.useCutCorners) {
            HudCard(
                chamferDp = 12,
                verticalPadding = 8.dp,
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
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        HeadingMiniOrb(size = 28.dp)
                        Column(modifier = Modifier.padding(start = 10.dp)) {
                            Text("HEADING AI", color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("Your AI Assistant", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    HeadingStatusPill(
                        text = activeProviderLabel.substringBefore("•").trim().ifBlank { "Live" },
                        accent = HeadingColors.NeonGreen
                    )
                }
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
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("chat_stop_btn")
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
                        onCopy = { text -> clipboard.setText(AnnotatedString(text)) },
                        onRetry = onSendMessage,
                        isSpeaking = extensions.isTtsSpeaking && extensions.activeSpeakingTurnId == turn.id,
                        onPlayTts = extensions.onPlayChatTurnTts,
                        onStopTts = extensions.onStopTtsPlayback,
                        onDeleteTurn = extensions.onDeleteChatTurn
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

        if (!pendingAttachmentLabel.isNullOrBlank()) {
            FilterChip(
                selected = true,
                onClick = onClearAttachment,
                label = { Text("Attached: $pendingAttachmentLabel", color = HeadingColors.CyanBright, fontSize = 11.sp) },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Remove attachment", tint = HeadingColors.NeonRed, modifier = Modifier.size(15.dp)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = HeadingColors.SurfaceElevated),
                modifier = Modifier.padding(horizontal = layout.horizontalPadding, vertical = 4.dp)
            )
        }

        // Luminous Pill Composer Bar matching Image 1 col 2 & Image 2 Panel 2
        Surface(
            color = HeadingColors.SurfaceCard,
            border = BorderStroke(1.3.dp, HeadingColors.BorderCyanBright),
            shape = RoundedCornerShape(30.dp),
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth()
                .padding(horizontal = layout.horizontalPadding, vertical = 8.dp)
                .defaultMinSize(minHeight = 56.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(HeadingColors.SurfaceElevated.copy(alpha = 0.85f), HeadingColors.DeepNavy.copy(alpha = 0.95f))
                        )
                    )
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    IconButton(
                        onClick = { showAttachMenu = true },
                        modifier = Modifier.size(48.dp).testTag("chat_attach_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(HeadingColors.CyanCore.copy(alpha = 0.16f))
                                .border(1.2.dp, HeadingColors.BorderCyanBright, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Attach image or PDF", tint = HeadingColors.CyanBright, modifier = Modifier.size(20.dp))
                        }
                    }
                    DropdownMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = { showAttachMenu = false },
                        containerColor = HeadingColors.DeepNavy
                    ) {
                        DropdownMenuItem(
                            text = { Text("Attach Photo (Photo Picker)", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Image, null, tint = HeadingColors.CyanGlow) },
                            onClick = {
                                showAttachMenu = false
                                onPickPhoto()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Attach Document / PDF", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Description, null, tint = HeadingColors.CyanGlow) },
                            onClick = {
                                showAttachMenu = false
                                onPickDocument()
                            }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (draftInput.isEmpty()) {
                        Text("Type a message...", color = HeadingColors.TextMuted, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = draftInput,
                        onValueChange = onDraftChange,
                        maxLines = 4,
                        textStyle = TextStyle(color = HeadingColors.TextPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(HeadingColors.CyanGlow),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val clean = draftInput.trim()
                                if (clean.isNotEmpty()) onSendMessage(clean)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("chat_input_field")
                    )
                }

                IconButton(
                    onClick = onOpenVoiceOverlay,
                    modifier = Modifier.size(48.dp).testTag("chat_mic_button")
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "Voice input", tint = HeadingColors.CyanGlow, modifier = Modifier.size(20.dp))
                }

                IconButton(
                    onClick = {
                        val clean = draftInput.trim()
                        if (clean.isNotEmpty()) onSendMessage(clean)
                    },
                    modifier = Modifier.size(48.dp).testTag("chat_send_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .drawBehind {
                                drawCircle(
                                    Brush.radialGradient(listOf(HeadingColors.CyanGlow.copy(alpha = 0.5f), Color.Transparent)),
                                    radius = size.minDimension * 0.68f
                                )
                            }
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(HeadingColors.CyanBright, HeadingColors.CyanCore, HeadingColors.CyanDeep)
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showHistoryDialog) {
        ChatHistoryDialog(
            turnCount = chatTurns.size,
            chatTurns = chatTurns,
            chatSessions = extensions.chatSessions,
            activeSessionId = extensions.activeChatSessionId,
            onSwitchSession = extensions.onSwitchChatSession,
            onNewConversation = extensions.onNewConversation,
            onDismiss = { showHistoryDialog = false }
        )
    }

    if (showClearConfirm) {
        ChatClearConfirmDialog(
            onConfirmClear = onClearChat,
            onDismiss = { showClearConfirm = false }
        )
    }
}
