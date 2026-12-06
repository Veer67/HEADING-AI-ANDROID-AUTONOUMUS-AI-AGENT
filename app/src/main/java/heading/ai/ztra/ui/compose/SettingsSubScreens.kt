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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Web
import heading.ai.ztra.data.preferences.MotionIntensity
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingUiStyle

@Composable
fun AppearanceSettingsScreen(
    currentUiStyle: HeadingUiStyle,
    reducedMotion: Boolean,
    motionIntensity: MotionIntensity = MotionIntensity.BALANCED,
    useLegacyWebViewHud: Boolean = false,
    onChangeUiStyle: (HeadingUiStyle) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onChangeMotionIntensity: (MotionIntensity) -> Unit = {},
    onToggleLegacyWebViewHud: (Boolean) -> Unit = {},
    onOpenStyleSelector: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceAssistant: () -> Unit
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 20.dp)
    ) {
        HeadingTopBar(title = "Appearance", showBack = true, showOrbBadge = false, onLeadingClick = onBack, onOrbClick = onOpenVoiceAssistant)
        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 760.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Palette, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Interface Theme", color = HeadingColors.CyanBright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Select the futuristic HUD style across all HEADING AI screens.", color = HeadingColors.TextMuted, fontSize = 12.sp)
            }
            HeadingUiStyle.entries.forEach { style ->
                val selected = style == currentUiStyle
                HudCard(
                    borderColor = if (selected) HeadingColors.CyanBright else HeadingColors.BorderCyan,
                    onClick = { onChangeUiStyle(style) },
                    modifier = Modifier.testTag("appearance_style_${style.name.lowercase()}")
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(style.displayName, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(style.summary, color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                        if (selected) {
                            Icon(Icons.Default.CheckCircle, "Selected", tint = HeadingColors.NeonGreen, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            HudCard(borderColor = HeadingColors.BorderCyan) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Speed, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Motion Intensity", color = HeadingColors.CyanBright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MotionIntensity.entries.forEach { level ->
                        val active = !reducedMotion && motionIntensity == level || (reducedMotion && level == MotionIntensity.LOW)
                        OutlinedButton(
                            onClick = { onChangeMotionIntensity(level) },
                            border = BorderStroke(1.2.dp, if (active) HeadingColors.CyanGlow else HeadingColors.BorderCyan),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("appearance_motion_${level.name.lowercase()}")
                        ) {
                            Text(
                                text = level.label,
                                color = if (active) HeadingColors.CyanBright else HeadingColors.TextMuted,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = (if (reducedMotion) MotionIntensity.LOW else motionIntensity).summary,
                    color = HeadingColors.TextMuted,
                    fontSize = 11.sp
                )
            }
            HudCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reduced Motion", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Restrains continuous orb pulse & orbital rotation", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = reducedMotion,
                        onCheckedChange = onToggleReducedMotion,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("appearance_reduced_motion_switch")
                    )
                }
            }
            HudCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Icon(Icons.Default.Web, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Legacy WebView HUD Fallback", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Optional classic HTML/JS HUD instead of primary Compose HUD", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    Switch(
                        checked = useLegacyWebViewHud,
                        onCheckedChange = onToggleLegacyWebViewHud,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("appearance_legacy_webview_switch")
                    )
                }
            }
            HeadingPrimaryButton(text = "Open Full Style Studio", testTag = "appearance_studio_btn", onClick = onOpenStyleSelector)
        }
    }
}

@Composable
fun ChatDataSettingsScreen(
    sessionCount: Int,
    turnCount: Int,
    memoryCount: Int,
    onOpenMemoryCenter: () -> Unit,
    onClearAllSessions: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceAssistant: () -> Unit
) {
    BackHandler(onBack = onBack)
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 20.dp)
    ) {
        HeadingTopBar(title = "Conversation & Memory", showBack = true, showOrbBadge = false, onLeadingClick = onBack, onOrbClick = onOpenVoiceAssistant)
        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 760.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright, modifier = Modifier.testTag("chat_data_summary_card")) {
                Text("Local Storage Summary", color = HeadingColors.CyanBright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Saved Conversations: $sessionCount sessions ($turnCount turns)", color = HeadingColors.TextPrimary, fontSize = 13.sp)
                Text("Memory Core Facts: $memoryCount stored locally in Room SQLite", color = HeadingColors.TextPrimary, fontSize = 13.sp)
            }
            HeadingPrimaryButton(
                text = "Open Memory Core",
                testTag = "chat_data_open_memory_btn",
                onClick = onOpenMemoryCenter
            )
            OutlinedButton(
                onClick = { confirmClear = true },
                border = BorderStroke(1.2.dp, HeadingColors.NeonRed),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("chat_data_clear_btn")
            ) {
                Icon(Icons.Default.DeleteSweep, null, tint = HeadingColors.NeonRed, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Clear All Conversations", color = HeadingColors.NeonRed, fontWeight = FontWeight.Bold)
            }
            HudCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Memory, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Privacy Boundary", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Passwords, OTPs, payment details, and PINs are automatically excluded from Memory Core persistence.",
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Clear All Conversations?", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = { Text("Removes all saved local chat sessions. Memory Core records remain preserved until cleared.", color = HeadingColors.TextMuted, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClearAllSessions() }, modifier = Modifier.testTag("chat_data_confirm_clear_yes")) {
                    Text("Clear All", color = HeadingColors.NeonRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = HeadingColors.TextMuted) }
            }
        )
    }
}

@Composable
fun NotificationsSettingsScreen(
    notificationsGranted: Boolean,
    wakeWordEnabled: Boolean,
    onRequestNotifications: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceAssistant: () -> Unit
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 20.dp)
    ) {
        HeadingTopBar(title = "Notifications", showBack = true, showOrbBadge = false, onLeadingClick = onBack, onOrbClick = onOpenVoiceAssistant)
        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 760.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright, modifier = Modifier.testTag("notifications_status_card")) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        HudSquareIconBadge(icon = Icons.Default.Notifications, contentDescription = "Notifications", size = 40.dp, iconSize = 20.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("System Notifications", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(if (notificationsGranted) "POST_NOTIFICATIONS granted" else "Permission not granted", color = HeadingColors.TextMuted, fontSize = 12.sp)
                        }
                    }
                    HeadingStatusPill(
                        text = if (notificationsGranted) "Enabled" else "Action Needed",
                        accent = if (notificationsGranted) HeadingColors.NeonGreen else HeadingColors.TelemetryGold
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "Used exclusively for persistent foreground Voice Session controls and Screen Vision Stop indicator.",
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp
                )
            }
            Button(
                onClick = onRequestNotifications,
                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("notifications_action_btn")
            ) {
                Text(
                    text = if (notificationsGranted) "Review Notification Permission" else "Enable Notifications",
                    color = HeadingColors.VoidBackground,
                    fontWeight = FontWeight.Bold
                )
            }
            HudCard {
                Text("Wake Word Standby Notice", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (wakeWordEnabled) "Offline wake-word service shows a transparent notification whenever microphone standby is active." else "Offline wake-word standby is currently disabled.",
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp
                )
            }
        }
    }
}
