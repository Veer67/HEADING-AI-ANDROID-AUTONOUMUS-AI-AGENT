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
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.mcp.McpAuditEntry
import heading.ai.ztra.mcp.McpPairedClient
import heading.ai.ztra.mcp.McpPairingPin
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors

private val MCP_CONFIGURABLE_SCOPES = listOf(
    "device_status",
    "perceive_screen",
    "memory_query",
    "file_list",
    "browser_read"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun McpHubScreen(
    isEnabled: Boolean,
    lanIp: String,
    activePin: McpPairingPin?,
    pairedClients: List<McpPairedClient>,
    auditLog: List<McpAuditEntry>,
    onToggleEnabled: (Boolean) -> Unit,
    onGeneratePin: () -> Unit,
    onRevokeClient: (String) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    ubuntuConnectionState: UbuntuConnectionState = UbuntuConnectionState(),
    onOpenUbuntuControl: () -> Unit = {},
    extensions: HeadingAppExtensions = HeadingAppExtensions()
) {
    BackHandler(onBack = onBack)
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(bottom = 20.dp)
    ) {
        HeadingTopBar(
            subtitle = "MCP HUB (LAN COMPANION)",
            showBack = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 12.dp, overrideMaxWidth = 860.dp) {
            HudCard(borderColor = ubuntuStatusAccent(ubuntuConnectionState.status)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Computer, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Ubuntu System Agent Control", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    UbuntuConnectionStatusPill(connectionState = ubuntuConnectionState, testTag = "mcp_ubuntu_status_pill")
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Real-time terminal execution, workspace files, process management, live system resources & security audit log.",
                    color = HeadingColors.TextMuted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onOpenUbuntuControl,
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("mcp_open_ubuntu_btn")
                ) {
                    Text("Open Ubuntu Control Workspace", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                }
            }

            HudCard(borderColor = HeadingColors.BorderCyanBright) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable LAN-Only MCP Server", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Off by default • Authenticated pairing only • No Remote Desktop / VNC",
                            color = HeadingColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("mcp_enable_switch")
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (extensions.mcpServerRunning) {
                        "HTTP/SSE Listener ACTIVE: http://$lanIp:${extensions.mcpServerPort}/mcp"
                    } else {
                        "Local Endpoint IP: $lanIp (Port ${extensions.mcpServerPort} stopped)"
                    },
                    color = if (extensions.mcpServerRunning) HeadingColors.NeonGreen else HeadingColors.CyanBright,
                    fontSize = 12.sp,
                    modifier = Modifier.testTag("mcp_endpoint_status")
                )
                if (isEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            if (extensions.mcpServerRunning) extensions.onStopMcpServer()
                            else extensions.onStartMcpServer()
                        },
                        border = BorderStroke(1.dp, if (extensions.mcpServerRunning) HeadingColors.NeonRed else HeadingColors.CyanBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("mcp_http_server_toggle_btn")
                    ) {
                        Text(
                            text = if (extensions.mcpServerRunning) "Stop HTTP/SSE MCP Listener" else "Start HTTP/SSE MCP Listener (Port ${extensions.mcpServerPort})",
                            color = if (extensions.mcpServerRunning) HeadingColors.NeonRed else HeadingColors.CyanBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (isEnabled) {
                HudCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Client Pairing PIN (2-Minute Expiry)", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (activePin != null) {
                        Text(
                            text = "PIN: ${activePin.pin}",
                            color = HeadingColors.NeonGreen,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 4.sp
                        )
                    } else {
                        Text("No active pairing PIN.", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onGeneratePin,
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("mcp_generate_pin_btn")
                    ) {
                        Text("Generate 6-Digit Pairing PIN", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                    }
                }
            }

            HudCard {
                Text("Paired Companion Clients (${pairedClients.size})", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                if (pairedClients.isEmpty()) {
                    Text("No external clients paired.", color = HeadingColors.TextMuted, fontSize = 12.sp)
                } else {
                    pairedClients.forEach { client ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(client.clientName, color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("ID: ${client.clientId}", color = HeadingColors.TextSubtle, fontSize = 10.sp)
                                }
                                OutlinedButton(
                                    onClick = { onRevokeClient(client.clientId) },
                                    border = BorderStroke(1.dp, HeadingColors.NeonRed),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Revoke", color = HeadingColors.NeonRed, fontSize = 11.sp)
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                MCP_CONFIGURABLE_SCOPES.forEach { scopeName ->
                                    val granted = scopeName in client.allowedScopes
                                    FilterChip(
                                        selected = granted,
                                        onClick = {
                                            val updated = if (granted) client.allowedScopes - scopeName else client.allowedScopes + scopeName
                                            extensions.onUpdateMcpClientScopes(client.clientId, updated)
                                        },
                                        label = { Text(scopeName, fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.24f),
                                            selectedLabelColor = HeadingColors.CyanBright,
                                            labelColor = HeadingColors.TextMuted
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HudCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("MCP Security Audit Log", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (auditLog.isEmpty()) {
                    Text("No MCP requests logged yet.", color = HeadingColors.TextMuted, fontSize = 12.sp)
                } else {
                    auditLog.take(12).forEach { entry ->
                        Text(
                            text = "[${if (entry.allowed) "ALLOW" else "BLOCK"}] ${entry.clientName} -> ${entry.toolOrMethod}: ${entry.summary}",
                            color = if (entry.allowed) HeadingColors.TextMuted else HeadingColors.NeonRed,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
