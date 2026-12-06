package heading.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import heading.desktop.state.DesktopAppState
import heading.desktop.state.DesktopScreen
import heading.desktop.ui.DesktopChatView
import heading.desktop.ui.DesktopHomeView
import heading.desktop.ui.DesktopPhoneLinkView
import heading.desktop.ui.DesktopSettingsView
import heading.desktop.ui.DesktopVoiceCreditsView
import heading.desktop.ui.DesktopWorkspaceView
import heading.desktop.ui.HeadingDesktopColors
import heading.desktop.ui.HeadingDesktopTheme
import java.awt.Dimension
import javax.imageio.ImageIO

fun main() = application {
    val state = remember { DesktopAppState() }
    val windowState = rememberWindowState(width = 1080.dp, height = 720.dp)
    val appIcon = remember {
        runCatching {
            val stream = Thread.currentThread().contextClassLoader?.getResourceAsStream("icon.png")
            stream?.use { ImageIO.read(it)?.toPainter() }
        }.getOrNull()
    }

    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "HEADING AI — Desktop Assistant",
        icon = appIcon,
        resizable = true,
        onPreviewKeyEvent = { ev ->
            if (ev.type == KeyEventType.KeyDown && ev.isCtrlPressed) {
                when (ev.key) {
                    Key.One -> { state.currentScreen = DesktopScreen.HOME; true }
                    Key.Two -> { state.currentScreen = DesktopScreen.CHAT; true }
                    Key.Three -> { state.currentScreen = DesktopScreen.VOICE; true }
                    Key.Four -> { state.currentScreen = DesktopScreen.WORKSPACE; true }
                    Key.Five -> { state.currentScreen = DesktopScreen.PHONE_LINK; true }
                    Key.Six -> { state.currentScreen = DesktopScreen.SETTINGS; true }
                    Key.N -> { state.newChat(); state.currentScreen = DesktopScreen.CHAT; true }
                    Key.O -> { state.toggleOnlineMode(); true }
                    else -> false
                }
            } else if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape && state.bannerMessage != null) {
                state.dismissToast()
                true
            } else {
                false
            }
        }
    ) {
        window.minimumSize = Dimension(820, 560)
        HeadingDesktopTheme {
            HeadingDesktopShell(state)
        }
    }
}

@Composable
private fun HeadingDesktopShell(state: DesktopAppState) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.radialGradient(
                    colors = listOf(
                        HeadingDesktopColors.RadialCenter,
                        HeadingDesktopColors.SecondaryBg,
                        HeadingDesktopColors.VoidBg
                    )
                )
            )
    ) {
        NavigationRail(
            modifier = Modifier.fillMaxHeight().width(92.dp),
            containerColor = HeadingDesktopColors.SecondaryBg.copy(alpha = 0.94f)
        ) {
            Spacer(Modifier.height(14.dp))
            Text("HEADING", color = HeadingDesktopColors.TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 1.sp)
            Text("AI HUD", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(16.dp))
            val items = listOf(
                Triple(DesktopScreen.HOME, Icons.Default.Home, "Home"),
                Triple(DesktopScreen.CHAT, Icons.AutoMirrored.Filled.Chat, "Chat"),
                Triple(DesktopScreen.VOICE, Icons.Default.GraphicEq, "Voice"),
                Triple(DesktopScreen.WORKSPACE, Icons.Default.Folder, "Files"),
                Triple(DesktopScreen.PHONE_LINK, Icons.Default.PhoneAndroid, "Phone"),
                Triple(DesktopScreen.SETTINGS, Icons.Default.Settings, "Settings")
            )
            items.forEach { (screen, icon, label) ->
                NavigationRailItem(
                    selected = state.currentScreen == screen,
                    onClick = { state.currentScreen = screen },
                    icon = { Icon(icon, contentDescription = label) },
                    label = { Text(label, fontSize = 11.sp) },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = HeadingDesktopColors.CyanBright,
                        selectedTextColor = HeadingDesktopColors.CyanBright,
                        indicatorColor = HeadingDesktopColors.NeonCyan.copy(alpha = 0.24f),
                        unselectedIconColor = HeadingDesktopColors.TextMuted,
                        unselectedTextColor = HeadingDesktopColors.TextMuted
                    )
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(1.dp)
                .background(HeadingDesktopColors.BorderCyan)
        )

        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.bannerMessage?.let { msg ->
                Surface(
                    color = HeadingDesktopColors.CardBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HeadingDesktopColors.NeonCyan),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, color = HeadingDesktopColors.TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { state.dismissToast() }) {
                            Text("Dismiss", color = HeadingDesktopColors.NeonCyan, fontSize = 11.sp)
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state.currentScreen) {
                    DesktopScreen.HOME -> DesktopHomeView(state)
                    DesktopScreen.CHAT -> DesktopChatView(state)
                    DesktopScreen.VOICE -> DesktopVoiceCreditsView(state)
                    DesktopScreen.WORKSPACE -> DesktopWorkspaceView(state)
                    DesktopScreen.PHONE_LINK -> DesktopPhoneLinkView(state)
                    DesktopScreen.SETTINGS -> DesktopSettingsView(state)
                }
            }
        }
    }
}
