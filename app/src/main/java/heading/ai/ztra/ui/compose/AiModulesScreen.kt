package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.device.HardwareMetrics
import heading.ai.ztra.network.provider.AiProvider
import heading.ai.ztra.network.provider.ProviderHealth
import heading.ai.ztra.ui.components.EmptyState
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors

/**
 * Unified AI Model & Provider Directory screen (Online Cloud Providers + On-Device LiteRT-LM Offline LLM).
 */
@Composable
fun AiModelsScreen(
    hardware: HardwareMetrics? = null,
    providers: List<AiProvider>,
    activeProviderId: String,
    healthStates: Map<String, ProviderHealth>,
    hasKeyProvider: (String) -> Boolean,
    onSelectProvider: (String, String) -> Unit,
    onManageProvider: (String) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions(),
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var selectedTab by remember { mutableStateOf("CONFIGURED") }
    var searchQuery by remember { mutableStateOf("") }
    val scroll = rememberScrollState()

    val q = searchQuery.trim().lowercase()
    val filteredProviders = providers.filter {
        val matchesQuery = q.isEmpty() ||
            it.displayName.lowercase().contains(q) ||
            it.providerId.contains(q) ||
            it.getModels().any { m -> m.displayName.lowercase().contains(q) || m.id.lowercase().contains(q) }
        val matchesTab = selectedTab == "ALL" || hasKeyProvider(it.providerId) || it.providerId == activeProviderId
        matchesQuery && matchesTab
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 18.dp)
    ) {
        HeadingTopBar(
            title = "AI Models",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(onClick = { onManageProvider(activeProviderId) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Model options", tint = HeadingColors.CyanBright)
                }
            }
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp) {
            HeadingSegmentedTabBar(
                tabs = listOf(
                    Triple("Configured", selectedTab == "CONFIGURED", "ai_models_tab_installed"),
                    Triple("All Providers", selectedTab == "ALL", "ai_models_tab_discover"),
                    Triple("Offline LLM", selectedTab == "OFFLINE", "ai_models_tab_offline")
                ),
                onSelectIndex = { idx ->
                    selectedTab = when (idx) {
                        0 -> "CONFIGURED"
                        1 -> "ALL"
                        else -> "OFFLINE"
                    }
                }
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter AI models or providers...", color = HeadingColors.TextMuted) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null, tint = HeadingColors.CyanGlow) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Close, "Clear", tint = HeadingColors.TextMuted) }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeadingColors.CyanGlow,
                    unfocusedBorderColor = HeadingColors.BorderCyan,
                    focusedTextColor = HeadingColors.TextPrimary,
                    unfocusedTextColor = HeadingColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("ai_models_search_input")
            )

            if (selectedTab == "OFFLINE") {
                OfflineModelsPanel(
                    capabilityProfile = extensions.deviceCapabilityProfile,
                    localModels = extensions.localModels,
                    downloadEvent = extensions.localModelDownloadEvent,
                    loadedModelState = extensions.loadedLocalModelState,
                    onStartDownload = extensions.onStartModelDownload,
                    onCancelDownload = extensions.onCancelModelDownload,
                    onLoadModel = extensions.onLoadLocalModel,
                    onUnloadModel = extensions.onUnloadLocalModel,
                    onDeleteModel = extensions.onDeleteLocalModel,
                    onImportLocalFile = extensions.onImportLocalModelFile,
                    contextTokens = extensions.offlineContextTokens,
                    onChangeContextTokens = extensions.onChangeOfflineContextTokens
                )
            } else {
                HudCard(
                    borderColor = HeadingColors.BorderCyanBright,
                    chamferDp = 14,
                    modifier = Modifier.testTag("ai_models_local_hero_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            HudSquareIconBadge(icon = Icons.Default.Memory, contentDescription = "Local LLM", size = 44.dp, iconSize = 24.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Downloadable Local LLM", color = HeadingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("Now download and run open-weights LLMs offline on your device.", color = HeadingColors.TextMuted, fontSize = 11.5.sp, lineHeight = 15.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        HeadingStatusPill(text = "New!", accent = HeadingColors.NeonGreen)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HeadingPrimaryButton(
                        text = "Download Models >",
                        testTag = "ai_models_open_offline_btn",
                        onClick = { selectedTab = "OFFLINE" }
                    )
                }

                if (extensions.localModels.isNotEmpty() && q.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Popular Local Models", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Offline Tab >",
                            color = HeadingColors.CyanBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    extensions.localModels.take(3).forEach { localModel ->
                        val sizeMb = (localModel.expectedSizeBytes / (1024L * 1024L)).coerceAtLeast(1L)
                        val isLoaded = extensions.loadedLocalModelState.modelId == localModel.modelId &&
                            extensions.loadedLocalModelState.phase == heading.ai.ztra.network.provider.LocalRuntimeLoadPhase.READY
                        val isInstalled = localModel.status == heading.ai.ztra.data.memory.LocalModelEntity.STATUS_INSTALLED ||
                            localModel.status == heading.ai.ztra.data.memory.LocalModelEntity.STATUS_LOADED ||
                            localModel.status == heading.ai.ztra.data.memory.LocalModelEntity.STATUS_DOWNLOADED
                        val badgeAccent = when {
                            isLoaded -> HeadingColors.NeonGreen
                            isInstalled -> HeadingColors.CyanBright
                            else -> HeadingColors.CyanGlow
                        }
                        val badgeText = when {
                            isLoaded -> "Loaded"
                            isInstalled -> "Ready"
                            else -> "~${sizeMb} MB"
                        }
                        HudCard(
                            borderColor = if (isLoaded) HeadingColors.NeonGreen else HeadingColors.BorderCyan,
                            chamferDp = 10,
                            verticalPadding = 8.dp,
                            onClick = { selectedTab = "OFFLINE" },
                            modifier = Modifier.testTag("ai_models_popular_${localModel.modelId}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    HudSquareIconBadge(icon = Icons.Default.Memory, contentDescription = localModel.displayName, size = 36.dp, iconSize = 19.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(localModel.displayName, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Min ${localModel.minRamMb / 1024} GB RAM • On-Device LiteRT-LM", color = HeadingColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                HeadingStatusPill(text = badgeText, accent = badgeAccent)
                            }
                        }
                    }
                }

                if (filteredProviders.isEmpty()) {
                    EmptyState(title = "No Models Match Filter", message = "Clear filter text to browse configured and available online providers.")
                } else {
                    filteredProviders.forEach { provider ->
                        val configured = hasKeyProvider(provider.providerId)
                        val health = healthStates[provider.providerId]
                        val isActive = provider.providerId == activeProviderId
                        val (statusText, statusColor) = when {
                            health?.reachable == true -> "Connected" to HeadingColors.NeonGreen
                            configured && isActive -> "Active" to HeadingColors.NeonGreen
                            configured -> "Ready" to HeadingColors.CyanBright
                            else -> "Available" to HeadingColors.TelemetryGold
                        }
                        HudCard(
                            borderColor = if (isActive) HeadingColors.BorderCyanBright else HeadingColors.BorderCyan,
                            chamferDp = 10,
                            verticalPadding = 8.dp,
                            onClick = {
                                val defaultModel = provider.getModels().firstOrNull()?.id
                                if (defaultModel != null) onSelectProvider(provider.providerId, defaultModel)
                                onManageProvider(provider.providerId)
                            },
                            modifier = Modifier.testTag("ai_model_provider_${provider.providerId}")
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    ProviderBrandBadge(providerId = provider.providerId, size = 34.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(provider.displayName, color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(provider.getModels().firstOrNull()?.displayName ?: provider.providerId, color = HeadingColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(7.dp).background(statusColor, CircleShape))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(statusText, color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                            .background(Brush.horizontalGradient(listOf(HeadingColors.CyanDeep, HeadingColors.CyanCore)))
                                            .border(1.dp, HeadingColors.CyanBright.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Manage", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                HudCard {
                    Text("Capabilities", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    ModelFeatureCheckRow("Multi-Provider Cloud AI Routing")
                    ModelFeatureCheckRow("On-Device LiteRT-LM Open-Weights Runtime")
                    ModelFeatureCheckRow("Gemini Live Real-Time Voice & Vision")
                    ModelFeatureCheckRow("Vosk Wake Word & Owner Voice Biometrics")
                }

                if (hardware != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, tint = HeadingColors.NeonGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Device profile: ${hardware.brand} ${hardware.model} (${hardware.abi})",
                            color = HeadingColors.TextMuted, fontSize = 11.sp
                        )
                    }
                }

                HeadingPrimaryButton(
                    text = if (selectedTab == "CONFIGURED") "Download Local Models >" else "Show Configured Only",
                    testTag = "ai_models_discover_cta",
                    onClick = { selectedTab = if (selectedTab == "CONFIGURED") "OFFLINE" else "CONFIGURED" }
                )
            }
        }
    }
}

@Composable
private fun ModelFeatureCheckRow(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Icon(Icons.Default.CheckCircle, null, tint = HeadingColors.NeonGreen, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, color = HeadingColors.TextPrimary, fontSize = 12.sp)
    }
}
