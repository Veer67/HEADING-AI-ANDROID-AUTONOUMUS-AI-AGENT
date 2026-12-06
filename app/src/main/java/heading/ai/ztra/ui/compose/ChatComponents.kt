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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.ui.theme.HeadingBrushes
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingHudShape
import heading.ai.ztra.ui.theme.LocalHeadingUiStyle
import kotlinx.coroutines.delay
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
    val timeLabel = remember {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
    }
    Spacer(modifier = Modifier.height(6.dp))
    HudCard(
        borderColor = HeadingColors.BorderCyanBright,
        chamferDp = 14,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_index_welcome_card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            HeadingMiniOrb(size = 44.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Hello $displayUser",
                    color = HeadingColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "HEADING AI • Ready to help",
                    color = HeadingColors.CyanGlow,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(text = timeLabel, color = HeadingColors.TextMuted, fontSize = 10.sp)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Ask a question, share a photo or PDF, or tap a starter below to begin.",
            color = HeadingColors.TextPrimary.copy(alpha = 0.92f),
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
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
    onDeleteTurn: (String) -> Unit = {},
    onSaveMemory: (String) -> Unit = {}
) {
    val turnTime = remember(turn.timestamp) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(turn.timestamp))
    }
    var copiedRecently by remember(turn.id) { mutableStateOf(false) }
    var savedMemoryRecently by remember(turn.id) { mutableStateOf(false) }
    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(1800L)
            copiedRecently = false
        }
    }
    LaunchedEffect(savedMemoryRecently) {
        if (savedMemoryRecently) {
            delay(2000L)
            savedMemoryRecently = false
        }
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
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (copiedRecently) HeadingColors.NeonGreen.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable {
                                        onCopy(turn.headingResponse)
                                        copiedRecently = true
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("chat_copy_turn_${turn.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (copiedRecently) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = "Copy response",
                                    tint = if (copiedRecently) HeadingColors.NeonGreen else HeadingColors.CyanBright,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (copiedRecently) "Copied" else "Copy",
                                    color = if (copiedRecently) HeadingColors.NeonGreen else HeadingColors.CyanBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (savedMemoryRecently) HeadingColors.CyanCore.copy(alpha = 0.2f) else Color.Transparent)
                                    .clickable {
                                        onSaveMemory(turn.headingResponse)
                                        savedMemoryRecently = true
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("chat_save_memory_${turn.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (savedMemoryRecently) Icons.Default.Check else Icons.Default.BookmarkAdd,
                                    contentDescription = "Save to Memory",
                                    tint = if (savedMemoryRecently) HeadingColors.NeonGreen else HeadingColors.CyanGlow,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = if (savedMemoryRecently) "Saved" else "Remember",
                                    color = if (savedMemoryRecently) HeadingColors.NeonGreen else HeadingColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            if (turn.userTranscript.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onRetry(turn.userTranscript) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Refresh, "Retry message", tint = HeadingColors.CyanBright, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Retry", color = HeadingColors.CyanBright, fontSize = 11.sp)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onDeleteTurn(turn.id) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("chat_delete_turn_${turn.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.DeleteOutline, "Delete message", tint = HeadingColors.TextSubtle, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(text = turnTime, color = HeadingColors.TextSubtle, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

