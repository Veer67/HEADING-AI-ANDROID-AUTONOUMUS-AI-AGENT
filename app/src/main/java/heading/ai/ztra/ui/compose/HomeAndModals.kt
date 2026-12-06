package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.ui.components.HeadingAdaptiveGrid
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingUiStyle
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec
import heading.ai.ztra.ui.theme.LocalHeadingUiStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Panel 1 & Screen 1: HEADING AI Home Dashboard combining the glowing HUD orb,
 * Online/Offline switcher, real amplitude waveform strip, quick voice/chat actions,
 * adaptive 4-tile cluster, prompt composer, and live Active Assistant status bar.
 */
@Composable
fun HomeDashboardScreen(
    userName: String,
    isOnline: Boolean,
    networkMode: NetworkMode = NetworkMode.ONLINE_ALLOWED,
    isSessionActive: Boolean,
    isScreenSharing: Boolean,
    hasOrbError: Boolean = false,
    conversationState: ConversationState,
    audioLevel: Float,
    activeProviderLabel: String,
    reducedMotion: Boolean,
    hasActiveTask: Boolean,
    onOpenMenu: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    onOpenVoiceAssistant: () -> Unit = onOpenVoiceOverlay,
    onOpenQuickTools: () -> Unit,
    onNavigate: (HeadingScreen) -> Unit,
    onChangeNetworkMode: (NetworkMode) -> Unit = {},
    onSubmitHomeInput: (String) -> Unit,
    onStopScreenSharing: () -> Unit,
    onOpenStyleSelector: () -> Unit = {},
    ubuntuConnectionState: UbuntuConnectionState = UbuntuConnectionState(),
    modifier: Modifier = Modifier
) {
    var homeInput by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
    val displayUser = userName.ifBlank { "Veer" }
    val layout = LocalHeadingLayoutSpec.current
    val uiStyle = LocalHeadingUiStyle.current
    val currentTimeLabel = remember {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Branded Header matching Panel 1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(
                    onClick = onOpenMenu,
                    modifier = Modifier.size(48.dp).testTag("top_menu_button")
                ) {
                    Icon(Icons.Default.Menu, contentDescription = "Open navigation menu", tint = HeadingColors.CyanBright)
                }
                HeadingBrandLogoMark(size = 30.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "HEADING AI",
                        color = HeadingColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp,
                        maxLines = 1
                    )
                    Text(
                        text = "Personal AI Operating System",
                        color = HeadingColors.TextMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenStyleSelector,
                    modifier = Modifier.size(48.dp).testTag("home_style_shortcut")
                ) {
                    Icon(Icons.Default.Palette, contentDescription = "Select UI Style", tint = HeadingColors.CyanGlow)
                }
                IconButton(
                    onClick = { onNavigate(HeadingScreen.SETTINGS) },
                    modifier = Modifier.size(48.dp).testTag("home_settings_shortcut")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Open Settings", tint = HeadingColors.CyanBright)
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            val viewportHeight = maxHeight
            val isTallPortrait = !layout.useTwoPaneHome && viewportHeight >= 580.dp
            val orbSize = layout.adaptiveOrbSize()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewportHeight)
                    .verticalScroll(scrollState)
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (isTallPortrait) Arrangement.SpaceBetween else Arrangement.Top
            ) {
                Column(
                    modifier = Modifier
                        .then(if (layout.maxContentWidth != Dp.Unspecified) Modifier.widthIn(max = layout.maxContentWidth) else Modifier)
                        .fillMaxWidth()
                        .padding(horizontal = layout.horizontalPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (layout.isSmallWidth) 8.dp else 10.dp)
                ) {
                    OnlineOfflineModeBar(
                        isOnline = isOnline,
                        networkMode = networkMode,
                        activeProviderLabel = activeProviderLabel,
                        onSelectOnline = { onChangeNetworkMode(NetworkMode.ONLINE_ALLOWED) },
                        onSelectOffline = {
                            onChangeNetworkMode(NetworkMode.OFFLINE_ONLY)
                        },
                        onOpenProviders = { onNavigate(HeadingScreen.PROVIDERS) }
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UbuntuConnectionStatusPill(
                            connectionState = ubuntuConnectionState,
                            onClick = { onNavigate(HeadingScreen.DESKTOP_CONNECTION) },
                            testTag = "home_ubuntu_status_pill"
                        )
                        Surface(
                            onClick = { onNavigate(HeadingScreen.HUB) },
                            color = HeadingColors.SurfaceCard,
                            border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("home_control_hub_pill")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text("Control Hub", color = HeadingColors.CyanGlow, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (uiStyle == HeadingUiStyle.ARC_REACTOR_TACTICAL || uiStyle == HeadingUiStyle.QUANTUM_EMERALD_PRO) {
                            Surface(
                                color = HeadingColors.TelemetryGold.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, HeadingColors.TelemetryGold.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = currentTimeLabel,
                                    color = HeadingColors.TelemetryGold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (isSessionActive) {
                        HomeActiveStatusCard(
                            isOnline = isOnline,
                            isSessionActive = true,
                            activeProviderLabel = activeProviderLabel,
                            onClick = onOpenVoiceAssistant
                        )
                    }

                    if (isScreenSharing) {
                        ScreenVisionLiveBanner(onStopScreenSharing = onStopScreenSharing)
                    }
                }

                if (layout.useTwoPaneHome) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 1040.dp)
                            .fillMaxWidth()
                            .padding(horizontal = layout.horizontalPadding, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(0.46f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            HomeHeroOrbStage(
                                isOnline = isOnline,
                                isSessionActive = isSessionActive,
                                isScreenSharing = isScreenSharing,
                                isToolExecuting = hasActiveTask,
                                hasOrbError = hasOrbError,
                                conversationState = conversationState,
                                audioLevel = audioLevel,
                                reducedMotion = reducedMotion,
                                orbSize = orbSize,
                                onOrbClick = onOpenVoiceAssistant
                            )
                        }

                        Column(
                            modifier = Modifier.weight(0.54f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HomeWelcomeBanner(displayUser = displayUser, onClick = { onNavigate(HeadingScreen.CHAT) })
                            if (isSessionActive) {
                                HeadingAudioWaveformStrip(audioLevel = audioLevel, active = true, reducedMotion = reducedMotion, height = 26.dp)
                            }
                            HomeQuickTileCluster(
                                isSessionActive = isSessionActive,
                                hasActiveTask = hasActiveTask,
                                columns = if (layout.isLandscapeCompact) 2 else 4,
                                onNavigate = onNavigate,
                                onOpenVoiceOverlay = onOpenVoiceAssistant,
                                onOpenQuickTools = onOpenQuickTools
                            )
                            HomeInputComposerPill(
                                homeInput = homeInput,
                                onValueChange = { homeInput = it },
                                onOpenVoiceOverlay = onOpenVoiceOverlay,
                                onSubmit = { prompt -> homeInput = ""; onSubmitHomeInput(prompt) },
                                onEmptySubmit = { onNavigate(HeadingScreen.CHAT) }
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .then(if (layout.maxContentWidth != Dp.Unspecified) Modifier.widthIn(max = layout.maxContentWidth) else Modifier)
                            .fillMaxWidth()
                            .padding(horizontal = layout.horizontalPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (layout.isSmallWidth) 8.dp else 10.dp)
                    ) {
                        HomeHeroOrbStage(
                            isOnline = isOnline,
                            isSessionActive = isSessionActive,
                            isScreenSharing = isScreenSharing,
                            isToolExecuting = hasActiveTask,
                            hasOrbError = hasOrbError,
                            conversationState = conversationState,
                            audioLevel = audioLevel,
                            reducedMotion = reducedMotion,
                            orbSize = orbSize,
                            onOrbClick = onOpenVoiceAssistant
                        )

                        HomeWelcomeBanner(displayUser = displayUser, onClick = { onNavigate(HeadingScreen.CHAT) })

                        if (isSessionActive) {
                            HeadingAudioWaveformStrip(
                                audioLevel = audioLevel,
                                active = true,
                                reducedMotion = reducedMotion,
                                height = 26.dp
                            )
                        }

                        HomeQuickTileCluster(
                            isSessionActive = isSessionActive,
                            hasActiveTask = hasActiveTask,
                            columns = if (layout.isSmallWidth && layout.isLargeFontScale) 2 else 4,
                            onNavigate = onNavigate,
                            onOpenVoiceOverlay = onOpenVoiceAssistant,
                            onOpenQuickTools = onOpenQuickTools
                        )

                        HomeInputComposerPill(
                            homeInput = homeInput,
                            onValueChange = { homeInput = it },
                            onOpenVoiceOverlay = onOpenVoiceOverlay,
                            onSubmit = { prompt -> homeInput = ""; onSubmitHomeInput(prompt) },
                            onEmptySubmit = { onNavigate(HeadingScreen.CHAT) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeroOrbStage(
    isOnline: Boolean,
    isSessionActive: Boolean,
    isScreenSharing: Boolean,
    isToolExecuting: Boolean,
    hasOrbError: Boolean,
    conversationState: ConversationState,
    audioLevel: Float,
    reducedMotion: Boolean,
    orbSize: Dp,
    onOrbClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(horizontalAlignment = Alignment.Start) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(8.dp).background(if (isOnline) HeadingColors.NeonGreen else HeadingColors.TelemetryGold, CircleShape))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isOnline) "ONLINE" else "OFFLINE",
                        color = if (isOnline) HeadingColors.NeonGreen else HeadingColors.TelemetryGold,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isSessionActive) "VOICE LIVE" else "SYSTEM\nREADY",
                    color = HeadingColors.TextMuted, fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.8.sp
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("VOICE", color = HeadingColors.CyanGlow, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when {
                        hasOrbError -> "ERROR"
                        isScreenSharing -> "SCREEN"
                        isToolExecuting -> "TOOLS"
                        isSessionActive -> conversationState.displayName
                        isOnline -> "READY"
                        else -> "STANDBY"
                    },
                    color = when {
                        hasOrbError -> HeadingColors.NeonRed
                        isScreenSharing -> HeadingColors.CyanBright
                        isToolExecuting -> HeadingColors.TelemetryGold
                        isSessionActive -> HeadingColors.CyanBright
                        isOnline -> HeadingColors.CyanGlow
                        else -> HeadingColors.TelemetryGold
                    },
                    fontSize = 10.sp, letterSpacing = 0.8.sp
                )
            }
        }
        HeadingOrb(
            conversationState = conversationState,
            audioLevel = audioLevel,
            isOnline = isOnline || isSessionActive,
            hasError = hasOrbError,
            isScreenSharing = isScreenSharing,
            isToolExecuting = isToolExecuting,
            reducedMotion = reducedMotion,
            size = orbSize,
            onClick = onOrbClick,
            modifier = Modifier.align(Alignment.Center).padding(top = 6.dp)
        )
    }
    if (LocalHeadingUiStyle.current == HeadingUiStyle.ARC_REACTOR_TACTICAL) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isSessionActive) "VOICE LIVE • ${conversationState.displayName}" else "SYSTEM ONLINE • TAP TO SPEAK",
            color = HeadingColors.CyanBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp
        )
    }
}

private data class HomeTileSpec(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val badge: String?,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
private fun HomeQuickTileCluster(
    isSessionActive: Boolean,
    hasActiveTask: Boolean,
    columns: Int,
    onNavigate: (HeadingScreen) -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    onOpenQuickTools: () -> Unit
) {
    val items = listOf(
        HomeTileSpec("Chat", Icons.AutoMirrored.Filled.Chat, null, "tile_chat") { onNavigate(HeadingScreen.CHAT) },
        HomeTileSpec("Voice", Icons.Default.GraphicEq, if (isSessionActive) "LIVE" else null, "tile_voice", onOpenVoiceOverlay),
        HomeTileSpec("Tools", Icons.Default.Build, null, "tile_tools", onOpenQuickTools),
        HomeTileSpec("Tasks", Icons.Default.TaskAlt, if (hasActiveTask) "ACT" else null, "tile_tasks") { onNavigate(HeadingScreen.TASKS) }
    )
    HeadingAdaptiveGrid(items = items, columns = columns, horizontalSpacing = 10.dp, verticalSpacing = 10.dp) { item, cellModifier ->
        HomeQuickTile(label = item.label, icon = item.icon, badge = item.badge, testTag = item.tag, onClick = item.onClick, modifier = cellModifier)
    }
}
