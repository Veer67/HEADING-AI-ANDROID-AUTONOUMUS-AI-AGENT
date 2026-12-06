package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.data.repository.ChatSession
import heading.ai.ztra.ui.theme.HeadingColors

@Composable
fun ChatHistoryDialog(
    turnCount: Int,
    chatTurns: List<ChatTurn>,
    chatSessions: List<ChatSession>,
    activeSessionId: String,
    onSwitchSession: (String) -> Unit,
    onNewConversation: () -> Unit,
    onDismiss: () -> Unit,
    onToggleFavoriteSession: (String) -> Unit = {},
    onDeleteSession: (String) -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HeadingColors.SurfaceCard,
        title = { Text("Conversations ($turnCount turns)", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (chatSessions.isNotEmpty()) {
                    Text("Saved Live & Text Sessions", color = HeadingColors.CyanBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    chatSessions.take(8).forEach { session ->
                        val isCurrent = session.id == activeSessionId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isCurrent) HeadingColors.CyanCore.copy(alpha = 0.16f)
                                    else HeadingColors.DeepNavy.copy(alpha = 0.72f)
                                )
                                .border(
                                    1.dp,
                                    if (isCurrent) HeadingColors.CyanGlow else HeadingColors.BorderCyan,
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(start = 10.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${if (isCurrent) "▶ " else ""}${session.title} (${session.turns.size})",
                                color = if (isCurrent) HeadingColors.CyanGlow else HeadingColors.TextPrimary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSwitchSession(session.id); onDismiss() }
                                    .padding(vertical = 12.dp)
                                    .testTag("chat_session_${session.id}")
                            )
                            IconButton(
                                onClick = { onToggleFavoriteSession(session.id) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (session.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Favorite conversation",
                                    tint = if (session.isFavorite) HeadingColors.CyanGlow else HeadingColors.TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteSession(session.id) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete conversation",
                                    tint = HeadingColors.NeonRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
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

@Composable
fun ChatMemoryQuickDialog(
    memories: List<MemoryEntity>,
    onSaveFact: (String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onOpenFullMemoryCore: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    var draftFact by remember { mutableStateOf("") }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f))
            .clickable(onClick = onDismiss)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        HudCard(
            borderColor = HeadingColors.BorderCyanBright,
            chamferDp = 16,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false, onClick = {})
                .testTag("chat_memory_quick_dialog")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Memory Core (${memories.size})",
                            color = HeadingColors.CyanBright,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = HeadingColors.TextMuted)
                    }
                }
                OutlinedTextField(
                    value = draftFact,
                    onValueChange = { draftFact = it },
                    label = { Text("Save a preference, name, or note...", color = HeadingColors.TextMuted) },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary,
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("chat_quick_memory_input")
                )
                Button(
                    onClick = {
                        val clean = draftFact.trim()
                        if (clean.isNotEmpty()) {
                            onSaveFact(clean)
                            draftFact = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.fillMaxWidth().testTag("chat_quick_memory_save_btn")
                ) {
                    Text("Save to Memory", color = Color.White, fontWeight = FontWeight.Bold)
                }
                if (memories.isEmpty()) {
                    Text("No saved facts yet. Add facts above or tap Remember on any AI reply.", color = HeadingColors.TextMuted, fontSize = 12.sp)
                } else {
                    memories.take(5).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(HeadingColors.DeepNavy.copy(alpha = 0.85f))
                                .border(1.dp, HeadingColors.BorderCyan, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.category.uppercase(), color = HeadingColors.CyanGlow, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                Text(item.rawText, color = HeadingColors.TextPrimary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onDeleteMemory(item.id) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete memory", tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { onDismiss(); onOpenFullMemoryCore() }, modifier = Modifier.testTag("chat_open_memory_center_btn")) {
                        Text("Open Memory Center", color = HeadingColors.CyanBright, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ChatToolsQuickDialog(
    toolsCount: Int,
    cursorEnabled: Boolean,
    onToggleCursor: (Boolean) -> Unit,
    onRunTool: (String) -> Unit,
    onOpenToolsHub: () -> Unit,
    onOpenDesktopPairing: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val quickTools = remember {
        listOf(
            "device_status" to "Device Status",
            "hardware_capabilities" to "Hardware Audit",
            "perceive_screen" to "Screen Inspect",
            "capture_camera_photo" to "Camera Snapshot"
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f))
            .clickable(onClick = onDismiss)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        HudCard(
            borderColor = HeadingColors.BorderCyanBright,
            chamferDp = 16,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false, onClick = {})
                .testTag("chat_tools_quick_dialog")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (toolsCount > 0) "In-Chat Tools ($toolsCount)" else "In-Chat Tools",
                            color = HeadingColors.CyanBright,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = HeadingColors.TextMuted)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(HeadingColors.DeepNavy.copy(alpha = 0.85f))
                        .border(1.dp, HeadingColors.BorderCyan, RoundedCornerShape(10.dp))
                        .clickable { onToggleCursor(!cursorEnabled) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.TouchApp, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Virtual Cursor Overlay", color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (cursorEnabled) "Active during automation" else "Disabled", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    Text(
                        text = if (cursorEnabled) "ON" else "OFF",
                        color = if (cursorEnabled) HeadingColors.NeonGreen else HeadingColors.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                quickTools.forEach { (toolId, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(HeadingColors.SurfaceElevated.copy(alpha = 0.85f))
                            .border(1.dp, HeadingColors.BorderCyan, RoundedCornerShape(10.dp))
                            .clickable { onRunTool(toolId); onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("chat_quick_tool_$toolId"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("RUN", color = HeadingColors.CyanGlow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onDismiss(); onOpenDesktopPairing() },
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.DeepNavy),
                        border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                    ) {
                        Icon(Icons.Default.Computer, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Desktop", color = HeadingColors.TextPrimary, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { onDismiss(); onOpenToolsHub() },
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("Full Tools Hub", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
