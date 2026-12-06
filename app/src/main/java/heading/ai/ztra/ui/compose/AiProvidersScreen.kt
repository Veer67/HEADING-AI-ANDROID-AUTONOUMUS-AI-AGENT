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
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.network.provider.AiProvider
import heading.ai.ztra.network.provider.ProviderHealth
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.launch

/**
 * Panel 7 & Screen 8: Online AI Provider Detail Hero Card + All 7 Modular Adapters,
 * Keystore-encrypted API credential entry, enable/disable toggle, and usage stats.
 */
@Composable
fun ProvidersRouterScreen(
    providers: List<AiProvider>,
    activeProviderId: String,
    activeModelId: String,
    healthStates: Map<String, ProviderHealth>,
    maskedKeyProvider: (String) -> String,
    hasKeyProvider: (String) -> Boolean,
    initialFocusProviderId: String? = null,
    onSelectProvider: (String, String) -> Unit,
    onSaveProviderKey: (String, String) -> Unit,
    onClearProviderKey: (String) -> Unit,
    onTestProvider: suspend (String) -> ProviderHealth,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions()
) {
    BackHandler(onBack = onBack)
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var selectedProviderId by remember(initialFocusProviderId, activeProviderId) {
        mutableStateOf(initialFocusProviderId ?: activeProviderId)
    }
    var expandedProviderId by remember(initialFocusProviderId) {
        mutableStateOf(initialFocusProviderId)
    }
    var keyDraft by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var testingId by remember { mutableStateOf<String?>(null) }
    var showUsageDialog by remember { mutableStateOf(false) }
    var confirmClearKey by remember { mutableStateOf(false) }

    val selectedProvider = providers.find { it.providerId == selectedProviderId } ?: providers.firstOrNull()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 20.dp)
    ) {
        HeadingTopBar(
            title = "AI Providers",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(onClick = { showUsageDialog = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Provider usage", tint = HeadingColors.CyanBright)
                }
            }
        )

        HeadingResponsiveBody(verticalSpacing = 8.dp, overrideMaxWidth = 800.dp) {
            HudCard(
                borderColor = if (extensions.paidApiWarningEnabled) HeadingColors.BorderCyanBright else HeadingColors.BorderCyan,
                chamferDp = 12,
                modifier = Modifier.testTag("providers_cost_guardrail_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Routing: ${extensions.routingPriorityMode} • ${if (extensions.freeTierPreferred) "Free-Tier Preferred" else "All Tiers Allowed"}",
                            color = HeadingColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (extensions.paidApiWarningEnabled) "Paid API guardrail active — billed providers require confirmation." else "Paid API calls proceed silently when selected.",
                            color = HeadingColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = extensions.freeTierPreferred,
                        onCheckedChange = extensions.onToggleFreeTierPreferred,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("providers_free_tier_switch")
                    )
                }
            }
            providers.forEach { provider ->
                val isSelected = provider.providerId == selectedProviderId
                val isExpanded = provider.providerId == expandedProviderId
                val isActive = provider.providerId == activeProviderId
                val health = healthStates[provider.providerId]
                val configured = hasKeyProvider(provider.providerId)
                val isEnabled = provider.providerId !in extensions.disabledProviderIds

                val (badgeLabel, badgeColor) = when {
                    !isEnabled -> "Disabled" to HeadingColors.NeonRed
                    health?.reachable == true -> "Connected" to HeadingColors.NeonGreen
                    health != null && !health.reachable -> "Error" to HeadingColors.NeonRed
                    configured -> "Configured" to HeadingColors.CyanBright
                    else -> "Available" to HeadingColors.TelemetryGold
                }

                HudCard(
                    borderColor = if (isActive || isSelected) HeadingColors.BorderCyanBright else HeadingColors.BorderCyan,
                    chamferDp = 10,
                    verticalPadding = 8.dp,
                    onClick = {
                        selectedProviderId = provider.providerId
                        expandedProviderId = if (isExpanded) null else provider.providerId
                        onSelectProvider(provider.providerId, provider.getModels().firstOrNull()?.id.orEmpty())
                    },
                    modifier = Modifier.testTag("provider_card_${provider.providerId}")
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            ProviderBrandBadge(providerId = provider.providerId, size = 34.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(provider.displayName, color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(provider.getModels().firstOrNull()?.displayName ?: maskedKeyProvider(provider.providerId), color = HeadingColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HeadingStatusPill(text = badgeLabel, accent = badgeColor)
                            Switch(
                                checked = isEnabled,
                                onCheckedChange = { checked -> extensions.onToggleProviderEnabled(provider.providerId, checked) },
                                colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                                modifier = Modifier.testTag("provider_enable_switch_${provider.providerId}")
                            )
                        }
                    }

                    if (isExpanded) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Key: ${maskedKeyProvider(provider.providerId)}", color = HeadingColors.CyanBright, fontSize = 11.sp)
                        provider.getModels().forEach { m ->
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = isActive && activeModelId == m.id,
                                    onClick = { onSelectProvider(provider.providerId, m.id) },
                                    colors = RadioButtonDefaults.colors(selectedColor = HeadingColors.CyanBright)
                                )
                                Column {
                                    Text(m.displayName, color = HeadingColors.TextPrimary, fontSize = 12.sp)
                                    Text("Vision: ${m.capabilities.supportsVision} • Tools: ${m.capabilities.supportsTools} • ${m.contextWindow / 1000}k", color = HeadingColors.TextSubtle, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }

            HeadingPrimaryButton(
                text = "Manage Providers >",
                testTag = "manage_providers_cta",
                onClick = {
                    expandedProviderId = selectedProviderId
                    scope.launch { scroll.animateScrollTo(scroll.maxValue) }
                }
            )

            if (selectedProvider != null) {
                val selHealth = healthStates[selectedProvider.providerId]
                val selConfigured = hasKeyProvider(selectedProvider.providerId)
                val (heroStatus, heroColor) = when {
                    selHealth?.reachable == true -> "Connected" to HeadingColors.NeonGreen
                    selHealth != null && !selHealth.reachable -> "Error" to HeadingColors.NeonRed
                    selConfigured -> "Configured" to HeadingColors.CyanBright
                    else -> "Available" to HeadingColors.TelemetryGold
                }
                val firstModel = selectedProvider.getModels().firstOrNull()
                HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 16, modifier = Modifier.testTag("provider_detail_hero_card")) {
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        HeadingStatusPill(text = heroStatus, accent = heroColor)
                        Spacer(modifier = Modifier.height(8.dp))
                        ProviderBrandBadge(providerId = selectedProvider.providerId, size = 44.dp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(selectedProvider.displayName, color = HeadingColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Active Model: ${if (selectedProvider.providerId == activeProviderId) activeModelId else firstModel?.displayName ?: "Default"}",
                            color = HeadingColors.TextMuted, fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            ProviderCapRow("Streaming & Cloud Responses", true)
                            ProviderCapRow("Multimodal Vision Support", firstModel?.capabilities?.supportsVision == true)
                            ProviderCapRow("Tool & Agent Calling", firstModel?.capabilities?.supportsTools == true)
                        }
                        TextButton(
                            onClick = { showUsageDialog = true },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("provider_usage_info_btn")
                        ) {
                            Text("Usage Info", color = HeadingColors.CyanBright, fontSize = 12.sp)
                        }
                    }
                }
            }

            if (selectedProvider != null) {
                HudCard(borderColor = HeadingColors.BorderCyanBright) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("${selectedProvider.displayName} API Key (Keystore)", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        label = { Text("Paste ${selectedProvider.displayName} API Key", color = HeadingColors.TextMuted) },
                        singleLine = true,
                        visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row {
                                IconButton(
                                    onClick = { clipboard.getText()?.text?.takeIf { it.isNotBlank() }?.let { keyDraft = it.trim() } },
                                    modifier = Modifier.size(48.dp).testTag("paste_provider_key_btn")
                                ) { Icon(Icons.Default.ContentPaste, "Paste API Key", tint = HeadingColors.CyanBright) }
                                IconButton(onClick = { keyVisible = !keyVisible }, modifier = Modifier.size(48.dp).testTag("toggle_provider_key_vis_btn")) {
                                    Icon(if (keyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (keyVisible) "Hide key" else "Show key", tint = HeadingColors.CyanGlow)
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HeadingColors.CyanGlow, unfocusedBorderColor = HeadingColors.BorderCyan,
                            focusedTextColor = HeadingColors.TextPrimary, unfocusedTextColor = HeadingColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("provider_key_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (keyDraft.isNotBlank()) { onSaveProviderKey(selectedProvider.providerId, keyDraft.trim()); keyDraft = "" } },
                            colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("save_provider_key_btn")
                        ) { Text("Save Key", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = { scope.launch { testingId = selectedProvider.providerId; onTestProvider(selectedProvider.providerId); testingId = null } },
                            border = BorderStroke(1.dp, HeadingColors.CyanGlow),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("test_provider_btn")
                        ) {
                            Icon(Icons.Default.NetworkCheck, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (testingId == selectedProvider.providerId) "Testing..." else "Test", color = HeadingColors.CyanBright, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { confirmClearKey = true },
                            border = BorderStroke(1.dp, HeadingColors.NeonRed),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("clear_provider_key_btn")
                        ) { Text("Clear", color = HeadingColors.NeonRed, fontSize = 12.sp) }
                    }

                    val lastHealth = healthStates[selectedProvider.providerId]
                    if (lastHealth != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("${lastHealth.statusLabel}${lastHealth.errorMessage?.let { " • $it" } ?: ""}", color = if (lastHealth.reachable) HeadingColors.NeonGreen else HeadingColors.NeonRed, fontSize = 12.sp)
                    }
                    val usage = extensions.providerUsageSnapshots[selectedProvider.providerId]
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (usage != null && usage.requestCount > 0) {
                            val costText = if (usage.hasKnownRate && usage.estimatedCostUsd != null) "Est. $${String.format(java.util.Locale.US, "%.4f", usage.estimatedCostUsd)}" else usage.costNote
                            "Usage: ${usage.requestCount} req (${usage.successCount} ok / ${usage.failureCount} err) • ${usage.lastLatencyMs} ms • ~${usage.estimatedTokensTotal} tok • $costText"
                        } else "Usage: No requests sent via ${selectedProvider.displayName} this session.",
                        color = HeadingColors.TextMuted, fontSize = 11.sp, modifier = Modifier.testTag("provider_usage_stats")
                    )
                }
            }

            ProviderProxyAdapterCard(
                proxyConfig = extensions.proxyConfig,
                onSaveProxyConfig = extensions.onSaveProxyConfig,
                onClearProxyConfig = extensions.onClearProxyConfig
            )
        }
    }

    if (confirmClearKey && selectedProvider != null) {
        AlertDialog(
            onDismissRequest = { confirmClearKey = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Clear ${selectedProvider.displayName} API Key?", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = { Text("Removes the encrypted credential from Android Keystore on this device.", color = HeadingColors.TextMuted, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { onClearProviderKey(selectedProvider.providerId); confirmClearKey = false }, modifier = Modifier.testTag("confirm_clear_key_yes")) {
                    Text("Clear Key", color = HeadingColors.NeonRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClearKey = false }) { Text("Cancel", color = HeadingColors.TextMuted) } }
        )
    }

    if (showUsageDialog && selectedProvider != null) {
        val usage = extensions.providerUsageSnapshots[selectedProvider.providerId]
        AlertDialog(
            onDismissRequest = { showUsageDialog = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("${selectedProvider.displayName} Session Usage", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = {
                Text(
                    if (usage != null && usage.requestCount > 0) {
                        "Requests: ${usage.requestCount} (${usage.successCount} succeeded, ${usage.failureCount} failed)\n" +
                            "Estimated Tokens: ${usage.estimatedTokensTotal}\nLast Latency: ${usage.lastLatencyMs} ms\n${usage.costNote}"
                    } else "No requests recorded this session yet. Usage counters update automatically on live API calls.",
                    color = HeadingColors.TextMuted, fontSize = 13.sp
                )
            },
            confirmButton = { TextButton(onClick = { showUsageDialog = false }) { Text("Close", color = HeadingColors.CyanBright) } }
        )
    }
}

@Composable
private fun ProviderCapRow(label: String, supported: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.CheckCircle, null, tint = if (supported) HeadingColors.NeonGreen else HeadingColors.TextSubtle, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, color = if (supported) HeadingColors.TextPrimary else HeadingColors.TextMuted, fontSize = 12.sp)
    }
}
