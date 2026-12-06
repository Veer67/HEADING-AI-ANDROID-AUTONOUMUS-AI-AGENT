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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayLesson
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.LocalHeadingUiStyle

/**
 * Primary 3-Tab Bottom Navigation Dock (Home | Chat | Settings) per global navigation spec,
 * while secondary workspaces live cleanly in the Navigation Drawer and Control Center Hub.
 */
@Composable
fun HeadingBottomDock(
    currentScreen: HeadingScreen,
    onSelectScreen: (HeadingScreen) -> Unit,
    onCenterMicClick: () -> Unit = {}
) {
    val uiStyle = LocalHeadingUiStyle.current
    val selectedTab = when (currentScreen) {
        HeadingScreen.CHAT, HeadingScreen.CHAT_LANDING, HeadingScreen.VOICE_ASSISTANT -> HeadingScreen.CHAT_LANDING
        HeadingScreen.SETTINGS,
        HeadingScreen.AI_SETTINGS,
        HeadingScreen.DEVICE_SETTINGS,
        HeadingScreen.PRIVACY_SECURITY,
        HeadingScreen.APPEARANCE,
        HeadingScreen.CHAT_DATA,
        HeadingScreen.NOTIFICATIONS,
        HeadingScreen.APP_INFO,
        HeadingScreen.PROVIDERS,
        HeadingScreen.AI_MODELS,
        HeadingScreen.VOICE,
        HeadingScreen.VOICE_LIBRARY,
        HeadingScreen.VOICE_ENROLLMENT,
        HeadingScreen.PERMISSIONS -> HeadingScreen.SETTINGS
        else -> HeadingScreen.HOME
    }

    val isMinimal = uiStyle == heading.ai.ztra.ui.theme.HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL
    val dockShape = if (uiStyle.useFloatingCenterMicDock) {
        RoundedCornerShape(26.dp)
    } else if (isMinimal) {
        RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (uiStyle.useFloatingCenterMicDock) 10.dp else 0.dp,
                vertical = if (uiStyle.useFloatingCenterMicDock) 6.dp else 0.dp
            )
            .clip(dockShape)
            .background(
                if (isMinimal) Brush.verticalGradient(listOf(HeadingColors.SurfaceDock, HeadingColors.SurfaceDock))
                else Brush.verticalGradient(listOf(HeadingColors.DeepNavy.copy(alpha = 0.92f), HeadingColors.SurfaceDock.copy(alpha = 0.98f)))
            )
            .then(
                if (uiStyle.useFloatingCenterMicDock) {
                    Modifier.border(1.1.dp, HeadingColors.BorderCyan, dockShape)
                } else {
                    Modifier.drawBehind {
                        drawLine(
                            color = HeadingColors.BorderCyan,
                            start = Offset(0f, 0.5.dp.toPx()),
                            end = Offset(size.width, 0.5.dp.toPx()),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockTabItem(
                label = "Home",
                icon = Icons.Default.Home,
                selected = selectedTab == HeadingScreen.HOME,
                testTag = "nav_home",
                onClick = { onSelectScreen(HeadingScreen.HOME) },
                modifier = Modifier.weight(1f)
            )
            DockTabItem(
                label = "Chat",
                icon = Icons.AutoMirrored.Filled.Chat,
                selected = selectedTab == HeadingScreen.CHAT_LANDING,
                testTag = "nav_chat",
                onClick = { onSelectScreen(HeadingScreen.CHAT_LANDING) },
                modifier = Modifier.weight(1f)
            )
            if (uiStyle.useFloatingCenterMicDock) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(HeadingColors.CyanBright, HeadingColors.CyanCore, HeadingColors.CyanDeep)
                            )
                        )
                        .border(1.4.dp, HeadingColors.CyanBright, CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "Tap to speak", onClick = onCenterMicClick)
                        .testTag("nav_center_mic"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice Assistant Mic",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            DockTabItem(
                label = "Settings",
                icon = Icons.Default.Settings,
                selected = selectedTab == HeadingScreen.SETTINGS,
                testTag = "nav_settings",
                onClick = { onSelectScreen(HeadingScreen.SETTINGS) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DockTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isMinimal = LocalHeadingUiStyle.current == heading.ai.ztra.ui.theme.HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL
    val tint = if (selected) HeadingColors.CyanGlow else HeadingColors.TextMuted
    val itemShape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .padding(horizontal = 6.dp)
            .defaultMinSize(minHeight = 56.dp)
            .clip(itemShape)
            .then(
                if (selected) {
                    Modifier.background(
                        if (isMinimal) HeadingColors.CyanCore.copy(alpha = 0.14f)
                        else HeadingColors.CyanCore.copy(alpha = 0.22f)
                    )
                } else {
                    Modifier
                }
            )
            .clickable(role = Role.Tab, onClickLabel = label, onClick = onClick)
            .testTag(testTag)
            .padding(top = 6.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                color = if (selected) HeadingColors.TextPrimary else HeadingColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .width(if (selected) 28.dp else 0.dp)
                    .height(2.5.dp)
                    .background(
                        color = HeadingColors.CyanGlow,
                        shape = RoundedCornerShape(3.dp)
                    )
            )
        }
    }
}

@Composable
fun HeadingNavigationRail(
    currentScreen: HeadingScreen,
    onSelectScreen: (HeadingScreen) -> Unit
) {
    val railScroll = rememberScrollState()
    NavigationRail(
        containerColor = HeadingColors.SurfaceDock,
        contentColor = HeadingColors.TextPrimary
    ) {
        Column(
            modifier = Modifier.verticalScroll(railScroll),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val items = listOf(
                Triple(HeadingScreen.HOME, "Home", Icons.Default.Home to "nav_rail_home"),
                Triple(HeadingScreen.CHAT, "Chat", Icons.AutoMirrored.Filled.Chat to "nav_rail_chat"),
                Triple(HeadingScreen.HUB, "Hub", Icons.Default.Dashboard to "nav_rail_hub"),
                Triple(HeadingScreen.SKILLS, "Skills", Icons.Default.PlayLesson to "nav_rail_skills"),
                Triple(HeadingScreen.AGENT_HUB, "Agents", Icons.Default.SmartToy to "nav_rail_agents"),
                Triple(HeadingScreen.TOOLS, "Tools", Icons.Default.Build to "nav_rail_tools"),
                Triple(HeadingScreen.SETTINGS, "Settings", Icons.Default.Settings to "nav_rail_settings")
            )
            items.forEach { (screen, label, iconAndTag) ->
                val selected = currentScreen == screen || (screen == HeadingScreen.CHAT && currentScreen == HeadingScreen.CHAT_LANDING)
                NavigationRailItem(
                    selected = selected,
                    onClick = { onSelectScreen(screen) },
                    icon = { Icon(imageVector = iconAndTag.first, contentDescription = label) },
                    label = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = HeadingColors.CyanGlow,
                        selectedTextColor = HeadingColors.TextPrimary,
                        indicatorColor = HeadingColors.CyanCore.copy(alpha = 0.16f),
                        unselectedIconColor = HeadingColors.TextMuted,
                        unselectedTextColor = HeadingColors.TextMuted
                    ),
                    modifier = Modifier.testTag(iconAndTag.second)
                )
            }
        }
    }
}
