package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ScreenShare
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors

data class PermissionStatusItem(
    val title: String,
    val subtitle: String,
    val granted: Boolean,
    val enables: String,
    val doesNotEnable: String,
    val iconKey: String,
    val actionLabel: String,
    val onAction: () -> Unit
)

/**
 * Panel 10 & Screen 12: Permissions & Privacy with honest OS statuses,
 * Photo Picker zero-storage notice, clear scope disclosures, and trust banner.
 */
@Composable
fun PermissionsPrivacyScreen(
    permissions: List<PermissionStatusItem>,
    isScreenSharing: Boolean,
    reducedMotion: Boolean,
    offlineOnlyMode: Boolean,
    onStopScreenSharing: () -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onToggleOfflineOnly: (Boolean) -> Unit,
    onOpenScreenAwareness: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit
) {
    BackHandler(onBack = onBack)
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 20.dp)
    ) {
        HeadingTopBar(
            title = "Permissions",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(onClick = onOpenScreenAwareness, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Screen Awareness", tint = HeadingColors.CyanBright)
                }
            }
        )

        HeadingResponsiveBody(verticalSpacing = 9.dp, overrideMaxWidth = 800.dp) {
            if (isScreenSharing) {
                Button(
                    onClick = onStopScreenSharing,
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.NeonRed),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("stop_screen_sharing_settings_btn")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Stop Active Screen Sharing Now", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            permissions.forEach { perm ->
                var expanded by remember(perm.iconKey) { mutableStateOf(false) }
                val icon: ImageVector = when (perm.iconKey) {
                    "mic" -> Icons.Default.Mic
                    "accessibility" -> Icons.Default.AccessibilityNew
                    "notifications" -> Icons.Default.Notifications
                    "screen" -> Icons.AutoMirrored.Filled.ScreenShare
                    else -> Icons.Default.BatteryChargingFull
                }
                HudCard(
                    chamferDp = 10,
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("perm_card_${perm.iconKey}")
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            HudSquareIconBadge(icon = icon, contentDescription = perm.title, size = 40.dp, iconSize = 20.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.padding(end = 8.dp)) {
                                Text(perm.title, color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(perm.subtitle, color = HeadingColors.TextMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (perm.granted) {
                            HudGreenCheckBadge(contentDescription = "Granted", size = 26.dp)
                        } else {
                            HeadingStatusPill(text = perm.actionLabel, accent = HeadingColors.TelemetryGold)
                        }
                    }
                    if (expanded) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Enables: ${perm.enables}", color = HeadingColors.CyanBright, fontSize = 11.sp)
                        Text("Does NOT Enable: ${perm.doesNotEnable}", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = perm.onAction,
                            colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp).testTag("perm_action_${perm.iconKey}")
                        ) {
                            Text(if (perm.granted) "Review in Settings" else perm.actionLabel, color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            }

            // Photo Picker Zero-Storage Notice (Play Policy Compliance)
            HudCard(chamferDp = 10) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        HudSquareIconBadge(icon = Icons.Default.PhotoLibrary, contentDescription = "Storage Privacy", size = 40.dp, iconSize = 20.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.padding(end = 8.dp)) {
                            Text("Storage & Media Picker", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("Uses Android Photo Picker — zero broad storage permission required.", color = HeadingColors.TextMuted, fontSize = 12.sp)
                        }
                    }
                    HudGreenCheckBadge(contentDescription = "Zero-permission picker", size = 26.dp)
                }
            }

            HeadingPrimaryButton(
                text = "Screen Awareness Controls >",
                testTag = "permissions_manage_screen_btn",
                onClick = onOpenScreenAwareness
            )

            HudCard {
                Text("Safety & Experience Controls", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline-Only Mode", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Blocks cloud requests & runs local tools + Vosk only", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(checked = offlineOnlyMode, onCheckedChange = onToggleOfflineOnly, colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reduced Motion", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Disables continuous orb rotation and glow pulses", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(checked = reducedMotion, onCheckedChange = onToggleReducedMotion, colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow))
                }
            }

            HudCard(borderColor = HeadingColors.BorderCyanBright, modifier = Modifier.testTag("permissions_trust_banner")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HudSquareIconBadge(icon = Icons.Default.Security, contentDescription = "Privacy Guarantee", size = 36.dp, iconSize = 19.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Your data is always safe and under your control.",
                        color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }

            HeadingPrimaryButton(
                text = "Continue",
                testTag = "permissions_continue_btn",
                onClick = onBack
            )
        }
    }
}

/**
 * About HEADING AI Screen (v1.9.15, Veer Prajapati developer attribution).
 */
@Composable
fun AppInfoScreen(
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit
) {
    BackHandler(onBack = onBack)
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 20.dp)
    ) {
        HeadingTopBar(title = "About HEADING AI", showBack = true, onLeadingClick = onBack, onOrbClick = onOpenVoiceOverlay)
        HeadingResponsiveBody(verticalSpacing = 12.dp, overrideMaxWidth = 800.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeadingBrandLogoMark(size = 44.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("HEADING AI • v1.9.15", color = HeadingColors.CyanBright, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Made with ❤️ by Veer • Developer: Veer Prajapati", color = HeadingColors.TextPrimary, fontSize = 12.sp)
                        Text("Vibe Coder | AI App Builder • @gojo_satoru_1114 • @build.with.veer", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                }
            }
            HudCard {
                Text("Core Capabilities", color = HeadingColors.CyanBright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "• 7-Provider Cloud AI Router (Gemini, OpenAI, Claude, DeepSeek, Qwen, Mistral, OpenRouter)\n" +
                        "• Android Keystore Encrypted Key Storage (zero hardcoded keys)\n" +
                        "• Offline Bundled Vosk Wake-Word & Speaker Verification (Zero Termux)\n" +
                        "• Room SQLite Memory Core with secret filtering & JSON export\n" +
                        "• Consent-gated Phone Automation & Financial/OTP hard safety blocks\n" +
                        "• Opt-in LAN-only MCP Hub with 2-min PIN pairing & token revocation",
                    color = HeadingColors.TextMuted, fontSize = 12.sp, lineHeight = 18.sp
                )
            }
            HudCard {
                Text("Upstream Attribution & License Boundary", color = HeadingColors.CyanBright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Upstream Source Attribution: Original codebase customized for HEADING AI & Veer Prajapati from upstream project (https://github.com/techgptx/Playlist, TAG v1.0.0) under TAMCL v1.0 (see repository LICENSE & SOURCE_ORIGIN.md).\n\n" +
                        "Clean-Room Boundary: Protocol research inspired by OpenJarvis and public MCP specifications. No AGPL-3.0 code or assets from reference repositories are copied into HEADING AI.\n\n" +
                        "Third-Party Libraries: Jetpack Compose, Material 3, Room, OkHttp, Gson, Vosk (Apache-2.0), Google ML Kit Text Recognition (Apache-2.0), AndroidX Security Crypto.",
                    color = HeadingColors.TextMuted, fontSize = 12.sp, lineHeight = 18.sp
                )
            }
        }
    }
}
