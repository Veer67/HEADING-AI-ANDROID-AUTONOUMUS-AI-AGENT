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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.ModelTraining
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewInAr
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import heading.ai.ztra.ui.theme.HeadingUiStyle
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec
import heading.ai.ztra.ui.theme.LocalHeadingUiStyle

private data class HubModuleSpec(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val destination: HeadingScreen,
    val testTag: String
)

/**
 * Screen 3: HEADING HUB (AI Control Center) with a balanced 2x4 primary grid and expandable modules.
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
    val isMinimal = LocalHeadingUiStyle.current == HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL

    val primaryModules = listOf(
        HubModuleSpec("AI Models", "Offline & cloud", Icons.Default.ModelTraining, HeadingScreen.AI_MODELS, "hub_tile_ai_models"),
        HubModuleSpec("Tasks", "Run automations", Icons.Default.TaskAlt, HeadingScreen.TASKS, "hub_tile_tasks"),
        HubModuleSpec("Voice Center", "Speak & listen", Icons.Default.GraphicEq, HeadingScreen.VOICE, "hub_tile_voice"),
        HubModuleSpec("AI Providers", "API keys & chat", Icons.Default.SettingsApplications, HeadingScreen.PROVIDERS, "hub_tile_providers"),
        HubModuleSpec("Tools & Skills", "Apps & utilities", Icons.Default.Build, HeadingScreen.TOOLS_HUB, "hub_tile_tools"),
        HubModuleSpec("Memory", "Saved facts", Icons.Default.Memory, HeadingScreen.MEMORY, "hub_tile_memory"),
        HubModuleSpec("Device Health", "Battery & RAM", Icons.Default.PermDeviceInformation, HeadingScreen.DEVICE_INTEL, "hub_tile_device"),
        HubModuleSpec("Permissions", "Access & safety", Icons.Default.Security, HeadingScreen.PERMISSIONS, "hub_tile_permissions")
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

        Spacer(modifier = Modifier.height(6.dp))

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
                .then(
                    if (isMinimal) {
                        Modifier.background(HeadingColors.BorderCyan)
                    } else {
                        Modifier.background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    HeadingColors.CyanGlow.copy(alpha = 0.72f),
                                    Color.Transparent
                                )
                            )
                        )
                    }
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
            onClick = { onNavigate(HeadingScreen.DESKTOP_CONNECTION) },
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
                    subtitle = mod.subtitle,
                    icon = mod.icon,
                    testTag = mod.testTag,
                    onClick = { onNavigate(mod.destination) },
                    modifier = cellModifier
                )
            }

            HudCard(
                borderColor = HeadingColors.BorderCyanBright,
                chamferDp = 12,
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
                        text = if (showMoreFeatures) "Hide Extended Modules" else "More Workspaces & PC Link",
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
                    HubModuleSpec("Agent Hub", "9 specialized roles & custom agents", Icons.Default.SmartToy, HeadingScreen.AGENT_HUB, "hub_extra_agents"),
                    HubModuleSpec("Workflow Studio", "Multi-step pipelines & approvals", Icons.Default.AccountTree, HeadingScreen.WORKFLOW_STUDIO, "hub_extra_workflows"),
                    HubModuleSpec("Offline AI Center", "Local LLM weights & RAM advisor", Icons.Default.OfflineBolt, HeadingScreen.OFFLINE_AI, "hub_extra_offline_ai"),
                    HubModuleSpec("Projects Workspace", "Organize sessions, files & agents", Icons.Default.FolderSpecial, HeadingScreen.PROJECTS, "hub_extra_projects"),
                    HubModuleSpec("Automation & Schedule", "WorkManager & Alarm jobs", Icons.Default.Schedule, HeadingScreen.AUTOMATION_SCHEDULE, "hub_extra_schedule"),
                    HubModuleSpec("Desktop Connection", "Pair & inspect Windows/Ubuntu host", Icons.Default.Link, HeadingScreen.DESKTOP_CONNECTION, "hub_extra_desktop_connection"),
                    HubModuleSpec("Desktop Agent", "Remote delegation & jailed paths", Icons.Default.Computer, HeadingScreen.DESKTOP_AGENT, "hub_extra_desktop_agent"),
                    HubModuleSpec("PC & Ubuntu Link", "Live terminal, files & processes", Icons.Default.Terminal, HeadingScreen.UBUNTU_CONTROL, "hub_extra_ubuntu_agent"),
                    HubModuleSpec("3D Viewer", "Interactive Compose mesh & OBJ/STL", Icons.Default.ViewInAr, HeadingScreen.VIEWER_3D, "hub_extra_3d_viewer"),
                    HubModuleSpec("MCP Companion", "Connect Claude, Cursor or IDE", Icons.Default.Hub, HeadingScreen.MCP_HUB, "hub_extra_mcp"),
                    HubModuleSpec("Safe Browser", "Browse & summarize web pages", Icons.Default.Public, HeadingScreen.BROWSER, "hub_extra_browser"),
                    HubModuleSpec("Image Studio", "Create images from prompts", Icons.Default.Image, HeadingScreen.IMAGE_STUDIO, "hub_extra_image_studio"),
                    HubModuleSpec("Screen Awareness", "Let HEADING read your screen", Icons.Default.Visibility, HeadingScreen.SCREEN_AWARENESS, "hub_extra_screen_awareness"),
                    HubModuleSpec("Diagnostics", "Check app health & share logs", Icons.Default.MonitorHeart, HeadingScreen.DIAGNOSTICS, "hub_extra_diagnostics"),
                    HubModuleSpec("Termux Proot Bridge", "Run local Linux shell tools", Icons.Default.Terminal, HeadingScreen.TERMUX_BRIDGE, "hub_extra_termux"),
                    HubModuleSpec("AI Routing Settings", "Auto/Online/Offline & free-tier rules", Icons.Default.Tune, HeadingScreen.AI_SETTINGS, "hub_extra_ai_settings"),
                    HubModuleSpec("Privacy & Security", "Keys, locks, host revoke & wipe", Icons.Default.Security, HeadingScreen.PRIVACY_SECURITY, "hub_extra_privacy")
                )
                extraModules.forEach { mod ->
                    HudCard(
                        chamferDp = 12,
                        verticalPadding = 9.dp,
                        onClick = { onNavigate(mod.destination) },
                        modifier = Modifier.testTag(mod.testTag)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(mod.icon, contentDescription = mod.title, tint = HeadingColors.CyanGlow, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(mod.title, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(mod.subtitle, color = HeadingColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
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
    subtitle: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isMinimal = LocalHeadingUiStyle.current == HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL
    val shape = HeadingHudShape(12.dp)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 78.dp)
            .clip(shape)
            .background(HeadingBrushes.CardBackgroundGradient)
            .border(if (isMinimal) 1.dp else 1.25.dp, HeadingColors.BorderCyan, shape)
            .hudFrameDecoration(chamferDp = 12.dp, accentColor = HeadingColors.CyanGlow)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .then(
                        if (isMinimal) {
                            Modifier.background(HeadingColors.SurfaceElevated, RoundedCornerShape(10.dp))
                        } else {
                            Modifier.background(
                                Brush.radialGradient(
                                    listOf(HeadingColors.CyanGlow.copy(alpha = 0.28f), Color.Transparent)
                                ),
                                CircleShape
                            )
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = HeadingColors.CyanBright,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                color = HeadingColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = if (LocalHeadingLayoutSpec.current.isLargeFontScale) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = HeadingColors.TextMuted,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
