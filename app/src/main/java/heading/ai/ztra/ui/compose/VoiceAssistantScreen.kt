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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec

/**
 * Panel 8: Full-screen Dedicated Voice Assistant interface with honest live state,
 * real audio-level waveform, permission/offline banners, Stop pill, and fallback composer.
 */
@Composable
fun VoiceAssistantScreen(
    isOnline: Boolean,
    networkMode: NetworkMode,
    activeProviderLabel: String,
    isSessionActive: Boolean,
    conversationState: ConversationState,
    audioLevel: Float,
    liveUserTranscript: String,
    liveAssistantResponse: String,
    micPermissionGranted: Boolean,
    reducedMotion: Boolean,
    onToggleMicOrSession: () -> Unit,
    onStopVoiceSession: () -> Unit,
    onInterruptVoice: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onSendFallbackPrompt: (String) -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var showTextFallback by remember { mutableStateOf(false) }
    var textDraft by remember { mutableStateOf("") }
    val layout = LocalHeadingLayoutSpec.current

    val modeStatusLabel = if (networkMode == NetworkMode.OFFLINE_ONLY || !isOnline) {
        "Offline • Vosk Wake Standby"
    } else {
        "Online • ${activeProviderLabel.substringBefore("•").trim()}"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp).testTag("voice_screen_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = HeadingColors.CyanBright)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                HeadingBrandLogoMark(size = 32.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "HEADING AI",
                        color = HeadingColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    Text(
                        text = modeStatusLabel,
                        color = HeadingColors.CyanBright,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onOpenVoiceSettings,
                modifier = Modifier.size(48.dp).testTag("voice_screen_settings_btn")
            ) {
                Icon(Icons.Default.Tune, contentDescription = "Voice & Audio Settings", tint = HeadingColors.CyanBright)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = layout.horizontalPadding, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!micPermissionGranted) {
                HudCard(borderColor = HeadingColors.TelemetryGold, modifier = Modifier.testTag("voice_perm_banner")) {
                    Text("Microphone Permission Required", color = HeadingColors.TelemetryGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Grant RECORD_AUDIO permission to enable live voice conversation and wake standby.",
                        color = HeadingColors.TextMuted,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onRequestMicPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.TelemetryGold),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp).testTag("voice_grant_mic_btn")
                    ) {
                        Text("Grant Microphone", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            } else if (networkMode == NetworkMode.OFFLINE_ONLY) {
                HudCard(borderColor = HeadingColors.CyanGlow, modifier = Modifier.testTag("voice_offline_notice")) {
                    Text("Offline Policy Active", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Cloud Gemini Live is paused under Offline-Only mode. Tap Mic for local Vosk/TTS voice or switch to text below.",
                        color = HeadingColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
            }

            HeadingAudioWaveformStrip(
                audioLevel = audioLevel,
                active = isSessionActive,
                reducedMotion = reducedMotion,
                height = 46.dp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Box(
                modifier = Modifier.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                HeadingOrb(
                    conversationState = conversationState,
                    audioLevel = audioLevel,
                    isOnline = isOnline || isSessionActive,
                    reducedMotion = reducedMotion,
                    size = 188.dp,
                    onClick = onToggleMicOrSession
                )
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(HeadingColors.CyanBright, HeadingColors.CyanCore, HeadingColors.CyanDeep)
                            )
                        )
                        .border(1.4.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "Toggle microphone", onClick = onToggleMicOrSession)
                        .testTag("voice_screen_mic_orb"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSessionActive) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = "Microphone control",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            val primaryHeadline = when {
                !micPermissionGranted -> "Microphone Disabled"
                !isSessionActive -> "Tap Orb to Start Voice"
                conversationState == ConversationState.LISTENING -> "Listening..."
                conversationState == ConversationState.THINKING -> "Thinking..."
                conversationState == ConversationState.SPEAKING -> "Speaking..."
                else -> "Standby Ready"
            }
            val subPrompt = when {
                !micPermissionGranted -> "Enable mic permission or use typed input below"
                !isSessionActive -> "Gemini Live & local speech synthesis ready"
                conversationState == ConversationState.LISTENING -> "Speak now"
                conversationState == ConversationState.SPEAKING -> "Tap Interrupt or Stop anytime"
                else -> "Processing your request"
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = primaryHeadline,
                    color = HeadingColors.CyanBright,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("voice_screen_status_title")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subPrompt,
                    color = HeadingColors.TextMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }

            if (liveUserTranscript.isNotBlank() || liveAssistantResponse.isNotBlank()) {
                HudCard(borderColor = HeadingColors.BorderCyanBright, modifier = Modifier.testTag("voice_live_transcript_card")) {
                    if (liveUserTranscript.isNotBlank()) {
                        Text("You: $liveUserTranscript", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    }
                    if (liveAssistantResponse.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("HEADING: $liveAssistantResponse", color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSessionActive) {
                    Surface(
                        onClick = onStopVoiceSession,
                        color = HeadingColors.NeonRed.copy(alpha = 0.22f),
                        border = BorderStroke(1.3.dp, HeadingColors.NeonRed),
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("voice_screen_stop_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, tint = HeadingColors.NeonRed, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop", color = HeadingColors.NeonRed, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Button(
                        onClick = onToggleMicOrSession,
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("voice_screen_start_btn")
                    ) {
                        Icon(Icons.Default.Mic, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start Voice Session", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                    }
                }
                if (conversationState == ConversationState.SPEAKING) {
                    OutlinedButton(
                        onClick = onInterruptVoice,
                        border = BorderStroke(1.dp, HeadingColors.TelemetryGold),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Interrupt", color = HeadingColors.TelemetryGold, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Surface(
                onClick = { showTextFallback = !showTextFallback },
                color = HeadingColors.SurfaceCard,
                border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.defaultMinSize(minHeight = 42.dp).testTag("voice_toggle_keyboard_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Keyboard, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (showTextFallback) "Hide Keyboard" else "Type Instead", color = HeadingColors.TextPrimary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (showTextFallback) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                        contentDescription = null,
                        tint = HeadingColors.CyanBright,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (showTextFallback) {
            Surface(
                color = HeadingColors.SurfaceCard,
                border = BorderStroke(1.2.dp, HeadingColors.BorderCyanBright),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = layout.horizontalPadding, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        if (textDraft.isEmpty()) {
                            Text("Type a message...", color = HeadingColors.TextMuted, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = textDraft,
                            onValueChange = { textDraft = it },
                            singleLine = true,
                            textStyle = TextStyle(color = HeadingColors.TextPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(HeadingColors.CyanGlow),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    val clean = textDraft.trim()
                                    if (clean.isNotEmpty()) {
                                        textDraft = ""
                                        onSendFallbackPrompt(clean)
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("voice_fallback_input")
                        )
                    }
                    IconButton(
                        onClick = {
                            val clean = textDraft.trim()
                            if (clean.isNotEmpty()) {
                                textDraft = ""
                                onSendFallbackPrompt(clean)
                            }
                        },
                        modifier = Modifier.size(44.dp).testTag("voice_fallback_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = HeadingColors.CyanBright)
                    }
                }
            }
        }
    }
}
