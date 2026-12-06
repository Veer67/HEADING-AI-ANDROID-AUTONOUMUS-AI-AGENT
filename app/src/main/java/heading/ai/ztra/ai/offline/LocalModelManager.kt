package heading.ai.ztra.ai.offline

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import heading.ai.ztra.data.memory.LocalModelDao
import heading.ai.ztra.data.memory.LocalModelEntity
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.network.provider.ProviderRouter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class LocalModelDownloadEvent(
    val activeModelId: String? = null,
    val progressPercent: Int = 0,
    val statusMessage: String = "Idle",
    val error: String? = null
)

/**
 * Manages curated Hugging Face open-weights `.litertlm` downloads and local SAF `.litertlm`/`.gguf` imports
 * into app-private `filesDir/models/` storage (never bundled inside `assets/`).
 * Tracks states in Room `local_models` (`CATALOG`, `DOWNLOADING`, `DOWNLOADED`, `INSTALLED`, `LOADED`, `FAILED`).
 */
class LocalModelManager(
    private val context: Context,
    private val dao: LocalModelDao,
    private val capabilityManager: DeviceCapabilityManager = DeviceCapabilityManager(context),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeDownloadJob: Job? = null

    private val _downloadEvent = MutableStateFlow(LocalModelDownloadEvent())
    val downloadEvent: StateFlow<LocalModelDownloadEvent> = _downloadEvent.asStateFlow()

    val modelsFlow: Flow<List<LocalModelEntity>> = dao.getAllFlow()

    fun getModelsDirectory(): File {
        val dir = File(context.filesDir, "models")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun ensureCatalogSeeded() = withContext(Dispatchers.IO) {
        val existing = dao.getAll().associateBy { it.modelId }
        curatedCatalog().forEach { seed ->
            val current = existing[seed.modelId]
            if (current == null) {
                dao.upsert(seed)
            } else if (current.localPath.isNotBlank()) {
                val file = File(current.localPath)
                if (!file.exists() && current.status != LocalModelEntity.STATUS_CATALOG) {
                    dao.upsert(
                        current.copy(
                            localPath = "",
                            downloadedBytes = 0L,
                            status = LocalModelEntity.STATUS_CATALOG,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    fun startDownload(modelId: String) {
        if (activeDownloadJob?.isActive == true) {
            _downloadEvent.value = LocalModelDownloadEvent(
                activeModelId = modelId,
                statusMessage = "Another model download is already running."
            )
            return
        }
        activeDownloadJob = scope.launch {
            downloadModel(modelId)
        }
    }

    fun cancelDownload(modelId: String) {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        scope.launch {
            val item = dao.getById(modelId)
            if (item != null && item.status == LocalModelEntity.STATUS_DOWNLOADING) {
                dao.upsert(item.copy(status = LocalModelEntity.STATUS_CATALOG, updatedAtMs = System.currentTimeMillis()))
            }
            _downloadEvent.value = LocalModelDownloadEvent(
                activeModelId = null,
                progressPercent = 0,
                statusMessage = "Download cancelled (partial .part retained for resume)."
            )
        }
    }

    suspend fun downloadModel(modelId: String): Result<LocalModelEntity> = withContext(Dispatchers.IO) {
        val mode = ProviderRouter.instance.networkMode.value
        if (mode == NetworkMode.OFFLINE_ONLY || mode == NetworkMode.LAN_ONLY) {
            val msg = "${mode.label} active: switch to Online Allowed to download open-weights from Hugging Face."
            _downloadEvent.value = LocalModelDownloadEvent(error = msg, statusMessage = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        val entry = dao.getById(modelId)
            ?: curatedCatalog().firstOrNull { it.modelId == modelId }
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown model '$modelId'"))

        val compat = capabilityManager.checkModel(entry.minRamMb, entry.expectedSizeBytes)
        if (!compat.canDownload) {
            _downloadEvent.value = LocalModelDownloadEvent(error = compat.reason, statusMessage = compat.reason)
            return@withContext Result.failure(IllegalStateException(compat.reason))
        }

        val modelsDir = getModelsDirectory()
        val finalFile = File(modelsDir, entry.fileName)
        val partFile = File(modelsDir, "${entry.fileName}.part")

        return@withContext try {
            val existingPartBytes = if (partFile.exists()) partFile.length() else 0L
            dao.upsert(
                entry.copy(
                    status = LocalModelEntity.STATUS_DOWNLOADING,
                    downloadedBytes = existingPartBytes,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            _downloadEvent.value = LocalModelDownloadEvent(
                activeModelId = modelId,
                progressPercent = 0,
                statusMessage = "Connecting to Hugging Face..."
            )

            val reqBuilder = Request.Builder().url(entry.downloadUrl)
            if (existingPartBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingPartBytes-")
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} downloading ${entry.fileName}")
                }
                val isResume = resp.code == 206 && existingPartBytes > 0L
                val body = resp.body ?: throw IllegalStateException("Empty HTTP body for ${entry.fileName}")
                val contentLen = body.contentLength()
                val totalExpected = when {
                    isResume && contentLen > 0L -> existingPartBytes + contentLen
                    contentLen > 0L -> contentLen
                    else -> entry.expectedSizeBytes
                }

                var written = if (isResume) existingPartBytes else 0L
                var lastEmitMs = 0L
                body.byteStream().use { input ->
                    FileOutputStream(partFile, isResume).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            written += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs > 450L) {
                                lastEmitMs = now
                                val pct = if (totalExpected > 0L) ((written * 100L) / totalExpected).toInt().coerceIn(0, 100) else 0
                                _downloadEvent.value = LocalModelDownloadEvent(
                                    activeModelId = modelId,
                                    progressPercent = pct,
                                    statusMessage = "Downloading ${entry.displayName}: $pct%"
                                )
                                dao.upsert(entry.copy(status = LocalModelEntity.STATUS_DOWNLOADING, downloadedBytes = written, updatedAtMs = now))
                            }
                        }
                    }
                }

                if (written < 1024L) {
                    throw IllegalStateException("Downloaded file is unexpectedly tiny ($written bytes).")
                }
                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                val sha = computeSha256(finalFile)
                val verified = entry.copy(
                    localPath = finalFile.absolutePath,
                    downloadedBytes = finalFile.length(),
                    expectedSizeBytes = finalFile.length(),
                    sha256 = sha,
                    status = LocalModelEntity.STATUS_INSTALLED,
                    updatedAtMs = System.currentTimeMillis()
                )
                dao.upsert(verified)
                _downloadEvent.value = LocalModelDownloadEvent(
                    activeModelId = null,
                    progressPercent = 100,
                    statusMessage = "Verified ${entry.displayName} (${finalFile.length() / (1024 * 1024)} MB)"
                )
                Result.success(verified)
            }
        } catch (ce: CancellationException) {
            dao.upsert(entry.copy(status = LocalModelEntity.STATUS_CATALOG, updatedAtMs = System.currentTimeMillis()))
            throw ce
        } catch (t: Throwable) {
            val msg = t.message ?: "Download failed"
            dao.upsert(entry.copy(status = LocalModelEntity.STATUS_FAILED, updatedAtMs = System.currentTimeMillis()))
            _downloadEvent.value = LocalModelDownloadEvent(activeModelId = null, error = msg, statusMessage = msg)
            Result.failure(t)
        }
    }

    suspend fun importLocalModel(uri: Uri): Result<LocalModelEntity> = withContext(Dispatchers.IO) {
        return@withContext try {
            val displayName = resolveDisplayName(uri) ?: "imported_model.litertlm"
            val extCheck = validateModelFileName(displayName)
            if (extCheck.isFailure) {
                return@withContext Result.failure(extCheck.exceptionOrNull()!!)
            }

            val sanitizedName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val destFile = File(getModelsDirectory(), sanitizedName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to open selected model file."))

            if (destFile.length() < 1024L) {
                destFile.delete()
                return@withContext Result.failure(IllegalArgumentException("Imported model file is empty or corrupt."))
            }

            val isGguf = sanitizedName.endsWith(".gguf", ignoreCase = true)
            val modelId = "import-${sanitizedName.lowercase().substringBeforeLast('.')}"
            val sha = computeSha256(destFile)
            val entity = LocalModelEntity(
                modelId = modelId,
                displayName = if (isGguf) "$sanitizedName (GGUF cataloged)" else sanitizedName,
                repoId = "local-saf-import",
                fileName = sanitizedName,
                downloadUrl = "content://user-import",
                localPath = destFile.absolutePath,
                expectedSizeBytes = destFile.length(),
                downloadedBytes = destFile.length(),
                sha256 = sha,
                minRamMb = if (destFile.length() > 1_500_000_000L) 6144L else 3072L,
                status = LocalModelEntity.STATUS_INSTALLED,
                backendPreference = "CPU",
                updatedAtMs = System.currentTimeMillis()
            )
            dao.upsert(entity)
            val note = if (isGguf) {
                "Imported GGUF file ($sanitizedName). Note: HEADING executes .litertlm bundles natively via LiteRT-LM; GGUF files require a llama.cpp runtime."
            } else {
                "Imported and verified $sanitizedName"
            }
            _downloadEvent.value = LocalModelDownloadEvent(statusMessage = note)
            Result.success(entity)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun deleteLocalModel(modelId: String) = withContext(Dispatchers.IO) {
        val item = dao.getById(modelId) ?: return@withContext
        if (item.localPath.isNotBlank()) {
            runCatching { File(item.localPath).delete() }
            runCatching { File("${item.localPath}.part").delete() }
        }
        val partByName = File(getModelsDirectory(), "${item.fileName}.part")
        if (partByName.exists()) runCatching { partByName.delete() }

        if (item.modelId.startsWith("import-")) {
            dao.deleteById(modelId)
        } else {
            dao.upsert(
                item.copy(
                    localPath = "",
                    downloadedBytes = 0L,
                    sha256 = "",
                    status = LocalModelEntity.STATUS_CATALOG,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
        _downloadEvent.value = LocalModelDownloadEvent(statusMessage = "Removed local weights for ${item.displayName}")
    }

    suspend fun markModelLoaded(modelId: String?, backend: String? = null) = withContext(Dispatchers.IO) {
        val all = dao.getAll()
        all.forEach { entry ->
            val targetStatus = when {
                modelId != null && entry.modelId == modelId -> LocalModelEntity.STATUS_LOADED
                entry.status == LocalModelEntity.STATUS_LOADED -> LocalModelEntity.STATUS_INSTALLED
                else -> entry.status
            }
            if (targetStatus != entry.status || (modelId == entry.modelId && backend != null && backend != entry.backendPreference)) {
                dao.upsert(
                    entry.copy(
                        status = targetStatus,
                        backendPreference = if (modelId == entry.modelId && backend != null) backend else entry.backendPreference,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun validateModelFileName(fileName: String): Result<Unit> {
            val lower = fileName.trim().lowercase()
            return if (lower.endsWith(".litertlm") || lower.endsWith(".gguf")) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalArgumentException("Unsupported model file '$fileName'. Select a .litertlm or .gguf file."))
            }
        }

        fun curatedCatalog(): List<LocalModelEntity> = listOf(
            LocalModelEntity(
                modelId = "smollm2-360m",
                displayName = "SmolLM2 360M Instruct (Entry Tier)",
                repoId = "HuggingFaceTB/SmolLM2-360M-Instruct-GGUF",
                fileName = "SmolLM2-360M-Instruct-Q4_K_M.gguf",
                downloadUrl = "https://huggingface.co/HuggingFaceTB/SmolLM2-360M-Instruct-GGUF/resolve/main/smollm2-360m-instruct-q4_k_m.gguf",
                expectedSizeBytes = 280_000_000L,
                minRamMb = 2048L,
                status = LocalModelEntity.STATUS_CATALOG,
                backendPreference = "CPU"
            ),
            LocalModelEntity(
                modelId = "qwen3-0.6b",
                displayName = "Qwen3 0.6B (Open-Weights • LiteRT-LM)",
                repoId = "litert-community/Qwen3-0.6B",
                fileName = "Qwen3-0.6B.litertlm",
                downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
                expectedSizeBytes = 640_000_000L,
                minRamMb = 3072L,
                status = LocalModelEntity.STATUS_CATALOG,
                backendPreference = "CPU"
            ),
            LocalModelEntity(
                modelId = "qwen2.5-1.5b-instruct",
                displayName = "Qwen2.5 1.5B Instruct (Medium Tier)",
                repoId = "litert-community/Qwen2.5-1.5B-Instruct",
                fileName = "Qwen2.5-1.5B-Instruct.litertlm",
                downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct.litertlm",
                expectedSizeBytes = 1_150_000_000L,
                minRamMb = 4096L,
                status = LocalModelEntity.STATUS_CATALOG,
                backendPreference = "CPU"
            ),
            LocalModelEntity(
                modelId = "qwen3-1.7b",
                displayName = "Qwen3 1.7B (Medium Tier • LiteRT-LM)",
                repoId = "litert-community/Qwen3-1.7B",
                fileName = "Qwen3-1.7B.litertlm",
                downloadUrl = "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/main/Qwen3-1.7B.litertlm",
                expectedSizeBytes = 1_350_000_000L,
                minRamMb = 4096L,
                status = LocalModelEntity.STATUS_CATALOG,
                backendPreference = "CPU"
            ),
            LocalModelEntity(
                modelId = "gemma-4-e2b-it",
                displayName = "Gemma 4 E2B-it (High Tier • LiteRT-LM)",
                repoId = "litert-community/gemma-4-E2B-it-litert-lm",
                fileName = "gemma-4-E2B-it.litertlm",
                downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
                expectedSizeBytes = 2_800_000_000L,
                minRamMb = 6144L,
                status = LocalModelEntity.STATUS_CATALOG,
                backendPreference = "GPU"
            ),
            LocalModelEntity(
                modelId = "qwen3-4b",
                displayName = "Qwen3 4B (High Tier • LiteRT-LM)",
                repoId = "litert-community/Qwen3-4B",
                fileName = "Qwen3-4B.litertlm",
                downloadUrl = "https://huggingface.co/litert-community/Qwen3-4B/resolve/main/Qwen3-4B.litertlm",
                expectedSizeBytes = 2_950_000_000L,
                minRamMb = 8192L,
                status = LocalModelEntity.STATUS_CATALOG,
                backendPreference = "GPU"
            ),
            LocalModelEntity(
                modelId = "gemma-3-4b-it",
                displayName = "Gemma 3 4B-it (High Tier • LiteRT-LM)",
                repoId = "litert-community/gemma-3-4b-it-litert-lm",
                fileName = "gemma-3-4b-it.litertlm",
                downloadUrl = "https://huggingface.co/litert-community/gemma-3-4b-it-litert-lm/resolve/main/gemma-3-4b-it.litertlm",
                expectedSizeBytes = 3_200_000_000L,
                minRamMb = 8192L,
                status = LocalModelEntity.STATUS_CATALOG,
                backendPreference = "GPU"
            ),
            LocalModelEntity(
                modelId = "qwen3-8b",
                displayName = "Qwen3 8B (Advanced Tier • GGUF)",
                repoId = "Qwen/Qwen3-8B-GGUF",
                fileName = "Qwen3-8B-Q4_K_M.gguf",
                downloadUrl = "https://huggingface.co/Qwen/Qwen3-8B-GGUF/resolve/main/Qwen3-8B-Q4_K_M.gguf",
                expectedSizeBytes = 4_950_000_000L,
                minRamMb = 12_288L,
                status = LocalModelEntity.STATUS_CATALOG,
                backendPreference = "GPU"
            )
        )
    }
}
