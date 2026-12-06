package heading.ai.ztra.network.provider

import heading.ai.ztra.security.SecretStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URI
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class CredentialSource(val label: String) {
    KEYSTORE_BYOK("Local Keystore (BYOK)"),
    OPTIONAL_HTTPS_PROXY("Custom HTTPS Proxy Adapter")
}

data class ProviderProxyConfig(
    val enabled: Boolean = false,
    val proxyBaseUrl: String = "",
    val proxyToken: String = "",
    val hasToken: Boolean = false
) {
    val isActive: Boolean
        get() = enabled && proxyBaseUrl.isNotBlank()

    fun maskedToken(): String = when {
        proxyToken.isBlank() && !hasToken -> "None"
        proxyToken.length <= 8 -> "••••••••"
        else -> "${proxyToken.take(4)}••••${proxyToken.takeLast(4)}"
    }

    /**
     * Resolves an upstream provider URL either directly or through the user's validated HTTPS proxy.
     * Direct upstream URL metadata is passed cleanly via `X-Heading-Target-Provider` and `X-Heading-Target-Url`.
     */
    fun resolveEndpoint(directUrl: String, providerId: String): Pair<String, Map<String, String>> {
        if (!isActive) return directUrl to emptyMap()
        val validated = validateProxyBaseUrl(proxyBaseUrl).getOrElse { err ->
            throw IllegalStateException(err.message ?: "Invalid HTTPS proxy configuration")
        }
        val upstreamUri = URI(directUrl)
        val pathAndQuery = buildString {
            val rawPath = upstreamUri.rawPath.orEmpty()
            if (rawPath.isNotEmpty()) append(rawPath) else append("/")
            if (!upstreamUri.rawQuery.isNullOrBlank()) append("?${upstreamUri.rawQuery}")
        }
        val baseClean = validated.trimEnd('/')
        val targetUrl = "$baseClean$pathAndQuery"
        val headers = linkedMapOf(
            "X-Heading-Target-Provider" to providerId,
            "X-Heading-Target-Url" to directUrl
        )
        if (proxyToken.isNotBlank()) {
            headers["X-Heading-Proxy-Token"] = proxyToken
        }
        return targetUrl to headers
    }

    companion object {
        fun validateProxyBaseUrl(rawUrl: String): Result<String> {
            val trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("Enter an HTTPS proxy base URL first."))
            }
            if (trimmed.contains("@")) {
                return Result.failure(IllegalArgumentException("Proxy URL must not embed credentials."))
            }
            val uri = try {
                URI(trimmed)
            } catch (_: Exception) {
                return Result.failure(IllegalArgumentException("Invalid proxy URL syntax."))
            }
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme != "https") {
                return Result.failure(IllegalArgumentException("Security policy requires https:// for custom AI proxy endpoints."))
            }
            val host = uri.host?.trim().orEmpty()
            if (host.isEmpty() || !host.contains('.')) {
                return Result.failure(IllegalArgumentException("Proxy URL must include a valid HTTPS domain host."))
            }
            return Result.success(trimmed)
        }
    }
}

class ProviderCredentialResolver(private val secretStorage: SecretStorage) {

    fun loadProxyConfig(): ProviderProxyConfig {
        val enabled = secretStorage.getSecureString(KEY_PROXY_ENABLED, "false").equals("true", ignoreCase = true)
        val url = secretStorage.getSecureString(KEY_PROXY_BASE_URL, "").trim()
        val token = secretStorage.getSecureString(KEY_PROXY_AUTH_TOKEN, "").trim()
        return ProviderProxyConfig(
            enabled = enabled,
            proxyBaseUrl = url,
            proxyToken = token,
            hasToken = token.isNotEmpty()
        )
    }

    fun saveProxyConfig(enabled: Boolean, baseUrl: String, newToken: String?): Result<ProviderProxyConfig> {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (enabled || cleanUrl.isNotEmpty()) {
            val validation = ProviderProxyConfig.validateProxyBaseUrl(cleanUrl)
            if (validation.isFailure) {
                return Result.failure(validation.exceptionOrNull()!!)
            }
        }
        secretStorage.putSecureString(KEY_PROXY_ENABLED, enabled.toString())
        if (cleanUrl.isEmpty()) {
            secretStorage.removeSecureKey(KEY_PROXY_BASE_URL)
        } else {
            secretStorage.putSecureString(KEY_PROXY_BASE_URL, cleanUrl)
        }
        if (newToken != null) {
            val cleanToken = newToken.trim()
            if (cleanToken.isEmpty()) {
                secretStorage.removeSecureKey(KEY_PROXY_AUTH_TOKEN)
            } else {
                secretStorage.putSecureString(KEY_PROXY_AUTH_TOKEN, cleanToken)
            }
        }
        return Result.success(loadProxyConfig())
    }

    fun clearProxyConfig(): ProviderProxyConfig {
        secretStorage.removeSecureKey(KEY_PROXY_ENABLED)
        secretStorage.removeSecureKey(KEY_PROXY_BASE_URL)
        secretStorage.removeSecureKey(KEY_PROXY_AUTH_TOKEN)
        return ProviderProxyConfig()
    }

    fun activeCredentialSource(): CredentialSource =
        if (loadProxyConfig().isActive) CredentialSource.OPTIONAL_HTTPS_PROXY else CredentialSource.KEYSTORE_BYOK

    companion object {
        private const val KEY_PROXY_ENABLED = "ai_proxy_enabled"
        private const val KEY_PROXY_BASE_URL = "ai_proxy_base_url"
        private const val KEY_PROXY_AUTH_TOKEN = "ai_proxy_auth_token"
    }
}

internal object ProviderHttpSupport {
    suspend fun executeCancellable(client: OkHttpClient, request: Request): Response {
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation {
                call.cancel()
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isCancelled || call.isCanceled()) {
                        continuation.resumeWithException(CancellationException("Request cancelled", e))
                    } else {
                        continuation.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    if (continuation.isCancelled) {
                        response.close()
                        return
                    }
                    continuation.resume(response)
                }
            })
        }
    }
}
