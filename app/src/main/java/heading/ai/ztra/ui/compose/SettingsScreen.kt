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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Computer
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
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.Tune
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
import heading.ai.ztra.ui.theme.LocalHeadingUiStyle

private data class SettingsCategoryEntry(
    val section: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val keywords: String,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * Panel 3 & Screen 4: Searchable & Grouped Settings Hub with HEADING AI Hero Card.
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
            "AI & VOICE",
            Icons.Default.Cloud, "AI Providers",
            "Active: ${activeProviderLabel.substringBefore("•").trim()} • Manage API keys",
            "provider gemini openai claude deepseek qwen mistral openrouter key api", "settings_providers_card"
        ) { onNavigate(HeadingScreen.PROVIDERS) },
        SettingsCategoryEntry(
            "AI & VOICE",
            Icons.Default.ModelTraining, "AI Models",
            "Switch cloud models or download offline AI",
            "model gemini openai claude deepseek qwen mistral openrouter offline", "settings_models_card"
        ) { onNavigate(HeadingScreen.AI_MODELS) },
        SettingsCategoryEntry(
            "AI & VOICE",
            Icons.Default.OfflineBolt, "Offline AI Center",
            "On-device weights, 4-tier RAM advisor & LiteRT-LM",
            "offline local llm ram headroom weights litertlm gguf context", "settings_offline_ai_card"
        ) { onNavigate(HeadingScreen.OFFLINE_AI) },
        SettingsCategoryEntry(
            "AI & VOICE",
            Icons.Default.Tune, "AI Routing & Cost Policy",
            "Auto/Online/Offline priority, free-tier preference & alerts",
            "routing cost free tier paid api fallback priority auto offline", "settings_ai_routing_card"
        ) { onNavigate(HeadingScreen.AI_SETTINGS) },
        SettingsCategoryEntry(
            "AI & VOICE",
            Icons.Default.GraphicEq, "Voice & Audio",
            "Voice style, auto-read, and speed ($selectedLanguage)",
            "voice tts stt speech audio autoplay rate pitch wake word", "settings_voice_card"
        ) { onNavigate(HeadingScreen.VOICE) },
        SettingsCategoryEntry(
            "AI & VOICE",
            Icons.Default.Language, "Quick Language",
            selectedLanguage.ifBlank { "Hindi / English" },
            "language hindi english speech locale", "settings_language_card"
        ) { showLanguageDialog = true },
        SettingsCategoryEntry(
            "LOOK & CHATS",
            Icons.Default.Palette, "Appearance",
            "Style: ${currentUiStyle.displayName}${if (reducedMotion) " • Reduced Motion" else ""}",
            "appearance theme style motion dark hud ui", "settings_appearance_card"
        ) { onNavigate(HeadingScreen.APPEARANCE) },
        SettingsCategoryEntry(
            "LOOK & CHATS",
            Icons.AutoMirrored.Filled.Chat, "Chat History",
            "$sessionCount saved conversations • Clear or review",
            "conversation chat history clear export storage data", "settings_chat_data_card"
        ) { onNavigate(HeadingScreen.CHAT_DATA) },
        SettingsCategoryEntry(
            "LOOK & CHATS",
            Icons.Default.Memory, "Saved Memory",
            "$memoryCount facts saved locally • Edit or export",
            "memory room sqlite facts notes export", "settings_memory_card"
        ) { onNavigate(HeadingScreen.MEMORY) },
        SettingsCategoryEntry(
            "DEVICE & PC LINK",
            Icons.Default.Computer, "Desktop Connection",
            "Pair & verify live Windows or Ubuntu PC link",
            "desktop pairing ubuntu windows lan companion qr pin connect", "settings_desktop_pairing_card"
        ) { onNavigate(HeadingScreen.DESKTOP_CONNECTION) },
        SettingsCategoryEntry(
            "DEVICE & PC LINK",
            Icons.Default.Hub, "MCP Phone Link",
            if (mcpEnabled) "Active • Wi-Fi/USB link for Claude & Cursor" else "Off • Connect PC AI apps to your phone",
            "mcp hub claude cursor companion lan usb pairing", "settings_mcp_card"
        ) { onNavigate(HeadingScreen.MCP_HUB) },
        SettingsCategoryEntry(
            "DEVICE & PC LINK",
            Icons.Default.Build, "Tools & Custom Skills",
            "Automations, virtual cursor & custom workflows",
            "tools cursor virtual pointer skills workflows accessibility autoclicker saf", "settings_tools_hub_card"
        ) { onNavigate(HeadingScreen.TOOLS_HUB) },
        SettingsCategoryEntry(
            "DEVICE & PC LINK",
            Icons.Default.SettingsApplications, "Device Settings",
            "Virtual cursor, motion intensity & UI controls",
            "device settings cursor overlay motion telemetry theme", "settings_device_settings_card"
        ) { onNavigate(HeadingScreen.DEVICE_SETTINGS) },
        SettingsCategoryEntry(
            "DEVICE & PC LINK",
            Icons.Default.PermDeviceInformation, "Device & Battery",
            "Check RAM, storage, battery & internet speed",
            "device battery ram storage cpu hardware ping speed", "settings_device_card"
        ) { onNavigate(HeadingScreen.DEVICE_INTEL) },
        SettingsCategoryEntry(
            "PRIVACY & ABOUT",
            Icons.Default.Security, "Privacy & Security",
            "App lock, Keystore audit, host revoke & data wipe",
            "privacy security biometric lock keystore audit revoke wipe", "settings_privacy_security_card"
        ) { onNavigate(HeadingScreen.PRIVACY_SECURITY) },
        SettingsCategoryEntry(
            "PRIVACY & ABOUT",
            Icons.Default.Security, "Permissions & Privacy",
            "Mic, accessibility & app safety controls",
            "permissions privacy security mic accessibility screen capture", "settings_permissions_card"
        ) { onNavigate(HeadingScreen.PERMISSIONS) },
        SettingsCategoryEntry(
            "PRIVACY & ABOUT",
            Icons.Default.Visibility, "Screen Awareness",
            "Let HEADING see your screen only when you start it",
            "screen awareness mediaprojection share vision", "settings_screen_awareness_card"
        ) { onNavigate(HeadingScreen.SCREEN_AWARENESS) },
        SettingsCategoryEntry(
            "PRIVACY & ABOUT",
            Icons.Default.Notifications, "Notifications",
            if (notificationsGranted) "Active • Background alerts enabled" else "Tap to allow background alerts",
            "notifications alerts updates status", "settings_notifications_card"
        ) { onNavigate(HeadingScreen.NOTIFICATIONS) },
        SettingsCategoryEntry(
            "PRIVACY & ABOUT",
            Icons.Default.MonitorHeart, "Diagnostics",
            "Check app health & share a safe support report",
            "diagnostics logs crash health redacted report", "settings_diagnostics_card"
        ) { onNavigate(HeadingScreen.DIAGNOSTICS) },
        SettingsCategoryEntry(
            "PRIVACY & ABOUT",
            Icons.Default.Info, "About HEADING AI",
            "Version, developer credits & licenses",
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
            } else if (q.isNotEmpty()) {
                filtered.forEach { cat ->
                    SettingsRowCard(icon = cat.icon, title = cat.title, subtitle = cat.subtitle, testTag = cat.testTag, onClick = cat.onClick)
                }
            } else {
                var currentSection = ""
                filtered.forEach { cat ->
                    if (cat.section != currentSection) {
                        currentSection = cat.section
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp, start = 4.dp, end = 4.dp)
                        ) {
                            Text(
                                text = currentSection,
                                color = HeadingColors.CyanBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(1.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                HeadingColors.CyanGlow.copy(alpha = 0.55f),
                                                HeadingColors.CyanCore.copy(alpha = 0.10f)
                                            )
                                        )
                                    )
                            )
                        }
                    }
                    SettingsRowCard(icon = cat.icon, title = cat.title, subtitle = cat.subtitle, testTag = cat.testTag, onClick = cat.onClick)
                }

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
