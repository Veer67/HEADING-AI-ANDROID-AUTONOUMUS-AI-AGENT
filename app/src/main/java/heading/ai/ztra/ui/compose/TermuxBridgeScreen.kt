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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.mcp.TermuxAllowedCommand
import heading.ai.ztra.mcp.TermuxBridgeStatus
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.launch

/**
 * Optional Termux / Ubuntu Proot Bridge screen (disabled by default; strictly loopback + allowlisted).
 */
@Composable
fun TermuxBridgeScreen(
    status: TermuxBridgeStatus,
    onToggleEnabled: (Boolean) -> Unit,
    onConfigure: (url: String, token: String) -> Result<String>,
    onProbeHealth: suspend () -> Result<String>,
    onExecuteAllowlisted: suspend (TermuxAllowedCommand, String, Boolean) -> Result<String>,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    var urlDraft by remember(status.bridgeUrl) { mutableStateOf(status.bridgeUrl) }
    var tokenDraft by remember { mutableStateOf("") }
    var argDraft by remember { mutableStateOf("") }
    var actionNotice by remember { mutableStateOf<String?>(null) }
    var pendingConfirmCommand by remember { mutableStateOf<TermuxAllowedCommand?>(null) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 20.dp).testTag("termux_bridge_screen")) {
        HeadingTopBar(
            title = "Termux Proot Bridge",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Optional Local Termux Bridge", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Offline AI runs natively via LiteRT-LM and does not depend on Termux.",
                            color = HeadingColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = status.enabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("termux_bridge_enable_switch")
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                HeadingStatusPill(
                    text = when {
                        !status.enabled -> "Disabled (Opt-In)"
                        status.reachable -> "Loopback Connected"
                        else -> "Standby / Unreachable"
                    },
                    accent = when {
                        !status.enabled -> HeadingColors.TextMuted
                        status.reachable -> HeadingColors.NeonGreen
                        else -> HeadingColors.TelemetryGold
                    }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(status.lastStatusNote, color = HeadingColors.CyanBright, fontSize = 11.sp)
            }

            HudCard(borderColor = HeadingColors.BorderCyan) {
                Text("Loopback Endpoint & Keystore Token", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    label = { Text("Loopback URL (127.0.0.1 only)", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow, unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary, unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("termux_url_input")
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = tokenDraft,
                    onValueChange = { tokenDraft = it },
                    label = { Text(if (status.hasToken) "Replace Pairing Token (Saved)" else "Paste Pairing Token", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow, unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary, unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("termux_token_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val res = onConfigure(urlDraft, tokenDraft)
                            tokenDraft = ""
                            actionNotice = res.getOrElse { it.message ?: "Invalid configuration" }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp).testTag("termux_save_btn")
                    ) { Text("Save Loopback Config", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                actionNotice = onProbeHealth().fold(
                                    onSuccess = { "Bridge reachable: $it" },
                                    onFailure = { it.message ?: "Probe failed" }
                                )
                            }
                        },
                        enabled = status.enabled,
                        border = BorderStroke(1.dp, HeadingColors.CyanGlow),
                        modifier = Modifier.defaultMinSize(minHeight = 46.dp).testTag("termux_probe_btn")
                    ) { Text("Probe", color = HeadingColors.CyanBright, fontSize = 12.sp) }
                }
            }

            HudCard(borderColor = HeadingColors.BorderCyan) {
                Text("Allowlisted Bridge Actions (Jailed Workspace)", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = argDraft,
                    onValueChange = { argDraft = it },
                    label = { Text("Relative path or approved script name (no ..)", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow, unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary, unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("termux_arg_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                TermuxAllowedCommand.entries.forEach { cmd ->
                    OutlinedButton(
                        onClick = {
                            if (cmd.requiresConfirmation) {
                                pendingConfirmCommand = cmd
                            } else {
                                scope.launch {
                                    actionNotice = onExecuteAllowlisted(cmd, argDraft, true).fold(
                                        onSuccess = { it },
                                        onFailure = { it.message ?: "Failed" }
                                    )
                                }
                            }
                        },
                        enabled = status.enabled,
                        border = BorderStroke(1.dp, if (cmd.requiresConfirmation) HeadingColors.TelemetryGold else HeadingColors.BorderCyan),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).defaultMinSize(minHeight = 44.dp).testTag("termux_cmd_${cmd.commandId}")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(cmd.label, color = HeadingColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(cmd.description, color = HeadingColors.TextMuted, fontSize = 10.sp)
                        }
                    }
                }
            }

            if (!actionNotice.isNullOrBlank()) {
                HudCard {
                    Text(actionNotice.orEmpty(), color = HeadingColors.CyanBright, fontSize = 11.5.sp)
                }
            }
            if (status.recentOutputs.isNotEmpty()) {
                HudCard {
                    Text("Recent Bridge Output", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    status.recentOutputs.take(5).forEach { line ->
                        Text(line, color = HeadingColors.TextMuted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }
        }
    }

    val confirmCmd = pendingConfirmCommand
    if (confirmCmd != null) {
        AlertDialog(
            onDismissRequest = { pendingConfirmCommand = null },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Confirm T2 Bridge Execution?", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = { Text("Run '${confirmCmd.commandId}' with arg '${argDraft.ifBlank { "(default)" }}' inside the Termux workspace jail?", color = HeadingColors.TextMuted, fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = {
                    val cmd = confirmCmd
                    pendingConfirmCommand = null
                    scope.launch {
                        actionNotice = onExecuteAllowlisted(cmd, argDraft, true).fold(
                            onSuccess = { it },
                            onFailure = { it.message ?: "Failed" }
                        )
                    }
                }) { Text("Run", color = HeadingColors.TelemetryGold, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { pendingConfirmCommand = null }) { Text("Cancel", color = HeadingColors.TextMuted) } }
        )
    }
}
