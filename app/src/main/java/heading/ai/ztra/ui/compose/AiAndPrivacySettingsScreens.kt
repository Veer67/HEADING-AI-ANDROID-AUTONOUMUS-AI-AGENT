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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import heading.ai.ztra.data.preferences.MotionIntensity
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.mcp.McpPairedClient
import heading.ai.ztra.mcp.PairedDesktopDevice
import heading.ai.ztra.network.provider.AiProvider
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingUiStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Screen 21: AI Settings — Auto/Online/Offline routing priority, free-tier preference,
 * paid API confirmation guardrails, and cloud-vs-local quick actions.
 */
@Composable
fun AiSettingsScreen(
    networkMode: NetworkMode,
    extensions: HeadingAppExtensions,
    onChangeNetworkMode: (NetworkMode) -> Unit,
    onNavigate: (HeadingScreen) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("ai_settings_screen")
    ) {
        HeadingTopBar(
            title = "AI Routing & Cost",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 800.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Tune, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Engine Priority & Fallback", color = HeadingColors.CyanBright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("AUTO" to "Auto", "ONLINE_FIRST" to "Cloud First", "OFFLINE_FIRST" to "Local First").forEach { (mode, label) ->
                        FilterChip(
                            selected = extensions.routingPriorityMode == mode,
                            onClick = { extensions.onChangeRoutingPriorityMode(mode) },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.22f),
                                selectedLabelColor = HeadingColors.CyanBright,
                                labelColor = HeadingColors.TextMuted
                            ),
                            modifier = Modifier.testTag("ai_routing_mode_${mode.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Network Policy", color = HeadingColors.TextMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetworkMode.entries.forEach { policy ->
                        FilterChip(
                            selected = networkMode == policy,
                            onClick = { onChangeNetworkMode(policy) },
                            label = { Text(policy.label, fontSize = 10.5.sp) },
                            modifier = Modifier.testTag("ai_network_policy_${policy.name.lowercase()}")
                        )
                    }
                }
            }

            HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Prefer Free-Tier Providers", color = HeadingColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        Text("Prioritize free quotas or loaded on-device models before metered endpoints", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = extensions.freeTierPreferred,
                        onCheckedChange = extensions.onToggleFreeTierPreferred,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("ai_settings_free_tier_switch")
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Warn Before Paid API Calls", color = HeadingColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        Text("Never silently fall back to a billed model without your consent", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = extensions.paidApiWarningEnabled,
                        onCheckedChange = extensions.onTogglePaidApiWarning,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("ai_settings_paid_warn_switch")
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onNavigate(HeadingScreen.PROVIDERS) },
                    border = BorderStroke(1.dp, HeadingColors.CyanBright),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                ) { Text("Cloud Providers", color = HeadingColors.CyanBright, fontSize = 12.sp) }
                Button(
                    onClick = { onNavigate(HeadingScreen.OFFLINE_AI) },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                ) { Text("Offline AI Center", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            }
        }
    }
}

/**
 * Screen 23: Device Settings — UI Theme selector, Motion Intensity, Virtual Cursor overlay, and Telemetry shortcut.
 */
@Composable
fun DeviceSettingsScreen(
    currentUiStyle: HeadingUiStyle,
    reducedMotion: Boolean,
    extensions: HeadingAppExtensions,
    onChangeUiStyle: (HeadingUiStyle) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onOpenStyleSelector: () -> Unit,
    onNavigate: (HeadingScreen) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("device_settings_screen")
    ) {
        HeadingTopBar(
            title = "Device Settings",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 800.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12) {
                Text("Visual Theme & Motion", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Current Theme: ${currentUiStyle.displayName}", color = HeadingColors.TextPrimary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MotionIntensity.entries.forEach { level ->
                        val active = (reducedMotion && level == MotionIntensity.LOW) || (!reducedMotion && extensions.motionIntensity == level)
                        FilterChip(
                            selected = active,
                            onClick = { extensions.onChangeMotionIntensity(level) },
                            label = { Text(level.label, fontSize = 11.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Reduced Motion", color = HeadingColors.TextPrimary, fontSize = 13.sp)
                    Switch(checked = reducedMotion, onCheckedChange = onToggleReducedMotion, colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow))
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onOpenStyleSelector,
                    border = BorderStroke(1.dp, HeadingColors.CyanBright),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) { Text("Open Theme Selector", color = HeadingColors.CyanBright, fontSize = 12.sp) }
            }

            HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12) {
                Text("Virtual Cursor & Automation Pointer", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Position: ${extensions.cursorPositionLabel}", color = HeadingColors.TextMuted, fontSize = 11.5.sp)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Enable Virtual Cursor", color = HeadingColors.TextPrimary, fontSize = 13.sp)
                    Switch(
                        checked = extensions.cursorEnabled,
                        onCheckedChange = extensions.onToggleCursorEnabled,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("device_settings_cursor_switch")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = extensions.onCenterTestCursor,
                        border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) { Text("Show Pointer", color = HeadingColors.CyanBright, fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { onNavigate(HeadingScreen.DEVICE_INTEL) },
                        border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) { Text("Hardware Stats", color = HeadingColors.TextPrimary, fontSize = 12.sp) }
                }
            }
        }
    }
}

/**
 * Screen 24: Privacy & Security — Keystore key audit, biometric lock preference,
 * screen-share emergency stop, paired desktop & MCP client controls, and confirmed wipe actions.
 */
@Composable
fun PrivacySecuritySettingsScreen(
    providers: List<AiProvider>,
    hasKeyProvider: (String) -> Boolean,
    isScreenSharing: Boolean,
    mcpEnabled: Boolean,
    mcpClients: List<McpPairedClient>,
    pairedDesktops: List<PairedDesktopDevice>,
    extensions: HeadingAppExtensions,
    onStopScreenSharing: () -> Unit,
    onExportMemoriesJson: suspend () -> String,
    onClearAllMemories: () -> Unit,
    onNavigate: (HeadingScreen) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    scope: CoroutineScope,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var confirmWipe by remember { mutableStateOf(false) }
    var exportedPreview by remember { mutableStateOf<String?>(null) }
    val keyCount = providers.count { hasKeyProvider(it.providerId) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("privacy_security_screen")
    ) {
        HeadingTopBar(
            title = "Privacy & Security",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 800.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Icon(Icons.Default.Lock, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("App Lock Guard", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("Require lock verification on sensitive settings", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    Switch(
                        checked = extensions.biometricAppLockEnabled,
                        onCheckedChange = extensions.onToggleBiometricAppLock,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("privacy_biometric_switch")
                    )
                }
            }

            HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Android Keystore & Host Trust Audit", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text("Encrypted Cloud API Keys: $keyCount configured in Keystore", color = HeadingColors.TextPrimary, fontSize = 12.sp)
                Text("Paired Desktop Hosts: ${pairedDesktops.size} • MCP Clients: ${mcpClients.size} (${if (mcpEnabled) "Server Active" else "Server Off"})", color = HeadingColors.TextMuted, fontSize = 11.5.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onNavigate(HeadingScreen.PERMISSIONS) },
                        border = BorderStroke(1.dp, HeadingColors.CyanBright),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("privacy_open_permissions_btn")
                    ) { Text("OS Permissions", color = HeadingColors.CyanBright, fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { onNavigate(HeadingScreen.DESKTOP_CONNECTION) },
                        border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("privacy_manage_hosts_btn")
                    ) { Text("Manage Hosts", color = HeadingColors.TextPrimary, fontSize = 12.sp) }
                }
            }

            if (isScreenSharing) {
                HudCard(borderColor = HeadingColors.NeonRed, chamferDp = 12) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Screen Awareness Active", color = HeadingColors.NeonRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("MediaProjection frames are being analyzed only for your session.", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                        Button(
                            onClick = onStopScreenSharing,
                            colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.NeonRed),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("privacy_stop_screenshare_btn")
                        ) {
                            Icon(Icons.Default.VisibilityOff, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("STOP", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12) {
                Text("Local Data Export & Wipe", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            scope.launch { exportedPreview = onExportMemoriesJson().take(240) }
                        },
                        border = BorderStroke(1.dp, HeadingColors.CyanBright),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("privacy_export_memory_btn")
                    ) { Text("Export Redacted JSON", color = HeadingColors.CyanBright, fontSize = 11.5.sp) }
                    OutlinedButton(
                        onClick = { confirmWipe = true },
                        border = BorderStroke(1.dp, HeadingColors.NeonRed),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("privacy_wipe_data_btn")
                    ) {
                        Icon(Icons.Default.DeleteSweep, null, tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Wipe Data", color = HeadingColors.NeonRed, fontSize = 11.5.sp)
                    }
                }
                if (!exportedPreview.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Redacted Snapshot: ${exportedPreview.orEmpty()}", color = HeadingColors.TextMuted, fontSize = 11.sp)
                }
            }
        }
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Wipe Local Chats & Memory?", color = HeadingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("Deletes saved local conversations and Room Memory records on this device.", color = HeadingColors.TextMuted, fontSize = 13.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        extensions.onClearAllChatSessions()
                        onClearAllMemories()
                        confirmWipe = false
                    },
                    modifier = Modifier.testTag("privacy_wipe_confirm_yes")
                ) { Text("Wipe Now", color = HeadingColors.NeonRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Cancel", color = HeadingColors.TextMuted) } }
        )
    }
}
