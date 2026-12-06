package heading.ai.ztra.mcp

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import heading.ai.ztra.data.preferences.NetworkMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ParsedPairingTarget(
    val url: String,
    val pin: String,
    val type: String = "desktop"
)

data class DiscoveredDesktopHost(
    val baseUrl: String,
    val name: String,
    val os: String,
    val service: String,
    val pinActive: Boolean,
    val via: String
)

/**
 * Clean-room local discovery & pairing-URI parser for HEADING Desktop Agents and MCP Hosts.
 * Supports:
 * 1) `heading-pair://v1?url=http://192.168.1.42:8765&pin=123456&type=desktop`
 * 2) JSON pairing payloads (`{"url":"...","pin":"..."}`)
 * 3) NSD/mDNS service resolution (`_heading-agent._tcp.`, `_heading-mcp._tcp.`) + bounded LAN HTTP probe.
 */
object LanDesktopDiscovery {

    private val probeHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(260, TimeUnit.MILLISECONDS)
            .readTimeout(450, TimeUnit.MILLISECONDS)
            .build()
    }

    fun parsePairingPayload(rawInput: String): ParsedPairingTarget? {
        val raw = rawInput.trim()
        if (raw.isEmpty()) return null

        if (raw.startsWith("heading-pair://", ignoreCase = true)) {
            return runCatching {
                val uri = URI(raw)
                val query = uri.rawQuery.orEmpty()
                val params = mutableMapOf<String, String>()
                query.split("&").forEach { part ->
                    val idx = part.indexOf('=')
                    if (idx > 0) {
                        val k = URLDecoder.decode(part.substring(0, idx), "UTF-8").lowercase()
                        val v = URLDecoder.decode(part.substring(idx + 1), "UTF-8").trim()
                        params[k] = v
                    }
                }
                val url = params["url"]?.trim()?.trimEnd('/').orEmpty()
                val pin = params["pin"].orEmpty().filter { it.isDigit() }.take(8)
                val type = params["type"]?.ifBlank { "desktop" } ?: "desktop"
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    ParsedPairingTarget(url = url, pin = pin, type = type)
                } else {
                    null
                }
            }.getOrNull()
        }

        if (raw.startsWith("{")) {
            return runCatching {
                val json = JSONObject(raw)
                val url = json.optString("url", json.optString("baseUrl", "")).trim().trimEnd('/')
                val pin = json.optString("pin", "").trim().filter { it.isDigit() }.take(8)
                val type = json.optString("type", "desktop").ifBlank { "desktop" }
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    ParsedPairingTarget(url = url, pin = pin, type = type)
                } else {
                    null
                }
            }.getOrNull()
        }

        val urlRegex = Regex("""https?://[^\s,;]+""", RegexOption.IGNORE_CASE)
        val urlMatch = urlRegex.find(raw)?.value?.trimEnd('/', ',', ';')
        if (urlMatch != null) {
            val remainder = raw.replace(urlMatch, " ")
            val pinMatch = Regex("""\b\d{6}\b""").find(remainder)?.value.orEmpty()
            return ParsedPairingTarget(url = urlMatch, pin = pinMatch, type = "desktop")
        }

        return null
    }

    suspend fun discoverLocalHosts(
        context: Context,
        networkMode: NetworkMode,
        extraCandidateUrls: List<String> = emptyList(),
        httpClient: OkHttpClient = probeHttpClient
    ): List<DiscoveredDesktopHost> = withContext(Dispatchers.IO) {
        if (networkMode == NetworkMode.OFFLINE_ONLY) {
            return@withContext emptyList()
        }

        val discovered = ConcurrentHashMap<String, DiscoveredDesktopHost>()

        // 1. Best-effort mDNS / NSD browse for explicit HEADING services
        val nsdUrls = runCatching { browseNsdServiceUrls(context, timeoutMs = 950L) }.getOrDefault(emptyList())

        // 2. Bounded local loopback, emulator host, and local /24 subnet candidate URLs
        val candidateUrls = LinkedHashSet<String>().apply {
            addAll(extraCandidateUrls.map { it.trim().trimEnd('/') }.filter { it.startsWith("http") })
            addAll(nsdUrls.map { it.trim().trimEnd('/') })
            add("http://127.0.0.1:8765")
            add("http://10.0.2.2:8765")
            localIpv4Addresses().forEach { localIp ->
                val prefix = localIp.substringBeforeLast('.')
                if (prefix.count { it == '.' } == 2) {
                    // Probe common gateway / workstation leases + fast local subnet sweep
                    for (hostOctet in 1..254) {
                        val candidateIp = "$prefix.$hostOctet"
                        if (candidateIp != localIp) {
                            add("http://$candidateIp:8765")
                        }
                    }
                }
            }
        }

        // Probe in bounded parallel chunks of 48 sockets so scan completes within ~1.6s
        candidateUrls.chunked(48).forEach { batch ->
            coroutineScope {
                batch.map { baseUrl ->
                    async {
                        if (!NetworkMode.isLanOrLoopbackUrl(baseUrl) && networkMode != NetworkMode.ONLINE_ALLOWED) {
                            return@async
                        }
                        val hostInfo = probeDesktopPairInfo(baseUrl, httpClient, via = if (nsdUrls.contains(baseUrl)) "mDNS" else "LAN Scan")
                        if (hostInfo != null) {
                            discovered[hostInfo.baseUrl] = hostInfo
                        }
                    }
                }.awaitAll()
            }
        }

        discovered.values.sortedBy { it.name.lowercase() }
    }

    internal fun probeDesktopPairInfo(
        baseUrl: String,
        httpClient: OkHttpClient = probeHttpClient,
        via: String = "LAN Scan"
    ): DiscoveredDesktopHost? {
        return try {
            val req = Request.Builder()
                .url("$baseUrl/api/pair/info")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                val service = json.optString("service", "")
                if (!service.contains("heading", ignoreCase = true)) return null
                val platformObj = json.optJSONObject("platform")
                val osLabel = platformObj?.let {
                    "${it.optString("os", "Desktop")} ${it.optString("version", "")}".trim()
                } ?: json.optString("os", "Desktop")
                DiscoveredDesktopHost(
                    baseUrl = baseUrl,
                    name = json.optString("hostname", baseUrl).ifBlank { baseUrl },
                    os = osLabel,
                    service = service,
                    pinActive = json.optBoolean("pairing_pin_active", true),
                    via = via
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun localIpv4Addresses(): List<String> {
        return try {
            val out = mutableListOf<String>()
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        addr.hostAddress?.let { out.add(it) }
                    }
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun browseNsdServiceUrls(context: Context, timeoutMs: Long): List<String> {
        val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
            ?: return emptyList()
        val found = ConcurrentHashMap.newKeySet<String>()
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()
        val serviceTypes = listOf("_heading-agent._tcp.", "_heading-mcp._tcp.")

        withTimeoutOrNull(timeoutMs) {
            serviceTypes.forEach { serviceType ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String?) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                        val info = serviceInfo ?: return
                        runCatching {
                            @Suppress("DEPRECATION")
                            nsd.resolveService(info, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(si: NsdServiceInfo?, errorCode: Int) {}
                                override fun onServiceResolved(resolved: NsdServiceInfo?) {
                                    @Suppress("DEPRECATION")
                                    val hostIp = resolved?.host?.hostAddress ?: return
                                    val port = resolved.port.takeIf { it > 0 } ?: 8765
                                    found.add("http://$hostIp:$port")
                                }
                            })
                        }
                    }
                    override fun onServiceLost(serviceInfo: NsdServiceInfo?) {}
                    override fun onDiscoveryStopped(serviceType: String?) {}
                    override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                }
                listeners.add(listener)
                runCatching { nsd.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener) }
            }
            kotlinx.coroutines.delay(timeoutMs - 80L)
        }
        listeners.forEach { listener ->
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
        return found.toList()
    }
}
