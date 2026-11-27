package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.ui.components.HeadingAdaptiveGrid
import heading.ai.ztra.ui.theme.HeadingBrushes
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingHudShape
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec

/**
 * Reference Image 2 Panel 6: Quick Tools Modal with 3x2 glowing HUD tiles.
 */
@Composable
fun QuickToolsModal(
    onDismiss: () -> Unit,
    onToolSelected: (QuickToolAction) -> Unit
) {
    BackHandler(onBack = onDismiss)
    val layout = LocalHeadingLayoutSpec.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC801050D))
            .clickable(onClick = onDismiss)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        HudCard(
            borderColor = HeadingColors.BorderCyanBright,
            chamferDp = 16,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .clickable(enabled = false, onClick = {})
                .testTag("quick_tools_modal")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.size(40.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(HeadingColors.CyanGlow, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "QUICK TOOLS",
                        color = HeadingColors.CyanBright,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.6.sp
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_quick_tools")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Quick Tools",
                        tint = HeadingColors.CyanBright
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val tools = listOf(
                QuickToolSpec(QuickToolAction.GENERATE_IMAGE, "Generate\nImage", Icons.Default.Image),
                QuickToolSpec(QuickToolAction.READ_PDF, "Read\nPDF", Icons.Default.Description),
                QuickToolSpec(QuickToolAction.SEARCH_WEB, "Search\nWeb", Icons.Default.Public),
                QuickToolSpec(QuickToolAction.RUN_CODE, "Run\nCode", Icons.Default.Code),
                QuickToolSpec(QuickToolAction.CONTROL_PHONE, "Control\nPhone", Icons.Default.PhoneAndroid),
                QuickToolSpec(QuickToolAction.SYSTEM_INFO, "System\nInfo", Icons.Default.PermDeviceInformation)
            )

            HeadingAdaptiveGrid(
                items = tools,
                columns = if (layout.isSmallWidth && layout.isLargeFontScale) 2 else 3,
                horizontalSpacing = 8.dp,
                verticalSpacing = 8.dp
            ) { tool, cellModifier ->
                val tileShape = HeadingHudShape(10.dp)
                Surface(
                    onClick = {
                        onDismiss()
                        onToolSelected(tool.action)
                    },
                    color = HeadingColors.DeepNavy.copy(alpha = 0.88f),
                    border = BorderStroke(1.2.dp, HeadingColors.BorderCyan),
                    shape = tileShape,
                    modifier = cellModifier
                        .defaultMinSize(minHeight = 92.dp)
                        .testTag("quick_tool_${tool.action.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier
                            .background(HeadingBrushes.CardBackgroundGradient)
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(
                                    Brush.radialGradient(listOf(HeadingColors.CyanGlow.copy(alpha = 0.28f), Color.Transparent)),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label.replace('\n', ' '),
                                tint = HeadingColors.CyanBright,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tool.label,
                            color = HeadingColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }
    }
}

enum class QuickToolAction {
    GENERATE_IMAGE, READ_PDF, SEARCH_WEB, RUN_CODE, CONTROL_PHONE, SYSTEM_INFO
}

internal fun handleQuickToolSelection(
    action: QuickToolAction,
    onPickDocument: () -> Unit,
    onPrefillChat: (String) -> Unit,
    onNavigate: (HeadingScreen) -> Unit
) {
    when (action) {
        QuickToolAction.GENERATE_IMAGE -> onPrefillChat("Create a detailed visual concept or image prompt for: ")
        QuickToolAction.READ_PDF -> {
            onPickDocument()
            onNavigate(HeadingScreen.CHAT)
        }
        QuickToolAction.SEARCH_WEB -> onPrefillChat("Search and summarize current info about: ")
        QuickToolAction.RUN_CODE -> onPrefillChat("Review or write runnable Kotlin/Python code for: ")
        QuickToolAction.CONTROL_PHONE -> onNavigate(HeadingScreen.TASKS)
        QuickToolAction.SYSTEM_INFO -> onNavigate(HeadingScreen.DEVICE_INTEL)
    }
}

private data class QuickToolSpec(
    val action: QuickToolAction,
    val label: String,
    val icon: ImageVector
)

/**
 * Reference Image 2 Panel 5: Voice Assistant Overlay with flanked symmetrical equalizer waves & mic orb.
 */
@Composable
fun VoiceAssistantOverlay(
    isSessionActive: Boolean,
    conversationState: ConversationState,
    audioLevel: Float,
    liveUserTranscript: String,
    liveAssistantResponse: String,
    reducedMotion: Boolean,
    onToggleMicOrSession: () -> Unit,
    onInterrupt: () -> Unit,
    onStopSession: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onBack@ onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD601050D))
            .clickable(onClick = onDismiss)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        HudCard(
            borderColor = HeadingColors.BorderCyanBright,
            chamferDp = 16,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .clickable(enabled = false, onClick = {})
                .testTag("voice_assistant_overlay")
        ) {
            Text(
                text = "VOICE ASSISTANT",
                color = HeadingColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.8.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Symmetrical Equalizer Bars flanking the concentric Voice Orb (exact Image 2 Panel 5 composition)
            Box(
                modifier = Modifier.fillMaxWidth().height(172.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    val ringRadius = 74.dp.toPx()
                    val weights = listOf(0.28f, 0.56f, 0.90f, 1.0f, 0.72f, 0.44f, 0.24f)
                    val boost = if (isSessionActive && !reducedMotion) 0.55f + audioLevel.coerceIn(0f, 1f) * 0.75f else 0.6f
                    weights.forEachIndexed { idx, w ->
                        val halfH = 18.dp.toPx() * w * boost + 4.dp.toPx()
                        val dx = ringRadius + 10.dp.toPx() + idx * 7.dp.toPx()
                        if (c.x - dx > 6.dp.toPx()) {
                            drawLine(HeadingColors.CyanBright, Offset(c.x - dx, c.y - halfH), Offset(c.x - dx, c.y + halfH), 3.dp.toPx(), StrokeCap.Round)
                            drawLine(HeadingColors.CyanBright, Offset(c.x + dx, c.y - halfH), Offset(c.x + dx, c.y + halfH), 3.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }

                HeadingOrb(
                    conversationState = conversationState,
                    audioLevel = audioLevel,
                    isOnline = isSessionActive,
                    reducedMotion = reducedMotion,
                    size = 156.dp,
                    onClick = onToggleMicOrSession
                )
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .background(
                            Brush.radialGradient(listOf(HeadingColors.CyanGlow, HeadingColors.CyanCore, HeadingColors.CyanDeep)),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSessionActive) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = "Voice session mic control",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val statusLabel = when {
                !isSessionActive -> "Tap Mic Orb to start live voice"
                conversationState == ConversationState.LISTENING -> "Listening..."
                conversationState == ConversationState.THINKING -> "Thinking..."
                conversationState == ConversationState.SPEAKING -> "Speaking..."
                else -> "Standby Ready"
            }

            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.size(7.dp).background(HeadingColors.CyanGlow, CircleShape))
                Text(
                    text = statusLabel,
                    color = HeadingColors.CyanBright,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Box(modifier = Modifier.size(7.dp).background(HeadingColors.CyanGlow, CircleShape))
            }

            if (liveUserTranscript.isNotBlank() || liveAssistantResponse.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = HeadingColors.DeepNavy.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                    shape = HeadingHudShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        if (liveUserTranscript.isNotBlank()) {
                            Text(
                                text = "You: $liveUserTranscript",
                                color = HeadingColors.TextMuted,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (liveAssistantResponse.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "HEADING: $liveAssistantResponse",
                                color = HeadingColors.TextPrimary,
                                fontSize = 12.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onToggleMicOrSession,
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("voice_toggle_btn")
                ) {
                    Text(
                        text = if (isSessionActive) "Mute / Mic" else "Start Live",
                        color = HeadingColors.VoidBackground,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                if (conversationState == ConversationState.SPEAKING) {
                    OutlinedButton(
                        onClick = onInterrupt,
                        border = BorderStroke(1.dp, HeadingColors.TelemetryGold),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("voice_interrupt_btn")
                    ) {
                        Text("Interrupt", color = HeadingColors.TelemetryGold, fontSize = 12.sp)
                    }
                } else if (isSessionActive) {
                    OutlinedButton(
                        onClick = onStopSession,
                        border = BorderStroke(1.dp, HeadingColors.NeonRed),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("voice_stop_btn")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop session", tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop", color = HeadingColors.NeonRed, fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("voice_close_btn")
                ) {
                    Text("Close", color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * First-run privacy & consent onboarding modal.
 */
@Composable
fun OnboardingConsentModal(
    onGrantMicPermission: () -> Unit,
    onContinue: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD801040A))
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        HudCard(
            borderColor = HeadingColors.BorderCyanBright,
            chamferDp = 16,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .testTag("onboarding_modal")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeadingMiniOrb(size = 42.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Welcome to HEADING AI", color = HeadingColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Privacy-First Android Assistant", color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "• Encrypted Keys: API keys & MCP tokens stay in Android Keystore.\n" +
                    "• Optional Permissions: Microphone is only needed for Voice Live; Accessibility & Screen Vision remain OFF until you explicitly enable them.\n" +
                    "• Financial Guardrails: Passwords, OTPs, PINs & banking apps are never automated or saved to Memory Core.",
                color = HeadingColors.TextMuted,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onGrantMicPermission,
                    border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("onboarding_mic_btn")
                ) {
                    Text("Setup Mic", color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
                Button(
                    onClick = onContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("onboarding_continue_btn")
                ) {
                    Text("Get Started", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}
