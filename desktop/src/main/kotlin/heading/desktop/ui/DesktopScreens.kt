package heading.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.desktop.state.DesktopAppState
import heading.desktop.state.DesktopScreen
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopHomeView(state: DesktopAppState) {
    val telemetry = remember(state.currentScreen, state.chatTurns.size) { state.readTelemetry() }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DesktopHeaderRow(
            title = "Welcome back, ${state.settings.userName.ifBlank { "Veer" }}",
            subtitle = "Unified Online & Offline Desktop AI Runtime • Ctrl+1..6 to switch tabs",
            trailing = {
                Button(
                    onClick = { state.toggleOnlineMode() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.settings.onlineMode) HeadingDesktopColors.NeonCyan else HeadingDesktopColors.WarningGold
                    )
                ) {
                    Text(
                        if (state.settings.onlineMode) "Online Mode" else "Offline Ollama",
                        color = HeadingDesktopColors.VoidBg,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )

        HudPanel(borderColor = HeadingDesktopColors.NeonCyan.copy(alpha = 0.55f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                HeadingDesktopOrb(mode = state.orbMode, reducedMotion = state.settings.reducedMotion)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("HEADING Assistant Core", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        text = if (state.settings.onlineMode) {
                            "Active Provider: ${state.settings.activeProviderId.uppercase()} (${state.settings.activeModelId})"
                        } else {
                            "Offline Engine: Ollama @ ${state.settings.ollamaBaseUrl} (${state.settings.ollamaModel})"
                        },
                        color = HeadingDesktopColors.TextPrimary,
                        fontSize = 13.sp
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { state.currentScreen = DesktopScreen.CHAT }) {
                            Text("Open Chat", color = HeadingDesktopColors.NeonCyan)
                        }
                        OutlinedButton(onClick = { state.currentScreen = DesktopScreen.VOICE }) {
                            Text("Voice & Credits", color = HeadingDesktopColors.NeonCyan)
                        }
                        OutlinedButton(onClick = { state.currentScreen = DesktopScreen.WORKSPACE }) {
                            Text("Workspace Files", color = HeadingDesktopColors.NeonCyan)
                        }
                        OutlinedButton(onClick = { state.currentScreen = DesktopScreen.PHONE_LINK }) {
                            Text("Pair Android Phone", color = HeadingDesktopColors.SoftBlue)
                        }
                    }
                }
            }
        }

        HudPanel {
            Text("Lightweight Laptop Telemetry", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                text = "OS: ${telemetry.osName} (${telemetry.arch}) • CPU Cores: ${telemetry.cpuCores} • RAM Used: ${telemetry.usedHeapMb} MB / ${telemetry.maxHeapMb} MB cap",
                color = HeadingDesktopColors.TextMuted,
                fontSize = 12.sp
            )
            Text(
                text = "Workspace Jail: ${state.settings.workspaceDir}",
                color = HeadingDesktopColors.TextMuted,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun DesktopChatView(state: DesktopAppState) {
    var draft by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DesktopHeaderRow(
            title = "Unified AI Chat",
            subtitle = if (state.settings.onlineMode) {
                "${state.settings.activeProviderId.uppercase()} • ${state.settings.activeModelId}"
            } else {
                "Offline Ollama • ${state.settings.ollamaModel}"
            },
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val dialog = FileDialog(null as Frame?, "Export Chat Transcript", FileDialog.SAVE).apply {
                            file = "heading_chat_export.txt"
                            isVisible = true
                        }
                        val dir = dialog.directory
                        val name = dialog.file
                        if (dir != null && name != null) {
                            val content = state.chatTurns.joinToString("\n\n") { "[${it.role.uppercase()}] ${it.text}" }
                            File(dir, name).writeText(content, Charsets.UTF_8)
                            state.showToast("Exported chat to $name")
                        }
                    }) {
                        Text("Save As...", color = HeadingDesktopColors.NeonCyan)
                    }
                    OutlinedButton(onClick = { state.newChat() }) {
                        Text("New Chat (Ctrl+N)", color = HeadingDesktopColors.NeonCyan)
                    }
                }
            }
        )

        HudPanel(modifier = Modifier.weight(1f)) {
            if (state.chatTurns.isEmpty()) {
                Text(
                    "Ask HEADING anything. Uses your saved Gemini/OpenRouter key online, or local Ollama when Offline Mode is active.",
                    color = HeadingDesktopColors.TextMuted,
                    fontSize = 13.sp
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.chatTurns, key = { it.id }) { turn ->
                        val isUser = turn.role == "user"
                        HudPanel(
                            borderColor = if (isUser) HeadingDesktopColors.NeonCyan else HeadingDesktopColors.BorderCyan,
                            padding = 10.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (isUser) state.settings.userName.ifBlank { "You" } else "HEADING (${turn.provider})",
                                    color = if (isUser) HeadingDesktopColors.NeonCyan else HeadingDesktopColors.SuccessGreen,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!isUser) {
                                    OutlinedButton(onClick = { state.speakFreeLocally(turn.text) }) {
                                        Text("Speak Free", fontSize = 10.sp, color = HeadingDesktopColors.SoftBlue)
                                    }
                                }
                            }
                            Text(turn.text, color = HeadingDesktopColors.TextPrimary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("Message HEADING (Ctrl+Enter to send)") },
                modifier = Modifier
                    .weight(1f)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter && ev.isCtrlPressed && !state.isSending) {
                            val msg = draft
                            draft = ""
                            state.sendChatMessage(msg)
                            true
                        } else false
                    }
            )
            Button(
                enabled = draft.isNotBlank() && !state.isSending,
                onClick = {
                    val msg = draft
                    draft = ""
                    state.sendChatMessage(msg)
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeadingDesktopColors.NeonCyan)
            ) {
                Text(if (state.isSending) "Sending..." else "Send", color = HeadingDesktopColors.VoidBg, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopVoiceCreditsView(state: DesktopAppState) {
    var apiKeyDraft by remember { mutableStateOf("") }
    var voiceIdDraft by remember(state.settings.elevenLabsVoiceId) { mutableStateOf(state.settings.elevenLabsVoiceId) }
    var speechTestDraft by remember { mutableStateOf("Hello ${state.settings.userName}, HEADING Desktop voice credits are active.") }
    val snap = state.elevenLabsCredits

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DesktopHeaderRow(
            title = "Voice & ElevenLabs Credits",
            subtitle = "Manage ElevenLabs BYOK API Key, credit meter, Voice ID, and 0-credit Linux speech"
        )

        HudPanel {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("ElevenLabs API Key & Credits", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                StatusPill(
                    text = if (snap != null) "${snap.remaining} / ${snap.limit} Left" else state.storage.maskKey(state.settings.elevenLabsApiKey),
                    accent = if (snap != null && snap.remaining == 0) HeadingDesktopColors.ErrorRed else HeadingDesktopColors.SuccessGreen
                )
            }
            OutlinedTextField(
                value = apiKeyDraft,
                onValueChange = { apiKeyDraft = it },
                label = { Text("Paste ElevenLabs API Key (sk_...)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = apiKeyDraft.isNotBlank(),
                    onClick = {
                        state.updateSettings({ it.copy(elevenLabsApiKey = apiKeyDraft.trim()) }, "Saved ElevenLabs API key")
                        apiKeyDraft = ""
                        state.refreshElevenLabsCredits()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingDesktopColors.NeonCyan)
                ) {
                    Text("Save Key & Check Credits", color = HeadingDesktopColors.VoidBg, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { state.refreshElevenLabsCredits() }) {
                    Text("Refresh Credits", color = HeadingDesktopColors.NeonCyan)
                }
            }
            if (snap != null) {
                LinearProgressIndicator(
                    progress = { snap.usageFraction },
                    color = if (snap.remaining == 0) HeadingDesktopColors.ErrorRed else HeadingDesktopColors.SuccessGreen,
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )
                Text(
                    "Tier: ${snap.tier} • ${snap.remaining} remaining of ${snap.limit} credits${if (state.lastCharsBilled > 0) " • Last clip: -${state.lastCharsBilled}" else ""}",
                    color = HeadingDesktopColors.TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        HudPanel {
            Text("Voice ID & Synthesis", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            OutlinedTextField(
                value = voiceIdDraft,
                onValueChange = { voiceIdDraft = it },
                label = { Text("ElevenLabs Voice ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("eleven_flash_v2_5" to "Flash v2.5", "eleven_multilingual_v2" to "Multilingual v2").forEach { (id, label) ->
                    FilterChip(
                        selected = state.settings.elevenLabsModelId == id,
                        onClick = { state.updateSettings({ it.copy(elevenLabsModelId = id) }) },
                        label = { Text(label) }
                    )
                }
            }
            state.elevenLabsVoiceInfo?.let { info ->
                Text("Loaded Voice: ${info.name} (${info.category}) • Preview URL: ${info.previewUrl.ifBlank { "N/A" }}", color = HeadingDesktopColors.SuccessGreen, fontSize = 12.sp)
            }
            OutlinedTextField(
                value = speechTestDraft,
                onValueChange = { speechTestDraft = it },
                label = { Text("Speech Text") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { state.lookupElevenLabsVoice(voiceIdDraft) }) {
                    Text("Lookup & Apply Voice", color = HeadingDesktopColors.NeonCyan)
                }
                Button(
                    onClick = { state.synthesizeElevenLabsClip(speechTestDraft) },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingDesktopColors.NeonCyan)
                ) {
                    Text("Generate MP3 (-Credits)", color = HeadingDesktopColors.VoidBg, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { state.speakFreeLocally(speechTestDraft) }) {
                    Text("Speak Free (0 Credits)", color = HeadingDesktopColors.SuccessGreen)
                }
            }
            state.lastAudioSavedPath?.let { path ->
                Text("Saved MP3: $path", color = HeadingDesktopColors.TextMuted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun DesktopWorkspaceView(state: DesktopAppState) {
    var fileNameDraft by remember(state.selectedFileName) { mutableStateOf(state.selectedFileName.ifBlank { "notes.md" }) }
    var contentDraft by remember(state.selectedFileContent) { mutableStateOf(state.selectedFileContent) }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DesktopHeaderRow(
            title = "Linux / Desktop Workspace",
            subtitle = "Jailed folder: ${state.settings.workspaceDir}",
            trailing = {
                OutlinedButton(onClick = { state.refreshWorkspace() }) {
                    Text("Refresh", color = HeadingDesktopColors.NeonCyan)
                }
            }
        )

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HudPanel(modifier = Modifier.width(260.dp)) {
                Text("Files (${state.workspaceFiles.size})", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.workspaceFiles, key = { it.name }) { entry ->
                        OutlinedButton(
                            onClick = { if (!entry.isDirectory) state.openWorkspaceFile(entry.name) },
                            border = BorderStroke(1.dp, HeadingDesktopColors.BorderCyan),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (entry.isDirectory) "[DIR] ${entry.name}" else "${entry.name} (${entry.sizeBytes}B)",
                                color = HeadingDesktopColors.TextPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            HudPanel(modifier = Modifier.weight(1f)) {
                OutlinedTextField(
                    value = fileNameDraft,
                    onValueChange = { fileNameDraft = it },
                    label = { Text("Relative Filename") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contentDraft,
                    onValueChange = { contentDraft = it },
                    label = { Text("File Content") },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                Button(
                    onClick = { state.saveWorkspaceFile(fileNameDraft, contentDraft) },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingDesktopColors.NeonCyan)
                ) {
                    Text("Save File Safely", color = HeadingDesktopColors.VoidBg, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopSettingsView(state: DesktopAppState) {
    var userName by remember(state.settings.userName) { mutableStateOf(state.settings.userName) }
    var geminiKey by remember { mutableStateOf("") }
    var openRouterKey by remember { mutableStateOf("") }
    var modelId by remember(state.settings.activeModelId) { mutableStateOf(state.settings.activeModelId) }
    var ollamaUrl by remember(state.settings.ollamaBaseUrl) { mutableStateOf(state.settings.ollamaBaseUrl) }
    var ollamaModel by remember(state.settings.ollamaModel) { mutableStateOf(state.settings.ollamaModel) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DesktopHeaderRow(
            title = "Settings & Providers",
            subtitle = "Stored locally via cross-platform JVM Preferences (no Android runtime required)"
        )

        HudPanel {
            Text("Profile & Performance", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = userName, onValueChange = { userName = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Low-Power Laptop Mode (Reduced Motion)", color = HeadingDesktopColors.TextPrimary, fontSize = 13.sp)
                    Text("Disables continuous orb animations to reduce CPU/battery usage", color = HeadingDesktopColors.TextMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = state.settings.reducedMotion,
                    onCheckedChange = { checked -> state.updateSettings({ it.copy(reducedMotion = checked) }) }
                )
            }
        }

        HudPanel {
            Text("Online AI Provider & Keys", color = HeadingDesktopColors.NeonCyan, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("gemini" to "Google Gemini", "openrouter" to "OpenRouter", "ollama" to "Local Ollama").forEach { (id, label) ->
                    FilterChip(
                        selected = state.settings.activeProviderId == id,
                        onClick = {
                            val defaultModel = when (id) {
                                "openrouter" -> "google/gemini-2.5-flash"
                                "ollama" -> state.settings.ollamaModel
                                else -> "gemini-2.5-flash"
                            }
                            modelId = defaultModel
                            state.updateSettings({ it.copy(activeProviderId = id, activeModelId = defaultModel) })
                        },
                        label = { Text(label) }
                    )
                }
            }
            OutlinedTextField(value = modelId, onValueChange = { modelId = it }, label = { Text("Active Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = geminiKey,
                onValueChange = { geminiKey = it },
                label = { Text("Gemini API Key (${state.storage.maskKey(state.settings.geminiApiKey)})") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = openRouterKey,
                onValueChange = { openRouterKey = it },
                label = { Text("OpenRouter API Key (${state.storage.maskKey(state.settings.openRouterApiKey)})") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(value = ollamaUrl, onValueChange = { ollamaUrl = it }, label = { Text("Offline Ollama URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = ollamaModel, onValueChange = { ollamaModel = it }, label = { Text("Offline Ollama Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    state.updateSettings(
                        transform = { cur ->
                            cur.copy(
                                userName = userName.trim().ifBlank { "Veer" },
                                activeModelId = modelId.trim().ifBlank { cur.activeModelId },
                                geminiApiKey = if (geminiKey.isNotBlank()) geminiKey.trim() else cur.geminiApiKey,
                                openRouterApiKey = if (openRouterKey.isNotBlank()) openRouterKey.trim() else cur.openRouterApiKey,
                                ollamaBaseUrl = ollamaUrl.trim().ifBlank { cur.ollamaBaseUrl },
                                ollamaModel = ollamaModel.trim().ifBlank { cur.ollamaModel }
                            )
                        },
                        toast = "Desktop settings saved"
                    )
                    geminiKey = ""
                    openRouterKey = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeadingDesktopColors.NeonCyan)
            ) {
                Text("Save Settings", color = HeadingDesktopColors.VoidBg, fontWeight = FontWeight.Bold)
            }
        }
    }
}
