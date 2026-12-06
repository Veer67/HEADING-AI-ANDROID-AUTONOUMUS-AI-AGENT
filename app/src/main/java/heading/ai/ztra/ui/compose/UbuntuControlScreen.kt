package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.mcp.LanDesktopDiscovery
import heading.ai.ztra.mcp.PairedDesktopDevice
import heading.ai.ztra.mcp.PendingUbuntuAction
import heading.ai.ztra.mcp.UbuntuAuditEntry
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.mcp.UbuntuDirectoryListing
import heading.ai.ztra.mcp.UbuntuFileContent
import heading.ai.ztra.mcp.UbuntuLinkStatus
import heading.ai.ztra.mcp.UbuntuProcessInfo
import heading.ai.ztra.mcp.UbuntuSystemResources
import heading.ai.ztra.mcp.UbuntuTerminalEntry
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reusable live Ubuntu agent connection status pill usable in HUD header, Home, Hub, MCP Hub, and Ubuntu Control.
 */
@Composable
fun UbuntuConnectionStatusPill(
    connectionState: UbuntuConnectionState,
    onClick: (() -> Unit)? = null,
    testTag: String = "ubuntu_connection_status_pill",
    modifier: Modifier = Modifier
) {
    val accent = ubuntuStatusAccent(connectionState.status)
    val label = when (connectionState.status) {
        UbuntuLinkStatus.CONNECTED -> "UBUNTU • ${connectionState.latencyMs ?: 0}ms"
        UbuntuLinkStatus.CONNECTING -> "PC LINK • CONNECTING"
        UbuntuLinkStatus.NOT_PAIRED -> "PC LINK • TAP TO PAIR"
        UbuntuLinkStatus.AUTH_ERROR -> "PC LINK • PIN EXPIRED"
        UbuntuLinkStatus.BLOCKED_BY_NETWORK_MODE -> "PC LINK • OFFLINE MODE"
        UbuntuLinkStatus.UNREACHABLE -> "PC LINK • OFFLINE"
    }

    val pill: @Composable (Modifier) -> Unit = { pillMod ->
        Surface(
            color = accent.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.85f)),
            shape = RoundedCornerShape(10.dp),
            modifier = pillMod
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(7.dp).background(accent, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(text = label, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
            }
        }
    }

    if (onClick != null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .defaultMinSize(minHeight = 48.dp)
                .clickable(onClick = onClick)
                .testTag(testTag)
        ) {
            pill(Modifier)
        }
    } else {
        pill(modifier.testTag(testTag))
    }
}

internal fun ubuntuStatusAccent(status: UbuntuLinkStatus): Color = when (status) {
    UbuntuLinkStatus.CONNECTED -> HeadingColors.NeonGreen
    UbuntuLinkStatus.CONNECTING, UbuntuLinkStatus.NOT_PAIRED -> HeadingColors.TelemetryGold
    UbuntuLinkStatus.AUTH_ERROR, UbuntuLinkStatus.BLOCKED_BY_NETWORK_MODE, UbuntuLinkStatus.UNREACHABLE -> HeadingColors.NeonRed
}

@Composable
fun UbuntuControlScreen(
    connectionState: UbuntuConnectionState,
    pairedDevices: List<PairedDesktopDevice>,
    resources: UbuntuSystemResources?,
    directoryListing: UbuntuDirectoryListing?,
    openedFile: UbuntuFileContent?,
    processes: List<UbuntuProcessInfo>,
    terminalHistory: List<UbuntuTerminalEntry>,
    auditEntries: List<UbuntuAuditEntry>,
    busyAction: Boolean,
    onPairHost: (String, String) -> Unit,
    onSelectDevice: (String) -> Unit,
    onRevokeDevice: (String) -> Unit,
    onRefreshConnection: () -> Unit,
    onRefreshResources: () -> Unit,
    onBrowseDirectory: (String) -> Unit,
    onReadFile: (String) -> Unit,
    onWriteFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onExecuteCommand: (String) -> Unit,
    onRefreshProcesses: (String) -> Unit,
    onSignalProcess: (UbuntuProcessInfo, String) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions(),
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var selectedTab by remember { mutableIntStateOf(0) }
    var hostUrlInput by remember { mutableStateOf("http://192.168.1.100:8765") }
    var pinInput by remember { mutableStateOf("") }
    var showPairingPanel by remember(pairedDevices.size) { mutableStateOf(pairedDevices.isEmpty()) }
    val hasPaired = pairedDevices.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 22.dp)
    ) {
        HeadingTopBar(
            subtitle = "DESKTOP AGENT (WINDOWS & UBUNTU)",
            showBack = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 12.dp, overrideMaxWidth = 920.dp) {
            // Connection status telemetry card
            HudCard(
                borderColor = ubuntuStatusAccent(connectionState.status),
                modifier = Modifier.testTag("ubuntu_status_header_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UbuntuConnectionStatusPill(connectionState = connectionState)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onRefreshConnection,
                            modifier = Modifier.size(48.dp).testTag("ubuntu_ping_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Ping Ubuntu Agent", tint = HeadingColors.CyanBright)
                        }
                        OutlinedButton(
                            onClick = { showPairingPanel = !showPairingPanel },
                            border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("ubuntu_toggle_pair_btn")
                        ) {
                            Text(if (showPairingPanel) "Hide Pair" else "Pair Host", color = HeadingColors.CyanBright, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = connectionState.activeDevice?.let { "${it.name} (${it.os}) • ${it.baseUrl}" } ?: "No Ubuntu host selected",
                    color = HeadingColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(connectionState.statusDetail, color = HeadingColors.TextMuted, fontSize = 11.sp)
            }

            if (showPairingPanel) {
                UbuntuMobilePinPairingCard(
                    lanIp = extensions.mcpLanIp,
                    serverRunning = extensions.mcpServerRunning,
                    serverPort = extensions.mcpServerPort,
                    activePin = extensions.mcpActivePin,
                    onGenerateMobilePin = extensions.onGenerateMobilePairPin
                )

                UbuntuDiscoveryAndPayloadCard(
                    discoveredHosts = extensions.discoveredDesktopHosts,
                    isScanning = extensions.isScanningLanDesktops,
                    onScanLan = extensions.onScanLanDesktops,
                    onSelectDiscoveredHost = { host ->
                        hostUrlInput = host.baseUrl
                        showPairingPanel = true
                    },
                    onPairPayload = { raw ->
                        val parsed = LanDesktopDiscovery.parsePairingPayload(raw)
                        if (parsed != null) {
                            hostUrlInput = parsed.url
                            if (parsed.pin.length == 6) pinInput = parsed.pin
                        }
                        extensions.onPairDesktopPayload(raw)
                    }
                )

                HudCard(modifier = Modifier.testTag("ubuntu_pair_card")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Connect by IP & 6-Digit PIN", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Open HEADING Desktop on your Windows or Ubuntu PC and enter its Wi-Fi URL and PIN below.",
                        color = HeadingColors.TextMuted,
                        fontSize = 11.5.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = hostUrlInput,
                        onValueChange = { hostUrlInput = it },
                        label = { Text("Desktop Wi-Fi URL") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HeadingColors.CyanGlow,
                            unfocusedBorderColor = HeadingColors.BorderCyan,
                            focusedTextColor = HeadingColors.TextPrimary,
                            unfocusedTextColor = HeadingColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("ubuntu_pair_url_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 6) pinInput = it },
                        label = { Text("6-Digit PIN") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HeadingColors.CyanGlow,
                            unfocusedBorderColor = HeadingColors.BorderCyan,
                            focusedTextColor = HeadingColors.TextPrimary,
                            unfocusedTextColor = HeadingColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("ubuntu_pair_pin_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onPairHost(hostUrlInput.trim(), pinInput.trim()) },
                        enabled = !busyAction && hostUrlInput.isNotBlank() && pinInput.trim().length == 6,
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("ubuntu_pair_submit_btn")
                    ) {
                        Text(if (busyAction) "Connecting..." else "Connect PC", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                    }

                    if (pairedDevices.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Paired Hosts (${pairedDevices.size})", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        pairedDevices.forEach { dev ->
                            val isSelected = dev.deviceId == connectionState.activeDevice?.deviceId
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f).clickable { onSelectDevice(dev.deviceId) }
                                ) {
                                    Icon(Icons.Default.Computer, contentDescription = null, tint = if (isSelected) HeadingColors.NeonGreen else HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text("${dev.name}${if (isSelected) " (Active)" else ""}", color = HeadingColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text(dev.baseUrl, color = HeadingColors.TextMuted, fontSize = 10.sp)
                                    }
                                }
                                IconButton(
                                    onClick = { onRevokeDevice(dev.deviceId) },
                                    modifier = Modifier.size(48.dp).testTag("ubuntu_revoke_${dev.deviceId}")
                                ) {
                                    Icon(Icons.Default.LinkOff, contentDescription = "Revoke ${dev.name}", tint = HeadingColors.NeonRed)
                                }
                            }
                        }
                    }
                }
            }

            // 5-Tab Workspace Selector
            val tabs = listOf(
                Triple("Resources", 0, "ubuntu_tab_resources"),
                Triple("Files", 1, "ubuntu_tab_files"),
                Triple("Terminal", 2, "ubuntu_tab_terminal"),
                Triple("Processes", 3, "ubuntu_tab_processes"),
                Triple("Audit (${auditEntries.size})", 4, "ubuntu_tab_audit")
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEach { (title, idx, tag) ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = {
                            selectedTab = idx
                            if (idx == 0 && resources == null && hasPaired) onRefreshResources()
                            if (idx == 1 && directoryListing == null && hasPaired) onBrowseDirectory("")
                            if (idx == 3 && processes.isEmpty() && hasPaired) onRefreshProcesses("")
                        },
                        label = { Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.28f),
                            selectedLabelColor = HeadingColors.CyanGlow,
                            labelColor = HeadingColors.TextMuted
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag(tag)
                    )
                }
            }

            when (selectedTab) {
                0 -> UbuntuResourcesTab(resources, hasPaired, onRefreshResources)
                1 -> UbuntuFilesTab(directoryListing, openedFile, hasPaired, onBrowseDirectory, onReadFile, onWriteFile, onDeleteFile)
                2 -> UbuntuTerminalTab(terminalHistory, hasPaired, busyAction, onExecuteCommand)
                3 -> UbuntuProcessesTab(processes, hasPaired, onRefreshProcesses, onSignalProcess)
                else -> UbuntuAuditTab(auditEntries)
            }
        }
    }
}

@Composable
fun UbuntuSecurityConfirmationDialog(
    pending: PendingUbuntuAction,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    val isPrivileged = pending.verdict.isPrivileged
    val accent = if (isPrivileged) HeadingColors.NeonRed else HeadingColors.TelemetryGold

    AlertDialog(
        onDismissRequest = onDeny,
        containerColor = HeadingColors.SurfaceCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Security, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(pending.title, color = HeadingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("ubuntu_security_confirm_dialog")) {
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (isPrivileged) "PRIVILEGED OPERATION • ${pending.verdict.riskTier.code}" else "CONFIRMATION REQUIRED • ${pending.verdict.riskTier.code}",
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(pending.targetSummary, color = HeadingColors.TextPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                Text(pending.verdict.reason, color = HeadingColors.TextMuted, fontSize = 12.sp)
                Text("This action and your approval decision will be recorded in the Security Audit Log.", color = HeadingColors.CyanBright, fontSize = 11.sp)
            }
        },
        confirmButton = {
            Button(
                onClick = onApprove,
                colors = ButtonDefaults.buttonColors(containerColor = if (isPrivileged) HeadingColors.NeonRed else HeadingColors.CyanCore),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("ubuntu_confirm_approve_btn")
            ) {
                Text("Approve & Run", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDeny,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("ubuntu_confirm_deny_btn")
            ) {
                Text("Deny & Block", color = HeadingColors.CyanBright)
            }
        }
    )
}

@Composable
internal fun UbuntuAuditTab(entries: List<UbuntuAuditEntry>) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("ubuntu_audit_list")) {
        if (entries.isEmpty()) {
            HudCard {
                Text("No Ubuntu companion actions recorded yet. Every terminal command, file read/write, and process signal is logged here and in Room.", color = HeadingColors.TextMuted, fontSize = 12.sp)
            }
        } else {
            entries.forEach { entry ->
                val accent = when (entry.outcome) {
                    "EXECUTED", "ALLOWED" -> HeadingColors.NeonGreen
                    "CONFIRM_PENDING" -> HeadingColors.TelemetryGold
                    else -> HeadingColors.NeonRed
                }
                HudCard(borderColor = accent.copy(alpha = 0.7f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "[${entry.riskTier}${if (entry.isPrivileged) "•PRIV" else ""}] ${entry.toolId}",
                            color = HeadingColors.CyanBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = accent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(entry.outcome, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text("${formatter.format(Date(entry.timestampMs))} • ${entry.actionTarget}", color = HeadingColors.TextPrimary, fontSize = 11.sp)
                    Text(entry.detail, color = HeadingColors.TextMuted, fontSize = 11.sp)
                }
            }
        }
    }
}
