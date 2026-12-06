package heading.ai.ztra.ui.compose

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.mcp.McpAuditEntry
import heading.ai.ztra.mcp.McpPairedClient
import heading.ai.ztra.mcp.McpPairingPin
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MCP_CONFIGURABLE_SCOPES = listOf(
    "device_status",
    "perceive_screen",
    "memory_query",
    "file_list",
    "browser_read",
    "tap",
    "scroll",
    "back",
    "launch_app",
    "pointer_control",
    "cursor_control"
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
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var clientGuideTab by remember { mutableIntStateOf(0) }
    var showDevSnippets by remember { mutableStateOf(false) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(bottom = 24.dp)
    ) {
        HeadingTopBar(
            subtitle = "MCP HUB (PHONE-AS-MCP SERVER)",
            showBack = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 12.dp, overrideMaxWidth = 860.dp) {
            // Bidirectional Ubuntu/Desktop companion launcher
            HudCard(borderColor = ubuntuStatusAccent(ubuntuConnectionState.status)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Computer, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Desktop & Ubuntu Companion", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    UbuntuConnectionStatusPill(connectionState = ubuntuConnectionState, testTag = "mcp_ubuntu_status_pill")
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Auto-discover LAN PCs, control Ubuntu/Windows workspace files, terminal commands, processes & live telemetry.",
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
                    Text("Open Desktop Pairing & Control", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                }
            }

            // Phone-as-MCP-Server listener toggle
            HudCard(borderColor = HeadingColors.BorderCyanBright) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable On-Device MCP Server", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "LAN / ADB USB only • Bearer token auth • Off by default",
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

            // Ephemeral PIN + Desktop Client Connection Guides (Claude Desktop / Cursor / Claude Code / ADB USB / HEADING Desktop)
            if (isEnabled) {
                val host = if (lanIp.startsWith("127.") || lanIp == "Unavailable") "127.0.0.1" else lanIp
                val port = extensions.mcpServerPort
                val baseUrl = "http://$host:$port"
                val pinValue = activePin?.pin ?: "<PIN>"
                val pairingUri = "heading-pair://v1?url=$baseUrl&pin=$pinValue&type=phone-mcp"
                val adbSnippet = "adb forward tcp:$port tcp:$port && npx -y mcp-remote http://127.0.0.1:$port/mcp --header \"Authorization: Bearer <TOKEN_FROM_PAIR_COMMAND>\" --allow-http"
                val mcpRemoteJson = extensions.mcpRemoteConfigSnippet.ifBlank {
                    """{"mcpServers":{"heading-android":{"command":"npx","args":["-y","mcp-remote","$baseUrl/mcp","--header","Authorization: Bearer <TOKEN_FROM_PAIR_COMMAND>","--allow-http"]}}}"""
                }
                val claudeCodeCmd = extensions.mcpClaudeCodeCommand.ifBlank {
                    "claude mcp add heading-android -- npx -y mcp-remote $baseUrl/mcp --header \"Authorization: Bearer <TOKEN_FROM_PAIR_COMMAND>\" --allow-http"
                }
                val desktopBridgeSnippet = """{"mcpServers":{"heading-android":{"command":"node","args":["desktop-mcp/dist/cli.js","--bridge-phone"],"env":{"HEADING_PHONE_URL":"$baseUrl","HEADING_CLIENT_ID":"${pairedClients.lastOrNull()?.clientId ?: "<CLIENT_ID>"}","HEADING_PHONE_TOKEN":"<TOKEN_FROM_PAIR_COMMAND>"}}}}"""
                val desktopPairCli = "python3 desktop_agent/heading_desktop_agent.py --lan --pair-mobile $baseUrl --pin $pinValue"

                HudCard(modifier = Modifier.testTag("mcp_pin_pairing_card")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pair Your PC (2-Minute PIN)", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "1. Start listener above   2. Tap Generate PIN   3. Copy Pair URI into HEADING Desktop (Phone Link).",
                        color = HeadingColors.TextMuted,
                        fontSize = 11.5.sp
                    )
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
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = HeadingColors.DeepNavy,
                        border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = pairingUri,
                            color = HeadingColors.CyanBright,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onGeneratePin,
                            colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("mcp_generate_pin_btn")
                        ) {
                            Text("Generate PIN", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(pairingUri))
                                Toast.makeText(context, "Copied heading-pair:// URI", Toast.LENGTH_SHORT).show()
                            },
                            border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("mcp_copy_pair_uri_btn")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Copy Pair URI", color = HeadingColors.CyanBright, fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showDevSnippets = !showDevSnippets },
                        border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("mcp_toggle_dev_snippets_btn")
                    ) {
                        Text(
                            text = if (showDevSnippets) "Hide Developer IDE / CLI Config" else "Developer IDE / CLI Config (Claude, Cursor, ADB)",
                            color = HeadingColors.CyanBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (showDevSnippets) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val guideTabs = listOf("Claude / Cursor", "Claude Code CLI", "ADB USB", "HEADING PC")
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            guideTabs.forEachIndexed { idx, title ->
                                FilterChip(
                                    selected = clientGuideTab == idx,
                                    onClick = { clientGuideTab = idx },
                                    label = { Text(title, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.25f),
                                        selectedLabelColor = HeadingColors.CyanGlow,
                                        labelColor = HeadingColors.TextMuted
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("mcp_guide_tab_$idx")
                                )
                            }
                        }

                        val activePayload = when (clientGuideTab) {
                            0 -> mcpRemoteJson
                            1 -> claudeCodeCmd
                            2 -> adbSnippet
                            else -> "$desktopBridgeSnippet\n\n# Or Pair CLI:\n$desktopPairCli"
                        }
                        val activeCopyLabel = when (clientGuideTab) {
                            0 -> "Copy mcp-remote JSON"
                            1 -> "Copy Claude CLI"
                            2 -> "Copy ADB USB Cmd"
                            else -> "Copy Desktop Snippet"
                        }

                        Surface(
                            color = HeadingColors.VoidBackground,
                            border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = activePayload,
                                color = HeadingColors.TextMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                val toCopy = if (clientGuideTab == 3) desktopPairCli else activePayload
                                clipboard.setText(AnnotatedString(toCopy))
                                Toast.makeText(context, "$activeCopyLabel copied", Toast.LENGTH_SHORT).show()
                            },
                            border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("mcp_copy_active_guide_btn")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(activeCopyLabel, color = HeadingColors.CyanBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Privacy & Banking Guardrail Shield
            HudCard(borderColor = HeadingColors.NeonGreen.copy(alpha = 0.7f), modifier = Modifier.testTag("mcp_safety_shield_card")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = HeadingColors.NeonGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Privacy & Safety Guardrail Shield", color = HeadingColors.NeonGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "• Banking, UPI & 2FA Authenticator apps (GPay, PhonePe, Paytm, BHIM, HDFC/SBI/ICICI, Authy) are blocked from remote launch/inspection.\n" +
                        "• Sensitive input fields & OTP/CVV/PIN keywords are automatically masked or rejected.\n" +
                        "• High-risk T2/T3 actions cannot auto-approve remotely—on-device confirmation is mandatory.",
                    color = HeadingColors.TextMuted,
                    fontSize = 11.sp
                )
            }

            // Paired Clients & Scope Controls
            HudCard {
                Text("Paired Companion Clients (${pairedClients.size})", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                if (pairedClients.isEmpty()) {
                    Text("No external clients paired yet. Pair HEADING Desktop, Claude, or Cursor using a 6-digit PIN.", color = HeadingColors.TextMuted, fontSize = 12.sp)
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
                                    val lastSeenLabel = if (client.lastSeenMs > 0L) {
                                        "Last active ${timeFormatter.format(Date(client.lastSeenMs))}"
                                    } else {
                                        "Paired • awaiting first RPC"
                                    }
                                    Text("ID: ${client.clientId} • $lastSeenLabel", color = HeadingColors.TextSubtle, fontSize = 10.sp)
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
                                        ),
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // MCP Audit Log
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
