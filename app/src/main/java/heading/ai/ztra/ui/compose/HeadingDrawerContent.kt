package heading.ai.ztra.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.ModelTraining
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ui.theme.HeadingColors

private data class DrawerNavEntry(
    val section: String,
    val label: String,
    val icon: ImageVector,
    val destination: HeadingScreen,
    val testTag: String
)

/**
 * Organized Secondary Navigation Drawer providing 1-tap access to every HEADING AI workspace
 * without crowding the 3-tab bottom bar.
 */
@Composable
fun HeadingDrawerSheetContent(
    currentScreen: HeadingScreen,
    userName: String,
    isOnline: Boolean,
    onNavigate: (HeadingScreen) -> Unit,
    onClose: () -> Unit
) {
    val entries = listOf(
        DrawerNavEntry("PRIMARY", "Home Command Center", Icons.Default.Home, HeadingScreen.HOME, "drawer_nav_home"),
        DrawerNavEntry("PRIMARY", "Chat Workspace", Icons.AutoMirrored.Filled.Chat, HeadingScreen.CHAT_LANDING, "drawer_nav_chat"),
        DrawerNavEntry("PRIMARY", "Control Center Hub", Icons.Default.Dashboard, HeadingScreen.HUB, "drawer_nav_hub"),
        DrawerNavEntry("PRIMARY", "Voice Studio", Icons.Default.GraphicEq, HeadingScreen.VOICE_ASSISTANT, "drawer_nav_voice"),
        DrawerNavEntry("PRIMARY", "Projects Workspace", Icons.Default.FolderSpecial, HeadingScreen.PROJECTS, "drawer_nav_projects"),

        DrawerNavEntry("AGENTS & AUTOMATION", "Agent Hub", Icons.Default.SmartToy, HeadingScreen.AGENT_HUB, "drawer_nav_agents"),
        DrawerNavEntry("AGENTS & AUTOMATION", "Workflow Studio", Icons.Default.AccountTree, HeadingScreen.WORKFLOW_STUDIO, "drawer_nav_workflows"),
        DrawerNavEntry("AGENTS & AUTOMATION", "Task Manager", Icons.Default.TaskAlt, HeadingScreen.TASKS, "drawer_nav_tasks"),
        DrawerNavEntry("AGENTS & AUTOMATION", "Automation & Schedule", Icons.Default.Schedule, HeadingScreen.AUTOMATION_SCHEDULE, "drawer_nav_schedule"),

        DrawerNavEntry("MODELS & INTELLIGENCE", "Models Hub", Icons.Default.ModelTraining, HeadingScreen.AI_MODELS, "drawer_nav_models"),
        DrawerNavEntry("MODELS & INTELLIGENCE", "Offline AI Center", Icons.Default.OfflineBolt, HeadingScreen.OFFLINE_AI, "drawer_nav_offline_ai"),
        DrawerNavEntry("MODELS & INTELLIGENCE", "Device Intelligence", Icons.Default.PermDeviceInformation, HeadingScreen.DEVICE_INTEL, "drawer_nav_device"),
        DrawerNavEntry("MODELS & INTELLIGENCE", "Memory Center", Icons.Default.Memory, HeadingScreen.MEMORY, "drawer_nav_memory"),

        DrawerNavEntry("TOOLS, BROWSER & PC", "Tools & MCP Hub", Icons.Default.Build, HeadingScreen.TOOLS_HUB, "drawer_nav_tools_hub"),
        DrawerNavEntry("TOOLS, BROWSER & PC", "HEADING Browser", Icons.Default.Public, HeadingScreen.BROWSER, "drawer_nav_browser"),
        DrawerNavEntry("TOOLS, BROWSER & PC", "Screen Context", Icons.Default.Visibility, HeadingScreen.SCREEN_AWARENESS, "drawer_nav_screen_context"),
        DrawerNavEntry("TOOLS, BROWSER & PC", "Image Studio", Icons.Default.Image, HeadingScreen.IMAGE_STUDIO, "drawer_nav_image_studio"),
        DrawerNavEntry("TOOLS, BROWSER & PC", "Desktop Connection", Icons.Default.Link, HeadingScreen.DESKTOP_CONNECTION, "drawer_nav_desktop_connection"),
        DrawerNavEntry("TOOLS, BROWSER & PC", "Desktop Agent", Icons.Default.Computer, HeadingScreen.DESKTOP_AGENT, "drawer_nav_desktop_agent"),
        DrawerNavEntry("TOOLS, BROWSER & PC", "Ubuntu System Agent", Icons.Default.Terminal, HeadingScreen.UBUNTU_CONTROL, "drawer_nav_ubuntu"),
        DrawerNavEntry("TOOLS, BROWSER & PC", "MCP Companion Server", Icons.Default.Hub, HeadingScreen.MCP_HUB, "drawer_nav_mcp"),
        DrawerNavEntry("TOOLS, BROWSER & PC", "3D Viewer", Icons.Default.ViewInAr, HeadingScreen.VIEWER_3D, "drawer_nav_3d_viewer"),

        DrawerNavEntry("SETTINGS & SECURITY", "Settings Home", Icons.Default.Settings, HeadingScreen.SETTINGS, "drawer_nav_settings"),
        DrawerNavEntry("SETTINGS & SECURITY", "AI Routing Settings", Icons.Default.ModelTraining, HeadingScreen.AI_SETTINGS, "drawer_nav_ai_settings"),
        DrawerNavEntry("SETTINGS & SECURITY", "Privacy & Security", Icons.Default.Security, HeadingScreen.PRIVACY_SECURITY, "drawer_nav_privacy")
    )

    Surface(
        color = HeadingColors.DeepNavy,
        contentColor = HeadingColors.TextPrimary,
        shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
        tonalElevation = 4.dp,
        modifier = Modifier
            .widthIn(max = 316.dp)
            .fillMaxHeight()
            .border(
                width = 1.dp,
                color = HeadingColors.BorderCyan,
                shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
            )
            .testTag("heading_nav_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    HeadingMiniOrb(size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("HEADING AI", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(if (isOnline) HeadingColors.NeonGreen else HeadingColors.TelemetryGold, CircleShape)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${userName.ifBlank { "Veer" }} • ${if (isOnline) "Online" else "Offline"}",
                                color = HeadingColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp).testTag("drawer_close_btn")) {
                    Icon(Icons.Default.Close, contentDescription = "Close navigation menu", tint = HeadingColors.TextMuted)
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = HeadingColors.BorderCyan)
            Spacer(Modifier.height(6.dp))

            var activeSection = ""
            entries.forEach { entry ->
                if (entry.section != activeSection) {
                    activeSection = entry.section
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = activeSection,
                        color = HeadingColors.TextSubtle,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                val selected = currentScreen == entry.destination
                val shape = RoundedCornerShape(10.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(shape)
                        .background(if (selected) HeadingColors.SurfaceElevated else HeadingColors.DeepNavy)
                        .then(
                            if (selected) Modifier.border(1.dp, HeadingColors.BorderCyanBright, shape)
                            else Modifier
                        )
                        .clickable {
                            println("DEBUG_ROW_CLICKED: ${entry.testTag}")
                            onClose()
                            onNavigate(entry.destination)
                        }
                        .testTag(entry.testTag)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = entry.label,
                        tint = if (selected) HeadingColors.CyanGlow else HeadingColors.TextMuted,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = entry.label,
                        color = if (selected) HeadingColors.TextPrimary else HeadingColors.TextMuted,
                        fontSize = 13.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
