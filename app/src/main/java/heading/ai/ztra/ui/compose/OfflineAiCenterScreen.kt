package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.network.provider.LocalRuntimeLoadPhase
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors

/**
 * Screen 09: Dedicated Offline AI Center combining 4-tier hardware RAM headroom advisor,
 * LiteRT-LM / GGUF catalog, SAF import, and one-tap Offline Chat launch.
 */
@Composable
fun OfflineAiCenterScreen(
    extensions: HeadingAppExtensions,
    onChangeNetworkMode: (NetworkMode) -> Unit,
    onLaunchOfflineChat: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val modelReady = extensions.loadedLocalModelState.phase == LocalRuntimeLoadPhase.READY

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("offline_ai_center_screen")
    ) {
        HeadingTopBar(
            title = "Offline AI Center",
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
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        HudSquareIconBadge(icon = Icons.Default.OfflineBolt, contentDescription = "Offline AI", size = 40.dp, iconSize = 22.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Private On-Device Intelligence", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Weights are downloaded only when you tap Download or import via SAF.",
                                color = HeadingColors.TextMuted,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onChangeNetworkMode(NetworkMode.OFFLINE_ONLY)
                        onLaunchOfflineChat()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("offline_launch_chat_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Chat, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (modelReady) "Launch Offline Chat (${extensions.loadedLocalModelState.modelId})" else "Switch to Offline Mode & Open Chat",
                        color = HeadingColors.VoidBackground,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }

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
        }
    }
}
