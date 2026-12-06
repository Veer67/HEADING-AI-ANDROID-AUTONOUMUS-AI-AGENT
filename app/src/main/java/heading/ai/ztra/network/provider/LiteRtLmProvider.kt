package heading.ai.ztra.network.provider

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import heading.ai.ztra.ai.offline.DeviceCapabilityManager
import heading.ai.ztra.data.memory.LocalModelEntity
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

enum class LocalRuntimeLoadPhase(val label: String) {
    UNLOADED("Not Loaded"),
    LOADING("Loading Weights..."),
    READY("Loaded & Ready"),
    ERROR("Load Error")
}

data class LoadedLocalModelState(
    val phase: LocalRuntimeLoadPhase = LocalRuntimeLoadPhase.UNLOADED,
    val modelId: String? = null,
    val displayName: String? = null,
    val modelPath: String? = null,
    val backendLabel: String = "CPU",
    val statusNote: String = "No on-device LLM loaded yet."
)

/**
 * On-device AIProvider backed by Google AI Edge LiteRT-LM (`litertlm-android`).
 * Enforces single-thread executor confinement for native Engine/Conversation lifecycles,
 * GPU-to-CPU fallback, thermal/RAM gating via DeviceCapabilityManager, and clean AutoCloseable disposal.
 */
class LiteRtLmProvider(
    private val context: Context,
    private val capabilityManager: DeviceCapabilityManager = DeviceCapabilityManager(context)
) : AiProvider {

    override val providerId: String = PROVIDER_ID
    override val displayName: String = "On-Device LiteRT-LM"
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        supportsStreaming = true,
        supportsVision = false,
        supportsVoiceLive = false,
        supportsTools = false
    )

    private val engineDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "heading-litertlm-engine").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var activeConversation: Conversation? = null
    private var activeSystemInstruction: String = ""

    private val _loadedState = MutableStateFlow(LoadedLocalModelState())
    val loadedState: StateFlow<LoadedLocalModelState> = _loadedState.asStateFlow()

    override fun getModels(): List<ProviderModel> {
        val loaded = _loadedState.value
        return buildList {
            if (!loaded.modelId.isNullOrBlank()) {
                add(
                    ProviderModel(
                        id = loaded.modelId,
                        displayName = loaded.displayName ?: loaded.modelId,
                        providerId = providerId,
                        supportsVision = false,
                        contextWindow = 8192,
                        capabilities = capabilities
                    )
                )
            } else {
                add(
                    ProviderModel(
                        id = "qwen3-0.6b",
                        displayName = "Qwen3 0.6B (On-Device)",
                        providerId = providerId,
                        supportsVision = false,
                        contextWindow = 8192,
                        capabilities = capabilities
                    )
                )
                add(
                    ProviderModel(
                        id = "gemma-4-e2b-it",
                        displayName = "Gemma 4 E2B-it (On-Device)",
                        providerId = providerId,
                        supportsVision = false,
                        contextWindow = 8192,
                        capabilities = capabilities
                    )
                )
            }
        }
    }

    suspend fun loadModel(
        entity: LocalModelEntity,
        preferGpu: Boolean = entity.backendPreference.equals("GPU", ignoreCase = true)
    ): Result<LoadedLocalModelState> = mutex.withLock {
        withContext(engineDispatcher) {
            val file = File(entity.localPath)
            if (!file.exists() || file.length() < 1024L) {
                val msg = "Model weights not found on disk for ${entity.displayName}."
                _loadedState.value = LoadedLocalModelState(
                    phase = LocalRuntimeLoadPhase.ERROR,
                    modelId = entity.modelId,
                    displayName = entity.displayName,
                    statusNote = msg
                )
                return@withContext Result.failure(IllegalStateException(msg))
            }
            if (entity.fileName.endsWith(".gguf", ignoreCase = true)) {
                val msg = "${entity.fileName} is a GGUF file. On-device execution requires a .litertlm bundle."
                _loadedState.value = LoadedLocalModelState(
                    phase = LocalRuntimeLoadPhase.ERROR,
                    modelId = entity.modelId,
                    displayName = entity.displayName,
                    statusNote = msg
                )
                return@withContext Result.failure(UnsupportedOperationException(msg))
            }

            val compat = capabilityManager.checkModel(entity.minRamMb, file.length())
            if (!compat.canLoadNow) {
                _loadedState.value = LoadedLocalModelState(
                    phase = LocalRuntimeLoadPhase.ERROR,
                    modelId = entity.modelId,
                    displayName = entity.displayName,
                    statusNote = compat.reason
                )
                return@withContext Result.failure(IllegalStateException(compat.reason))
            }

            closeResourcesLocked()
            _loadedState.value = LoadedLocalModelState(
                phase = LocalRuntimeLoadPhase.LOADING,
                modelId = entity.modelId,
                displayName = entity.displayName,
                modelPath = file.absolutePath,
                backendLabel = if (preferGpu) "GPU" else "CPU",
                statusNote = "Initializing LiteRT-LM Engine..."
            )

            val cachePath = File(context.cacheDir, "litertlm_cache").apply { mkdirs() }.absolutePath
            val backendsToTry = if (preferGpu) {
                listOf("GPU" to Backend.GPU(), "CPU" to Backend.CPU())
            } else {
                listOf("CPU" to Backend.CPU())
            }

            var lastError: Throwable? = null
            for ((backendName, backend) in backendsToTry) {
                try {
                    val config = EngineConfig(
                        modelPath = file.absolutePath,
                        backend = backend,
                        cacheDir = cachePath
                    )
                    val newEngine = Engine(config)
                    newEngine.initialize()
                    engine = newEngine
                    val readyState = LoadedLocalModelState(
                        phase = LocalRuntimeLoadPhase.READY,
                        modelId = entity.modelId,
                        displayName = entity.displayName,
                        modelPath = file.absolutePath,
                        backendLabel = backendName,
                        statusNote = "Loaded ${entity.displayName} on $backendName backend"
                    )
                    _loadedState.value = readyState
                    return@withContext Result.success(readyState)
                } catch (t: Throwable) {
                    lastError = t
                    closeResourcesLocked()
                }
            }

            val failMsg = lastError?.message ?: "Failed to initialize LiteRT-LM Engine."
            _loadedState.value = LoadedLocalModelState(
                phase = LocalRuntimeLoadPhase.ERROR,
                modelId = entity.modelId,
                displayName = entity.displayName,
                statusNote = failMsg
            )
            Result.failure(lastError ?: IllegalStateException(failMsg))
        }
    }

    suspend fun unloadModel() = mutex.withLock {
        withContext(engineDispatcher) {
            closeResourcesLocked()
            _loadedState.value = LoadedLocalModelState(
                phase = LocalRuntimeLoadPhase.UNLOADED,
                statusNote = "On-device model unloaded cleanly."
            )
        }
    }

    fun cancelActiveGeneration() {
        runCatching { activeConversation?.cancelProcess() }
    }

    override suspend fun testConnection(apiKey: String): ProviderHealth {
        val state = _loadedState.value
        val ready = state.phase == LocalRuntimeLoadPhase.READY && engine != null
        return ProviderHealth(
            providerId = providerId,
            reachable = ready,
            statusLabel = if (ready) "Loaded (${state.backendLabel})" else state.phase.label,
            errorMessage = if (ready) null else state.statusNote
        )
    }

    override suspend fun sendMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String
    ): Result<String> = streamMessage(model, messages, apiKey) {}

    override suspend fun streamMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String,
        onToken: (String) -> Unit
    ): Result<String> = mutex.withLock {
        withContext(engineDispatcher) {
            val activeEngine = engine
            if (activeEngine == null || _loadedState.value.phase != LocalRuntimeLoadPhase.READY) {
                return@withContext Result.failure(
                    IllegalStateException("No on-device .litertlm model is currently loaded. Open Hub -> AI Models -> Offline to load one.")
                )
            }

            val sysPrompt = messages.firstOrNull { it.role == "system" }?.content
                ?: "You are HEADING AI running privately on-device."
            val userTurns = messages.filter { it.role != "system" }
            val latestPrompt = buildString {
                if (userTurns.size > 1) {
                    appendLine("Recent context:")
                    userTurns.dropLast(1).takeLast(4).forEach { turn ->
                        appendLine("${turn.role}: ${turn.content.take(400)}")
                    }
                    appendLine()
                }
                append(userTurns.lastOrNull()?.content.orEmpty())
            }.trim()

            return@withContext try {
                if (activeConversation == null || activeSystemInstruction != sysPrompt) {
                    runCatching { activeConversation?.close() }
                    val convConfig = ConversationConfig(
                        systemInstruction = Contents.of(sysPrompt),
                        samplerConfig = SamplerConfig(
                            topK = 10,
                            topP = 0.95,
                            temperature = 0.8
                        )
                    )
                    activeConversation = activeEngine.createConversation(convConfig)
                    activeSystemInstruction = sysPrompt
                }

                val conv = activeConversation
                    ?: return@withContext Result.failure(IllegalStateException("Unable to open LiteRT-LM conversation"))
                val fullReply = StringBuilder()
                conv.sendMessageAsync(latestPrompt).collect { messageChunk ->
                    val chunkText = messageChunk.toString()
                    if (chunkText.isNotEmpty()) {
                        fullReply.append(chunkText)
                        onToken(chunkText)
                    }
                }
                Result.success(fullReply.toString().trim().ifBlank { "(Empty local model response)" })
            } catch (t: Throwable) {
                runCatching { activeConversation?.cancelProcess() }
                Result.failure(t)
            }
        }
    }

    private fun closeResourcesLocked() {
        runCatching { activeConversation?.cancelProcess() }
        runCatching { activeConversation?.close() }
        activeConversation = null
        activeSystemInstruction = ""
        runCatching { engine?.close() }
        engine = null
    }

    companion object {
        const val PROVIDER_ID = "litert_lm"
    }
}
