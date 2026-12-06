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
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import heading.ai.ztra.mcp.PairedDesktopDevice
import heading.ai.ztra.mcp.UbuntuAuditEntry
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.mcp.UbuntuLinkStatus
import heading.ai.ztra.mcp.UbuntuSystemResources
import heading.ai.ztra.ui.components.EmptyState
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors

/**
 * Screen 15: Desktop Connection — clearly separates Paired Hosts vs. Currently Connected Live Session,
 * supporting QR/URI payload paste, 6-digit PIN + URL pairing, LAN scan, Windows & Ubuntu hosts, and revoke.
 */
@Composable
fun DesktopConnectionScreen(
    connectionState: UbuntuConnectionState,
    pairedDevices: List<PairedDesktopDevice>,
    busyAction: Boolean,
    onPairHost: (String, String) -> Unit,
    onSelectDevice: (String) -> Unit,
    onRevokeDevice: (String) -> Unit,
    onRefreshConnection: () -> Unit,
    onNavigate: (HeadingScreen) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions(),
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var hostUrlInput by remember { mutableStateOf("http://192.168.1.100:8765") }
    var pinInput by remember { mutableStateOf("") }
    var uriPayloadInput by remember { mutableStateOf("") }

    val isLiveConnected = connectionState.status == UbuntuLinkStatus.CONNECTED

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("desktop_connection_screen")
    ) {
        HeadingTopBar(
            title = "Desktop Connection",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 820.dp) {
            // Section 1: Currently Connected Live Session (separate from Paired list)
            HudCard(
                borderColor = if (isLiveConnected) HeadingColors.NeonGreen else HeadingColors.BorderCyanBright,
                chamferDp = 12,
                modifier = Modifier.testTag("desktop_live_session_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Live Connection Status", color = HeadingColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (isLiveConnected) {
                                "${connectionState.activeDevice?.name ?: "Desktop Host"} • Live (${connectionState.latencyMs ?: 0}ms)"
                            } else {
                                "No Active Live Connection (${connectionState.status.label})"
                            },
                            color = HeadingColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Note: A paired host stores trust credentials locally; live telemetry requires the companion service running on Windows or Ubuntu.",
                            color = HeadingColors.TextSubtle,
                            fontSize = 11.sp
                        )
                    }
                    HeadingStatusPill(
                        text = if (isLiveConnected) "Connected" else "Standby",
                        accent = if (isLiveConnected) HeadingColors.NeonGreen else HeadingColors.TelemetryGold
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onRefreshConnection,
                        border = BorderStroke(1.dp, HeadingColors.CyanBright),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("desktop_refresh_btn")
                    ) {
                        Icon(Icons.Default.Refresh, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Verify Live Link", color = HeadingColors.CyanBright, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { onNavigate(HeadingScreen.DESKTOP_AGENT) },
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("desktop_open_agent_btn")
                    ) {
                        Icon(Icons.Default.Computer, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Desktop Agent", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            // Section 2: Pair via URI / QR Payload or LAN Discovery
            HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12, modifier = Modifier.testTag("desktop_pair_card")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Link, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pair Windows or Ubuntu Companion", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = extensions.onScanLanDesktops,
                        enabled = !extensions.isScanningLanDesktops,
                        border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("desktop_scan_lan_btn")
                    ) {
                        Icon(Icons.Default.Radar, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (extensions.isScanningLanDesktops) "Scanning LAN..." else "Scan Wi-Fi LAN",
                            color = HeadingColors.TextPrimary,
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { onNavigate(HeadingScreen.MCP_HUB) },
                        border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("desktop_open_mcp_btn")
                    ) {
                        Text("MCP Phone Server", color = HeadingColors.CyanBright, fontSize = 12.sp)
                    }
                }

                if (extensions.discoveredDesktopHosts.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    extensions.discoveredDesktopHosts.forEach { host ->
                        OutlinedButton(
                            onClick = { hostUrlInput = host.baseUrl },
                            border = BorderStroke(1.dp, HeadingColors.CyanGlow),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Use ${host.name} (${host.baseUrl})", color = HeadingColors.CyanBright, fontSize = 11.5.sp)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = hostUrlInput,
                    onValueChange = { hostUrlInput = it },
                    label = { Text("Desktop Host URL (http://LAN-IP:8765)", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("desktop_host_url_input")
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text("6-Digit Pairing PIN", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("desktop_pin_input")
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onPairHost(hostUrlInput.trim(), pinInput.trim()) },
                    enabled = !busyAction && hostUrlInput.isNotBlank() && pinInput.length == 6,
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("desktop_pair_pin_btn")
                ) {
                    Text(if (busyAction) "Pairing..." else "Pair Desktop Host", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = uriPayloadInput,
                    onValueChange = { uriPayloadInput = it },
                    label = { Text("Or paste heading-pair://v1?url=...&pin=...", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("desktop_pair_payload_input")
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { if (extensions.onPairDesktopPayload(uriPayloadInput.trim())) uriPayloadInput = "" },
                    enabled = uriPayloadInput.isNotBlank(),
                    border = BorderStroke(1.dp, HeadingColors.CyanBright),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("desktop_pair_payload_btn")
                ) {
                    Text("Pair via Pairing URI / QR Text", color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
            }

            // Section 3: Paired Desktops Registry
            Text(
                text = "Paired Desktops (${pairedDevices.size})",
                color = HeadingColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            if (pairedDevices.isEmpty()) {
                EmptyState(
                    title = "No Paired Computers Yet",
                    message = "Enter your Windows or Ubuntu HEADING Desktop Companion URL & 6-digit PIN above."
                )
            } else {
                pairedDevices.forEach { dev ->
                    val isSelected = connectionState.activeDevice?.deviceId == dev.deviceId
                    HudCard(
                        borderColor = if (isSelected) HeadingColors.CyanBright else HeadingColors.BorderCyan,
                        chamferDp = 12,
                        onClick = { onSelectDevice(dev.deviceId) },
                        modifier = Modifier.testTag("desktop_paired_card_${dev.deviceId}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.name, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("${dev.os.uppercase()} • ${dev.baseUrl}", color = HeadingColors.TextMuted, fontSize = 11.5.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                HeadingStatusPill(
                                    text = if (isSelected && isLiveConnected) "Connected" else if (isSelected) "Selected" else "Paired",
                                    accent = if (isSelected && isLiveConnected) HeadingColors.NeonGreen else HeadingColors.CyanBright
                                )
                                IconButton(
                                    onClick = { onRevokeDevice(dev.deviceId) },
                                    modifier = Modifier.size(48.dp).testTag("desktop_revoke_${dev.deviceId}")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, "Revoke desktop pairing", tint = HeadingColors.NeonRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Screen 16: Desktop Agent — Windows & Ubuntu task delegation controls, workspace jail verification,
 * human approval guardrails, and live audit log viewer.
 */
@Composable
fun DesktopAgentScreen(
    connectionState: UbuntuConnectionState,
    resources: UbuntuSystemResources?,
    auditEntries: List<UbuntuAuditEntry>,
    busyAction: Boolean,
    onRefreshResources: () -> Unit,
    onExecuteCommand: (String) -> Unit,
    onNavigate: (HeadingScreen) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var commandInput by remember { mutableStateOf("") }
    val activeName = connectionState.activeDevice?.name ?: "Unpaired Host"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("desktop_agent_screen")
    ) {
        HeadingTopBar(
            title = "Desktop Agent",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 820.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Active Target: $activeName", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (resources != null) {
                                "Host: ${resources.hostname} • Load ${String.format(java.util.Locale.US, "%.2f", resources.loadAverage1m)} • RAM ${resources.memUsedMb?.toInt() ?: 0}/${resources.memTotalMb?.toInt() ?: 0} MB"
                            } else {
                                "Status: ${connectionState.status.label} • Refresh telemetry when companion is online."
                            },
                            color = HeadingColors.TextMuted,
                            fontSize = 11.5.sp
                        )
                    }
                    HeadingStatusPill(
                        text = connectionState.status.label,
                        accent = ubuntuStatusAccent(connectionState.status)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onRefreshResources,
                        enabled = !busyAction,
                        border = BorderStroke(1.dp, HeadingColors.CyanBright),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("desktop_agent_refresh_btn")
                    ) {
                        Icon(Icons.Default.Refresh, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Read Telemetry", color = HeadingColors.CyanBright, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { onNavigate(HeadingScreen.UBUNTU_CONTROL) },
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("desktop_agent_open_ubuntu_btn")
                    ) {
                        Icon(Icons.Default.Terminal, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Full Console", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scoped Remote Task Delegation", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Commands run inside the desktop companion's workspace jail. Write, delete, and process signals require explicit confirmation.",
                    color = HeadingColors.TextMuted,
                    fontSize = 11.5.sp
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    label = { Text("Allowlisted command (e.g., uname -a, git status)", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("desktop_agent_cmd_input")
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (commandInput.isNotBlank()) {
                            onExecuteCommand(commandInput.trim())
                            commandInput = ""
                        }
                    },
                    enabled = !busyAction && commandInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("desktop_agent_run_cmd_btn")
                ) {
                    Text("Delegate Command", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12, modifier = Modifier.testTag("desktop_agent_audit_card")) {
                Text("Desktop Delegation Audit Log (${auditEntries.size})", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                if (auditEntries.isEmpty()) {
                    Text("No desktop delegation events recorded yet.", color = HeadingColors.TextMuted, fontSize = 12.sp)
                } else {
                    auditEntries.take(8).forEach { entry ->
                        val entryOk = entry.outcome == "ALLOWED" || entry.outcome == "EXECUTED"
                        Text(
                            text = "• [${entry.outcome}] ${entry.toolId}: ${entry.actionTarget} — ${entry.detail}",
                            color = if (entryOk) HeadingColors.TextPrimary else HeadingColors.TelemetryGold,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
