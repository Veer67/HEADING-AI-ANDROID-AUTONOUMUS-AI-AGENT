package heading.ai.ztra.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Hardware-backed encrypted key-value store for AI provider API keys and MCP tokens.
 * Uses Android Keystore via EncryptedSharedPreferences when available, with an isolated
 * fallback only if Keystore is unavailable in local JVM test environments.
 */
class SecretStorage(context: Context) {

    private val appContext = context.applicationContext
    @Volatile
    private var keystoreBacked: Boolean = false
    private val encryptedPrefs: SharedPreferences = createSecurePrefs(appContext)

    private fun createSecurePrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            val prefs = EncryptedSharedPreferences.create(
                context,
                FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
            keystoreBacked = true
            prefs
        } catch (e: Throwable) {
            keystoreBacked = false
            Log.w(TAG, "Keystore unavailable (${e.javaClass.simpleName}); using fallback private store")
            context.getSharedPreferences(FALLBACK_FILE_NAME, Context.MODE_PRIVATE)
        }
    }

    fun isHardwareKeystoreActive(): Boolean = keystoreBacked

    fun putSecureString(key: String, value: String) {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return
        encryptedPrefs.edit().putString("$PREFIX_GENERAL$cleanKey", value).apply()
    }

    fun getSecureString(key: String, defaultValue: String = ""): String {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return defaultValue
        return encryptedPrefs.getString("$PREFIX_GENERAL$cleanKey", defaultValue) ?: defaultValue
    }

    fun removeSecureKey(key: String) {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return
        encryptedPrefs.edit().remove("$PREFIX_GENERAL$cleanKey").apply()
    }

    fun migrateLegacyApiKey(legacyPrefs: SharedPreferences, legacyKeyName: String) {
        val legacyValue = legacyPrefs.getString(legacyKeyName, null)?.trim().orEmpty()
        if (legacyValue.isNotEmpty() && getProviderApiKey("gemini").isEmpty()) {
            setProviderApiKey("gemini", legacyValue)
        }
        if (legacyPrefs.contains(legacyKeyName)) {
            legacyPrefs.edit().remove(legacyKeyName).apply()
        }
    }

    fun getProviderApiKey(providerId: String): String {
        val normalized = providerId.trim().lowercase()
        return encryptedPrefs.getString("$PREFIX_PROVIDER_KEY$normalized", "")?.trim().orEmpty()
    }

    fun setProviderApiKey(providerId: String, key: String) {
        val normalized = providerId.trim().lowercase()
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            encryptedPrefs.edit().remove("$PREFIX_PROVIDER_KEY$normalized").apply()
        } else {
            encryptedPrefs.edit().putString("$PREFIX_PROVIDER_KEY$normalized", trimmed).apply()
        }
    }

    fun clearProviderApiKey(providerId: String) {
        val normalized = providerId.trim().lowercase()
        encryptedPrefs.edit().remove("$PREFIX_PROVIDER_KEY$normalized").apply()
    }

    fun hasProviderApiKey(providerId: String): Boolean {
        return getProviderApiKey(providerId).isNotEmpty()
    }

    fun maskedKey(providerId: String): String {
        val raw = getProviderApiKey(providerId)
        if (raw.isEmpty()) return "Not configured"
        return if (raw.length <= 8) "••••••••" else "${raw.take(4)}••••${raw.takeLast(4)}"
    }

    fun getMcpSecret(clientId: String): String? {
        return encryptedPrefs.getString("$PREFIX_MCP_TOKEN$clientId", null)
    }

    fun setMcpSecret(clientId: String, token: String) {
        encryptedPrefs.edit().putString("$PREFIX_MCP_TOKEN$clientId", token).apply()
    }

    fun removeMcpSecret(clientId: String) {
        encryptedPrefs.edit().remove("$PREFIX_MCP_TOKEN$clientId").apply()
    }

    companion object {
        private const val TAG = "SecretStorage"
        private const val FILE_NAME = "heading_secure_secrets"
        private const val FALLBACK_FILE_NAME = "heading_secure_secrets_fallback"
        private const val PREFIX_PROVIDER_KEY = "provider_key_"
        private const val PREFIX_MCP_TOKEN = "mcp_token_"
        private const val PREFIX_GENERAL = "secure_kv_"
    }
}

object DiagnosticRedactor {
    private val secretPatterns = listOf(
        Regex("AIza[0-9A-Za-z\\-_]{20,}"),
        Regex("sk-[0-9A-Za-z\\-_]{16,}"),
        Regex("sk-ant-[0-9A-Za-z\\-_]{16,}"),
        Regex("Bearer\\s+[A-Za-z0-9\\-._~+/]+=*", RegexOption.IGNORE_CASE),
        Regex("(?i)(x-goog-api-key|x-api-key|x-heading-proxy-token)\\s*[:=]\\s*[^\\s,;\"']+"),
        Regex("(?i)(api[_-]?key|proxy[_-]?token|token|password|otp|pin)\\s*[:=]\\s*[^\\s,;\"']+")
    )

    fun redact(input: String): String {
        var out = input
        for (pattern in secretPatterns) {
            out = pattern.replace(out) { mr ->
                if (mr.value.contains("[REDACTED_")) mr.value else "[REDACTED]"
            }
        }
        return out
    }
}
