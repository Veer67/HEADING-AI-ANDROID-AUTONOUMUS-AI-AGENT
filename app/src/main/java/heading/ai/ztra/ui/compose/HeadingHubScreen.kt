package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.ModelTraining
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.mcp.UbuntuConnectionState
import heading.ai.ztra.ui.components.HeadingAdaptiveGrid
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingBrushes
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingHudShape
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec

private data class HubModuleSpec(
    val title: String,
    val icon: ImageVector,
    val destination: HeadingScreen,
    val testTag: String
)

/**
 * Screen 3: HEADING HUB (AI Control Center) matching Reference Image 1 (col 3 row 1).
 */
@Composable
fun HeadingHubScreen(
    isOnline: Boolean,
    voskReady: Boolean,
    reducedMotion: Boolean,
    onOpenMenu: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    onNavigate: (HeadingScreen) -> Unit,
    onBack: () -> Unit,
    ubuntuConnectionState: UbuntuConnectionState = UbuntuConnectionState(),
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var showMoreFeatures by remember { mutableStateOf(false) }

    val primaryModules = listOf(
        HubModuleSpec("AI Models", Icons.Default.ModelTraining, HeadingScreen.AI_MODELS, "hub_tile_ai_models"),
        HubModuleSpec("Task Execution", Icons.Default.TaskAlt, HeadingScreen.TASKS, "hub_tile_tasks"),
        HubModuleSpec("Voice Center", Icons.Default.GraphicEq, HeadingScreen.VOICE, "hub_tile_voice"),
        HubModuleSpec("AI Providers", Icons.Default.SettingsApplications, HeadingScreen.PROVIDERS, "hub_tile_providers"),
        HubModuleSpec("Tools & Skills", Icons.Default.Build, HeadingScreen.TOOLS_HUB, "hub_tile_tools"),
        HubModuleSpec("Memory", Icons.Default.Memory, HeadingScreen.MEMORY, "hub_tile_memory"),
        HubModuleSpec("Device & Runtime", Icons.Default.PermDeviceInformation, HeadingScreen.DEVICE_INTEL, "hub_tile_device"),
        HubModuleSpec("Permissions", Icons.Default.Security, HeadingScreen.PERMISSIONS, "hub_tile_permissions")
    )

    val layout = LocalHeadingLayoutSpec.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HeadingTopBar(
            title = null,
            wordmarkLeft = "HEADING ",
            wordmarkRight = "HUB",
            showBack = false,
            onLeadingClick = onOpenMenu,
            onOrbClick = onOpenVoiceOverlay
        )

        Spacer(modifier = Modifier.height(4.dp))

        HeadingHubOrb(size = layout.adaptiveHubOrbSize(), reducedMotion = reducedMotion)

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "AI Control Center",
            color = HeadingColors.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .width(196.dp)
                .height(1.dp)
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(
                            androidx.compose.ui.graphics.Color.Transparent,
                            HeadingColors.CyanGlow.copy(alpha = 0.72f),
                            androidx.compose.ui.graphics.Color.Transparent
                        )
                    )
                )
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(if (isOnline) HeadingColors.NeonGreen else HeadingColors.TelemetryGold, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isOnline) "Online" else "Offline",
                    color = HeadingColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(HeadingColors.CyanGlow, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (voskReady) "Wake Ready" else "Wake Init",
                    color = HeadingColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        UbuntuConnectionStatusPill(
            connectionState = ubuntuConnectionState,
            onClick = { onNavigate(HeadingScreen.UBUNTU_CONTROL) },
            testTag = "hub_ubuntu_status_pill"
        )

        Spacer(modifier = Modifier.height(6.dp))

        HeadingResponsiveBody(verticalSpacing = 8.dp) {
            HeadingAdaptiveGrid(
                items = primaryModules,
                columns = layout.hubGridColumns,
                horizontalSpacing = 8.dp,
                verticalSpacing = 8.dp
            ) { mod, cellModifier ->
                HubGridCard(
                    title = mod.title,
                    icon = mod.icon,
                    testTag = mod.testTag,
                    onClick = { onNavigate(mod.destination) },
                    modifier = cellModifier
                )
            }

            // "More Features >" expandable row
            HudCard(
                borderColor = HeadingColors.BorderCyanBright,
                chamferDp = 10,
                verticalPadding = 9.dp,
                onClick = { showMoreFeatures = !showMoreFeatures },
                modifier = Modifier.testTag("hub_more_features_btn")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showMoreFeatures) "Hide Extended Features" else "More Features",
                        color = HeadingColors.CyanBright,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = HeadingColors.CyanGlow,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (showMoreFeatures) {
                val extraModules = listOf(
                    HubModuleSpec("Ubuntu System Agent", Icons.Default.Computer, HeadingScreen.UBUNTU_CONTROL, "hub_extra_ubuntu_agent"),
                    HubModuleSpec("Screen Awareness", Icons.Default.Visibility, HeadingScreen.SCREEN_AWARENESS, "hub_extra_screen_awareness"),
                    HubModuleSpec("Diagnostics", Icons.Default.MonitorHeart, HeadingScreen.DIAGNOSTICS, "hub_extra_diagnostics"),
                    HubModuleSpec("MCP Companion", Icons.Default.Hub, HeadingScreen.MCP_HUB, "hub_extra_mcp")
                )
                extraModules.forEach { mod ->
                    HudCard(
                        chamferDp = 10,
                        verticalPadding = 9.dp,
                        onClick = { onNavigate(mod.destination) },
                        modifier = Modifier.testTag(mod.testTag)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(mod.icon, contentDescription = mod.title, tint = HeadingColors.CyanGlow, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(mod.title, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = HeadingColors.CyanBright)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubGridCard(
    title: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = HeadingHudShape(10.dp)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 68.dp)
            .clip(shape)
            .background(HeadingBrushes.CardBackgroundGradient)
            .border(1.25.dp, HeadingColors.BorderCyan, shape)
            .hudFrameDecoration(chamferDp = 10.dp, accentColor = HeadingColors.CyanGlow)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            listOf(HeadingColors.CyanGlow.copy(alpha = 0.28f), androidx.compose.ui.graphics.Color.Transparent)
                        ),
                        androidx.compose.foundation.shape.CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = HeadingColors.CyanBright,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                color = HeadingColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = if (LocalHeadingLayoutSpec.current.isLargeFontScale) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
