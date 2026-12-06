package heading.ai.ztra.data.preferences

import java.net.InetAddress
import java.net.URI

/**
 * Explicit four-state network execution policy for HEADING AI.
 * Offline-first honesty: cloud calls are strictly blocked in OFFLINE_ONLY and LAN_ONLY,
 * and require explicit per-turn approval in ASK_BEFORE_CLOUD.
 */
enum class NetworkMode(val label: String, val description: String) {
    OFFLINE_ONLY(
        label = "Offline Only",
        description = "Blocks all cloud LLM, search, and LAN companion requests. Uses local models, Room memory, Vosk STT, and SAF workspace tools only."
    ),
    LAN_ONLY(
        label = "LAN Only",
        description = "Allows paired local LAN desktop companions and local MCP traffic while blocking public cloud endpoints."
    ),
    ONLINE_ALLOWED(
        label = "Online Allowed",
        description = "Permits configured cloud AI providers and live Gemini audio alongside local tools."
    ),
    ASK_BEFORE_CLOUD(
        label = "Ask Before Cloud",
        description = "Prompts for explicit confirmation before dispatching any request to a public cloud AI provider."
    );

    fun allowsCloudRequests(approvedForThisTurn: Boolean = false): Boolean = when (this) {
        OFFLINE_ONLY -> false
        LAN_ONLY -> false
        ONLINE_ALLOWED -> true
        ASK_BEFORE_CLOUD -> approvedForThisTurn
    }

    fun allowsLanRequests(): Boolean = when (this) {
        OFFLINE_ONLY -> false
        LAN_ONLY, ONLINE_ALLOWED, ASK_BEFORE_CLOUD -> true
    }

    companion object {
        fun fromString(raw: String?): NetworkMode {
            val clean = raw?.trim()?.uppercase() ?: return ONLINE_ALLOWED
            return entries.firstOrNull { it.name == clean } ?: ONLINE_ALLOWED
        }

        fun isLanOrLoopbackUrl(urlString: String): Boolean {
            val uri = try {
                URI(urlString.trim())
            } catch (_: Exception) {
                return false
            }
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme != "http" && scheme != "https") return false

            val rawHost = uri.host?.lowercase()?.trim().orEmpty()
            val host = rawHost.removePrefix("[").removeSuffix("]").substringBefore("%")
            if (host.isBlank() || host == "0.0.0.0" || host == "::") return false

            if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "0:0:0:0:0:0:0:1" || host.endsWith(".local")) {
                return true
            }

            val octets = host.split(".")
            if (octets.size == 4 && octets.all { it.toIntOrNull() in 0..255 }) {
                val a = octets[0].toInt()
                val b = octets[1].toInt()
                if (a == 10) return true
                if (a == 172 && b in 16..31) return true
                if (a == 192 && b == 168) return true
                if (a == 127) return true
                return false
            }

            // IPv6 literal inspection only (avoid arbitrary external DNS lookups)
            if (!host.contains(":")) return false
            if (host.startsWith("fc") || host.startsWith("fd")) return true
            return try {
                val addr = InetAddress.getByName(host)
                !addr.isAnyLocalAddress && !addr.isLinkLocalAddress && (addr.isLoopbackAddress || addr.isSiteLocalAddress)
            } catch (_: Exception) {
                false
            }
        }
    }
}
