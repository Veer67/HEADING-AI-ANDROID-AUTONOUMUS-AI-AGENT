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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.ModelTraining
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.GeminiConstants
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.ui.components.EmptyState
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingUiStyle

private data class SettingsCategoryEntry(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val keywords: String,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * Panel 3 & Screen 4: Searchable 12-Category Settings Hub with HEADING AI v1.9.15 Hero Card,
 * Developer Credits (Veer Prajapati), and zero prohibited package strings or role titles.
 */
@Composable
fun SettingsHomeScreen(
    selectedLanguage: String,
    reducedMotion: Boolean,
    networkMode: NetworkMode,
    currentUiStyle: HeadingUiStyle = HeadingUiStyle.CYBER_JARVIS_HUD,
    notificationsGranted: Boolean,
    mcpEnabled: Boolean,
    sessionCount: Int = 0,
    memoryCount: Int = 0,
    activeProviderLabel: String = "Gemini",
    onChangeUiStyle: (HeadingUiStyle) -> Unit = {},
    onToggleReducedMotion: (Boolean) -> Unit,
    onChangeNetworkMode: (NetworkMode) -> Unit,
    onChangeLanguage: (String) -> Unit,
    onRequestNotifications: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    onNavigate: (HeadingScreen) -> Unit,
    onLaunchUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val scroll = rememberScrollState()
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showLanguageDialog by remember { mutableStateOf(false) }

    val categories = listOf(
        SettingsCategoryEntry(
            Icons.Default.Palette, "Appearance",
            "Theme: ${currentUiStyle.displayName}${if (reducedMotion) " • Reduced Motion" else ""}",
            "appearance theme style motion dark hud ui", "settings_appearance_card"
        ) { onNavigate(HeadingScreen.APPEARANCE) },
        SettingsCategoryEntry(
            Icons.Default.Cloud, "AI Providers",
            "Active: ${activeProviderLabel.substringBefore("•").trim()} • Keys & models",
            "provider gemini openai claude deepseek qwen mistral openrouter key api", "settings_providers_card"
        ) { onNavigate(HeadingScreen.PROVIDERS) },
        SettingsCategoryEntry(
            Icons.Default.ModelTraining, "Model Management",
            "Online AI models & active provider engines",
            "model gemini openai claude deepseek qwen mistral openrouter", "settings_models_card"
        ) { onNavigate(HeadingScreen.AI_MODELS) },
        SettingsCategoryEntry(
            Icons.Default.GraphicEq, "Voice & Audio",
            "STT, TTS, Auto-play, Language ($selectedLanguage)",
            "voice tts stt speech audio autoplay rate pitch wake word", "settings_voice_card"
        ) { onNavigate(HeadingScreen.VOICE) },
        SettingsCategoryEntry(
            Icons.Default.Security, "Permissions & Privacy",
            "Mic, Accessibility, Screen Vision & Safety Controls",
            "permissions privacy security mic accessibility screen capture", "settings_permissions_card"
        ) { onNavigate(HeadingScreen.PERMISSIONS) },
        SettingsCategoryEntry(
            Icons.AutoMirrored.Filled.Chat, "Conversation & Memory",
            "$sessionCount sessions • Clear or inspect data",
            "conversation chat history clear export storage data", "settings_chat_data_card"
        ) { onNavigate(HeadingScreen.CHAT_DATA) },
        SettingsCategoryEntry(
            Icons.Default.Memory, "Memory Core",
            "$memoryCount local memories • Search, edit & export",
            "memory room sqlite facts notes export", "settings_memory_card"
        ) { onNavigate(HeadingScreen.MEMORY) },
        SettingsCategoryEntry(
            Icons.Default.Notifications, "Notifications",
            if (notificationsGranted) "Enabled • Foreground & Alerts active" else "Action needed • Tap to configure",
            "notifications alerts updates status", "settings_notifications_card"
        ) { onNavigate(HeadingScreen.NOTIFICATIONS) },
        SettingsCategoryEntry(
            Icons.Default.PermDeviceInformation, "Device & Performance",
            "Battery, RAM, storage, network speed & USB",
            "device battery ram storage cpu hardware ping speed", "settings_device_card"
        ) { onNavigate(HeadingScreen.DEVICE_INTEL) },
        SettingsCategoryEntry(
            Icons.Default.MonitorHeart, "Diagnostics",
            "App health, runtime readiness & redacted export",
            "diagnostics logs crash health redacted report", "settings_diagnostics_card"
        ) { onNavigate(HeadingScreen.DIAGNOSTICS) },
        SettingsCategoryEntry(
            Icons.Default.Info, "About HEADING AI",
            "Developer credits, architecture & licenses",
            "about info developer veer prajapati license version", "settings_info_card"
        ) { onNavigate(HeadingScreen.APP_INFO) }
    )

    val q = searchQuery.trim().lowercase()
    val filtered = if (q.isEmpty()) categories else categories.filter {
        it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q) || it.keywords.contains(q)
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 18.dp)
    ) {
        HeadingTopBar(
            title = "Settings",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(
                    onClick = { searchVisible = !searchVisible; if (!searchVisible) searchQuery = "" },
                    modifier = Modifier.size(48.dp).testTag("settings_search_toggle")
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Search settings", tint = HeadingColors.CyanBright)
                }
            }
        )

        HeadingResponsiveBody(verticalSpacing = 9.dp, overrideMaxWidth = 760.dp) {
            if (searchVisible) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search settings...", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = HeadingColors.CyanGlow) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, "Clear search", tint = HeadingColors.TextMuted)
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("settings_search_input")
                )
            }

            if (q.isEmpty()) {
                // Hero Identity Card matching Panel 3 (v1.9.15 Professional Build • Made with ❤️ by Veer)
                HudCard(
                    borderColor = HeadingColors.BorderCyanBright,
                    chamferDp = 16,
                    onClick = { onNavigate(HeadingScreen.APP_INFO) },
                    modifier = Modifier.testTag("settings_owner_card")
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        HeadingBrandLogoMark(size = 54.dp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("HEADING AI", color = HeadingColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                            Text("v1.9.15 • Professional Build", color = HeadingColors.CyanBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text("Made with ❤️ by Veer", color = HeadingColors.CyanGlow, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Text("Veer Prajapati • Vibe Coder | AI App Builder", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = HeadingColors.CyanBright)
                    }
                }
            }

            if (filtered.isEmpty()) {
                EmptyState(title = "No Settings Match \"$searchQuery\"", message = "Try another keyword such as voice, theme, offline, or privacy.")
            } else {
                filtered.forEach { cat ->
                    SettingsRowCard(icon = cat.icon, title = cat.title, subtitle = cat.subtitle, testTag = cat.testTag, onClick = cat.onClick)
                }
            }

            if (q.isEmpty()) {
                SettingsRowCard(
                    icon = Icons.Default.Language,
                    title = "Quick Language",
                    subtitle = selectedLanguage.ifBlank { "Hindi / English" },
                    testTag = "settings_language_card",
                    onClick = { showLanguageDialog = true }
                )

                HeadingPrimaryButton(
                    text = "Download More Models",
                    testTag = "settings_download_models_btn",
                    onClick = { onNavigate(HeadingScreen.AI_MODELS) }
                )

                HudCard(modifier = Modifier.testTag("settings_connect_card")) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp).clip(CircleShape)
                                .background(Brush.radialGradient(listOf(HeadingColors.CyanGlow.copy(alpha = 0.28f), HeadingColors.CyanCore.copy(alpha = 0.12f))))
                                .border(1.2.dp, HeadingColors.BorderCyanBright, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Groups, contentDescription = "Developer social profiles", tint = HeadingColors.CyanBright, modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Connect With Developer", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = { onLaunchUrl("https://www.instagram.com/gojo_satoru_1114/") },
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("social_link_personal")
                                ) {
                                    Text("@gojo_satoru_1114", color = HeadingColors.CyanBright, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                TextButton(
                                    onClick = { onLaunchUrl("https://www.instagram.com/build.with.veer/") },
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("social_link_creator")
                                ) {
                                    Text("@build.with.veer", color = HeadingColors.CyanGlow, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                SettingsRowCard(
                    icon = Icons.Default.Visibility,
                    title = "Screen Awareness",
                    subtitle = "Consent-based MediaProjection session control",
                    testTag = "settings_screen_awareness_card",
                    onClick = { onNavigate(HeadingScreen.SCREEN_AWARENESS) }
                )

                SettingsRowCard(
                    icon = Icons.Default.Hub,
                    title = "MCP Hub (LAN Companion)",
                    subtitle = if (mcpEnabled) "Armed • LAN-only PIN pairing active" else "Disabled by default • Desktop companion pairing",
                    testTag = "settings_mcp_card",
                    onClick = { onNavigate(HeadingScreen.MCP_HUB) }
                )
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Select Voice & Chat Language", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GeminiConstants.SUPPORTED_LANGUAGES.take(7).forEach { lang ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onChangeLanguage(lang); showLanguageDialog = false }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selectedLanguage == lang, onClick = { onChangeLanguage(lang); showLanguageDialog = false }, colors = RadioButtonDefaults.colors(selectedColor = HeadingColors.CyanGlow))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(lang, color = HeadingColors.TextPrimary, fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLanguageDialog = false }) { Text("Close", color = HeadingColors.CyanGlow) } }
        )
    }
}

@Composable
fun SettingsRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    HudCard(onClick = onClick, chamferDp = 12, modifier = Modifier.defaultMinSize(minHeight = 64.dp).testTag(testTag)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HudSquareIconBadge(icon = icon, contentDescription = title, size = 40.dp, iconSize = 21.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                Text(text = title, color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = subtitle, color = HeadingColors.TextMuted, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = HeadingColors.CyanBright)
        }
    }
}
