package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.memory.VoiceProfileEntity
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors

@Composable
fun VoiceLibraryComposeScreen(
    profiles: List<VoiceProfileEntity>,
    activeProfileId: String = "gemini-puck",
    onDeviceSpeechAvailable: Boolean = false,
    voskReady: Boolean = false,
    elevenLabsConfigured: Boolean = false,
    elevenLabsMaskedKey: String = "Not configured",
    lastVoiceNotice: String = "",
    onSelectVoiceProfile: (VoiceProfileEntity) -> Unit = {},
    onDeleteVoiceProfile: (String) -> Unit = {},
    onOpenVoiceEnrollment: () -> Unit = {},
    onOpenProvidersOrVoiceSettings: () -> Unit = {},
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 18.dp)
    ) {
        HeadingTopBar(
            subtitle = "VOICE LIBRARY",
            showBack = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 12.dp, overrideMaxWidth = 860.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright) {
                Text("Offline Speech & Fallback Readiness", color = HeadingColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Android On-Device SpeechRecognizer: ${if (onDeviceSpeechAvailable) "Available" else "Not reported on device"}",
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp
                )
                Text(
                    "Bundled Vosk Wake Model: ${if (voskReady) "Ready" else "Initializing"}",
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Offline Only falls back from cloud/cloned voice to Android Offline TTS.",
                    color = HeadingColors.CyanBright,
                    fontSize = 12.sp,
                    modifier = Modifier.testTag("voice_offline_disclosure")
                )
                if (lastVoiceNotice.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(lastVoiceNotice, color = HeadingColors.NeonGreen, fontSize = 12.sp)
                }
            }

            HudCard {
                Text("ElevenLabs BYOK Cloning Governance", color = HeadingColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Key Status: ${if (elevenLabsConfigured) elevenLabsMaskedKey else "Not configured"}",
                    color = HeadingColors.CyanBright,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Instant Voice Cloning requires your own ElevenLabs API key on a paid Starter+ plan, clean >= 10s speech sample, and explicit owner consent.",
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenVoiceEnrollment,
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("voice_open_enrollment_btn")
                    ) {
                        Text("Enroll Own Voice", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenProvidersOrVoiceSettings,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("voice_open_el_credits_btn")
                    ) {
                        Text("API Key & Credits", color = HeadingColors.CyanBright)
                    }
                }
            }

            profiles.forEach { profile ->
                val isSelected = profile.profileId == activeProfileId ||
                    profile.remoteVoiceId.equals(activeProfileId, ignoreCase = true)
                HudCard(
                    borderColor = if (isSelected) HeadingColors.CyanGlow else HeadingColors.BorderCyan,
                    modifier = Modifier.testTag("voice_profile_${profile.profileId}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.displayName, color = HeadingColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "${profile.provider} • ${profile.languageTag} • ${if (profile.offlineSupported) "Offline Ready" else "Cloud Only"}${if (profile.isCloned) " • Cloned" else ""}",
                                color = HeadingColors.CyanBright,
                                fontSize = 11.sp
                            )
                        }
                    }
                    if (profile.notes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(profile.notes, color = HeadingColors.TextMuted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSelectVoiceProfile(profile) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) HeadingColors.NeonGreen else HeadingColors.CyanCore
                            ),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("voice_select_${profile.profileId}")
                        ) {
                            Text(
                                if (isSelected) "Active" else "Select",
                                color = HeadingColors.VoidBackground,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!profile.profileId.startsWith("gemini-") && !profile.profileId.startsWith("android-")) {
                            OutlinedButton(
                                onClick = { onDeleteVoiceProfile(profile.profileId) },
                                border = BorderStroke(1.dp, HeadingColors.NeonRed),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("voice_delete_${profile.profileId}")
                            ) {
                                Text("Delete", color = HeadingColors.NeonRed)
                            }
                        }
                    }
                }
            }
        }
    }
}
