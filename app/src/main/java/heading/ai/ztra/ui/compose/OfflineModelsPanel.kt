package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ai.offline.DeviceCapabilityManager
import heading.ai.ztra.ai.offline.DeviceCapabilityProfile
import heading.ai.ztra.ai.offline.LocalModelDownloadEvent
import heading.ai.ztra.data.memory.LocalModelEntity
import heading.ai.ztra.network.provider.LoadedLocalModelState
import heading.ai.ztra.network.provider.LocalRuntimeLoadPhase
import heading.ai.ztra.ui.theme.HeadingColors

/**
 * On-Device Offline AI Models panel with 4-tier RAM + KV Cache + Context + OS headroom advisor,
 * LiteRT-LM open-weights downloader, SAF importer, and honest .litertlm vs .gguf runtime badges.
 */
@Composable
fun OfflineModelsPanel(
    capabilityProfile: DeviceCapabilityProfile?,
    localModels: List<LocalModelEntity>,
    downloadEvent: LocalModelDownloadEvent,
    loadedModelState: LoadedLocalModelState,
    onStartDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onLoadModel: (LocalModelEntity) -> Unit,
    onUnloadModel: () -> Unit,
    onDeleteModel: (String) -> Unit,
    onImportLocalFile: () -> Unit,
    contextTokens: Int = 2048,
    onChangeContextTokens: (Int) -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag("offline_models_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (capabilityProfile != null) {
            val tierAccent = when {
                capabilityProfile.isThermalThrottled || capabilityProfile.isLowMemorySystem -> HeadingColors.NeonRed
                else -> HeadingColors.CyanBright
            }
            HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12, modifier = Modifier.testTag("offline_capability_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("4-Tier RAM & Headroom Advisor", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    HeadingStatusPill(text = capabilityProfile.deviceRamTier.tierTitle, accent = tierAccent)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${capabilityProfile.deviceRamTier.ramBandLabel} • ${capabilityProfile.deviceRamTier.summary}",
                    color = HeadingColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Free RAM: ${capabilityProfile.availableRamMb} / ${capabilityProfile.totalRamMb} MB • Disk: ${String.format(java.util.Locale.US, "%.1f", capabilityProfile.freeStorageGb)} GB free",
                    color = HeadingColors.TextMuted,
                    fontSize = 11.5.sp
                )
                Text(
                    text = "CPU: ${capabilityProfile.cpuAbi} (${capabilityProfile.cpuCores} cores) • Thermal: ${capabilityProfile.thermalStatusLabel}",
                    color = HeadingColors.TextMuted,
                    fontSize = 11.sp
                )
                Text(
                    text = capabilityProfile.gpuBackendNote,
                    color = HeadingColors.TextSubtle,
                    fontSize = 10.5.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("Context Budget (KV Cache Impact)", color = HeadingColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1024, 2048, 4096).forEach { ctx ->
                        val active = contextTokens == ctx
                        FilterChip(
                            selected = active,
                            onClick = { onChangeContextTokens(ctx) },
                            label = { Text("$ctx tok", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.22f),
                                selectedLabelColor = HeadingColors.CyanBright,
                                labelColor = HeadingColors.TextMuted
                            ),
                            modifier = Modifier.testTag("offline_ctx_${ctx}_chip")
                        )
                    }
                }
            }
        }

        HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "LiteRT-LM Runtime: ${loadedModelState.phase.label}",
                        color = if (loadedModelState.phase == LocalRuntimeLoadPhase.READY) HeadingColors.NeonGreen else HeadingColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(loadedModelState.statusNote, color = HeadingColors.TextMuted, fontSize = 11.sp)
                }
                if (loadedModelState.phase == LocalRuntimeLoadPhase.READY) {
                    OutlinedButton(
                        onClick = onUnloadModel,
                        border = BorderStroke(1.dp, HeadingColors.NeonRed),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("offline_unload_btn")
                    ) {
                        Icon(Icons.Default.Stop, null, tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Unload", color = HeadingColors.NeonRed, fontSize = 11.sp)
                    }
                }
            }
        }

        if (downloadEvent.activeModelId != null || downloadEvent.error != null || downloadEvent.statusMessage != "Idle") {
            HudCard(borderColor = if (downloadEvent.error != null) HeadingColors.NeonRed else HeadingColors.CyanGlow, verticalPadding = 8.dp) {
                Text(
                    text = downloadEvent.error ?: downloadEvent.statusMessage,
                    color = if (downloadEvent.error != null) HeadingColors.NeonRed else HeadingColors.CyanBright,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (downloadEvent.activeModelId != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (downloadEvent.progressPercent / 100f).coerceIn(0f, 1f) },
                        color = HeadingColors.CyanGlow,
                        trackColor = HeadingColors.DeepNavy,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        localModels.forEach { model ->
            val weightsMb = (model.expectedSizeBytes / (1024L * 1024L)).coerceAtLeast(64L)
            val headroom = capabilityProfile?.let {
                DeviceCapabilityManager.estimateModelHeadroom(
                    modelId = model.modelId,
                    modelWeightsMb = weightsMb,
                    availableRamMb = it.availableRamMb,
                    totalRamMb = it.totalRamMb,
                    contextTokens = contextTokens,
                    thermalCode = it.thermalStatusCode
                )
            }
            val compat = capabilityProfile?.let {
                DeviceCapabilityManager.evaluateCompatibility(
                    totalRamMb = it.totalRamMb,
                    availableRamMb = it.availableRamMb,
                    freeStorageBytes = it.freeStorageBytes,
                    thermalCode = it.thermalStatusCode,
                    minRamMb = model.minRamMb,
                    expectedSizeBytes = model.expectedSizeBytes
                )
            }
            val isGguf = model.fileName.endsWith(".gguf", ignoreCase = true)
            val isThisLoaded = loadedModelState.phase == LocalRuntimeLoadPhase.READY && loadedModelState.modelId == model.modelId
            val isInstalled = model.status == LocalModelEntity.STATUS_INSTALLED || model.status == LocalModelEntity.STATUS_LOADED || model.status == LocalModelEntity.STATUS_DOWNLOADED
            val isDownloading = model.status == LocalModelEntity.STATUS_DOWNLOADING || downloadEvent.activeModelId == model.modelId

            val statusAccent = when {
                isThisLoaded -> HeadingColors.NeonGreen
                isDownloading -> HeadingColors.CyanBright
                isInstalled -> HeadingColors.CyanGlow
                model.status == LocalModelEntity.STATUS_FAILED -> HeadingColors.NeonRed
                else -> HeadingColors.TelemetryGold
            }
            val statusLabel = when {
                isThisLoaded -> "Loaded (${loadedModelState.backendLabel})"
                isDownloading -> "Downloading"
                isInstalled -> "Ready on Disk"
                model.status == LocalModelEntity.STATUS_FAILED -> "Failed"
                else -> if (isGguf) "GGUF" else "LiteRT-LM"
            }

            HudCard(
                borderColor = if (isThisLoaded) HeadingColors.NeonGreen else HeadingColors.BorderCyan,
                chamferDp = 12,
                modifier = Modifier.testTag("offline_model_card_${model.modelId}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(model.displayName, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${model.repoId} • ~${weightsMb} MB • Min ${model.minRamMb / 1024} GB RAM",
                            color = HeadingColors.TextMuted,
                            fontSize = 11.sp
                        )
                        if (isGguf) {
                            Text(
                                text = "Format: GGUF (requires external llama.cpp runtime; HEADING executes .litertlm natively)",
                                color = HeadingColors.TelemetryGold,
                                fontSize = 10.5.sp
                            )
                        }
                        if (headroom != null) {
                            Text(
                                text = "Budget @ ${headroom.contextTokens} tok: ${headroom.weightsMb}MB + ${headroom.runtimeBufferMb}MB runtime + ${headroom.kvCacheMb}MB KV + ${headroom.osReserveMb}MB OS = ${headroom.totalRequiredMb}MB",
                                color = if (headroom.fitsSafely) HeadingColors.CyanBright else HeadingColors.TelemetryGold,
                                fontSize = 10.5.sp
                            )
                        }
                        if (compat != null) {
                            Text(
                                text = "${compat.badge}: ${compat.reason}",
                                color = if (compat.compatible) HeadingColors.TextMuted else HeadingColors.NeonRed,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                    HeadingStatusPill(text = statusLabel, accent = statusAccent)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when {
                        isDownloading -> {
                            OutlinedButton(
                                onClick = { onCancelDownload(model.modelId) },
                                border = BorderStroke(1.dp, HeadingColors.NeonRed),
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("offline_cancel_${model.modelId}")
                            ) {
                                Icon(Icons.Default.Cancel, null, tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cancel", color = HeadingColors.NeonRed, fontSize = 12.sp)
                            }
                        }
                        isInstalled -> {
                            Button(
                                onClick = { if (isThisLoaded) onUnloadModel() else onLoadModel(model) },
                                enabled = isThisLoaded || (compat?.canLoadNow != false),
                                colors = ButtonDefaults.buttonColors(containerColor = if (isThisLoaded) HeadingColors.TelemetryGold else HeadingColors.CyanCore),
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("offline_load_${model.modelId}")
                            ) {
                                Icon(if (isThisLoaded) Icons.Default.Stop else Icons.Default.PlayArrow, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isThisLoaded) "Unload" else "Load into RAM", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onDeleteModel(model.modelId) },
                                border = BorderStroke(1.dp, HeadingColors.NeonRed),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("offline_delete_${model.modelId}")
                            ) {
                                Icon(Icons.Default.DeleteOutline, "Delete weights", tint = HeadingColors.NeonRed, modifier = Modifier.size(18.dp))
                            }
                        }
                        else -> {
                            Button(
                                onClick = { onStartDownload(model.modelId) },
                                enabled = compat?.canDownload != false,
                                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("offline_download_${model.modelId}")
                            ) {
                                Icon(Icons.Default.Download, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Download Open-Weights", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onImportLocalFile,
            border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("offline_import_model_btn")
        ) {
            Icon(Icons.Default.FolderOpen, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Import Local .litertlm or .gguf File (SAF)", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
