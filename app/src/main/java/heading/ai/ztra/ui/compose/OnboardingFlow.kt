package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ui.theme.HeadingColors

private data class OnboardingPageSpec(
    val title: String,
    val subtitle: String,
    val body: String,
    val icon: ImageVector
)

private val ONBOARDING_STEPS = listOf(
    OnboardingPageSpec(
        title = "Welcome to HEADING AI",
        subtitle = "Original Intelligent Assistant",
        body = "Voice-first AI built around real transparency, modular cloud engines, and genuine on-device capabilities.",
        icon = Icons.Default.Mic
    ),
    OnboardingPageSpec(
        title = "Online & Offline Modes",
        subtitle = "Switch Seamlessly Anytime",
        body = "Use cloud providers like Gemini, OpenAI, Claude, DeepSeek, Qwen, Mistral, and OpenRouter — or switch to Offline-Only policy anytime.",
        icon = Icons.Default.Cloud
    ),
    OnboardingPageSpec(
        title = "Encrypted AI Keys",
        subtitle = "Zero Hardcoded Credentials",
        body = "Your API keys and companion tokens are encrypted locally via Android Keystore and never included in the APK or exported logs.",
        icon = Icons.Default.Key
    ),
    OnboardingPageSpec(
        title = "Wake Word & Memory Core",
        subtitle = "Vosk + Room SQLite",
        body = "Use Vosk wake word detection and owner voice biometrics locally, while Room SQLite keeps conversations and Memory Core private.",
        icon = Icons.Default.Memory
    ),
    OnboardingPageSpec(
        title = "Permissions & Guardrails",
        subtitle = "Consent Before Every Action",
        body = "Microphone, Accessibility, and Screen Vision stay under your control with immediate Stop controls. Passwords, OTPs & banking flows are strictly blocked.",
        icon = Icons.Default.Security
    )
)

/**
 * Interactive 5-step skippable first-run onboarding modal preserving all compatibility tags.
 */
@Composable
fun MultiStepOnboardingModal(
    onGrantMicPermission: () -> Unit,
    onContinue: () -> Unit
) {
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = ONBOARDING_STEPS[stepIndex]
    val isLast = stepIndex == ONBOARDING_STEPS.lastIndex

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDE01040A))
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Step ${stepIndex + 1} of ${ONBOARDING_STEPS.size}",
                    color = HeadingColors.CyanBright,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = onContinue,
                    modifier = Modifier.testTag("onboarding_skip_btn")
                ) {
                    Text("Skip", color = HeadingColors.TextMuted, fontSize = 12.sp)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                HeadingBrandLogoMark(size = 44.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(step.title, color = HeadingColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(step.subtitle, color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
                Icon(step.icon, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(26.dp))
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = step.body,
                color = HeadingColors.TextMuted,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                ONBOARDING_STEPS.indices.forEach { idx ->
                    val active = idx == stepIndex
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(if (active) 10.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (active) HeadingColors.CyanBright else HeadingColors.SurfaceElevated)
                            .border(1.dp, HeadingColors.BorderCyan, CircleShape)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (stepIndex > 0) {
                    OutlinedButton(
                        onClick = { stepIndex -= 1 },
                        border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("onboarding_back_btn")
                    ) {
                        Text("Back", color = HeadingColors.CyanBright, fontSize = 12.sp)
                    }
                }
                if (isLast) {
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
                } else {
                    Button(
                        onClick = { stepIndex += 1 },
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("onboarding_next_btn")
                    ) {
                        Text("Continue", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
