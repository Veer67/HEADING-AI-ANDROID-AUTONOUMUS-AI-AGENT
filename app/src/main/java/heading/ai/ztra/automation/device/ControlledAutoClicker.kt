package heading.ai.ztra.automation.device

import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AutoClickerStatus {
    IDLE,
    RUNNING,
    PAUSED,
    STOPPED,
    COMPLETED,
    BLOCKED
}

data class AutoClickerConfig(
    val targetX: Float,
    val targetY: Float,
    val intervalMs: Long,
    val maxRepeats: Int,
    val maxDurationMs: Long,
    val targetPackage: String? = null
)

data class AutoClickerState(
    val status: AutoClickerStatus = AutoClickerStatus.IDLE,
    val targetX: Float = 0f,
    val targetY: Float = 0f,
    val completedTaps: Int = 0,
    val maxRepeats: Int = 0,
    val intervalMs: Long = DEFAULT_INTERVAL_MS,
    val blockerReason: String = "",
    val activeIndicatorVisible: Boolean = false
) {
    companion object {
        const val MIN_INTERVAL_MS = 100L
        const val DEFAULT_INTERVAL_MS = 500L
        const val MAX_ALLOWED_REPEATS = 100
        const val MAX_ALLOWED_DURATION_MS = 60_000L
    }
}

/**
 * Safety-bounded controlled rapid-clicker / auto-clicker.
 * Requires explicit start, minimum interval >= 100ms, max repeats <= 100, max duration <= 60s,
 * visual active status badge, immediate pause/resume/emergency stop, and SafetyPolicyEngine blocking.
 */
class ControlledAutoClicker(
    private val dispatchTap: (x: Float, y: Float) -> Boolean,
    private val foregroundPackageProvider: () -> String? = { null }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var runnerJob: Job? = null

    private val _state = MutableStateFlow(AutoClickerState())
    val state: StateFlow<AutoClickerState> = _state.asStateFlow()

    @Volatile
    private var isPausedFlag = false

    @Volatile
    private var stopRequested = false

    fun validateConfig(config: AutoClickerConfig): Result<AutoClickerConfig> {
        if (config.intervalMs < AutoClickerState.MIN_INTERVAL_MS) {
            return Result.failure(
                IllegalArgumentException("Interval must be >= ${AutoClickerState.MIN_INTERVAL_MS}ms for UI safety.")
            )
        }
        if (config.maxRepeats !in 1..AutoClickerState.MAX_ALLOWED_REPEATS) {
            return Result.failure(
                IllegalArgumentException("Max repeat count must be between 1 and ${AutoClickerState.MAX_ALLOWED_REPEATS}.")
            )
        }
        if (config.maxDurationMs !in 100L..AutoClickerState.MAX_ALLOWED_DURATION_MS) {
            return Result.failure(
                IllegalArgumentException("Max duration must be between 100ms and ${AutoClickerState.MAX_ALLOWED_DURATION_MS}ms.")
            )
        }
        if (config.targetX < 0f || config.targetY < 0f) {
            return Result.failure(IllegalArgumentException("Target coordinates must be non-negative."))
        }
        val activePkg = config.targetPackage ?: foregroundPackageProvider()
        val safety = SafetyPolicyEngine.evaluateAction("tap", targetPackage = activePkg)
        if (!safety.allowed) {
            return Result.failure(SecurityException(safety.reason))
        }
        return Result.success(config)
    }

    fun start(config: AutoClickerConfig, userConfirmed: Boolean): Result<AutoClickerState> {
        if (!userConfirmed) {
            return Result.failure(IllegalStateException("Explicit user confirmation is required before starting Controlled Auto-Clicker."))
        }
        val valid = validateConfig(config).getOrElse { err ->
            val blocked = AutoClickerState(
                status = AutoClickerStatus.BLOCKED,
                blockerReason = err.message ?: "Auto-clicker blocked by safety bounds",
                activeIndicatorVisible = false
            )
            _state.value = blocked
            return Result.failure(err)
        }

        runnerJob?.cancel()
        isPausedFlag = false
        stopRequested = false
        val startedAt = System.currentTimeMillis()
        _state.value = AutoClickerState(
            status = AutoClickerStatus.RUNNING,
            targetX = valid.targetX,
            targetY = valid.targetY,
            completedTaps = 0,
            maxRepeats = valid.maxRepeats,
            intervalMs = valid.intervalMs,
            blockerReason = "",
            activeIndicatorVisible = true
        )

        runnerJob = scope.launch {
            var count = 0
            while (isActive && !stopRequested && count < valid.maxRepeats) {
                if (System.currentTimeMillis() - startedAt >= valid.maxDurationMs) {
                    if (!stopRequested) {
                        _state.value = _state.value.copy(
                            status = AutoClickerStatus.COMPLETED,
                            activeIndicatorVisible = false
                        )
                    }
                    return@launch
                }
                if (isPausedFlag) {
                    delay(80L)
                    continue
                }

                val currentPkg = foregroundPackageProvider() ?: valid.targetPackage
                val policy = SafetyPolicyEngine.evaluateAction("tap", targetPackage = currentPkg)
                if (!policy.allowed) {
                    if (!stopRequested) {
                        _state.value = _state.value.copy(
                            status = AutoClickerStatus.BLOCKED,
                            blockerReason = policy.reason,
                            activeIndicatorVisible = false
                        )
                    }
                    return@launch
                }

                val ok = dispatchTap(valid.targetX, valid.targetY)
                if (stopRequested) return@launch
                if (!ok) {
                    _state.value = _state.value.copy(
                        status = AutoClickerStatus.STOPPED,
                        blockerReason = "Tap dispatch failed or Accessibility Service unavailable.",
                        activeIndicatorVisible = false
                    )
                    return@launch
                }
                count++
                if (!stopRequested) {
                    _state.value = _state.value.copy(completedTaps = count)
                }
                if (count < valid.maxRepeats) {
                    delay(valid.intervalMs)
                }
            }
            if (!stopRequested) {
                _state.value = _state.value.copy(
                    status = AutoClickerStatus.COMPLETED,
                    activeIndicatorVisible = false
                )
            }
        }

        return Result.success(_state.value)
    }

    fun pause() {
        if (_state.value.status == AutoClickerStatus.RUNNING) {
            isPausedFlag = true
            _state.value = _state.value.copy(status = AutoClickerStatus.PAUSED, activeIndicatorVisible = true)
        }
    }

    fun resume() {
        if (_state.value.status == AutoClickerStatus.PAUSED) {
            isPausedFlag = false
            _state.value = _state.value.copy(status = AutoClickerStatus.RUNNING, activeIndicatorVisible = true)
        }
    }

    fun emergencyStop(reason: String = "Emergency stopped by user") {
        stopRequested = true
        runnerJob?.cancel()
        runnerJob = null
        isPausedFlag = false
        _state.value = _state.value.copy(
            status = AutoClickerStatus.STOPPED,
            blockerReason = reason,
            activeIndicatorVisible = false
        )
    }
}
