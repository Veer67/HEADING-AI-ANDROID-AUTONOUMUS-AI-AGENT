package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.model.GeminiConstants
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import java.util.Locale

/**
 * Panel 5 & Screen 7: Voice & Audio Settings (< 420 lines).
 * Integrates STT Engine, TTS Engine, Language, Rate/Pitch sliders, Auto-play Responses switch,
 * real "Test Voice" button wired to AndroidTtsProvider, Wake Word, and Owner Voice Lock.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoicePersonalityScreen(
    userName: String,
    selectedVoice: String,
    selectedLanguage: String,
    selectedPersonality: String,
    isSessionActive: Boolean,
    conversationState: ConversationState = ConversationState.IDLE,
    audioLevel: Float,
    ownerVoiceEnabled: Boolean,
    onToggleLiveConversation: () -> Unit,
    onSaveProfile: (name: String, voice: String, language: String, personality: String) -> Unit,
    onOpenVoiceLibrary: () -> Unit,
    onOpenVoiceEnrollment: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions()
) {
    BackHandler(onBack = onBack)
    val scroll = rememberScrollState()
    var nameDraft by remember(userName) { mutableStateOf(userName) }
    var voiceDraft by remember(selectedVoice) { mutableStateOf(selectedVoice) }
    var languageDraft by remember(selectedLanguage) { mutableStateOf(selectedLanguage) }
    var personalityDraft by remember(selectedPersonality) { mutableStateOf(selectedPersonality) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var testFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var quotaNote by remember(extensions.elevenLabsQuotaLabel) { mutableStateOf(extensions.elevenLabsQuotaLabel) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HeadingTopBar(
            title = "Voice Center",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(onClick = onOpenVoiceLibrary, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Voice Library", tint = HeadingColors.CyanBright)
                }
            }
        )

        HeadingMicWaveGraphic(
            isListening = isSessionActive,
            audioLevel = audioLevel,
            onClick = onToggleLiveConversation
        )

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isSessionActive) "Tap orb to pause or speak" else "Tap to speak or listen",
            color = HeadingColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))

        val voiceStateLabel = when {
            !isSessionActive -> "Idle"
            conversationState == ConversationState.LISTENING -> "Listening"
            conversationState == ConversationState.THINKING -> "Thinking"
            conversationState == ConversationState.SPEAKING -> "Speaking"
            else -> "Ready"
        }
        val voiceStateAccent = when (voiceStateLabel) {
            "Listening" -> HeadingColors.NeonGreen
            "Thinking" -> HeadingColors.TelemetryGold
            "Speaking" -> HeadingColors.CyanBright
            else -> HeadingColors.CyanGlow
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeadingStatusPill(
                text = "State: $voiceStateLabel",
                accent = voiceStateAccent,
                modifier = Modifier.testTag("voice_state_pill")
            )
            if (isSessionActive) {
                OutlinedButton(
                    onClick = extensions.onStopVoiceSessionExplicit,
                    border = BorderStroke(1.dp, HeadingColors.NeonRed),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("voice_stop_session_btn")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop Voice Session", tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stop", color = HeadingColors.NeonRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 760.dp) {
            // Core Voice Center rows matching Reference Screen 7
            VoiceActionRowCard(
                icon = Icons.Default.RecordVoiceOver,
                title = "Voice Profile",
                subtitle = "$voiceDraft AI",
                trailingLabel = "Change",
                testTag = "voice_center_profile_card",
                onClick = { showProfileDialog = true }
            )

            VoiceActionRowCard(
                icon = Icons.Default.Language,
                title = "Language",
                subtitle = languageDraft,
                trailingLabel = "Change",
                testTag = "voice_center_language_card",
                onClick = { showLanguageDialog = true }
            )

            HudCard(chamferDp = 12) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        HudSquareIconBadge(icon = Icons.Default.GraphicEq, contentDescription = "Live Conversation", size = 38.dp, iconSize = 19.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Live Conversation", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (isSessionActive) "Gemini Live active" else "Start bidirectional live audio", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    Switch(
                        checked = isSessionActive,
                        onCheckedChange = { onToggleLiveConversation() },
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("voice_live_switch")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline Wake Standby (Hey HEADING)", color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("Local Vosk keyword spotter when idle", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = extensions.wakeWordEnabled,
                        onCheckedChange = extensions.onToggleWakeWord,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("voice_wake_switch")
                    )
                }
            }

            // Settings Card matching Panel 5 (Rate, Pitch, Auto-play Responses, Real Test Voice)
            HudCard(modifier = Modifier.testTag("voice_tts_tuning_card")) {
                Text("Settings & Audio Playback", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Speech Rate", color = HeadingColors.TextPrimary, fontSize = 13.sp)
                    Text("${String.format(Locale.US, "%.1fx", extensions.ttsSpeechRate)}", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = extensions.ttsSpeechRate,
                    onValueChange = { extensions.onUpdateTtsParams(it, extensions.ttsPitch) },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = HeadingColors.CyanBright, activeTrackColor = HeadingColors.CyanGlow),
                    modifier = Modifier.testTag("voice_rate_slider")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Speech Pitch", color = HeadingColors.TextPrimary, fontSize = 13.sp)
                    Text("${String.format(Locale.US, "%.1fx", extensions.ttsPitch)}", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = extensions.ttsPitch,
                    onValueChange = { extensions.onUpdateTtsParams(extensions.ttsSpeechRate, it) },
                    valueRange = 0.5f..1.5f,
                    colors = SliderDefaults.colors(thumbColor = HeadingColors.CyanBright, activeTrackColor = HeadingColors.CyanGlow),
                    modifier = Modifier.testTag("voice_pitch_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-play Responses", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Read chat replies aloud automatically using Android TTS", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = extensions.autoPlayTts,
                        onCheckedChange = extensions.onToggleAutoPlayTts,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("voice_autoplay_switch")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        extensions.onTestVoice("Hello ${nameDraft.ifBlank { "Veer" }}, HEADING voice synthesis is ready.") { ok, msg ->
                            testFeedback = ok to msg
                        }
                    },
                    border = BorderStroke(1.2.dp, HeadingColors.CyanBright),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("voice_test_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Voice", color = HeadingColors.CyanBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                testFeedback?.let { (ok, msg) ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("voice_test_feedback")) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (ok) HeadingColors.NeonGreen else HeadingColors.TelemetryGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (ok) "Your voice sounds great! ($msg)" else msg,
                            color = if (ok) HeadingColors.NeonGreen else HeadingColors.TelemetryGold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Section: Speech Recognition (STT) & Text-to-Speech (TTS) Engines + ElevenLabs
            HudCard(modifier = Modifier.testTag("voice_engine_routing_card")) {
                Text("Speech Recognition (STT)", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("auto" to "Auto", "vosk_offline" to "Vosk Offline", "android_native" to "Android Speech").forEach { (id, label) ->
                        FilterChip(
                            selected = extensions.preferredSttProvider == id,
                            onClick = { extensions.onChangeSttProvider(id) },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.24f),
                                selectedLabelColor = HeadingColors.CyanBright,
                                labelColor = HeadingColors.TextMuted
                            ),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("stt_provider_chip_$id")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Text-to-Speech (TTS)", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("auto" to "Auto", "android_native" to "Android Offline", "gemini_live" to "Gemini Live", "elevenlabs" to "ElevenLabs").forEach { (id, label) ->
                        FilterChip(
                            selected = extensions.preferredTtsProvider == id,
                            onClick = { extensions.onChangeTtsProvider(id) },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.24f),
                                selectedLabelColor = HeadingColors.CyanBright,
                                labelColor = HeadingColors.TextMuted
                            ),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("tts_provider_chip_$id")
                        )
                    }
                }
                if (extensions.preferredTtsProvider == "elevenlabs" || extensions.elevenLabsConfigured) {
                    VoiceElevenLabsCreditPanel(
                        extensions = extensions,
                        quotaNote = quotaNote,
                        onQuotaNoteChanged = { quotaNote = it }
                    )
                }
                if (extensions.voiceCapabilitySummary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = extensions.voiceCapabilitySummary,
                        color = HeadingColors.CyanBright,
                        fontSize = 11.sp,
                        modifier = Modifier.testTag("voice_capability_summary")
                    )
                }
            }

            HudCard {
                Text("Personalization & Assistant Mode", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Preferred Name (e.g. Veer)", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GeminiConstants.SUPPORTED_PERSONALITIES.forEach { mode ->
                        FilterChip(
                            selected = personalityDraft == mode,
                            onClick = { personalityDraft = mode },
                            label = { Text(mode, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.24f),
                                selectedLabelColor = HeadingColors.CyanBright,
                                labelColor = HeadingColors.TextMuted
                            ),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }
            }

            Button(
                onClick = { onSaveProfile(nameDraft, voiceDraft, languageDraft, personalityDraft) },
                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("save_voice_profile_btn")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = HeadingColors.VoidBackground)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save & Apply Voice Settings", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onOpenVoiceLibrary,
                    border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Voice Library", color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onOpenVoiceEnrollment,
                    border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("open_voice_enrollment_btn")
                ) {
                    Text(if (ownerVoiceEnabled) "Owner Lock Active" else "Owner Voice Lock", color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
            }
        }
    }

    if (showProfileDialog) {
        VoiceProfilePickerDialog(
            selectedVoice = voiceDraft,
            onSelect = { voice ->
                voiceDraft = voice
                onSaveProfile(nameDraft, voice, languageDraft, personalityDraft)
            },
            onOpenFullLibrary = onOpenVoiceLibrary,
            onDismiss = { showProfileDialog = false }
        )
    }

    if (showLanguageDialog) {
        VoiceLanguagePickerDialog(
            selectedLanguage = languageDraft,
            onSelect = { lang ->
                languageDraft = lang
                onSaveProfile(nameDraft, voiceDraft, lang, personalityDraft)
            },
            onDismiss = { showLanguageDialog = false }
        )
    }
}
