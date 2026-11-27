package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.data.repository.ChatSession
import heading.ai.ztra.ui.theme.HeadingBrushes
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingHudShape
import heading.ai.ztra.ui.theme.LocalHeadingUiStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StarterChipSpec(
    val title: String,
    val tag: String,
    val icon: ImageVector,
    val prefill: String
)

val DEFAULT_CHAT_STARTERS = listOf(
    StarterChipSpec("Explain Kotlin", "starter_explain_kotlin", Icons.Default.School, "Explain clearly with Kotlin examples: "),
    StarterChipSpec("Make an Image", "starter_make_an_image", Icons.Default.Image, "Create a detailed visual concept or image prompt for: "),
    StarterChipSpec("Write Code", "starter_write_code", Icons.Default.Code, "Help me write or debug clean code for: "),
    StarterChipSpec("Summarize", "starter_summarize", Icons.Default.Description, "Summarize the key points concisely: ")
)

@Composable
fun ChatWelcomeBubble(displayUser: String) {
    val timeLabel = androidx.compose.runtime.remember {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        HeadingBrandLogoMark(size = 40.dp)
        Spacer(modifier = Modifier.width(10.dp))
        HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 14, modifier = Modifier.weight(1f)) {
            Text(text = "Hello $displayUser 👋", color = HeadingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "I'm HEADING AI.\nYour AI assistant is ready.\n\nAsk me anything — code, study, create, automate, or speak naturally.",
                color = HeadingColors.TextPrimary.copy(alpha = 0.92f),
                fontSize = 13.5.sp,
                lineHeight = 19.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = timeLabel, color = HeadingColors.TextMuted, fontSize = 11.sp)
        }
    }
}

@Composable
fun ChatStarterCard(
    chip: StarterChipSpec,
    onSelectPrefill: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = HeadingHudShape(10.dp)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 62.dp)
            .background(HeadingBrushes.CardBackgroundGradient, shape)
            .border(1.25.dp, HeadingColors.BorderCyan, shape)
            .hudFrameDecoration(chamferDp = 10.dp, accentColor = HeadingColors.CyanGlow)
            .clickable { onSelectPrefill(chip.prefill) }
            .testTag(chip.tag)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.radialGradient(listOf(HeadingColors.CyanGlow.copy(alpha = 0.28f), HeadingColors.CyanCore.copy(alpha = 0.10f))))
                .border(1.dp, HeadingColors.BorderCyanBright, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = chip.icon, contentDescription = chip.title, tint = HeadingColors.CyanBright, modifier = Modifier.size(17.dp))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = chip.title, color = HeadingColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ChatTurnItem(
    turn: ChatTurn,
    onCopy: (String) -> Unit,
    onRetry: (String) -> Unit,
    isSpeaking: Boolean = false,
    onPlayTts: (String, String) -> Unit = { _, _ -> },
    onStopTts: () -> Unit = {},
    onDeleteTurn: (String) -> Unit = {}
) {
    val turnTime = androidx.compose.runtime.remember(turn.timestamp) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(turn.timestamp))
    }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (turn.userTranscript.isNotBlank()) {
            val showUserAvatar = !LocalHeadingUiStyle.current.useCutCorners
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Bottom) {
                Surface(
                    color = HeadingColors.CyanCore.copy(alpha = 0.22f),
                    border = BorderStroke(1.2.dp, HeadingColors.CyanGlow),
                    shape = HeadingHudShape(12.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.End) {
                        Text(text = turn.userTranscript, color = HeadingColors.TextPrimary, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(text = turnTime, color = HeadingColors.TextMuted, fontSize = 10.sp)
                    }
                }
                if (showUserAvatar) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(HeadingColors.SurfaceElevated)
                            .border(1.2.dp, HeadingColors.CyanGlow, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = Icons.Default.Person, contentDescription = "User", tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (turn.headingResponse.isNotBlank()) {
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                HeadingBrandLogoMark(size = 32.dp)
                Spacer(modifier = Modifier.width(8.dp))
                HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12, modifier = Modifier.weight(1f)) {
                    Text(text = turn.headingResponse, color = HeadingColors.TextPrimary, fontSize = 14.sp, lineHeight = 20.sp)
                    Spacer(modifier = Modifier.height(8.dp))

                    // Real TTS Playback Mini-Bar (Panel 9)
                    Surface(
                        onClick = { if (isSpeaking) onStopTts() else onPlayTts(turn.id, turn.headingResponse) },
                        color = HeadingColors.DeepNavy.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, if (isSpeaking) HeadingColors.CyanBright else HeadingColors.BorderCyan),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().testTag("chat_tts_btn_${turn.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(if (isSpeaking) HeadingColors.NeonRed else HeadingColors.CyanCore),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isSpeaking) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = if (isSpeaking) "Stop audio" else "Play audio",
                                        tint = androidx.compose.ui.graphics.Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isSpeaking) "Speaking response..." else "Play Response Audio",
                                    color = if (isSpeaking) HeadingColors.CyanBright else HeadingColors.TextMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = if (isSpeaking) "LIVE" else "TTS",
                                color = if (isSpeaking) HeadingColors.NeonGreen else HeadingColors.CyanGlow,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onCopy(turn.headingResponse) }.padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ContentCopy, "Copy response", tint = HeadingColors.TextMuted, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy", color = HeadingColors.TextMuted, fontSize = 11.sp)
                            }
                            if (turn.userTranscript.isNotBlank()) {
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onRetry(turn.userTranscript) }.padding(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Refresh, "Retry message", tint = HeadingColors.CyanBright, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Retry", color = HeadingColors.CyanBright, fontSize = 11.sp)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onDeleteTurn(turn.id) }
                                    .padding(4.dp)
                                    .testTag("chat_delete_turn_${turn.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.DeleteOutline, "Delete message", tint = HeadingColors.TextSubtle, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Delete", color = HeadingColors.TextSubtle, fontSize = 11.sp)
                            }
                        }
                        Text(text = turnTime, color = HeadingColors.TextSubtle, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ChatHistoryDialog(
    turnCount: Int,
    chatTurns: List<ChatTurn>,
    chatSessions: List<ChatSession>,
    activeSessionId: String,
    onSwitchSession: (String) -> Unit,
    onNewConversation: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HeadingColors.SurfaceCard,
        title = { Text("Conversations ($turnCount turns)", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (chatSessions.isNotEmpty()) {
                    Text("Saved Sessions", color = HeadingColors.CyanBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    chatSessions.take(6).forEach { session ->
                        val isCurrent = session.id == activeSessionId
                        TextButton(
                            onClick = { onSwitchSession(session.id); onDismiss() },
                            modifier = Modifier.fillMaxWidth().testTag("chat_session_${session.id}")
                        ) {
                            Text(
                                text = "${if (isCurrent) "▶ " else ""}${session.title} (${session.turns.size})",
                                color = if (isCurrent) HeadingColors.CyanGlow else HeadingColors.TextPrimary,
                                fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                if (chatTurns.isEmpty()) {
                    Text("No messages recorded in this session yet.", color = HeadingColors.TextMuted, fontSize = 13.sp)
                } else {
                    Text("Recent Turns", color = HeadingColors.CyanBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    chatTurns.takeLast(5).forEach { turn ->
                        Text(
                            text = "• ${turn.userTranscript.ifBlank { "(Voice turn)" }}",
                            color = HeadingColors.CyanBright, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onNewConversation(); onDismiss() }) { Text("New Chat", color = HeadingColors.NeonGreen) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = HeadingColors.CyanGlow) } }
    )
}

@Composable
fun ChatClearConfirmDialog(
    onConfirmClear: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HeadingColors.SurfaceCard,
        title = { Text("Clear Chat History?", color = HeadingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "This clears messages in the current conversation session.",
                color = HeadingColors.TextMuted, fontSize = 13.sp,
                modifier = Modifier.testTag("chat_clear_confirm_dialog")
            )
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirmClear() }, modifier = Modifier.testTag("chat_clear_confirm_yes")) {
                Text("Clear", color = HeadingColors.NeonRed, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = HeadingColors.TextMuted) } }
    )
}
