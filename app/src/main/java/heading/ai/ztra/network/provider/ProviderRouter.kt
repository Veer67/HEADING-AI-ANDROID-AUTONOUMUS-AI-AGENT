package heading.ai.ztra.network.provider

import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.data.preferences.NetworkMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class CloudBlockedByNetworkModeException(
    val mode: NetworkMode,
    message: String
) : IllegalStateException(message)

class CloudConsentRequiredException(
    val providerId: String,
    val modelId: String,
    message: String = "Ask Before Cloud is active. Approve sending this request to $providerId ($modelId)?"
) : IllegalStateException(message)

data class ModelRateCard(
    val inputUsdPerMillion: Double,
    val outputUsdPerMillion: Double,
    val sourceLabel: String = "Published list rate (est.)"
)

data class ProviderCostEstimate(
    val modelId: String,
    val estimatedCostUsd: Double?,
    val rateAvailable: Boolean,
    val pricingLabel: String
)

object ProviderCostEstimator {
    private val rateCards = mapOf(
        "gemini-2.5-flash" to ModelRateCard(0.15, 0.60),
        "gemini-2.5-pro" to ModelRateCard(1.25, 10.00),
        "gemini-2.0-flash" to ModelRateCard(0.10, 0.40),
        "gpt-4o" to ModelRateCard(2.50, 10.00),
        "gpt-4o-mini" to ModelRateCard(0.15, 0.60),
        "claude-3-5-sonnet-20241022" to ModelRateCard(3.00, 15.00),
        "claude-3-5-haiku-20241022" to ModelRateCard(0.80, 4.00),
        "deepseek-chat" to ModelRateCard(0.27, 1.10),
        "deepseek-reasoner" to ModelRateCard(0.55, 2.19),
        "mistral-large-latest" to ModelRateCard(2.00, 6.00),
        "mistral-small-latest" to ModelRateCard(0.20, 0.60)
    )

    fun estimate(
        modelId: String,
        approxInputTokens: Int,
        approxOutputTokens: Int
    ): ProviderCostEstimate {
        val cleanModel = modelId.trim().removePrefix("models/")
        val card = rateCards[cleanModel]
            ?: return ProviderCostEstimate(
                modelId = modelId,
                estimatedCostUsd = null,
                rateAvailable = false,
                pricingLabel = "Cost Rate Unavailable"
            )
        val inputUsd = (approxInputTokens.coerceAtLeast(0) / 1_000_000.0) * card.inputUsdPerMillion
        val outputUsd = (approxOutputTokens.coerceAtLeast(0) / 1_000_000.0) * card.outputUsdPerMillion
        val total = inputUsd + outputUsd
        return ProviderCostEstimate(
            modelId = modelId,
            estimatedCostUsd = total,
            rateAvailable = true,
            pricingLabel = "Est. ~$${String.format(java.util.Locale.US, "%.4f", total)} (${card.sourceLabel})"
        )
    }
}

/**
 * Capability-aware multi-provider router supporting Gemini, OpenAI, Anthropic Claude,
 * DeepSeek, Qwen, Mistral, and OpenRouter.
 *
 * Security & Honesty invariants:
 * - Keys are loaded strictly from encrypted SecretStorage.
 * - Silent fallback to Gemini (or any other provider) is DISABLED; fallback occurs only
 *   when explicitly requested with user consent.
 * - Enforces the active 4-state NetworkMode before any cloud transport runs.
 * - Transient 429/5xx errors retry with bounded exponential backoff; repeated failures apply
 *   temporary per-provider cooldowns and disclose honest rate/cost availability.
 */
class ProviderRouter internal constructor(
    private val backoffDelayFn: suspend (Long) -> Unit = { ms -> delay(ms) }
) {

    private val geminiProvider = GeminiProvider()
    private val openAiProvider = OpenAiCompatibleProvider(
        providerId = "openai",
        displayName = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        defaultModels = listOf(
            ProviderModel("gpt-4o", "GPT-4o (Multimodal)", "openai", supportsVision = true, contextWindow = 128000),
            ProviderModel("gpt-4o-mini", "GPT-4o Mini (Fast)", "openai", supportsVision = true, contextWindow = 128000)
        )
    )
    private val claudeProvider = ClaudeProvider()
    private val deepSeekProvider = OpenAiCompatibleProvider(
        providerId = "deepseek",
        displayName = "DeepSeek",
        baseUrl = "https://api.deepseek.com",
        defaultModels = listOf(
            ProviderModel("deepseek-chat", "DeepSeek-V3", "deepseek", supportsVision = false, contextWindow = 64000),
            ProviderModel("deepseek-reasoner", "DeepSeek-R1 (Reasoning)", "deepseek", supportsVision = false, contextWindow = 64000)
        )
    )
    private val qwenProvider = OpenAiCompatibleProvider(
        providerId = "qwen",
        displayName = "Qwen (Alibaba)",
        baseUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
        defaultModels = listOf(
            ProviderModel("qwen-plus", "Qwen Plus", "qwen", supportsVision = false, contextWindow = 131072),
            ProviderModel("qwen-turbo", "Qwen Turbo", "qwen", supportsVision = false, contextWindow = 131072)
        )
    )
    private val mistralProvider = OpenAiCompatibleProvider(
        providerId = "mistral",
        displayName = "Mistral AI",
        baseUrl = "https://api.mistral.ai/v1",
        defaultModels = listOf(
            ProviderModel("mistral-large-latest", "Mistral Large", "mistral", supportsVision = false, contextWindow = 128000),
            ProviderModel("mistral-small-latest", "Mistral Small", "mistral", supportsVision = false, contextWindow = 128000)
        )
    )
    private val openRouterProvider = OpenAiCompatibleProvider(
        providerId = "openrouter",
        displayName = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
        defaultModels = listOf(
            ProviderModel("openrouter/auto", "OpenRouter Auto", "openrouter", supportsVision = true, contextWindow = 128000),
            ProviderModel("google/gemini-2.5-flash", "Gemini 2.5 Flash (via OR)", "openrouter", supportsVision = true, contextWindow = 1048576)
        ),
        extraHeaders = mapOf("X-Title" to "HEADING AI Android")
    )

    private val providers = linkedMapOf<String, AiProvider>(
        "gemini" to geminiProvider,
        "openai" to openAiProvider,
        "claude" to claudeProvider,
        "deepseek" to deepSeekProvider,
        "qwen" to qwenProvider,
        "mistral" to mistralProvider,
        "openrouter" to openRouterProvider
    )

    private val _activeProviderId = MutableStateFlow("gemini")
    val activeProviderId: StateFlow<String> = _activeProviderId.asStateFlow()

    private val _activeModelId = MutableStateFlow("gemini-2.5-flash")
    val activeModelId: StateFlow<String> = _activeModelId.asStateFlow()

    private val _networkMode = MutableStateFlow(NetworkMode.ONLINE_ALLOWED)
    val networkMode: StateFlow<NetworkMode> = _networkMode.asStateFlow()

    private val _healthStates = MutableStateFlow<Map<String, ProviderHealth>>(emptyMap())
    val healthStates: StateFlow<Map<String, ProviderHealth>> = _healthStates.asStateFlow()

    private val _usageSnapshots = MutableStateFlow<Map<String, ProviderUsageSnapshot>>(emptyMap())
    val usageSnapshots: StateFlow<Map<String, ProviderUsageSnapshot>> = _usageSnapshots.asStateFlow()

    private val _disabledProviderIds = MutableStateFlow<Set<String>>(emptySet())
    val disabledProviderIds: StateFlow<Set<String>> = _disabledProviderIds.asStateFlow()

    private val _proxyConfig = MutableStateFlow(ProviderProxyConfig())
    val proxyConfig: StateFlow<ProviderProxyConfig> = _proxyConfig.asStateFlow()

    @Volatile
    private var offlineProvider: AiProvider? = null

    fun registerOfflineProvider(provider: AiProvider) {
        offlineProvider = provider
    }

    fun getOfflineProvider(): AiProvider? = offlineProvider

    internal fun registerProviderForTest(provider: AiProvider) {
        providers[provider.providerId] = provider
    }

    fun clearCooldown(providerId: String) {
        val current = _usageSnapshots.value[providerId] ?: return
        _usageSnapshots.value = _usageSnapshots.value + (providerId to current.copy(cooldownUntilMs = 0L))
    }

    fun syncFromPreferences(preferences: AppPreferences) {
        val pid = preferences.activeProviderId
        val mid = preferences.activeProviderModel
        _networkMode.value = preferences.networkMode
        _disabledProviderIds.value = preferences.disabledProviderIds
        _proxyConfig.value = ProviderCredentialResolver(preferences.secretStorage).loadProxyConfig()
        if (providers.containsKey(pid)) {
            _activeProviderId.value = pid
            val validIds = providers[pid]?.getModels()?.map { it.id }.orEmpty()
            _activeModelId.value = if (mid.isNotBlank() && (validIds.isEmpty() || mid in validIds || pid != "gemini")) {
                mid
            } else {
                providers[pid]?.getModels()?.firstOrNull()?.id.orEmpty()
            }
        }
    }

    fun updateProxyConfig(
        preferences: AppPreferences,
        enabled: Boolean,
        baseUrl: String,
        newToken: String?
    ): Result<ProviderProxyConfig> {
        val res = ProviderCredentialResolver(preferences.secretStorage).saveProxyConfig(enabled, baseUrl, newToken)
        res.onSuccess { _proxyConfig.value = it }
        return res
    }

    fun clearProxyConfig(preferences: AppPreferences): ProviderProxyConfig {
        val cleared = ProviderCredentialResolver(preferences.secretStorage).clearProxyConfig()
        _proxyConfig.value = cleared
        return cleared
    }

    fun isProviderEnabled(providerId: String): Boolean = providerId !in _disabledProviderIds.value

    fun setProviderEnabled(providerId: String, enabled: Boolean, preferences: AppPreferences? = null) {
        val next = if (enabled) _disabledProviderIds.value - providerId else _disabledProviderIds.value + providerId
        _disabledProviderIds.value = next
        preferences?.disabledProviderIds = next
    }

    fun getAllProviders(): List<AiProvider> = providers.values.toList()

    fun getProvider(id: String): AiProvider? =
        if (id == offlineProvider?.providerId) offlineProvider else providers[id]

    fun getActiveCapabilities(): ProviderCapabilities {
        val provider = getProvider(_activeProviderId.value) ?: geminiProvider
        val model = provider.getModels().firstOrNull { it.id == _activeModelId.value }
        return model?.capabilities ?: provider.capabilities
    }

    fun setNetworkMode(mode: NetworkMode, preferences: AppPreferences? = null) {
        _networkMode.value = mode
        preferences?.networkMode = mode
    }

    fun setActiveProvider(providerId: String, modelId: String? = null, preferences: AppPreferences? = null) {
        val target = getProvider(providerId)
        if (target != null) {
            _activeProviderId.value = providerId
            val resolvedModel = modelId?.takeIf { it.isNotBlank() }
                ?: target.getModels().firstOrNull()?.id
                ?: ""
            _activeModelId.value = resolvedModel
            preferences?.activeProviderId = providerId
            preferences?.activeProviderModel = resolvedModel
        }
    }

    fun checkCloudPolicy(
        mode: NetworkMode,
        providerId: String,
        modelId: String,
        approvedForThisTurn: Boolean = false
    ): Result<Unit> {
        if (providerId == LiteRtLmProvider.PROVIDER_ID) {
            return Result.success(Unit)
        }
        return when (mode) {
            NetworkMode.OFFLINE_ONLY -> Result.failure(
                CloudBlockedByNetworkModeException(
                    mode,
                    "Offline-Only Mode is active. Cloud provider '$providerId' cannot be contacted."
                )
            )
            NetworkMode.LAN_ONLY -> Result.failure(
                CloudBlockedByNetworkModeException(
                    mode,
                    "LAN-Only Mode is active. Public cloud provider '$providerId' is blocked; only paired LAN desktop companions are allowed."
                )
            )
            NetworkMode.ASK_BEFORE_CLOUD -> if (approvedForThisTurn) {
                Result.success(Unit)
            } else {
                Result.failure(CloudConsentRequiredException(providerId, modelId))
            }
            NetworkMode.ONLINE_ALLOWED -> Result.success(Unit)
        }
    }

    suspend fun testConnection(
        providerId: String,
        apiKey: String,
        mode: NetworkMode = NetworkMode.ONLINE_ALLOWED
    ): ProviderHealth {
        if (providerId != LiteRtLmProvider.PROVIDER_ID && (mode == NetworkMode.OFFLINE_ONLY || mode == NetworkMode.LAN_ONLY)) {
            val health = ProviderHealth(
                providerId = providerId,
                reachable = false,
                statusLabel = "Blocked (${mode.label})",
                errorMessage = "Switch Network Mode to Online Allowed to probe public cloud APIs"
            )
            _healthStates.value = _healthStates.value + (providerId to health)
            return health
        }
        val provider = getProvider(providerId)
            ?: return ProviderHealth(providerId, false, "Unknown Provider", errorMessage = "Provider $providerId not registered")
        val health = provider.testConnection(apiKey, _proxyConfig.value)
        _healthStates.value = _healthStates.value + (providerId to health)
        return health
    }

    suspend fun sendMessage(
        messages: List<ProviderMessage>,
        apiKey: String,
        mode: NetworkMode = _networkMode.value,
        approvedForThisTurn: Boolean = false,
        allowExplicitFallback: Boolean = false,
        explicitFallbackProviderId: String? = null,
        explicitFallbackApiKey: String = ""
    ): Result<String> {
        val provider = getProvider(_activeProviderId.value) ?: geminiProvider
        val model = _activeModelId.value
        if (!isProviderEnabled(provider.providerId)) {
            return Result.failure(IllegalStateException("Provider '${provider.displayName}' is disabled in AI Providers settings."))
        }
        val policyCheck = checkCloudPolicy(mode, provider.providerId, model, approvedForThisTurn)
        if (policyCheck.isFailure) {
            return Result.failure(policyCheck.exceptionOrNull()!!)
        }
        checkCooldown(provider.providerId)?.let { blockedErr ->
            return Result.failure(blockedErr)
        }

        val started = System.currentTimeMillis()
        val activeProxy = _proxyConfig.value
        val (primaryResult, retriesUsed) = executeWithRetry {
            provider.sendMessage(model, messages, apiKey, activeProxy)
        }
        val inputChars = messages.sumOf { it.content.length }
        val outputChars = primaryResult.getOrNull()?.length ?: 0
        recordUsage(
            providerId = provider.providerId,
            modelId = model,
            success = primaryResult.isSuccess,
            latencyMs = System.currentTimeMillis() - started,
            inputChars = inputChars,
            outputChars = outputChars,
            retriesUsed = retriesUsed,
            error = primaryResult.exceptionOrNull()?.message
        )
        if (primaryResult.isSuccess) return primaryResult

        if (allowExplicitFallback && !explicitFallbackProviderId.isNullOrBlank() && (explicitFallbackApiKey.isNotBlank() || activeProxy.isActive)) {
            val fbProvider = providers[explicitFallbackProviderId]
            if (fbProvider != null && fbProvider.providerId != provider.providerId) {
                val fbModel = fbProvider.getModels().firstOrNull()?.id.orEmpty()
                val fbStart = System.currentTimeMillis()
                val (fbResult, fbRetries) = executeWithRetry {
                    fbProvider.sendMessage(fbModel, messages, explicitFallbackApiKey, activeProxy)
                }
                recordUsage(
                    providerId = fbProvider.providerId,
                    modelId = fbModel,
                    success = fbResult.isSuccess,
                    latencyMs = System.currentTimeMillis() - fbStart,
                    inputChars = inputChars,
                    outputChars = fbResult.getOrNull()?.length ?: 0,
                    retriesUsed = fbRetries,
                    error = fbResult.exceptionOrNull()?.message
                )
                return fbResult.map { reply ->
                    "[Consented fallback via ${fbProvider.displayName} ($fbModel) after ${provider.displayName} error]\n$reply"
                }
            }
        }
        return primaryResult
    }

    suspend fun streamMessage(
        messages: List<ProviderMessage>,
        apiKey: String,
        mode: NetworkMode = _networkMode.value,
        approvedForThisTurn: Boolean = false,
        allowExplicitFallback: Boolean = false,
        explicitFallbackProviderId: String? = null,
        explicitFallbackApiKey: String = "",
        onToken: (String) -> Unit
    ): Result<String> {
        val provider = getProvider(_activeProviderId.value) ?: geminiProvider
        val model = _activeModelId.value
        if (!isProviderEnabled(provider.providerId)) {
            return Result.failure(IllegalStateException("Provider '${provider.displayName}' is disabled in AI Providers settings."))
        }
        val policyCheck = checkCloudPolicy(mode, provider.providerId, model, approvedForThisTurn)
        if (policyCheck.isFailure) {
            return Result.failure(policyCheck.exceptionOrNull()!!)
        }
        checkCooldown(provider.providerId)?.let { blockedErr ->
            return Result.failure(blockedErr)
        }

        val started = System.currentTimeMillis()
        val activeProxy = _proxyConfig.value
        val (primaryResult, retriesUsed) = executeWithRetry {
            provider.streamMessage(model, messages, apiKey, activeProxy, onToken)
        }
        val inputChars = messages.sumOf { it.content.length }
        val outputChars = primaryResult.getOrNull()?.length ?: 0
        recordUsage(
            providerId = provider.providerId,
            modelId = model,
            success = primaryResult.isSuccess,
            latencyMs = System.currentTimeMillis() - started,
            inputChars = inputChars,
            outputChars = outputChars,
            retriesUsed = retriesUsed,
            error = primaryResult.exceptionOrNull()?.message
        )
        if (primaryResult.isSuccess) return primaryResult

        if (allowExplicitFallback && !explicitFallbackProviderId.isNullOrBlank() && (explicitFallbackApiKey.isNotBlank() || activeProxy.isActive)) {
            val fbProvider = providers[explicitFallbackProviderId]
            if (fbProvider != null && fbProvider.providerId != provider.providerId) {
                val fbModel = fbProvider.getModels().firstOrNull()?.id.orEmpty()
                val fbStart = System.currentTimeMillis()
                val (fbResult, fbRetries) = executeWithRetry {
                    fbProvider.streamMessage(fbModel, messages, explicitFallbackApiKey, activeProxy, onToken)
                }
                recordUsage(
                    providerId = fbProvider.providerId,
                    modelId = fbModel,
                    success = fbResult.isSuccess,
                    latencyMs = System.currentTimeMillis() - fbStart,
                    inputChars = inputChars,
                    outputChars = fbResult.getOrNull()?.length ?: 0,
                    retriesUsed = fbRetries,
                    error = fbResult.exceptionOrNull()?.message
                )
                return fbResult
            }
        }
        return primaryResult
    }

    private fun checkCooldown(providerId: String): IllegalStateException? {
        val snap = _usageSnapshots.value[providerId] ?: return null
        val remainingMs = snap.cooldownUntilMs - System.currentTimeMillis()
        return if (remainingMs > 0L) {
            IllegalStateException(
                "Provider '$providerId' is in rate-limit cooldown (${(remainingMs / 1000L).coerceAtLeast(1)}s remaining)."
            )
        } else {
            null
        }
    }

    private suspend fun <T> executeWithRetry(
        maxAttempts: Int = 3,
        block: suspend () -> Result<T>
    ): Pair<Result<T>, Int> {
        var attempt = 0
        var lastResult: Result<T> = Result.failure(IllegalStateException("Unexecuted"))
        while (attempt < maxAttempts) {
            attempt++
            lastResult = block()
            if (lastResult.isSuccess) {
                return lastResult to (attempt - 1)
            }
            val err = lastResult.exceptionOrNull()
            if (!isTransientError(err) || attempt >= maxAttempts) {
                return lastResult to (attempt - 1)
            }
            val waitMs = 600L * (1 shl (attempt - 1)) // 600ms, 1200ms
            backoffDelayFn(waitMs)
        }
        return lastResult to (attempt - 1)
    }

    internal fun isTransientError(err: Throwable?): Boolean {
        if (err == null) return false
        if (err is SocketTimeoutException || err is UnknownHostException) return true
        val msg = err.message.orEmpty()
        return msg.contains("429") ||
            msg.contains("500") ||
            msg.contains("502") ||
            msg.contains("503") ||
            msg.contains("504") ||
            msg.contains("timeout", ignoreCase = true) ||
            msg.contains("rate limit", ignoreCase = true)
    }

    private fun recordUsage(
        providerId: String,
        modelId: String,
        success: Boolean,
        latencyMs: Long,
        inputChars: Int,
        outputChars: Int,
        retriesUsed: Int,
        error: String?
    ) {
        val current = _usageSnapshots.value[providerId] ?: ProviderUsageSnapshot(providerId)
        val inTok = (inputChars / 4).coerceAtLeast(if (inputChars > 0) 1 else 0)
        val outTok = (outputChars / 4).coerceAtLeast(if (outputChars > 0) 1 else 0)
        val estTokens = (inTok + outTok).coerceAtLeast(1)
        val costEst = ProviderCostEstimator.estimate(modelId, inTok, outTok)
        val isRateLimited = error?.contains("429") == true || error?.contains("rate limit", ignoreCase = true) == true
        val newRateLimitCount = current.rateLimitedCount + if (isRateLimited) 1 else 0
        val cooldown = if (isRateLimited) System.currentTimeMillis() + 30_000L else if (success) 0L else current.cooldownUntilMs

        val accumulatedCost = when {
            costEst.estimatedCostUsd == null -> current.estimatedCostUsd
            current.estimatedCostUsd == null -> costEst.estimatedCostUsd
            else -> current.estimatedCostUsd + costEst.estimatedCostUsd
        }

        val updated = current.copy(
            requestCount = current.requestCount + 1,
            successCount = current.successCount + if (success) 1 else 0,
            failureCount = current.failureCount + if (success) 0 else 1,
            estimatedTokensTotal = current.estimatedTokensTotal + estTokens,
            estimatedCostUsd = accumulatedCost,
            hasKnownRate = costEst.rateAvailable,
            costNote = if (costEst.rateAvailable) "Est. USD (published rate)" else "Rate Unavailable",
            lastLatencyMs = latencyMs,
            lastRetryCount = retriesUsed,
            lastError = error ?: if (success) null else current.lastError,
            rateLimitedCount = newRateLimitCount,
            cooldownUntilMs = cooldown
        )
        _usageSnapshots.value = _usageSnapshots.value + (providerId to updated)
    }

    companion object {
        val instance by lazy { ProviderRouter() }

        internal fun createTestInstance(backoffDelayFn: suspend (Long) -> Unit = {}): ProviderRouter {
            return ProviderRouter(backoffDelayFn = backoffDelayFn)
        }
    }
}

data class ProviderUsageSnapshot(
    val providerId: String,
    val requestCount: Int = 0,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val estimatedTokensTotal: Int = 0,
    val estimatedCostUsd: Double? = null,
    val hasKnownRate: Boolean = false,
    val costNote: String = "Rate Unavailable",
    val lastLatencyMs: Long = 0L,
    val lastRetryCount: Int = 0,
    val lastError: String? = null,
    val rateLimitedCount: Int = 0,
    val cooldownUntilMs: Long = 0L
)
