package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.network.provider.ProviderProxyConfig
import heading.ai.ztra.ui.theme.HeadingColors

@Composable
internal fun ProviderProxyAdapterCard(
    proxyConfig: ProviderProxyConfig,
    onSaveProxyConfig: (Boolean, String, String?) -> Result<String>,
    onClearProxyConfig: () -> Unit
) {
    var expanded by remember { mutableStateOf(proxyConfig.isActive) }
    var enabledDraft by remember(proxyConfig.enabled) { mutableStateOf(proxyConfig.enabled) }
    var urlDraft by remember(proxyConfig.proxyBaseUrl) { mutableStateOf(proxyConfig.proxyBaseUrl) }
    var tokenDraft by remember { mutableStateOf("") }
    var tokenVisible by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    HudCard(
        borderColor = if (proxyConfig.isActive) HeadingColors.CyanBright else HeadingColors.BorderCyan,
        chamferDp = 12,
        modifier = Modifier.testTag("provider_proxy_adapter_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Security, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Optional HTTPS Proxy Adapter",
                        color = HeadingColors.TextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (proxyConfig.isActive) {
                            "Active • ${proxyConfig.proxyBaseUrl}"
                        } else {
                            "Default: Direct Keystore BYOK (no external server)"
                        },
                        color = if (proxyConfig.isActive) HeadingColors.CyanBright else HeadingColors.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
            IconButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.size(48.dp).testTag("toggle_proxy_panel_btn")
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse proxy settings" else "Expand proxy settings",
                    tint = HeadingColors.CyanBright
                )
            }
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Route AI calls through custom HTTPS proxy", color = HeadingColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("Sends X-Heading-Target-Provider header; strictly requires https://", color = HeadingColors.TextMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = enabledDraft,
                    onCheckedChange = { enabledDraft = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                    modifier = Modifier.testTag("proxy_enable_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = urlDraft,
                onValueChange = { urlDraft = it },
                label = { Text("HTTPS Proxy Base URL", color = HeadingColors.TextMuted) },
                placeholder = { Text("https://proxy.example.com", color = HeadingColors.TextSubtle) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeadingColors.CyanGlow,
                    unfocusedBorderColor = HeadingColors.BorderCyan,
                    focusedTextColor = HeadingColors.TextPrimary,
                    unfocusedTextColor = HeadingColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("proxy_url_input")
            )

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = tokenDraft,
                onValueChange = { tokenDraft = it },
                label = {
                    Text(
                        if (proxyConfig.hasToken) "Replace Proxy Token (${proxyConfig.maskedToken()})" else "Optional Proxy Auth Token",
                        color = HeadingColors.TextMuted
                    )
                },
                singleLine = true,
                visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { tokenVisible = !tokenVisible }) {
                        Icon(
                            if (tokenVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (tokenVisible) "Hide proxy token" else "Show proxy token",
                            tint = HeadingColors.CyanGlow
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeadingColors.CyanGlow,
                    unfocusedBorderColor = HeadingColors.BorderCyan,
                    focusedTextColor = HeadingColors.TextPrimary,
                    unfocusedTextColor = HeadingColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("proxy_token_input")
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val tokenToSave = tokenDraft.takeIf { it.isNotBlank() }
                        val res = onSaveProxyConfig(enabledDraft, urlDraft.trim(), tokenToSave)
                        feedback = res.fold(
                            onSuccess = { msg ->
                                tokenDraft = ""
                                true to msg
                            },
                            onFailure = { err ->
                                false to (err.message ?: "Invalid proxy configuration")
                            }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("save_proxy_config_btn")
                ) {
                    Text("Save Proxy", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        onClearProxyConfig()
                        enabledDraft = false
                        urlDraft = ""
                        tokenDraft = ""
                        feedback = true to "Reverted to Direct Keystore BYOK."
                    },
                    border = BorderStroke(1.dp, HeadingColors.NeonRed),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("clear_proxy_config_btn")
                ) {
                    Text("Reset BYOK", color = HeadingColors.NeonRed, fontSize = 12.sp)
                }
            }

            feedback?.let { (ok, msg) ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    color = if (ok) HeadingColors.NeonGreen else HeadingColors.NeonRed,
                    fontSize = 11.5.sp,
                    modifier = Modifier.testTag("proxy_config_feedback")
                )
            }
        }
    }
}
