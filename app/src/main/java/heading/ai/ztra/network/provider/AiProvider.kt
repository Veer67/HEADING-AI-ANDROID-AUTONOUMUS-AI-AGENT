package heading.ai.ztra.network.provider

data class ProviderCapabilities(
    val supportsStreaming: Boolean = true,
    val supportsVision: Boolean = false,
    val supportsVoiceLive: Boolean = false,
    val supportsTools: Boolean = false
)

data class ProviderModel(
    val id: String,
    val displayName: String,
    val providerId: String,
    val supportsVision: Boolean = false,
    val contextWindow: Int = 128000,
    val capabilities: ProviderCapabilities = ProviderCapabilities(supportsVision = supportsVision)
)

data class ProviderHealth(
    val providerId: String,
    val reachable: Boolean,
    val statusLabel: String,
    val latencyMs: Long? = null,
    val errorMessage: String? = null,
    val checkedAtMs: Long = System.currentTimeMillis()
)

data class ProviderMessage(
    val role: String, // "system", "user", "assistant"
    val content: String,
    val imageBase64: String? = null,
    val imageMimeType: String? = null
)

interface AiProvider {
    val providerId: String
    val displayName: String
    val capabilities: ProviderCapabilities

    fun getModels(): List<ProviderModel>

    suspend fun testConnection(apiKey: String): ProviderHealth

    suspend fun testConnection(
        apiKey: String,
        proxyConfig: ProviderProxyConfig
    ): ProviderHealth = testConnection(apiKey)

    suspend fun sendMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String
    ): Result<String>

    suspend fun sendMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String,
        proxyConfig: ProviderProxyConfig
    ): Result<String> = sendMessage(model, messages, apiKey)

    suspend fun streamMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String,
        onToken: (String) -> Unit
    ): Result<String>

    suspend fun streamMessage(
        model: String,
        messages: List<ProviderMessage>,
        apiKey: String,
        proxyConfig: ProviderProxyConfig,
        onToken: (String) -> Unit
    ): Result<String> = streamMessage(model, messages, apiKey, onToken)
}
