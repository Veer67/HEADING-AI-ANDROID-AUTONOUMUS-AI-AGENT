package heading.ai.ztra.ai.offline

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import java.io.File

enum class RecommendedOfflineTier(val label: String, val summary: String) {
    GEMMA_E2B("Gemma 4 E2B + Qwen3 0.6B Ready", "Sufficient RAM and storage headroom for 2B-class and 0.6B-class on-device models."),
    QWEN_0_6B("Qwen3 0.6B Recommended", "Compact 0.6B-class quantization recommended to protect system RAM stability."),
    UNSAFE_LOW_RAM("Low Memory Headroom", "Available RAM is below safe on-device LLM threshold; close background apps or use Cloud mode.")
}

enum class RecommendedDeviceRamTier(
    val tierTitle: String,
    val ramBandLabel: String,
    val recommendedModelIds: List<String>,
    val summary: String
) {
    ENTRY_2_4GB(
        tierTitle = "Entry Tier",
        ramBandLabel = "2–4 GB RAM",
        recommendedModelIds = listOf("smollm2-360m", "qwen3-0.6b"),
        summary = "Compact quantized weights (360M–0.6B) preserve Android OS headroom."
    ),
    MEDIUM_4_6GB(
        tierTitle = "Medium Tier",
        ramBandLabel = "4–6 GB RAM",
        recommendedModelIds = listOf("qwen2.5-1.5b-instruct", "qwen3-1.7b"),
        summary = "Balanced 1.5B–1.7B models for responsive local chat and task drafting."
    ),
    HIGH_8_12GB(
        tierTitle = "High Tier",
        ramBandLabel = "8–12 GB RAM",
        recommendedModelIds = listOf("qwen3-4b", "gemma-3-4b-it", "gemma-4-e2b-it"),
        summary = "Capable 2B–4B models with deeper context windows and tool reasoning."
    ),
    ADVANCED_12_16GB(
        tierTitle = "Advanced Tier",
        ramBandLabel = "12–16+ GB RAM",
        recommendedModelIds = listOf("qwen3-8b", "gemma-4-e2b-it"),
        summary = "Large 8B-class weights eligible when thermal headroom is nominal."
    )
}

data class DeviceCapabilityProfile(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val isLowMemorySystem: Boolean,
    val freeStorageBytes: Long,
    val totalStorageBytes: Long,
    val cpuAbi: String,
    val cpuCores: Int,
    val thermalStatusCode: Int,
    val thermalStatusLabel: String,
    val openClDetected: Boolean,
    val gpuBackendNote: String,
    val recommendedTier: RecommendedOfflineTier,
    val deviceRamTier: RecommendedDeviceRamTier = DeviceCapabilityManager.resolveDeviceRamTier(
        totalRamMb = totalRamMb,
        availableRamMb = availableRamMb,
        thermalCode = thermalStatusCode
    ),
    val measuredAtMs: Long = System.currentTimeMillis()
) {
    val freeStorageGb: Double get() = freeStorageBytes / (1024.0 * 1024.0 * 1024.0)
    val isThermalThrottled: Boolean get() = thermalStatusCode >= 3 // THERMAL_STATUS_SEVERE+
}

data class ModelCompatibilityResult(
    val compatible: Boolean,
    val canDownload: Boolean,
    val canLoadNow: Boolean,
    val badge: String,
    val reason: String
)

data class LocalModelHeadroomEstimate(
    val modelId: String,
    val weightsMb: Long,
    val runtimeBufferMb: Long,
    val kvCacheMb: Long,
    val osReserveMb: Long,
    val totalRequiredMb: Long,
    val availableRamMb: Long,
    val contextTokens: Int,
    val fitsSafely: Boolean,
    val thermalSafe: Boolean,
    val reason: String
)

/**
 * Inspects real Android hardware headroom (RAM, free disk in filesDir, CPU ABI, thermal state,
 * KV-cache + runtime buffer + OS headroom budget, and optional OpenCL shared library presence)
 * before downloading or loading offline LLMs.
 */
class DeviceCapabilityManager(private val context: Context) {

    fun inspect(): DeviceCapabilityProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(0L)
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)

        val statFs = StatFs(context.filesDir.absolutePath)
        val freeStorageBytes = statFs.availableBytes.coerceAtLeast(0L)
        val totalStorageBytes = statFs.totalBytes.coerceAtLeast(0L)

        val (thermalCode, thermalLabel) = readThermalStatus()
        val openCl = detectOpenClLibrary()
        val gpuNote = if (openCl) {
            "OpenCL runtime library detected (GPU backend eligible with automatic CPU fallback)"
        } else {
            "CPU backend primary (OpenCL library not present on path)"
        }

        val tier = resolveRecommendedTier(
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            isLowMemory = memInfo.lowMemory,
            thermalCode = thermalCode
        )

        return DeviceCapabilityProfile(
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            isLowMemorySystem = memInfo.lowMemory,
            freeStorageBytes = freeStorageBytes,
            totalStorageBytes = totalStorageBytes,
            cpuAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            thermalStatusCode = thermalCode,
            thermalStatusLabel = thermalLabel,
            openClDetected = openCl,
            gpuBackendNote = gpuNote,
            recommendedTier = tier,
            deviceRamTier = resolveDeviceRamTier(totalRamMb, availRamMb, thermalCode)
        )
    }

    fun checkModel(minRamMb: Long, expectedSizeBytes: Long): ModelCompatibilityResult {
        val profile = inspect()
        return evaluateCompatibility(
            totalRamMb = profile.totalRamMb,
            availableRamMb = profile.availableRamMb,
            freeStorageBytes = profile.freeStorageBytes,
            thermalCode = profile.thermalStatusCode,
            minRamMb = minRamMb,
            expectedSizeBytes = expectedSizeBytes
        )
    }

    private fun readThermalStatus(): Pair<Int, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return -1 to "Unavailable (< Android 10)"
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return -1 to "Unavailable"
        val code = try {
            pm.currentThermalStatus
        } catch (_: Throwable) {
            -1
        }
        val label = when (code) {
            PowerManager.THERMAL_STATUS_NONE -> "Nominal (Measured)"
            PowerManager.THERMAL_STATUS_LIGHT -> "Light Warmth (Measured)"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderate (Measured)"
            PowerManager.THERMAL_STATUS_SEVERE -> "Severe Thermal Pressure (Measured)"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical Thermal Pressure (Measured)"
            PowerManager.THERMAL_STATUS_EMERGENCY, PowerManager.THERMAL_STATUS_SHUTDOWN -> "Emergency Throttle (Measured)"
            else -> "Unavailable"
        }
        return code to label
    }

    private fun detectOpenClLibrary(): Boolean {
        val paths = listOf(
            "/vendor/lib64/libOpenCL.so",
            "/system/vendor/lib64/libOpenCL.so",
            "/vendor/lib64/egl/libGLES_mali.so",
            "/vendor/lib64/libGLES_adreno.so"
        )
        return paths.any { runCatching { File(it).exists() }.getOrDefault(false) }
    }

    companion object {
        fun resolveRecommendedTier(
            totalRamMb: Long,
            availableRamMb: Long,
            isLowMemory: Boolean,
            thermalCode: Int
        ): RecommendedOfflineTier {
            if (isLowMemory || totalRamMb < 3072L || availableRamMb < 750L || thermalCode >= 4) {
                return RecommendedOfflineTier.UNSAFE_LOW_RAM
            }
            if (totalRamMb >= 6144L && availableRamMb >= 2200L) {
                return RecommendedOfflineTier.GEMMA_E2B
            }
            return RecommendedOfflineTier.QWEN_0_6B
        }

        fun resolveDeviceRamTier(
            totalRamMb: Long,
            availableRamMb: Long,
            thermalCode: Int = 0
        ): RecommendedDeviceRamTier = when {
            totalRamMb >= 11_500L && availableRamMb >= 5_500L && thermalCode < 3 ->
                RecommendedDeviceRamTier.ADVANCED_12_16GB
            totalRamMb >= 7_000L && availableRamMb >= 3_000L && thermalCode < 3 ->
                RecommendedDeviceRamTier.HIGH_8_12GB
            totalRamMb >= 3_800L && availableRamMb >= 1_600L ->
                RecommendedDeviceRamTier.MEDIUM_4_6GB
            else ->
                RecommendedDeviceRamTier.ENTRY_2_4GB
        }

        fun estimateModelHeadroom(
            modelId: String = "",
            modelWeightsMb: Long,
            availableRamMb: Long,
            totalRamMb: Long,
            contextTokens: Int = 2048,
            thermalCode: Int = 0
        ): LocalModelHeadroomEstimate {
            val safeContext = contextTokens.coerceIn(512, 8192)
            val weights = modelWeightsMb.coerceAtLeast(64L)
            val runtimeBuffer = (weights * 0.18).toLong().coerceIn(180L, 950L)
            val modelScale = (weights / 1000.0).coerceIn(0.35, 3.0)
            val kvCache = ((safeContext / 1024.0) * 140.0 * modelScale).toLong().coerceAtLeast(64L)
            val osReserve = when {
                totalRamMb <= 4096L -> 550L
                totalRamMb <= 8192L -> 750L
                else -> 950L
            }
            val totalRequired = weights + runtimeBuffer + kvCache + osReserve
            val thermalSafe = thermalCode < 3
            val fits = thermalSafe && availableRamMb >= totalRequired
            val reason = when {
                !thermalSafe -> "Thermal throttling active ($thermalCode); allow cooling before loading weights."
                availableRamMb < totalRequired ->
                    "Needs ~$totalRequired MB free headroom (${weights}MB weights + ${runtimeBuffer}MB runtime + ${kvCache}MB KV + ${osReserve}MB OS safety), only ${availableRamMb}MB available."
                else ->
                    "Fits safely within ${availableRamMb}MB free RAM (${totalRequired}MB estimated total @ $safeContext ctx)."
            }
            return LocalModelHeadroomEstimate(
                modelId = modelId,
                weightsMb = weights,
                runtimeBufferMb = runtimeBuffer,
                kvCacheMb = kvCache,
                osReserveMb = osReserve,
                totalRequiredMb = totalRequired,
                availableRamMb = availableRamMb,
                contextTokens = safeContext,
                fitsSafely = fits,
                thermalSafe = thermalSafe,
                reason = reason
            )
        }

        fun evaluateCompatibility(
            totalRamMb: Long,
            availableRamMb: Long,
            freeStorageBytes: Long,
            thermalCode: Int,
            minRamMb: Long,
            expectedSizeBytes: Long
        ): ModelCompatibilityResult {
            val requiredDisk = (expectedSizeBytes.coerceAtLeast(64L * 1024L * 1024L) * 1.35).toLong()
            val hasDisk = freeStorageBytes >= requiredDisk
            val hasTotalRam = totalRamMb >= minRamMb
            val weightsMb = (expectedSizeBytes / (1024L * 1024L)).coerceAtLeast(120L)
            val headroom = estimateModelHeadroom(
                modelWeightsMb = weightsMb,
                availableRamMb = availableRamMb,
                totalRamMb = totalRamMb,
                contextTokens = 2048,
                thermalCode = thermalCode
            )
            val minHeadroomMb = if (minRamMb >= 6000L) 1800L else 700L
            val hasAvailRam = availableRamMb >= minHeadroomMb && headroom.fitsSafely
            val thermalOk = thermalCode < 3

            val canLoad = hasTotalRam && hasAvailRam && thermalOk
            return when {
                !hasTotalRam -> ModelCompatibilityResult(
                    compatible = false,
                    canDownload = hasDisk,
                    canLoadNow = false,
                    badge = "RAM Below Spec",
                    reason = "Requires ${minRamMb / 1024} GB+ device RAM (detected ~${totalRamMb / 1024} GB)."
                )
                !hasDisk -> ModelCompatibilityResult(
                    compatible = true,
                    canDownload = false,
                    canLoadNow = canLoad,
                    badge = "Low Storage",
                    reason = "Needs ~${requiredDisk / (1024 * 1024)} MB free disk headroom; only ${freeStorageBytes / (1024 * 1024)} MB free."
                )
                !thermalOk -> ModelCompatibilityResult(
                    compatible = true,
                    canDownload = true,
                    canLoadNow = false,
                    badge = "Thermal Guard",
                    reason = "Device is thermally throttled; allow cooling before loading on-device LLM."
                )
                !hasAvailRam -> ModelCompatibilityResult(
                    compatible = true,
                    canDownload = true,
                    canLoadNow = false,
                    badge = "Close Apps to Load",
                    reason = headroom.reason
                )
                else -> ModelCompatibilityResult(
                    compatible = true,
                    canDownload = true,
                    canLoadNow = true,
                    badge = "Compatible",
                    reason = headroom.reason
                )
            }
        }
    }
}
