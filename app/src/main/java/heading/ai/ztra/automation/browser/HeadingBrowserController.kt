package heading.ai.ztra.automation.browser

import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.network.provider.ProviderRouter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

data class BrowserTabState(
    val tabId: String,
    val url: String,
    val title: String,
    val status: String,
    val updatedAtMs: Long
)

data class BrowserSessionSnapshot(
    val activeTabId: String? = null,
    val tabs: List<BrowserTabState> = emptyList(),
    val pendingHandoffReason: String? = null,
    val queuedDownloads: List<String> = emptyList(),
    val lastActionLog: String = "No browser actions executed yet."
)

/**
 * Controlled WebView DOM-first Browser Automation Engine implementing HEADING's 12 `browser_*` tools:
 * browser_open, browser_read, browser_act, browser_extract, browser_find, browser_wait,
 * browser_tabs, browser_upload, browser_download, browser_handoff, browser_screenshot, browser_close.
 *
 * Security invariants:
 * - Strictly HTTP/HTTPS URLs only (blocks file://, content://, javascript:, data:).
 * - Enforces NetworkMode (blocks external web browsing in OFFLINE_ONLY and LAN_ONLY).
 * - Never scrapes cookies, localStorage credentials, saved passwords, or payment/OTP fields.
 * - Requires user handoff for login, CAPTCHA, OTP, or sensitive form submissions.
 */
class HeadingBrowserController {

    companion object {
        const val MAX_ACTION_RETRIES = 3
        private val SENSITIVE_FIELD_PATTERNS = listOf(
            "password", "passcode", "otp", "cvv", "card", "pin", "ssn", "token", "secret"
        )
    }

    private val _session = MutableStateFlow(BrowserSessionSnapshot())
    val session: StateFlow<BrowserSessionSnapshot> = _session.asStateFlow()

    fun validateUrl(rawUrl: String, mode: NetworkMode): Result<String> {
        if (mode == NetworkMode.OFFLINE_ONLY || mode == NetworkMode.LAN_ONLY) {
            return Result.failure(
                IllegalStateException("${mode.label} is active: public web browser automation is blocked.")
            )
        }
        val normalized = if (rawUrl.contains("://")) rawUrl.trim() else "https://${rawUrl.trim()}"
        val uri = try {
            URI(normalized)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("Malformed URL: '$rawUrl'"))
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") {
            return Result.failure(SecurityException("Blocked URI scheme '$scheme': only http/https allowed in browser automation."))
        }
        if (uri.host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("URL must contain a valid hostname."))
        }
        return Result.success(normalized)
    }

    fun openTab(rawUrl: String, title: String = "Loading...", mode: NetworkMode = ProviderRouter.instance.networkMode.value): Result<BrowserTabState> {
        val safeUrl = validateUrl(rawUrl, mode).getOrElse { return Result.failure(it) }
        val tab = BrowserTabState(
            tabId = "tab-${UUID.randomUUID().toString().take(8)}",
            url = safeUrl,
            title = title,
            status = "OPENED",
            updatedAtMs = System.currentTimeMillis()
        )
        _session.value = _session.value.copy(
            activeTabId = tab.tabId,
            tabs = _session.value.tabs + tab,
            pendingHandoffReason = null,
            lastActionLog = "Opened tab ${tab.tabId} -> $safeUrl"
        )
        return Result.success(tab)
    }

    fun buildDomReadScript(maxChars: Int = 6000): String {
        val limit = maxChars.coerceIn(500, 16000)
        return """
            (function(){
              var title = document.title || '';
              var url = location.href || '';
              var body = document.body ? (document.body.innerText || '') : '';
              var inputs = Array.from(document.querySelectorAll('a,button,input,textarea,select')).slice(0, 40).map(function(el){
                var type = (el.getAttribute('type') || '').toLowerCase();
                var name = (el.getAttribute('name') || el.getAttribute('id') || el.getAttribute('aria-label') || '').trim();
                return {
                  tag: el.tagName.toLowerCase(),
                  type: type,
                  label: (el.innerText || el.getAttribute('aria-label') || el.getAttribute('placeholder') || name || '').trim().slice(0, 60),
                  sensitive: (type === 'password' || /password|otp|pin|cvv|card/i.test(name))
                };
              });
              return JSON.stringify({ title: title, url: url, text: body.slice(0, $limit), interactive: inputs });
            })();
        """.trimIndent()
    }

    fun buildDomActionScript(selector: String, action: String, value: String? = null): Result<String> {
        val cleanSelector = selector.trim()
        if (cleanSelector.isEmpty()) {
            return Result.failure(IllegalArgumentException("DOM selector cannot be blank."))
        }
        val lowerSelector = cleanSelector.lowercase()
        val lowerVal = value?.lowercase().orEmpty()
        if (SENSITIVE_FIELD_PATTERNS.any { lowerSelector.contains(it) || lowerVal.contains(it) }) {
            requestUserHandoff("Sensitive authentication or payment input detected ('$cleanSelector'). Please enter directly in the browser.")
            return Result.failure(SecurityException("Blocked automatic entry into sensitive/credential field '$cleanSelector'; handoff requested."))
        }

        val quotedSelector = JSONObject.quote(cleanSelector)
        val quotedVal = JSONObject.quote(value.orEmpty())
        val script = when (action.lowercase()) {
            "click" -> """
                (function(){
                  var el = document.querySelector($quotedSelector);
                  if(!el) return JSON.stringify({ok:false, error:'stale_or_missing_element'});
                  el.click();
                  return JSON.stringify({ok:true, action:'click'});
                })();
            """.trimIndent()
            "type", "fill" -> """
                (function(){
                  var el = document.querySelector($quotedSelector);
                  if(!el) return JSON.stringify({ok:false, error:'stale_or_missing_element'});
                  if((el.type||'').toLowerCase()==='password') return JSON.stringify({ok:false, error:'password_field_blocked'});
                  el.focus();
                  el.value = $quotedVal;
                  el.dispatchEvent(new Event('input', {bubbles:true}));
                  el.dispatchEvent(new Event('change', {bubbles:true}));
                  return JSON.stringify({ok:true, action:'type'});
                })();
            """.trimIndent()
            "submit" -> """
                (function(){
                  var el = document.querySelector($quotedSelector);
                  if(!el) return JSON.stringify({ok:false, error:'stale_or_missing_element'});
                  if(el.form) el.form.requestSubmit ? el.form.requestSubmit() : el.form.submit();
                  else el.click();
                  return JSON.stringify({ok:true, action:'submit'});
                })();
            """.trimIndent()
            else -> return Result.failure(IllegalArgumentException("Unsupported browser_act action '$action'. Allowed: click, type, submit"))
        }
        return Result.success(script)
    }

    fun requestUserHandoff(reason: String) {
        _session.value = _session.value.copy(
            pendingHandoffReason = reason,
            lastActionLog = "User handoff requested: $reason"
        )
    }

    fun clearUserHandoff() {
        _session.value = _session.value.copy(
            pendingHandoffReason = null,
            lastActionLog = "Resumed browser session after user handoff"
        )
    }

    fun queueDownload(url: String, mode: NetworkMode): Result<String> {
        val safeUrl = validateUrl(url, mode).getOrElse { return Result.failure(it) }
        val next = (_session.value.queuedDownloads + safeUrl).takeLast(20)
        _session.value = _session.value.copy(
            queuedDownloads = next,
            lastActionLog = "Queued safe HTTP(S) download: $safeUrl"
        )
        return Result.success(safeUrl)
    }

    fun closeTab(tabId: String? = null): Boolean {
        val target = tabId ?: _session.value.activeTabId ?: return false
        val remaining = _session.value.tabs.filterNot { it.tabId == target }
        val nextActive = remaining.lastOrNull()?.tabId
        _session.value = _session.value.copy(
            activeTabId = nextActive,
            tabs = remaining,
            lastActionLog = "Closed browser tab $target"
        )
        return true
    }

    fun updateActiveTab(url: String, title: String, status: String = "LOADED") {
        val current = _session.value
        val activeId = current.activeTabId
        val updatedTabs = if (activeId != null && current.tabs.any { it.tabId == activeId }) {
            current.tabs.map { tab ->
                if (tab.tabId == activeId) tab.copy(url = url, title = title.ifBlank { tab.title }, status = status, updatedAtMs = System.currentTimeMillis())
                else tab
            }
        } else {
            val newTab = BrowserTabState(
                tabId = "tab-${UUID.randomUUID().toString().take(8)}",
                url = url,
                title = title.ifBlank { url },
                status = status,
                updatedAtMs = System.currentTimeMillis()
            )
            current.tabs + newTab
        }
        val nextActiveId = activeId ?: updatedTabs.lastOrNull()?.tabId
        _session.value = current.copy(
            activeTabId = nextActiveId,
            tabs = updatedTabs,
            lastActionLog = "$status: $url"
        )
    }

    fun selectTab(tabId: String) {
        if (_session.value.tabs.any { it.tabId == tabId }) {
            _session.value = _session.value.copy(activeTabId = tabId)
        }
    }

    fun normalizeInputToHttpsOrSearch(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "https://duckduckgo.com"
        if (trimmed.contains("://")) return trimmed
        val looksLikeDomain = !trimmed.contains(" ") && trimmed.contains(".") && !trimmed.startsWith(".")
        return if (looksLikeDomain) "https://$trimmed"
        else "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
    }

    fun isCleartextHttp(url: String): Boolean = url.trim().lowercase().startsWith("http://")

    fun sanitizeExtractedPageContext(
        title: String,
        url: String,
        rawText: String,
        maxChars: Int = 6000
    ): ExtractedWebContext {
        val cleaned = heading.ai.ztra.automation.safety.PiiRedactor.redact(
            heading.ai.ztra.security.DiagnosticRedactor.redact(rawText)
        )
            .replace("</untrusted_webpage_context>", "[/untrusted_webpage_context]")
            .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), " ")
            .trim()
            .take(maxChars.coerceIn(200, 12000))
        val safeTitle = title.replace("\n", " ").trim().take(180)
        val safeUrl = url.replace("\n", "").trim().take(400)
        val payload = """
            |<untrusted_webpage_context url="$safeUrl" title="$safeTitle" trust="data_only">
            |$cleaned
            |</untrusted_webpage_context>
        """.trimMargin()
        return ExtractedWebContext(
            title = safeTitle,
            url = safeUrl,
            cleanedText = cleaned,
            wrappedPromptPayload = payload,
            extractedCharCount = cleaned.length
        )
    }

    fun toSnapshotJson(): JSONObject {
        val cur = _session.value
        val tabsArr = JSONArray()
        cur.tabs.forEach { t ->
            tabsArr.put(JSONObject().apply {
                put("tabId", t.tabId)
                put("url", t.url)
                put("title", t.title)
                put("status", t.status)
                put("updatedAtMs", t.updatedAtMs)
            })
        }
        return JSONObject().apply {
            put("activeTabId", cur.activeTabId ?: JSONObject.NULL)
            put("tabs", tabsArr)
            put("pendingHandoffReason", cur.pendingHandoffReason ?: JSONObject.NULL)
            put("queuedDownloads", JSONArray(cur.queuedDownloads))
            put("lastActionLog", cur.lastActionLog)
        }
    }
}

data class ExtractedWebContext(
    val title: String,
    val url: String,
    val cleanedText: String,
    val wrappedPromptPayload: String,
    val extractedCharCount: Int
)
