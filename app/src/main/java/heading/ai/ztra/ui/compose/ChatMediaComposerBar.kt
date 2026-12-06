package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ui.theme.HeadingColors

@Composable
internal fun ChatTopHeaderBar(
    copiedFullChat: Boolean,
    memoriesCount: Int,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    onCopyFullChat: () -> Unit,
    onNewConversation: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenLanding: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenScreenAwareness: () -> Unit,
    onRequestClearChat: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(HeadingColors.SurfaceElevated.copy(alpha = 0.94f), HeadingColors.VoidBackground.copy(alpha = 0.72f))
                )
            )
            .drawBehind {
                val accent = HeadingColors.CyanCore
                val stroke = 2.dp.toPx()
                val bracket = 9.dp.toPx()
                drawLine(HeadingColors.BorderCyan, Offset(0f, size.height), Offset(size.width, size.height), 1.2.dp.toPx())
                drawLine(accent, Offset(6.dp.toPx(), size.height), Offset(6.dp.toPx() + bracket, size.height), stroke, StrokeCap.Round)
                drawLine(accent, Offset(6.dp.toPx(), size.height), Offset(6.dp.toPx(), size.height - bracket), stroke, StrokeCap.Round)
                drawLine(accent, Offset(size.width - 6.dp.toPx(), size.height), Offset(size.width - 6.dp.toPx() - bracket, size.height), stroke, StrokeCap.Round)
                drawLine(accent, Offset(size.width - 6.dp.toPx(), size.height), Offset(size.width - 6.dp.toPx(), size.height - bracket), stroke, StrokeCap.Round)
            }
    ) {
        HeadingTopBar(
            title = null,
            wordmarkLeft = "HEADING ",
            wordmarkRight = "CHAT",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(
                    onClick = onCopyFullChat,
                    modifier = Modifier.size(48.dp).testTag("chat_copy_full_btn")
                ) {
                    Icon(
                        imageVector = if (copiedFullChat) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = "Copy full chat",
                        tint = if (copiedFullChat) HeadingColors.NeonGreen else HeadingColors.CyanBright
                    )
                }
                IconButton(
                    onClick = onNewConversation,
                    modifier = Modifier.size(48.dp).testTag("chat_new_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = "New conversation", tint = HeadingColors.CyanGlow)
                }
                IconButton(
                    onClick = onOpenHistory,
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
                            text = { Text("Copy Full Chat", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, null, tint = HeadingColors.CyanGlow) },
                            onClick = { showMenu = false; onCopyFullChat() }
                        )
                        DropdownMenuItem(
                            text = { Text("Memory Core ($memoriesCount)", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Memory, null, tint = HeadingColors.CyanGlow) },
                            onClick = { showMenu = false; onOpenMemory() }
                        )
                        DropdownMenuItem(
                            text = { Text("All Conversations", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.History, null, tint = HeadingColors.CyanGlow) },
                            onClick = { showMenu = false; onOpenLanding() }
                        )
                        DropdownMenuItem(
                            text = { Text("New Conversation", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, null, tint = HeadingColors.CyanGlow) },
                            onClick = { showMenu = false; onNewConversation() }
                        )
                        DropdownMenuItem(
                            text = { Text("Switch AI Provider", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.SettingsApplications, null, tint = HeadingColors.CyanGlow) },
                            onClick = { showMenu = false; onOpenProviders() }
                        )
                        DropdownMenuItem(
                            text = { Text("Screen Awareness", color = HeadingColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Visibility, null, tint = HeadingColors.CyanGlow) },
                            onClick = { showMenu = false; onOpenScreenAwareness() }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear Chat History", color = HeadingColors.NeonRed) },
                            leadingIcon = { Icon(Icons.Default.DeleteSweep, null, tint = HeadingColors.NeonRed) },
                            onClick = { showMenu = false; onRequestClearChat() }
                        )
                    }
                }
            }
        )
    }
}

@Composable
internal fun ChatMediaActionDock(
    horizontalPadding: Dp,
    copiedFullChat: Boolean,
    pendingAttachmentLabel: String?,
    onClearAttachment: () -> Unit,
    onCaptureCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickDocument: () -> Unit,
    onOpenTools: () -> Unit,
    onCopyFullChat: () -> Unit
) {
    if (!pendingAttachmentLabel.isNullOrBlank()) {
        FilterChip(
            selected = true,
            onClick = onClearAttachment,
            label = { Text("Attached: $pendingAttachmentLabel", color = HeadingColors.CyanBright, fontSize = 11.sp) },
            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Remove attachment", tint = HeadingColors.NeonRed, modifier = Modifier.size(15.dp)) },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = HeadingColors.SurfaceElevated),
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 4.dp)
        )
    }

    Row(
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChatMediaPill(
            label = "Camera",
            icon = Icons.Default.CameraAlt,
            testTag = "chat_camera_btn",
            onClick = onCaptureCamera
        )
        ChatMediaPill(
            label = "Photo",
            icon = Icons.Default.Image,
            testTag = "chat_upload_photo_btn",
            onClick = onPickPhoto
        )
        ChatMediaPill(
            label = "File",
            icon = Icons.Default.UploadFile,
            testTag = "chat_upload_file_btn",
            onClick = onPickDocument
        )
        ChatMediaPill(
            label = "Tools",
            icon = Icons.Default.Build,
            testTag = "chat_tools_btn",
            onClick = onOpenTools
        )
    }
}

@Composable
internal fun ChatInputComposerBar(
    horizontalPadding: Dp,
    draftInput: String,
    pendingAttachmentLabel: String?,
    onDraftChange: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onCaptureCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickDocument: () -> Unit,
    onOpenVoiceOverlay: () -> Unit
) {
    var showAttachMenu by remember { mutableStateOf(false) }

    Surface(
        color = HeadingColors.SurfaceCard,
        border = BorderStroke(1.3.dp, HeadingColors.BorderCyanBright),
        shape = RoundedCornerShape(30.dp),
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 6.dp)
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
                        Icon(Icons.Default.Add, contentDescription = "Attach camera, photo, or file", tint = HeadingColors.CyanBright, modifier = Modifier.size(20.dp))
                    }
                }
                DropdownMenu(
                    expanded = showAttachMenu,
                    onDismissRequest = { showAttachMenu = false },
                    containerColor = HeadingColors.DeepNavy
                ) {
                    DropdownMenuItem(
                        text = { Text("Take Camera Photo", color = HeadingColors.TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.CameraAlt, null, tint = HeadingColors.CyanGlow) },
                        onClick = {
                            showAttachMenu = false
                            onCaptureCamera()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Upload Photo (Photo Picker)", color = HeadingColors.TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Image, null, tint = HeadingColors.CyanGlow) },
                        onClick = {
                            showAttachMenu = false
                            onPickPhoto()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Upload File / PDF", color = HeadingColors.TextPrimary) },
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
                    Text("Ask anything...", color = HeadingColors.TextMuted, fontSize = 14.sp)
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
                            if (clean.isNotEmpty() || !pendingAttachmentLabel.isNullOrBlank()) {
                                onSendMessage(clean)
                            }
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
                    if (clean.isNotEmpty() || !pendingAttachmentLabel.isNullOrBlank()) {
                        onSendMessage(clean)
                    }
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

@Composable
private fun ChatMediaPill(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = HeadingColors.SurfaceElevated.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = HeadingColors.CyanBright, modifier = Modifier.size(17.dp))
            Text(text = label, color = HeadingColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
