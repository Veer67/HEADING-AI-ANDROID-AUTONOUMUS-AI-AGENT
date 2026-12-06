package heading.desktop.storage

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.prefs.Preferences

data class DesktopSettings(
    val userName: String = "Veer",
    val activeProviderId: String = "gemini",
    val activeModelId: String = "gemini-2.5-flash",
    val geminiApiKey: String = "",
    val openRouterApiKey: String = "",
    val elevenLabsApiKey: String = "",
    val elevenLabsVoiceId: String = "21m00Tcm4TlvDq8ikWAM",
    val elevenLabsModelId: String = "eleven_flash_v2_5",
    val ollamaBaseUrl: String = "http://127.0.0.1:11434",
    val ollamaModel: String = "qwen2.5:1.5b",
    val onlineMode: Boolean = true,
    val reducedMotion: Boolean = false,
    val workspaceDir: String = defaultWorkspacePath(),
    val pairedPhoneUrl: String = "",
    val pairedPhoneClientId: String = "",
    val pairedPhoneToken: String = ""
) {
    companion object {
        fun defaultWorkspacePath(): String =
            File(System.getProperty("user.home"), "HeadingWorkspace").absolutePath
    }
}

data class DesktopChatTurn(
    val id: String,
    val role: String,
    val text: String,
    val provider: String,
    val timestampMs: Long
)

data class DesktopWorkspaceFile(
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isDirectory: Boolean
)

/**
 * Cross-platform Linux/Windows/macOS persistence built on java.util.prefs.Preferences and java.io.File.
 * Replaces Android SharedPreferences, DataStore, and Room for lightweight desktop execution.
 */
class DesktopStorage(
    private val prefs: Preferences = Preferences.userNodeForPackage(DesktopStorage::class.java),
    private val appDataDir: File = File(System.getProperty("user.home"), ".heading-ai")
) {
    private val chatsFile: File
        get() = File(appDataDir, "chat_history.json")

    val audioCacheDir: File
        get() = File(appDataDir, "audio").apply {
            mkdirs()
            restrictOwnerOnly(this, isDirectory = true)
        }

    init {
        appDataDir.mkdirs()
        restrictOwnerOnly(appDataDir, isDirectory = true)
    }

    private fun restrictOwnerOnly(target: File, isDirectory: Boolean) {
        runCatching {
            val perms = if (isDirectory) "rwx------" else "rw-------"
            Files.setPosixFilePermissions(target.toPath(), PosixFilePermissions.fromString(perms))
        }
    }

    fun loadSettings(): DesktopSettings {
        val ws = prefs.get("workspace_dir", DesktopSettings.defaultWorkspacePath())
            .ifBlank { DesktopSettings.defaultWorkspacePath() }
        File(ws).mkdirs()
        return DesktopSettings(
            userName = prefs.get("user_name", "Veer"),
            activeProviderId = prefs.get("active_provider_id", "gemini"),
            activeModelId = prefs.get("active_model_id", "gemini-2.5-flash"),
            geminiApiKey = prefs.get("gemini_api_key", ""),
            openRouterApiKey = prefs.get("openrouter_api_key", ""),
            elevenLabsApiKey = prefs.get("elevenlabs_api_key", ""),
            elevenLabsVoiceId = prefs.get("elevenlabs_voice_id", "21m00Tcm4TlvDq8ikWAM"),
            elevenLabsModelId = prefs.get("elevenlabs_model_id", "eleven_flash_v2_5"),
            ollamaBaseUrl = prefs.get("ollama_base_url", "http://127.0.0.1:11434"),
            ollamaModel = prefs.get("ollama_model", "qwen2.5:1.5b"),
            onlineMode = prefs.getBoolean("online_mode", true),
            reducedMotion = prefs.getBoolean("reduced_motion", false),
            workspaceDir = ws,
            pairedPhoneUrl = prefs.get("paired_phone_url", ""),
            pairedPhoneClientId = prefs.get("paired_phone_client_id", ""),
            pairedPhoneToken = prefs.get("paired_phone_token", "")
        )
    }

    fun saveSettings(settings: DesktopSettings) {
        prefs.put("user_name", settings.userName.trim())
        prefs.put("active_provider_id", settings.activeProviderId.trim())
        prefs.put("active_model_id", settings.activeModelId.trim())
        prefs.put("gemini_api_key", settings.geminiApiKey.trim())
        prefs.put("openrouter_api_key", settings.openRouterApiKey.trim())
        prefs.put("elevenlabs_api_key", settings.elevenLabsApiKey.trim())
        prefs.put("elevenlabs_voice_id", settings.elevenLabsVoiceId.trim())
        prefs.put("elevenlabs_model_id", settings.elevenLabsModelId.trim())
        prefs.put("ollama_base_url", settings.ollamaBaseUrl.trim())
        prefs.put("ollama_model", settings.ollamaModel.trim())
        prefs.putBoolean("online_mode", settings.onlineMode)
        prefs.putBoolean("reduced_motion", settings.reducedMotion)
        prefs.put("workspace_dir", settings.workspaceDir.trim())
        prefs.put("paired_phone_url", settings.pairedPhoneUrl.trim())
        prefs.put("paired_phone_client_id", settings.pairedPhoneClientId.trim())
        prefs.put("paired_phone_token", settings.pairedPhoneToken.trim())
        prefs.flush()
    }

    fun loadChats(): List<DesktopChatTurn> {
        if (!chatsFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(chatsFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        DesktopChatTurn(
                            id = obj.optString("id"),
                            role = obj.optString("role"),
                            text = obj.optString("text"),
                            provider = obj.optString("provider"),
                            timestampMs = obj.optLong("timestampMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveChats(turns: List<DesktopChatTurn>) {
        appDataDir.mkdirs()
        val arr = JSONArray()
        turns.takeLast(200).forEach { turn ->
            arr.put(JSONObject().apply {
                put("id", turn.id)
                put("role", turn.role)
                put("text", turn.text)
                put("provider", turn.provider)
                put("timestampMs", turn.timestampMs)
            })
        }
        chatsFile.writeText(arr.toString(2), Charsets.UTF_8)
        restrictOwnerOnly(chatsFile, isDirectory = false)
    }

    fun listWorkspaceFiles(workspacePath: String): List<DesktopWorkspaceFile> {
        val root = File(workspacePath).apply { mkdirs() }
        val entries = root.listFiles() ?: return emptyList()
        return entries
            .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
            .map { file ->
                DesktopWorkspaceFile(
                    name = file.name,
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    lastModifiedMs = file.lastModified(),
                    isDirectory = file.isDirectory
                )
            }
    }

    fun resolveSafeWorkspaceFile(workspacePath: String, relativeName: String): Result<File> {
        val cleanName = relativeName.trim().removePrefix("/")
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("File name cannot be blank"))
        }
        val rootCanonical = File(workspacePath).apply { mkdirs() }.canonicalFile
        val targetCanonical = File(rootCanonical, cleanName).canonicalFile
        val rootPrefix = rootCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        if (targetCanonical.path != rootCanonical.path && !targetCanonical.path.startsWith(rootPrefix)) {
            return Result.failure(SecurityException("Path escapes workspace jail: $relativeName"))
        }
        return Result.success(targetCanonical)
    }

    fun writeWorkspaceText(workspacePath: String, relativeName: String, content: String): Result<File> {
        val safe = resolveSafeWorkspaceFile(workspacePath, relativeName).getOrElse { return Result.failure(it) }
        safe.parentFile?.mkdirs()
        safe.writeText(content, Charsets.UTF_8)
        return Result.success(safe)
    }

    fun readWorkspaceText(workspacePath: String, relativeName: String): Result<String> {
        val safe = resolveSafeWorkspaceFile(workspacePath, relativeName).getOrElse { return Result.failure(it) }
        if (!safe.exists() || !safe.isFile) {
            return Result.failure(IllegalArgumentException("File not found: $relativeName"))
        }
        return Result.success(safe.readText(Charsets.UTF_8).take(120_000))
    }

    fun maskKey(raw: String): String {
        val clean = raw.trim()
        if (clean.isBlank()) return "Not configured"
        return if (clean.length <= 8) "****" else "${clean.take(4)}...${clean.takeLast(4)}"
    }
}
