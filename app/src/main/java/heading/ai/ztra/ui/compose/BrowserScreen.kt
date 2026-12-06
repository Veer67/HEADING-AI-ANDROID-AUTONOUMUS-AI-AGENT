package heading.ai.ztra.ui.compose

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import heading.ai.ztra.automation.browser.BrowserSessionSnapshot
import heading.ai.ztra.automation.browser.HeadingBrowserController
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.data.memory.BrowserBookmarkEntity
import heading.ai.ztra.data.memory.BrowserHistoryEntity
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Integrated Safe WebView Browser ("Ask HEADING") with multi-tab management, Room Bookmarks/History,
 * Safe Browsing, scheme allowlists, zero addJavascriptInterface exposure, and explicit user-triggered page extraction.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    browserController: HeadingBrowserController,
    browserSession: BrowserSessionSnapshot,
    networkMode: NetworkMode,
    bookmarks: List<BrowserBookmarkEntity>,
    history: List<BrowserHistoryEntity>,
    onRecordHistory: (url: String, title: String) -> Unit,
    onToggleBookmark: (url: String, title: String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onSendToChat: (String) -> Unit,
    onSaveToMemory: suspend (String) -> String,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val activeTab = browserSession.tabs.firstOrNull { it.tabId == browserSession.activeTabId }
        ?: browserSession.tabs.lastOrNull()
    var urlInput by remember(activeTab?.tabId) {
        mutableStateOf(activeTab?.url ?: "https://duckduckgo.com")
    }
    var currentUrl by remember(activeTab?.tabId) {
        mutableStateOf(activeTab?.url ?: "https://duckduckgo.com")
    }
    var currentTitle by remember(activeTab?.tabId) { mutableStateOf(activeTab?.title ?: "HEADING Browser") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var pendingDownloadUrl by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val networkBlocked = networkMode == NetworkMode.OFFLINE_ONLY || networkMode == NetworkMode.LAN_ONLY
    val isBookmarked = bookmarks.any { it.url.equals(currentUrl, ignoreCase = true) }
    val isCleartext = browserController.isCleartextHttp(currentUrl)

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    fun navigateToInput(raw: String) {
        val normalized = browserController.normalizeInputToHttpsOrSearch(raw)
        val validRes = browserController.validateUrl(normalized, networkMode)
        val (policyOk, policyMsg) = SafetyPolicyEngine.validateNavigationUri(normalized)
        if (validRes.isFailure || !policyOk) {
            statusNotice = validRes.exceptionOrNull()?.message ?: policyMsg
            return
        }
        val safeUrl = validRes.getOrThrow()
        urlInput = safeUrl
        currentUrl = safeUrl
        if (browserSession.tabs.isEmpty()) {
            browserController.openTab(safeUrl, "Loading...", networkMode)
        } else {
            browserController.updateActiveTab(safeUrl, currentTitle, "LOADING")
        }
        webViewRef?.loadUrl(safeUrl)
    }

    fun triggerAskHeading(mode: String) {
        val wv = webViewRef
        if (wv == null) {
            statusNotice = "Open a page first before asking HEADING."
            return
        }
        wv.evaluateJavascript(browserController.buildDomReadScript()) { rawJson ->
            val cleanJson = rawJson?.trim().orEmpty()
            val decoded = runCatching {
                val unquoted = if (cleanJson.startsWith("\"")) JSONObject("{\"v\":$cleanJson}").getString("v") else cleanJson
                JSONObject(unquoted)
            }.getOrNull()
            val pageTitle = decoded?.optString("title", currentTitle).orEmpty().ifBlank { currentTitle }
            val pageUrl = decoded?.optString("url", currentUrl).orEmpty().ifBlank { currentUrl }
            val pageText = decoded?.optString("text", "").orEmpty()
            if (pageText.isBlank()) {
                statusNotice = "No readable page text extracted on current page."
                return@evaluateJavascript
            }
            val extracted = browserController.sanitizeExtractedPageContext(pageTitle, pageUrl, pageText)
            statusNotice = "Shared ${extracted.extractedCharCount} sanitized chars from '$pageTitle' with HEADING."
            when (mode) {
                "SAVE_MEMORY" -> scope.launch {
                    val res = onSaveToMemory("Webpage [$pageTitle | $pageUrl]: ${extracted.cleanedText.take(400)}")
                    statusNotice = "$res (${extracted.extractedCharCount} chars extracted)"
                }
                "EXPLAIN" -> onSendToChat(
                    "Explain the key concepts on this webpage clearly:\n\n${extracted.wrappedPromptPayload}"
                )
                "SEND_CHAT" -> onSendToChat(
                    "Use this webpage context for my next question:\n\n${extracted.wrappedPromptPayload}"
                )
                else -> onSendToChat(
                    "Summarize the key points from this webpage:\n\n${extracted.wrappedPromptPayload}"
                )
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().testTag("browser_screen")) {
        HeadingTopBar(
            title = "Safe Browser",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                Row {
                    IconButton(onClick = { showBookmarksDialog = true }, modifier = Modifier.size(48.dp).testTag("browser_bookmarks_open_btn")) {
                        Icon(Icons.Default.Bookmark, "Bookmarks", tint = HeadingColors.CyanBright)
                    }
                    IconButton(onClick = { showHistoryDialog = true }, modifier = Modifier.size(48.dp).testTag("browser_history_btn")) {
                        Icon(Icons.Default.History, "History", tint = HeadingColors.CyanGlow)
                    }
                }
            }
        )

        // Multi-Tab Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            browserSession.tabs.forEach { tab ->
                val selected = tab.tabId == activeTab?.tabId
                Surface(
                    onClick = {
                        browserController.selectTab(tab.tabId)
                        urlInput = tab.url
                        currentUrl = tab.url
                        webViewRef?.loadUrl(tab.url)
                    },
                    color = if (selected) HeadingColors.CyanCore.copy(alpha = 0.22f) else HeadingColors.SurfaceCard,
                    border = BorderStroke(1.dp, if (selected) HeadingColors.CyanBright else HeadingColors.BorderCyan),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Text(
                            text = tab.title.ifBlank { "Tab" },
                            color = HeadingColors.TextPrimary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(88.dp)
                        )
                        IconButton(
                            onClick = { browserController.closeTab(tab.tabId) },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Close, "Close tab", tint = HeadingColors.TextMuted, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
            Surface(
                onClick = {
                    if (!networkBlocked) {
                        browserController.openTab("https://duckduckgo.com", "New Tab", networkMode)
                    } else {
                        statusNotice = "${networkMode.label} blocks opening new online tabs."
                    }
                },
                color = HeadingColors.SurfaceCard,
                border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.defaultMinSize(minHeight = 32.dp).testTag("browser_new_tab_btn")
            ) {
                Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Add, "New Tab", tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                    Text("Tab", color = HeadingColors.CyanBright, fontSize = 11.sp)
                }
            }
        }

        // URL & Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = { webViewRef?.goBack() },
                enabled = canGoBack,
                modifier = Modifier.size(44.dp).testTag("browser_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = if (canGoBack) HeadingColors.CyanBright else HeadingColors.TextSubtle)
            }
            IconButton(
                onClick = { webViewRef?.goForward() },
                enabled = canGoForward,
                modifier = Modifier.size(44.dp).testTag("browser_forward_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, "Forward", tint = if (canGoForward) HeadingColors.CyanBright else HeadingColors.TextSubtle)
            }
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                singleLine = true,
                placeholder = { Text("Enter URL or search...", color = HeadingColors.TextMuted, fontSize = 12.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = if (isCleartext) Icons.Default.Warning else Icons.Default.Lock,
                        contentDescription = if (isCleartext) "Cleartext HTTP" else "HTTPS",
                        tint = if (isCleartext) HeadingColors.TelemetryGold else HeadingColors.NeonGreen,
                        modifier = Modifier.size(16.dp)
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { navigateToInput(urlInput) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeadingColors.CyanGlow,
                    unfocusedBorderColor = HeadingColors.BorderCyan,
                    focusedTextColor = HeadingColors.TextPrimary,
                    unfocusedTextColor = HeadingColors.TextPrimary
                ),
                modifier = Modifier.weight(1f).testTag("browser_url_input")
            )
            IconButton(
                onClick = { webViewRef?.reload() },
                modifier = Modifier.size(44.dp).testTag("browser_reload_btn")
            ) {
                Icon(Icons.Default.Refresh, "Reload", tint = HeadingColors.CyanGlow)
            }
            IconButton(
                onClick = { onToggleBookmark(currentUrl, currentTitle) },
                modifier = Modifier.size(44.dp).testTag("browser_bookmark_btn")
            ) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = "Bookmark page",
                    tint = if (isBookmarked) HeadingColors.TelemetryGold else HeadingColors.CyanBright
                )
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                color = HeadingColors.CyanGlow,
                trackColor = HeadingColors.DeepNavy,
                modifier = Modifier.fillMaxWidth().height(3.dp)
            )
        }

        if (statusNotice != null) {
            Surface(
                color = HeadingColors.CyanCore.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(statusNotice.orEmpty(), color = HeadingColors.CyanBright, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { statusNotice = null }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, "Dismiss", tint = HeadingColors.TextMuted, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // Main WebView viewport (or Offline Guard Card)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (networkBlocked) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HudCard(borderColor = HeadingColors.TelemetryGold) {
                        Text("${networkMode.label} Active", color = HeadingColors.TelemetryGold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "External browsing is paused while offline/LAN-only mode is active. You can still inspect saved Bookmarks and Browsing History above.",
                            color = HeadingColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                                WebSettingsCompat.setSafeBrowsingEnabled(settings, true)
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) {
                                        currentTitle = title
                                        browserController.updateActiveTab(currentUrl, title, "LOADED")
                                    }
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val target = request?.url?.toString().orEmpty()
                                    val valid = browserController.validateUrl(target, networkMode)
                                    val (policyOk, policyReason) = SafetyPolicyEngine.validateNavigationUri(target)
                                    if (valid.isFailure || !policyOk) {
                                        statusNotice = valid.exceptionOrNull()?.message ?: policyReason
                                        return true
                                    }
                                    return false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        urlInput = url
                                        val title = view?.title.orEmpty().ifBlank { url }
                                        currentTitle = title
                                        browserController.updateActiveTab(url, title, "LOADED")
                                        onRecordHistory(url, title)
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                }
                            }
                            setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                                val valid = browserController.queueDownload(url, networkMode)
                                if (valid.isSuccess) {
                                    pendingDownloadUrl = "$url||$userAgent||$contentDisposition||$mimetype"
                                } else {
                                    statusNotice = valid.exceptionOrNull()?.message ?: "Blocked unsafe download"
                                }
                            }
                            loadUrl(currentUrl)
                        }
                    },
                    modifier = Modifier.fillMaxSize().testTag("browser_webview")
                )
            }
        }

        // Glowing "Ask HEADING" Action Bar (explicit user-triggered context extraction)
        Surface(
            color = HeadingColors.DeepNavy.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.AutoAwesome, "Ask HEADING", tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
                Text("Ask HEADING:", color = HeadingColors.CyanBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Button(
                    onClick = { triggerAskHeading("SUMMARIZE") },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("browser_ask_summarize")
                ) { Text("Summarize", color = HeadingColors.VoidBackground, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                Button(
                    onClick = { triggerAskHeading("EXPLAIN") },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.SurfaceElevated),
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("browser_ask_explain")
                ) { Text("Explain", color = HeadingColors.CyanBright, fontSize = 11.sp) }
                Button(
                    onClick = { triggerAskHeading("SAVE_MEMORY") },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.SurfaceElevated),
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("browser_ask_save_memory")
                ) { Text("Save Memory", color = HeadingColors.NeonGreen, fontSize = 11.sp) }
                Button(
                    onClick = { triggerAskHeading("SEND_CHAT") },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.SurfaceElevated),
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("browser_ask_send_chat")
                ) { Text("Send to Chat", color = HeadingColors.TextPrimary, fontSize = 11.sp) }
            }
        }
    }

    if (showBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Saved Bookmarks (${bookmarks.size})", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (bookmarks.isEmpty()) {
                        Text("No bookmarks saved yet. Tap the bookmark icon on any page.", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    } else {
                        bookmarks.take(10).forEach { bm ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { showBookmarksDialog = false; navigateToInput(bm.url) }, modifier = Modifier.weight(1f)) {
                                    Text(bm.title.ifBlank { bm.url }, color = HeadingColors.CyanBright, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { onDeleteBookmark(bm.id) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.DeleteOutline, "Remove", tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBookmarksDialog = false }) { Text("Close", color = HeadingColors.CyanBright) } }
        )
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Recent Browser History", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (history.isEmpty()) {
                        Text("No browsing history recorded yet.", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    } else {
                        history.take(10).forEach { h ->
                            TextButton(onClick = { showHistoryDialog = false; navigateToInput(h.url) }) {
                                Text("${h.title.ifBlank { h.url }}\n${h.url}", color = HeadingColors.CyanBright, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            dismissButton = {
                if (history.isNotEmpty()) {
                    TextButton(onClick = { onClearHistory(); showHistoryDialog = false }) { Text("Clear History", color = HeadingColors.NeonRed) }
                }
            },
            confirmButton = { TextButton(onClick = { showHistoryDialog = false }) { Text("Close", color = HeadingColors.CyanBright) } }
        )
    }

    if (pendingDownloadUrl != null) {
        val parts = pendingDownloadUrl.orEmpty().split("||")
        val dlUrl = parts.getOrNull(0).orEmpty()
        val dlMime = parts.getOrNull(3).orEmpty().ifBlank { "application/octet-stream" }
        val dlName = URLUtil.guessFileName(dlUrl, parts.getOrNull(2), dlMime)
        AlertDialog(
            onDismissRequest = { pendingDownloadUrl = null },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Confirm File Download?", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = { Text("Download '$dlName' from:\n$dlUrl", color = HeadingColors.TextMuted, fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDownloadUrl = null
                    runCatching {
                        val req = DownloadManager.Request(Uri.parse(dlUrl))
                            .setMimeType(dlMime)
                            .setTitle(dlName)
                            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, dlName)
                        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                        dm.enqueue(req)
                        statusNotice = "Download started: $dlName"
                    }.onFailure {
                        statusNotice = "Download error: ${it.message}"
                    }
                }) { Text("Download", color = HeadingColors.CyanBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { pendingDownloadUrl = null }) { Text("Cancel", color = HeadingColors.TextMuted) } }
        )
    }
}
