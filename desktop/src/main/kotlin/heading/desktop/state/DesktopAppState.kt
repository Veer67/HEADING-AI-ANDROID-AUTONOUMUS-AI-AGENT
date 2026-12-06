package heading.desktop.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import heading.desktop.network.DesktopAiClient
import heading.desktop.network.DesktopPhoneClient
import heading.desktop.network.ElevenLabsCreditSnapshot
import heading.desktop.network.ElevenLabsVoiceInfo
import heading.desktop.network.PhoneHealthInfo
import heading.desktop.network.PhoneMcpTool
import heading.desktop.storage.DesktopChatTurn
import heading.desktop.storage.DesktopSettings
import heading.desktop.storage.DesktopStorage
import heading.desktop.storage.DesktopWorkspaceFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class DesktopScreen(val title: String) {
    HOME("Home"),
    CHAT("Chat"),
    VOICE("Voice & Credits"),
    WORKSPACE("Workspace"),
    PHONE_LINK("Phone Link"),
    SETTINGS("Settings")
}

enum class OrbMode(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    OFFLINE("Offline Mode"),
    ERROR("Attention")
}

data class LaptopTelemetry(
    val osName: String,
    val arch: String,
    val cpuCores: Int,
    val usedHeapMb: Long,
    val maxHeapMb: Long
)

class DesktopAppState(
    val storage: DesktopStorage = DesktopStorage(),
    val aiClient: DesktopAiClient = DesktopAiClient(),
    val phoneClient: DesktopPhoneClient = DesktopPhoneClient()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    var settings by mutableStateOf(storage.loadSettings())
        private set
    var currentScreen by mutableStateOf(DesktopScreen.HOME)
    var orbMode by mutableStateOf(if (settings.onlineMode) OrbMode.IDLE else OrbMode.OFFLINE)
        private set
    var chatTurns by mutableStateOf(storage.loadChats())
        private set
    var isSending by mutableStateOf(false)
        private set
    var bannerMessage by mutableStateOf<String?>(null)
        private set
    var workspaceFiles by mutableStateOf(storage.listWorkspaceFiles(settings.workspaceDir))
        private set
    var selectedFileContent by mutableStateOf("")
        private set
    var selectedFileName by mutableStateOf("")
        private set
    var elevenLabsCredits by mutableStateOf<ElevenLabsCreditSnapshot?>(null)
        private set
    var elevenLabsVoiceInfo by mutableStateOf<ElevenLabsVoiceInfo?>(null)
        private set
    var lastCharsBilled by mutableStateOf(0)
        private set
    var lastAudioSavedPath by mutableStateOf<String?>(null)
        private set
    var phoneHealth by mutableStateOf<PhoneHealthInfo?>(null)
        private set
    var phoneTools by mutableStateOf<List<PhoneMcpTool>>(emptyList())
        private set
    var phoneLog by mutableStateOf<List<String>>(emptyList())
        private set
    var isPhoneBusy by mutableStateOf(false)
        private set

    fun readTelemetry(): LaptopTelemetry {
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val max = rt.maxMemory() / (1024L * 1024L)
        return LaptopTelemetry(
            osName = System.getProperty("os.name").orEmpty(),
            arch = System.getProperty("os.arch").orEmpty(),
            cpuCores = rt.availableProcessors(),
            usedHeapMb = used,
            maxHeapMb = max
        )
    }

    fun showToast(message: String) {
        bannerMessage = message
    }

    fun dismissToast() {
        bannerMessage = null
    }

    fun updateSettings(transform: (DesktopSettings) -> DesktopSettings, toast: String? = null) {
        val updated = transform(settings)
        storage.saveSettings(updated)
        settings = updated
        orbMode = if (updated.onlineMode) OrbMode.IDLE else OrbMode.OFFLINE
        workspaceFiles = storage.listWorkspaceFiles(updated.workspaceDir)
        if (toast != null) showToast(toast)
    }

    fun toggleOnlineMode() {
        val next = !settings.onlineMode
        updateSettings(
            transform = { it.copy(onlineMode = next) },
            toast = if (next) "Switched to Online AI mode" else "Switched to Offline Local Ollama mode"
        )
    }

    fun newChat() {
        chatTurns = emptyList()
        storage.saveChats(emptyList())
        showToast("Started a fresh conversation")
    }

    fun sendChatMessage(input: String) {
        val clean = input.trim()
        if (clean.isEmpty() || isSending) return
        val userTurn = DesktopChatTurn(
            id = UUID.randomUUID().toString(),
            role = "user",
            text = clean,
            provider = "user",
            timestampMs = System.currentTimeMillis()
        )
        val priorHistory = chatTurns.map { it.role to it.text }
        chatTurns = chatTurns + userTurn
        storage.saveChats(chatTurns)
        isSending = true
        orbMode = OrbMode.THINKING
        val usedProvider = if (settings.onlineMode) settings.activeProviderId else "ollama"

        scope.launch {
            val res = aiClient.sendPrompt(settings, clean, priorHistory)
            res.fold(
                onSuccess = { reply ->
                    val aiTurn = DesktopChatTurn(
                        id = UUID.randomUUID().toString(),
                        role = "assistant",
                        text = reply,
                        provider = usedProvider,
                        timestampMs = System.currentTimeMillis()
                    )
                    chatTurns = chatTurns + aiTurn
                    storage.saveChats(chatTurns)
                    isSending = false
                    orbMode = if (settings.onlineMode) OrbMode.IDLE else OrbMode.OFFLINE
                },
                onFailure = { err ->
                    isSending = false
                    orbMode = OrbMode.ERROR
                    showToast(err.message ?: "Request failed")
                }
            )
        }
    }

    fun refreshElevenLabsCredits() {
        scope.launch {
            val res = aiClient.fetchElevenLabsCredits(settings.elevenLabsApiKey)
            res.fold(
                onSuccess = { snap ->
                    elevenLabsCredits = snap
                    showToast("Credits: ${snap.remaining} / ${snap.limit} remaining (${snap.tier})")
                },
                onFailure = { err -> showToast(err.message ?: "Unable to fetch ElevenLabs credits") }
            )
        }
    }

    fun lookupElevenLabsVoice(voiceId: String) {
        updateSettings({ it.copy(elevenLabsVoiceId = voiceId.trim()) })
        scope.launch {
            val res = aiClient.lookupElevenLabsVoice(settings.elevenLabsApiKey, voiceId)
            res.fold(
                onSuccess = { info ->
                    elevenLabsVoiceInfo = info
                    showToast("Voice applied: ${info.name} (${info.category})")
                },
                onFailure = { err -> showToast(err.message ?: "Voice lookup failed") }
            )
        }
    }

    fun synthesizeElevenLabsClip(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val cached = elevenLabsCredits
        if (cached != null && cached.limit > 0 && cached.remaining <= 0) {
            showToast("ElevenLabs credits exhausted (0 remaining). Using free local speech instead.")
            speakFreeLocally(clean)
            return
        }
        orbMode = OrbMode.SPEAKING
        scope.launch {
            val outFile = File(storage.audioCacheDir, "heading_tts_${System.currentTimeMillis()}.mp3")
            val res = aiClient.synthesizeElevenLabsMp3(
                apiKey = settings.elevenLabsApiKey,
                voiceId = settings.elevenLabsVoiceId,
                modelId = settings.elevenLabsModelId,
                text = clean,
                outputFile = outFile
            )
            res.fold(
                onSuccess = { saved ->
                    lastCharsBilled = clean.take(2000).length
                    lastAudioSavedPath = saved.absolutePath
                    orbMode = if (settings.onlineMode) OrbMode.IDLE else OrbMode.OFFLINE
                    showToast("Generated MP3 (-$lastCharsBilled credits): ${saved.name}")
                    refreshElevenLabsCredits()
                },
                onFailure = { err ->
                    orbMode = OrbMode.ERROR
                    showToast(err.message ?: "ElevenLabs synthesis failed")
                }
            )
        }
    }

    fun speakFreeLocally(text: String) {
        orbMode = OrbMode.SPEAKING
        scope.launch {
            val res = aiClient.speakFreeLocalSystem(text)
            orbMode = if (settings.onlineMode) OrbMode.IDLE else OrbMode.OFFLINE
            res.fold(
                onSuccess = { showToast(it) },
                onFailure = { showToast(it.message ?: "Local speech unavailable") }
            )
        }
    }

    fun refreshWorkspace() {
        workspaceFiles = storage.listWorkspaceFiles(settings.workspaceDir)
    }

    fun openWorkspaceFile(fileName: String) {
        storage.readWorkspaceText(settings.workspaceDir, fileName).fold(
            onSuccess = { text ->
                selectedFileName = fileName
                selectedFileContent = text
            },
            onFailure = { err -> showToast(err.message ?: "Unable to read file") }
        )
    }

    fun saveWorkspaceFile(fileName: String, content: String) {
        storage.writeWorkspaceText(settings.workspaceDir, fileName, content).fold(
            onSuccess = { saved ->
                selectedFileName = saved.name
                selectedFileContent = content
                refreshWorkspace()
                showToast("Saved ${saved.name} to workspace")
            },
            onFailure = { err -> showToast(err.message ?: "Save failed") }
        )
    }

    private fun appendPhoneLog(line: String) {
        phoneLog = (listOf(line) + phoneLog).take(30)
    }

    fun probePairedPhone(customUrl: String? = null) {
        val target = customUrl?.trim()?.ifBlank { settings.pairedPhoneUrl } ?: settings.pairedPhoneUrl
        if (target.isBlank()) {
            showToast("Enter your Android phone URL or heading-pair:// URI first")
            return
        }
        isPhoneBusy = true
        scope.launch {
            val res = phoneClient.probeHealth(target)
            isPhoneBusy = false
            res.fold(
                onSuccess = { info ->
                    phoneHealth = info
                    appendPhoneLog("HEALTH OK • ${info.serverName} (port ${info.port}, running=${info.serverRunning})")
                    showToast("Phone MCP Server reachable (${info.status})")
                },
                onFailure = { err ->
                    phoneHealth = null
                    appendPhoneLog("HEALTH ERR • ${err.message}")
                    showToast(err.message ?: "Unable to reach Android phone")
                }
            )
        }
    }

    fun pairAndroidPhone(urlOrUri: String, pinOverride: String, clientName: String = "HEADING Desktop") {
        val parsed = phoneClient.parsePairingInput(urlOrUri)
        val resolvedUrl = parsed?.url ?: phoneClient.normalizeBaseUrl(urlOrUri).orEmpty()
        val resolvedPin = pinOverride.trim().ifBlank { parsed?.pin.orEmpty() }
        if (resolvedUrl.isBlank()) {
            showToast("Provide a valid phone URL (e.g. http://192.168.1.50:8765) or heading-pair:// URI")
            return
        }
        isPhoneBusy = true
        scope.launch {
            val pairRes = phoneClient.pairWithPin(resolvedUrl, resolvedPin, clientName)
            pairRes.fold(
                onSuccess = { paired ->
                    updateSettings(
                        transform = {
                            it.copy(
                                pairedPhoneUrl = resolvedUrl,
                                pairedPhoneClientId = paired.clientId,
                                pairedPhoneToken = paired.token
                            )
                        },
                        toast = "Paired with Android phone (${paired.clientId})"
                    )
                    appendPhoneLog("PAIRED • $resolvedUrl as ${paired.clientName} (${paired.scopes.size} scopes)")
                    val health = phoneClient.probeHealth(resolvedUrl).getOrNull()
                    if (health != null) phoneHealth = health
                    val tools = phoneClient.listTools(resolvedUrl, paired.token, paired.clientId).getOrNull()
                    if (tools != null) phoneTools = tools
                    isPhoneBusy = false
                },
                onFailure = { err ->
                    isPhoneBusy = false
                    appendPhoneLog("PAIR ERR • ${err.message}")
                    showToast(err.message ?: "Pairing failed")
                }
            )
        }
    }

    fun refreshPhoneTools() {
        val url = settings.pairedPhoneUrl
        val token = settings.pairedPhoneToken
        if (url.isBlank() || token.isBlank()) {
            showToast("Pair your Android phone first")
            return
        }
        isPhoneBusy = true
        scope.launch {
            val res = phoneClient.listTools(url, token, settings.pairedPhoneClientId)
            isPhoneBusy = false
            res.fold(
                onSuccess = { list ->
                    phoneTools = list
                    appendPhoneLog("TOOLS/LIST • Loaded ${list.size} granted tools")
                    showToast("Loaded ${list.size} Android MCP tools")
                },
                onFailure = { err ->
                    appendPhoneLog("TOOLS/LIST ERR • ${err.message}")
                    showToast(err.message ?: "Failed to list phone tools")
                }
            )
        }
    }

    fun invokePhoneTool(toolName: String, rawArgsJson: String = "{}") {
        val url = settings.pairedPhoneUrl
        val token = settings.pairedPhoneToken
        if (url.isBlank() || token.isBlank()) {
            showToast("Pair your Android phone first")
            return
        }
        isPhoneBusy = true
        scope.launch {
            val res = phoneClient.callTool(url, token, settings.pairedPhoneClientId, toolName, rawArgsJson)
            isPhoneBusy = false
            res.fold(
                onSuccess = { call ->
                    appendPhoneLog("[${call.status.uppercase()}] ${call.tool} (${call.riskTier}) -> ${call.output.take(400)}")
                    if (call.error.isNotBlank()) {
                        showToast("${call.tool}: ${call.error}")
                    } else {
                        showToast("${call.tool} executed (${call.riskTier})")
                    }
                },
                onFailure = { err ->
                    appendPhoneLog("[BLOCKED/ERR] $toolName -> ${err.message}")
                    showToast(err.message ?: "Tool execution failed")
                }
            )
        }
    }

    fun disconnectPhone() {
        phoneHealth = null
        phoneTools = emptyList()
        updateSettings(
            transform = {
                it.copy(
                    pairedPhoneUrl = "",
                    pairedPhoneClientId = "",
                    pairedPhoneToken = ""
                )
            },
            toast = "Cleared paired Android phone session"
        )
        appendPhoneLog("DISCONNECTED • Local phone pairing cleared")
    }
}
