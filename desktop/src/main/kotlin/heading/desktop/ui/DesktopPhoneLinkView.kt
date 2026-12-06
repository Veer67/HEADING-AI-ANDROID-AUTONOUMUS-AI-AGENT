package heading.desktop.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.desktop.state.DesktopAppState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopPhoneLinkView(state: DesktopAppState) {
    val isPaired = state.settings.pairedPhoneUrl.isNotBlank() && state.settings.pairedPhoneToken.isNotBlank()
    var urlOrUriInput by remember(state.settings.pairedPhoneUrl) {
        mutableStateOf(state.settings.pairedPhoneUrl.ifBlank { "http://127.0.0.1:8765" })
    }
    var pinInput by remember { mutableStateOf("") }
    var clientNameInput by remember { mutableStateOf("HEADING Desktop") }
    var selectedToolName by remember { mutableStateOf("device_status") }
    var toolArgsJson by remember { mutableStateOf("{}") }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DesktopHeaderRow(
            title = "Android Phone Link (MCP)",
            subtitle = "Pair over Wi-Fi LAN or ADB USB (adb forward tcp:8765 tcp:8765) • JSON-RPC 2.0",
            trailing = {
                StatusPill(
                    text = when {
                        state.phoneHealth?.serverRunning == true -> "ONLINE • PORT ${state.phoneHealth?.port ?: 8765}"
                        isPaired -> "PAIRED • ${state.settings.pairedPhoneClientId}"
                        else -> "NOT PAIRED"
                    },
                    accent = when {
                        state.phoneHealth?.serverRunning == true -> HeadingDesktopColors.SuccessGreen
                        isPaired -> HeadingDesktopColors.NeonCyan
                        else -> HeadingDesktopColors.WarningGold
                    }
                )
            }
        )

        // Pairing & Quick USB/LAN Connect Card
        HudPanel(borderColor = HeadingDesktopColors.NeonCyan.copy(alpha = 0.55f)) {
            Text("Connect Your Android Phone", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                "1. On Android open Settings -> MCP Phone Link -> Turn On & Generate PIN.\n" +
                    "2. Paste the Phone URL / heading-pair:// URI + 6-digit PIN below, then click Pair Phone.",
                color = HeadingDesktopColors.TextMuted,
                fontSize = 12.sp
            )
            OutlinedTextField(
                value = urlOrUriInput,
                onValueChange = { next ->
                    urlOrUriInput = next
                    val parsed = state.phoneClient.parsePairingInput(next)
                    if (parsed != null && parsed.pin.length == 6) {
                        pinInput = parsed.pin
                    }
                },
                label = { Text("Phone URL or heading-pair:// URI") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 6) pinInput = it.filter(Char::isDigit) },
                    label = { Text("6-Digit PIN") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = clientNameInput,
                    onValueChange = { clientNameInput = it },
                    label = { Text("Desktop Client Label") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    enabled = !state.isPhoneBusy && urlOrUriInput.isNotBlank(),
                    onClick = { state.pairAndroidPhone(urlOrUriInput, pinInput, clientNameInput) },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingDesktopColors.NeonCyan),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(if (state.isPhoneBusy) "Connecting..." else "Pair Phone", color = HeadingDesktopColors.VoidBg, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    enabled = !state.isPhoneBusy,
                    onClick = {
                        urlOrUriInput = "http://127.0.0.1:8765"
                        state.probePairedPhone("http://127.0.0.1:8765")
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Use ADB USB (127.0.0.1:8765)", color = HeadingDesktopColors.SoftBlue)
                }
                OutlinedButton(
                    enabled = !state.isPhoneBusy,
                    onClick = { state.probePairedPhone(urlOrUriInput) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Probe /health", color = HeadingDesktopColors.NeonCyan)
                }
                if (isPaired) {
                    OutlinedButton(
                        onClick = { state.disconnectPhone() },
                        border = BorderStroke(1.dp, HeadingDesktopColors.ErrorRed),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Disconnect", color = HeadingDesktopColors.ErrorRed)
                    }
                }
            }
            if (isPaired) {
                Text(
                    "Active Session: ${state.settings.pairedPhoneUrl} • Client: ${state.settings.pairedPhoneClientId} • Token: ${state.storage.maskKey(state.settings.pairedPhoneToken)}",
                    color = HeadingDesktopColors.SuccessGreen,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // Interactive MCP Tools Console
        Row(modifier = Modifier.fillMaxWidth().height(340.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HudPanel(modifier = Modifier.weight(1f)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Granted Phone Tools (${state.phoneTools.size})", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedButton(
                        enabled = isPaired && !state.isPhoneBusy,
                        onClick = { state.refreshPhoneTools() },
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                    ) {
                        Text("Refresh Tools", color = HeadingDesktopColors.NeonCyan, fontSize = 11.sp)
                    }
                }
                if (state.phoneTools.isEmpty()) {
                    Text(
                        "Pair with your Android phone and click Refresh Tools to inspect granted MCP capabilities (device_status, perceive_screen, memory_query, tap, scroll, back).",
                        color = HeadingDesktopColors.TextMuted,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.phoneTools, key = { it.name }) { tool ->
                            OutlinedButton(
                                onClick = { selectedToolName = tool.name },
                                border = BorderStroke(
                                    1.dp,
                                    if (selectedToolName == tool.name) HeadingDesktopColors.NeonCyan else HeadingDesktopColors.BorderCyan
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tool.name, color = HeadingDesktopColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(tool.description, color = HeadingDesktopColors.TextMuted, fontSize = 10.sp)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill(
                                        text = tool.riskTier,
                                        accent = if (tool.requiresConfirmation) HeadingDesktopColors.WarningGold else HeadingDesktopColors.SuccessGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HudPanel(modifier = Modifier.weight(1f)) {
                Text("Invoke Android MCP Tool", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("device_status", "perceive_screen", "memory_query", "file_list").forEach { quickTool ->
                        OutlinedButton(
                            enabled = isPaired && !state.isPhoneBusy,
                            onClick = {
                                selectedToolName = quickTool
                                toolArgsJson = "{}"
                                state.invokePhoneTool(quickTool, "{}")
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                        ) {
                            Text(quickTool, color = HeadingDesktopColors.SoftBlue, fontSize = 11.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = selectedToolName,
                    onValueChange = { selectedToolName = it },
                    label = { Text("Tool Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = toolArgsJson,
                    onValueChange = { toolArgsJson = it },
                    label = { Text("JSON Arguments") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = isPaired && !state.isPhoneBusy && selectedToolName.isNotBlank(),
                    onClick = { state.invokePhoneTool(selectedToolName, toolArgsJson) },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingDesktopColors.NeonCyan),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Execute on Phone", color = HeadingDesktopColors.VoidBg, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Live RPC Log
        HudPanel {
            Text("Phone Link Telemetry & Audit Output", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (state.phoneLog.isEmpty()) {
                Text("No phone RPC calls yet.", color = HeadingDesktopColors.TextMuted, fontSize = 12.sp)
            } else {
                state.phoneLog.take(10).forEach { entry ->
                    Text(
                        text = entry,
                        color = if (entry.contains("ERR") || entry.contains("BLOCKED")) HeadingDesktopColors.ErrorRed else HeadingDesktopColors.TextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}
