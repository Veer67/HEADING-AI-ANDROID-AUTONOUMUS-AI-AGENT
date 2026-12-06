package heading.ai.ztra.ui.hub

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.audio.ElevenLabsVoiceClient
import heading.ai.ztra.automation.device.AutoClickerConfig
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.data.memory.SkillEntity
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.device.DeviceTelemetryManager
import heading.ai.ztra.mcp.DesktopCompanionClient
import heading.ai.ztra.mcp.DiscoveredDesktopHost
import heading.ai.ztra.mcp.LanDesktopDiscovery
import heading.ai.ztra.mcp.McpHubManager
import heading.ai.ztra.mcp.PendingUbuntuAction
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.security.DiagnosticRedactor
import heading.ai.ztra.background.HeadingConversationService
import heading.ai.ztra.ui.agent.InAppTaskHudBanner
import heading.ai.ztra.ui.settings.SettingsActivity
import heading.ai.ztra.ui.webview.HeadingWebViewHelper
import heading.ai.ztra.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Primary Control Hub Activity rendered in HTML5 + CSS3 + Vanilla JS via WebViewAssetLoader.
 * Hosts: Tools, Markdown Skills, Voice Library, Wake Runtime & SAF Workspaces, Tasks,
 * Memory Core v2, Device Intelligence, MCP & Paired Desktops, and Redacted Diagnostics.
 */
class HeadingHubActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
    }

    private lateinit var webView: WebView
    private lateinit var inAppTaskHudBanner: InAppTaskHudBanner
    private val app by lazy { HeadingApp.instance }
    private val prefs by lazy { app.preferences }
    private val telemetryManager by lazy { DeviceTelemetryManager(this) }
    private val taskStore by lazy { app.taskExecutionStore }
    private val safManager by lazy { app.safWorkspaceManager }
    private val skillManager by lazy { app.skillManager }
    private val voiceLibraryManager by lazy { app.voiceLibraryManager }
    private val autoClicker by lazy { app.controlledAutoClicker }
    private val pointerController by lazy { app.pointerOverlayController }
    private val browserController by lazy { app.headingBrowserController }
    private val mcpHub by lazy { McpHubManager.getInstance(this, prefs) }
    private val desktopClient by lazy { app.desktopCompanionClient }
    private val ubuntuAgentManager by lazy { app.ubuntuAgentManager }
    private val elevenLabsClient = ElevenLabsVoiceClient()

    private var initialTab: String = "tools"
    private var lastPingLatencyMs: Long? = null
    private var lastPingNote: String = "Not tested yet"
    private var isPageLoaded = false
    private var lastVoiceQuotaNote: String = ""
    private var discoveredHosts: List<DiscoveredDesktopHost> = emptyList()
    private var isScanningLan: Boolean = false
    private var discoveredAppsArr: JSONArray = JSONArray()
    private var activeConfirmActionId: String? = null
    private var activeConfirmDialog: androidx.appcompat.app.AlertDialog? = null

    private var pendingVoiceName: String = ""
    private var pendingVoiceLanguage: String = "en-US"
    private var pendingVoiceConsent: Boolean = false

    private var isolatedBrowserDialog: Dialog? = null
    private var isolatedBrowserWebView: WebView? = null
    private var fallbackCursorOverlay: heading.ai.ztra.ui.agent.AutomationCursorOverlay? = null

    private val openTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            val entry = safManager.registerWorkspaceTree(treeUri)
            Toast.makeText(this, "Authorized SAF workspace: ${entry.label}", Toast.LENGTH_SHORT).show()
            pushHubSnapshot()
        }
    }

    private val pickVoiceSampleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { audioUri: Uri? ->
        if (audioUri != null) {
            handlePickedVoiceSample(audioUri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        initialTab = intent?.getStringExtra(EXTRA_INITIAL_TAB)?.takeIf { it.isNotBlank() } ?: "tools"
        taskStore.reconcileInterruptedTask()

        webView = WebView(this)
        HeadingWebViewHelper.configureSecureWebView(webView, Color.parseColor("#02080F"))
        HeadingWebViewHelper.applySystemAndImeInsets(webView)

        val assetLoader = HeadingWebViewHelper.createAssetLoader(this)
        webView.addJavascriptInterface(HubBridge(), "HeadingHubBridge")
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                return HeadingWebViewHelper.shouldInterceptAssetRequest(assetLoader, request)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                if (HeadingWebViewHelper.isTrustedAssetUri(uri)) return false
                HeadingWebViewHelper.openExternalSafely(this@HeadingHubActivity, uri)
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                isPageLoaded = true
                pushHubSnapshot()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript("window.handleAndroidBack ? window.handleAndroidBack() : false") { result ->
                    if (result != "true") {
                        finish()
                    }
                }
            }
        })

        val rootContainer = FrameLayout(this)
        rootContainer.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        inAppTaskHudBanner = InAppTaskHudBanner(
            context = this,
            onPause = { app.agentOrchestrator.pause() },
            onResume = { app.agentOrchestrator.resume() },
            onCancel = { app.agentOrchestrator.cancel() },
            onDismiss = { app.agentOrchestrator.dismissTaskHud() },
            onPauseStore = { HeadingConversationService.pauseStoreTaskFromHud() },
            onResumeStore = { HeadingConversationService.resumeStoreTaskFromHud() },
            onCancelStore = { HeadingConversationService.cancelStoreTaskFromHud() },
            onStopSession = { HeadingConversationService.stopSessionFromHud() }
        )
        val density = resources.displayMetrics.density
        val hudLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        ).apply {
            topMargin = (84 * density).toInt()
            marginStart = (12 * density).toInt()
            marginEnd = (12 * density).toInt()
        }
        rootContainer.addView(inAppTaskHudBanner, hudLp)
        setContentView(rootContainer)
        fallbackCursorOverlay = heading.ai.ztra.ui.agent.AutomationCursorOverlay(
            context = applicationContext,
            preferences = prefs,
            preferAccessibilityOverlay = false
        )
        val startUrl = if (initialTab == "workspace") {
            HeadingWebViewHelper.assetUrl("workspace/index.html")
        } else {
            HeadingWebViewHelper.assetUrl("hub/hub.html?tab=${Uri.encode(initialTab)}")
        }
        webView.loadUrl(startUrl)
        observeReactiveHubUpdates()
    }

    override fun onResume() {
        super.onResume()
        if (::inAppTaskHudBanner.isInitialized) {
            bindBannerState()
        }
        HeadingConversationService.refreshTaskOverlay()
        if (isPageLoaded) {
            pushHubSnapshot()
        }
    }

    private fun bindBannerState() {
        inAppTaskHudBanner.bindState(
            snapshot = app.agentOrchestrator.taskSnapshot.value,
            storeState = taskStore.stateFlow.value,
            isSessionOn = HeadingConversationService.isSessionOn.value,
            isStandby = HeadingConversationService.isStandby.value,
            conversationState = HeadingConversationService.conversationState.value,
            audioLevel = HeadingConversationService.audioLevel.value
        )
    }

    override fun onDestroy() {
        ubuntuAgentManager.stopMonitoring()
        activeConfirmDialog?.dismiss()
        activeConfirmDialog = null
        fallbackCursorOverlay?.detach()
        fallbackCursorOverlay = null
        isolatedBrowserWebView?.destroy()
        isolatedBrowserWebView = null
        isolatedBrowserDialog?.dismiss()
        isolatedBrowserDialog = null
        super.onDestroy()
    }

    private fun observeReactiveHubUpdates() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ubuntuAgentManager.startMonitoring()
                launch {
                    heading.ai.ztra.audio.VoskModelManager.isModelReady.collect {
                        if (isPageLoaded) pushHubSnapshot()
                    }
                }
                launch {
                    autoClicker.state.collect {
                        if (isPageLoaded) pushHubSnapshot()
                    }
                }
                launch {
                    pointerController.state.collect { cursorState ->
                        if (heading.ai.ztra.automation.accessibility.HeadingAccessibilityService.isRunning()) {
                            fallbackCursorOverlay?.detach()
                        } else {
                            fallbackCursorOverlay?.renderState(cursorState)
                        }
                        if (isPageLoaded) pushHubSnapshot()
                    }
                }
                launch {
                    browserController.session.collect {
                        if (isPageLoaded) pushHubSnapshot()
                    }
                }
                launch {
                    app.agentOrchestrator.taskSnapshot.collect {
                        bindBannerState()
                    }
                }
                launch {
                    taskStore.stateFlow.collect {
                        bindBannerState()
                        if (isPageLoaded) pushHubSnapshot()
                    }
                }
                launch {
                    HeadingConversationService.isSessionOn.collect {
                        bindBannerState()
                    }
                }
                launch {
                    HeadingConversationService.isStandby.collect {
                        bindBannerState()
                    }
                }
                launch {
                    HeadingConversationService.conversationState.collect {
                        bindBannerState()
                    }
                }
                launch { mcpHub.isEnabled.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { mcpHub.isServerRunning.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { mcpHub.activePin.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { mcpHub.pairedClients.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { mcpHub.auditLog.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { ubuntuAgentManager.connectionState.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { ubuntuAgentManager.pairedDevices.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { ubuntuAgentManager.resources.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { ubuntuAgentManager.directoryListing.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { ubuntuAgentManager.openedFile.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { ubuntuAgentManager.processes.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { ubuntuAgentManager.terminalHistory.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { ubuntuAgentManager.auditLog.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch { ubuntuAgentManager.busyAction.collect { if (isPageLoaded) pushHubSnapshot() } }
                launch {
                    ubuntuAgentManager.lastNotice.collect { notice ->
                        if (!notice.isNullOrBlank()) {
                            evalToast(notice)
                            ubuntuAgentManager.clearNotice()
                        }
                    }
                }
                launch {
                    ubuntuAgentManager.pendingAction.collect { pending ->
                        if (pending != null && pending.id != activeConfirmActionId) {
                            showUbuntuConfirmationDialog(pending)
                        } else if (pending == null) {
                            activeConfirmActionId = null
                            activeConfirmDialog?.dismiss()
                            activeConfirmDialog = null
                        }
                    }
                }
            }
        }
    }

    private fun showUbuntuConfirmationDialog(pending: PendingUbuntuAction) {
        activeConfirmActionId = pending.id
        runOnUiThread {
            activeConfirmDialog?.dismiss()
            val badge = if (pending.verdict.isPrivileged) "PRIVILEGED ${pending.verdict.riskTier.code}" else pending.verdict.riskTier.code
            val dlg = MaterialAlertDialogBuilder(this)
                .setTitle("${pending.title} [$badge]")
                .setMessage("${pending.targetSummary}\n\n${pending.verdict.reason}")
                .setCancelable(false)
                .setPositiveButton("Approve & Execute") { _, _ ->
                    activeConfirmActionId = null
                    ubuntuAgentManager.approvePendingAction()
                }
                .setNegativeButton("Deny") { _, _ ->
                    activeConfirmActionId = null
                    ubuntuAgentManager.denyPendingAction()
                }
                .create()
            activeConfirmDialog = dlg
            dlg.show()
        }
    }

    private fun pushHubSnapshot() {
        lifecycleScope.launch {
            val json = withContext(Dispatchers.IO) { buildSnapshotJson() }
            val quoted = JSONObject.quote(json)
            webView.post {
                webView.evaluateJavascript("window.updateHubData && window.updateHubData($quoted)", null)
            }
        }
    }

    private fun handlePickedVoiceSample(audioUri: Uri) {
        val displayName = pendingVoiceName.ifBlank { "My Custom Voice" }
        val lang = pendingVoiceLanguage.ifBlank { "en-US" }
        val consent = pendingVoiceConsent

        lifecycleScope.launch(Dispatchers.IO) {
            var tempFile: File? = null
            try {
                val origName = resolveAudioFileName(audioUri)
                val ext = when {
                    origName.endsWith(".mp3", true) -> ".mp3"
                    origName.endsWith(".m4a", true) -> ".m4a"
                    else -> ".wav"
                }
                tempFile = File.createTempFile("voice_sample_", ext, cacheDir)
                contentResolver.openInputStream(audioUri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Cannot read selected audio file")

                val durationSec = measureAudioDurationSeconds(tempFile)
                val result = voiceLibraryManager.enrollConsentedElevenLabsVoice(
                    displayName = displayName,
                    sampleFile = tempFile,
                    durationSec = durationSec,
                    explicitConsentConfirmed = consent,
                    languageTag = lang
                )
                result.onSuccess { entity ->
                    evalToast("Cloned voice saved: ${entity.displayName}")
                    pushHubSnapshot()
                }.onFailure { err ->
                    evalToast(err.message ?: "Voice enrollment failed")
                }
            } catch (e: Exception) {
                evalToast("Sample error: ${e.message}")
            } finally {
                tempFile?.delete()
            }
        }
    }

    private fun resolveAudioFileName(uri: Uri): String {
        var name = "sample.wav"
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx) ?: name
                }
            }
        } catch (_: Exception) {}
        return name
    }

    private fun measureAudioDurationSeconds(file: File): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            (ms / 1000L).toInt()
        } catch (_: Exception) {
            0
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
        }
    }

    private fun openIsolatedBrowserDialog(tabUrl: String) {
        val safeCheck = browserController.validateUrl(tabUrl, prefs.networkMode)
        if (safeCheck.isFailure) {
            evalToast(safeCheck.exceptionOrNull()?.message ?: "Unsafe URL blocked")
            return
        }
        val cleanUrl = safeCheck.getOrThrow()

        isolatedBrowserDialog?.dismiss()
        isolatedBrowserWebView?.destroy()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#02080F"))
            setPadding(24, 24, 24, 24)
        }
        val header = TextView(this).apply {
            text = "HEADING Isolated Browser: $cleanUrl"
            setTextColor(Color.parseColor("#7BE1FF"))
            textSize = 13f
            setPadding(0, 0, 0, 12)
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 12)
        }
        val browserWv = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val nextUrl = request?.url?.toString().orEmpty()
                    val allowed = browserController.validateUrl(nextUrl, prefs.networkMode).isSuccess
                    if (!allowed) {
                        Toast.makeText(this@HeadingHubActivity, "Blocked unsafe redirect", Toast.LENGTH_SHORT).show()
                        return true
                    }
                    header.text = "HEADING Isolated Browser: $nextUrl"
                    return false
                }
            }
            loadUrl(cleanUrl)
        }
        isolatedBrowserWebView = browserWv

        val readBtn = MaterialButton(this).apply {
            text = "Read DOM"
            setOnClickListener {
                val script = browserController.buildDomReadScript()
                browserWv.evaluateJavascript(script) { domJson ->
                    val parsed = runCatching { JSONObject(domJson.trim('"').replace("\\\"", "\"").replace("\\\\", "\\")) }.getOrNull()
                    val preview = parsed?.optString("text")?.take(600) ?: domJson.take(600)
                    lifecycleScope.launch(Dispatchers.IO) {
                        HeadingToolRegistry.recordExecution(app.memoryDatabase.toolExecutionLogDao(), "browser_read", true, "Extracted ${preview.length} chars")
                    }
                    MaterialAlertDialogBuilder(this@HeadingHubActivity)
                        .setTitle("Visible DOM Extract")
                        .setMessage(DiagnosticRedactor.redact(preview.ifBlank { "No visible DOM text yet" }))
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }
        val handoffBtn = MaterialButton(this).apply {
            text = "Handoff / Pause"
            setOnClickListener {
                browserController.requestUserHandoff("Manual login / CAPTCHA / form review active")
                pushHubSnapshot()
                evalToast("Agent paused for user manual handoff")
            }
        }
        val closeBtn = MaterialButton(this).apply {
            text = "Close Tab"
            setOnClickListener {
                browserController.closeTab()
                isolatedBrowserDialog?.dismiss()
                pushHubSnapshot()
            }
        }
        controls.addView(readBtn)
        controls.addView(handoffBtn)
        controls.addView(closeBtn)
        root.addView(header)
        root.addView(controls)
        root.addView(browserWv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val dlg = Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen).apply {
            setContentView(root)
            setOnDismissListener {
                browserWv.destroy()
                if (isolatedBrowserWebView === browserWv) {
                    isolatedBrowserWebView = null
                }
            }
        }
        isolatedBrowserDialog = dlg
        dlg.show()
    }

    private suspend fun buildSnapshotJson(): String {
        val hw = telemetryManager.getHardwareMetrics()
        val bat = telemetryManager.getBatteryMetrics()
        val net = telemetryManager.getNetworkMetrics()
        val usb = telemetryManager.getUsbDevices()
        val taskState = taskStore.snapshot()
        val taskHistory = taskStore.getTaskHistory()
        val memories = app.memoryRepository.getAllMemories()
        val memorySync = app.memoryRepository.getSyncSummary()
        val workspaces = safManager.toWorkspacesJson()
        val pairedDesktops = desktopClient.listPairedDevices()
        val toolsJson = HeadingToolRegistry.toToolsJson(this@HeadingHubActivity)
        val skillsArr = skillManager.toSkillsJson()
        val voiceLibJson = voiceLibraryManager.toLibraryJson(prefs.voice).apply {
            put("quotaNote", lastVoiceQuotaNote)
        }

        val root = JSONObject()
        root.put("initialTab", initialTab)
        root.put("networkMode", prefs.networkMode.name)
        root.put("networkModeLabel", prefs.networkMode.label)
        root.put("activeProvider", ProviderRouter.instance.activeProviderId.value)
        root.put("activeModel", ProviderRouter.instance.activeModelId.value)
        root.put("reducedMotion", prefs.reducedMotion)

        // Tools Registry
        root.put("tools", toolsJson)

        // Markdown Skills
        root.put("skills", skillsArr)

        // Voice Library
        root.put("voiceLibrary", voiceLibJson)

        // Automation: Auto-Clicker, Pointer, Browser
        val ac = autoClicker.state.value
        val pt = pointerController.state.value
        root.put("automation", JSONObject().apply {
            put("autoClicker", JSONObject().apply {
                put("status", ac.status.name)
                put("targetX", ac.targetX.toDouble())
                put("targetY", ac.targetY.toDouble())
                put("completedTaps", ac.completedTaps)
                put("maxRepeats", ac.maxRepeats)
                put("intervalMs", ac.intervalMs)
                put("blockerReason", ac.blockerReason)
                put("activeIndicatorVisible", ac.activeIndicatorVisible)
            })
            put("pointer", JSONObject().apply {
                put("visible", pt.visible)
                put("cursorEnabled", pt.cursorEnabled)
                put("actionState", pt.actionState.name)
                put("x", pt.x.toDouble())
                put("y", pt.y.toDouble())
                put("mode", pt.mode.disclosureLabel)
                put("hasHardwareMouse", pt.hasHardwareMouse)
                put("hardwareDevices", JSONArray(pt.hardwarePointerDevices))
                put("lastActionNote", pt.lastActionNote)
            })
            put("browser", browserController.toSnapshotJson())
        })

        // Device telemetry
        root.put("device", JSONObject().apply {
            put("brand", hw.brand)
            put("model", hw.model)
            put("androidVersion", hw.androidVersion)
            put("abi", hw.abi)
            put("totalRamMb", hw.totalRamMb)
            put("availableRamMb", hw.availableRamMb)
            put("isLowMemory", hw.isLowMemory)
            put("totalStorageGb", hw.totalStorageGb.toDouble())
            put("freeStorageGb", hw.freeStorageGb.toDouble())
            put("thermalStatus", hw.thermalStatus)
            put("batteryPercent", bat.levelPercent)
            put("batteryCharging", bat.isCharging)
            put("batteryTempC", bat.temperatureCelsius.toDouble())
            put("batteryHealth", bat.health)
            put("powerSource", bat.powerSource)
            put("networkType", net.networkType)
            put("networkConnected", net.isConnected)
            put("rxMb", net.rxBytesTotal / (1024L * 1024L))
            put("txMb", net.txBytesTotal / (1024L * 1024L))
            put("pingMs", lastPingLatencyMs ?: JSONObject.NULL)
            put("pingNote", lastPingNote)
            put("usbCount", usb.count)
            put("usbDevices", JSONArray(usb.devices))
            put("accessibilityEnabled", PermissionHelper.isAccessibilityServiceEnabled(this@HeadingHubActivity))
        })

        // Vosk Wake Word / Biometrics & SAF Workspaces
        val voskReady = heading.ai.ztra.audio.VoskModelManager.isModelReady.value
        val speakerReady = heading.ai.ztra.audio.VoskModelManager.speakerModel != null
        root.put("offline", JSONObject().apply {
            put("voskSttReady", voskReady)
            put("speakerModelReady", speakerReady)
            put("workspaces", workspaces)
        })

        // Tasks & History
        root.put("tasks", JSONObject().apply {
            if (taskState != null) {
                put("active", JSONObject().apply {
                    put("taskId", taskState.taskId)
                    put("goal", taskState.goal)
                    put("status", taskState.status)
                    put("plan", JSONArray(taskState.plan))
                    put("completedSteps", JSONArray(taskState.completedSteps))
                    put("blocker", taskState.blocker)
                    put("lastTool", taskState.lastTool)
                    put("lastResult", taskState.lastResult)
                    put("lastEvidence", taskState.lastEvidence)
                    put("totalActions", taskState.totalDeviceActions)
                    put("failedActions", taskState.failedActions)
                    put("updatedAt", taskState.updatedAt)
                })
            } else {
                put("active", JSONObject.NULL)
            }
            val histArr = JSONArray()
            taskHistory.forEach { item ->
                histArr.put(JSONObject().apply {
                    put("taskId", item.taskId)
                    put("goal", item.goal)
                    put("status", item.status)
                    put("stepsCompleted", item.stepsCompleted)
                    put("totalSteps", item.totalSteps)
                    put("verificationNote", item.verificationNote)
                    put("updatedAt", item.updatedAt)
                })
            }
            put("history", histArr)
        })

        // Memory Core v2
        val memArr = JSONArray()
        memories.forEach { m ->
            memArr.put(JSONObject().apply {
                put("id", m.id)
                put("category", m.category)
                put("key", m.key)
                put("value", m.value)
                put("rawText", m.rawText)
                put("timestamp", m.timestamp)
                put("projectScope", m.projectScope)
                put("syncStatus", m.syncStatus)
                put("version", m.version)
                put("updatedAt", m.updatedAt)
            })
        }
        root.put("memories", memArr)
        root.put("memorySync", JSONObject().apply {
            put("totalCount", memorySync.totalCount)
            put("pendingSyncCount", memorySync.pendingSyncCount)
            put("localOnlyCount", memorySync.localOnlyCount)
            put("syncedCount", memorySync.syncedCount)
            put("conflictKeptLocalCount", memorySync.conflictKeptLocalCount)
        })

        // Provider Usage Telemetry
        val usageArr = JSONArray()
        ProviderRouter.instance.usageSnapshots.value.values.forEach { u ->
            usageArr.put(JSONObject().apply {
                put("providerId", u.providerId)
                put("requestCount", u.requestCount)
                put("successCount", u.successCount)
                put("failureCount", u.failureCount)
                put("estimatedTokensTotal", u.estimatedTokensTotal)
                put("lastLatencyMs", u.lastLatencyMs)
                put("rateLimitedCount", u.rateLimitedCount)
                put("lastError", DiagnosticRedactor.redact(u.lastError.orEmpty()))
            })
        }
        root.put("providerUsage", usageArr)

        // System Readiness Overview
        val accessibilityReady = PermissionHelper.isAccessibilityServiceEnabled(this@HeadingHubActivity)
        val uConn = ubuntuAgentManager.connectionState.value
        root.put("overview", JSONObject().apply {
            put("accessibilityEnabled", accessibilityReady)
            put("automationCursorEnabled", prefs.automationCursorEnabled)
            put("cursorVisible", pt.visible)
            put("cursorActionState", pt.actionState.name)
            put("voskReady", voskReady)
            put("mcpEnabled", mcpHub.isEnabled.value)
            put("mcpServerRunning", mcpHub.isServerRunning.value)
            put("mcpServerPort", mcpHub.serverPort.value.takeIf { it > 0 } ?: 8765)
            put("desktopStatus", uConn.status.name)
            put("desktopStatusLabel", uConn.status.label)
            put("desktopLatencyMs", uConn.latencyMs ?: JSONObject.NULL)
            put("toolsTotal", toolsJson.optInt("totalCount", 0))
            put("skillsTotal", skillsArr.length())
            put("memoriesTotal", memories.size)
            put("safCount", workspaces.length())
        })

        // MCP Hub & Paired Desktops
        val mcpClientsArr = JSONArray()
        mcpHub.pairedClients.value.forEach { c ->
            mcpClientsArr.put(JSONObject().apply {
                put("clientId", c.clientId)
                put("clientName", c.clientName)
                put("pairedAtMs", c.pairedAtMs)
                put("lastSeenMs", c.lastSeenMs)
                put("scopes", c.allowedScopes.joinToString(", "))
                put("scopesList", JSONArray(c.allowedScopes.toList()))
            })
        }
        val auditArr = JSONArray()
        mcpHub.auditLog.value.take(25).forEach { a ->
            auditArr.put(JSONObject().apply {
                put("timestampMs", a.timestampMs)
                put("clientName", a.clientName)
                put("toolOrMethod", a.toolOrMethod)
                put("allowed", a.allowed)
                put("summary", DiagnosticRedactor.redact(a.summary))
            })
        }
        val desktopArr = JSONArray()
        pairedDesktops.forEach { d ->
            desktopArr.put(JSONObject().apply {
                put("deviceId", d.deviceId)
                put("name", d.name)
                put("baseUrl", d.baseUrl)
                put("os", d.os)
                put("sessionType", d.sessionType)
                put("pairedAtMs", d.pairedAtMs)
                put("capabilitiesJson", d.capabilitiesJson)
            })
        }
        val configurableScopes = listOf(
            "device_status",
            "perceive_screen",
            "memory_query",
            "file_list",
            "browser_read",
            "pointer_control",
            "cursor_control"
        )
        root.put("mcp", JSONObject().apply {
            put("enabled", mcpHub.isEnabled.value)
            put("serverRunning", mcpHub.isServerRunning.value)
            put("serverPort", mcpHub.serverPort.value.takeIf { it > 0 } ?: 8765)
            put("bindAddress", mcpHub.bindAddress.value)
            put("lanIp", mcpHub.getLocalLanIp())
            val activePin = mcpHub.activePin.value
            put("activePin", activePin?.pin ?: JSONObject.NULL)
            put("pinExpiresAtMs", activePin?.expiresAtMs ?: 0L)
            put("pairingBundle", mcpHub.buildPairingBundle(mcpHub.bindAddress.value == "127.0.0.1"))
            put("configurableScopes", JSONArray(configurableScopes))
            put("clients", mcpClientsArr)
            put("audit", auditArr)
            put("desktops", desktopArr)
        })

        // Real-time Ubuntu / Desktop Agent Workspace State
        val uResources = ubuntuAgentManager.resources.value
        val uDir = ubuntuAgentManager.directoryListing.value
        val uFile = ubuntuAgentManager.openedFile.value
        val uProcs = ubuntuAgentManager.processes.value
        val uTerm = ubuntuAgentManager.terminalHistory.value
        val uAudit = ubuntuAgentManager.auditLog.value
        root.put("ubuntu", JSONObject().apply {
            put("busyAction", ubuntuAgentManager.busyAction.value)
            put("scanningLan", isScanningLan)
            put("connectionState", JSONObject().apply {
                put("status", uConn.status.name)
                put("label", uConn.status.label)
                put("latencyMs", uConn.latencyMs ?: JSONObject.NULL)
                put("uptimeSeconds", uConn.uptimeSeconds ?: JSONObject.NULL)
                put("statusDetail", uConn.statusDetail)
                put("activeDeviceId", uConn.activeDevice?.deviceId ?: JSONObject.NULL)
                put("activeDeviceName", uConn.activeDevice?.name ?: JSONObject.NULL)
                put("activeDeviceBaseUrl", uConn.activeDevice?.baseUrl ?: JSONObject.NULL)
                put("activeDeviceOs", uConn.activeDevice?.os ?: JSONObject.NULL)
            })
            val discoveredArr = JSONArray()
            discoveredHosts.forEach { h ->
                discoveredArr.put(JSONObject().apply {
                    put("baseUrl", h.baseUrl)
                    put("name", h.name)
                    put("os", h.os)
                    put("service", h.service)
                    put("pinActive", h.pinActive)
                    put("via", h.via)
                })
            }
            put("discoveredHosts", discoveredArr)
            if (uResources != null) {
                put("resources", JSONObject().apply {
                    put("hostname", uResources.hostname)
                    put("distro", uResources.distro)
                    put("kernel", uResources.kernel)
                    put("arch", uResources.architecture)
                    put("cpuCount", uResources.cpuCount)
                    put("load1m", uResources.loadAverage1m)
                    put("load5m", uResources.loadAverage5m)
                    put("memUsedMb", uResources.memUsedMb ?: JSONObject.NULL)
                    put("memTotalMb", uResources.memTotalMb ?: JSONObject.NULL)
                    put("memPercent", uResources.memPercent ?: JSONObject.NULL)
                    put("diskUsedGb", uResources.diskUsedGb)
                    put("diskTotalGb", uResources.diskTotalGb)
                    put("diskPercent", uResources.diskPercent)
                    put("cpuTempC", uResources.cpuTempCelsius ?: JSONObject.NULL)
                    put("workspaceDir", uResources.workspaceDir)
                })
            } else {
                put("resources", JSONObject.NULL)
            }
            if (uDir != null) {
                put("directory", JSONObject().apply {
                    put("currentRelPath", uDir.currentRelPath)
                    put("workspaceRoot", uDir.workspaceRoot)
                    val itemsArr = JSONArray()
                    uDir.items.forEach { item ->
                        itemsArr.put(JSONObject().apply {
                            put("name", item.name)
                            put("path", item.path)
                            put("isDir", item.isDir)
                            put("sizeBytes", item.sizeBytes)
                            put("mode", item.mode)
                        })
                    }
                    put("items", itemsArr)
                })
            } else {
                put("directory", JSONObject.NULL)
            }
            if (uFile != null) {
                put("openedFile", JSONObject().apply {
                    put("path", uFile.path)
                    put("sha256", uFile.sha256)
                    put("sizeBytes", uFile.sizeBytes)
                    put("content", DiagnosticRedactor.redact(uFile.content.take(12_000)))
                })
            } else {
                put("openedFile", JSONObject.NULL)
            }
            val procsArr = JSONArray()
            uProcs.take(60).forEach { p ->
                procsArr.put(JSONObject().apply {
                    put("pid", p.pid)
                    put("user", p.user)
                    put("cpuPercent", p.cpuPercent)
                    put("memPercent", p.memPercent)
                    put("stat", p.stat)
                    put("command", DiagnosticRedactor.redact(p.command))
                })
            }
            put("processes", procsArr)
            val termArr = JSONArray()
            uTerm.take(25).forEach { t ->
                termArr.put(JSONObject().apply {
                    put("command", t.command)
                    put("cwd", t.cwd)
                    put("exitCode", t.exitCode)
                    put("stdout", DiagnosticRedactor.redact(t.stdout.take(4000)))
                    put("stderr", DiagnosticRedactor.redact(t.stderr.take(2000)))
                    put("durationMs", t.durationMs)
                    put("riskBadge", t.riskBadge)
                    put("isError", t.isError)
                })
            }
            put("terminal", termArr)
            val uAuditArr = JSONArray()
            uAudit.take(30).forEach { a ->
                uAuditArr.put(JSONObject().apply {
                    put("timestampMs", a.timestampMs)
                    put("toolId", a.toolId)
                    put("target", a.actionTarget)
                    put("riskTier", a.riskTier)
                    put("isPrivileged", a.isPrivileged)
                    put("outcome", a.outcome)
                    put("detail", a.detail)
                })
            }
            put("audit", uAuditArr)
            put("apps", discoveredAppsArr)
        })

        // Diagnostics (strictly redacted)
        val pkgVersion = runCatching {
            val info = packageManager.getPackageInfo(packageName, 0)
            "${info.versionName ?: "1.9.2"} (${PackageInfoCompat.getLongVersionCode(info)})"
        }.getOrDefault("1.9.2")
        val diagText = DiagnosticRedactor.redact(
            buildString {
                appendLine("HEADING AI Diagnostic Snapshot (Redacted)")
                appendLine("App Package: $packageName | Version: $pkgVersion")
                appendLine("UI Engine: WebViewAssetLoader (${HeadingWebViewHelper.ASSET_HOST})")
                appendLine("Network Mode: ${prefs.networkMode.name} | Explicit Fallback Consent: ${prefs.explicitFallbackConsent}")
                appendLine("Active Provider: ${ProviderRouter.instance.activeProviderId.value} (${ProviderRouter.instance.activeModelId.value})")
                appendLine("Registered Tools: ${HeadingToolRegistry.getDynamicToolCount()} | Skills: ${skillsArr.length()} | Voice Profiles: ${voiceLibJson.optJSONArray("profiles")?.length() ?: 0}")
                appendLine("Device Hardware: ${hw.brand} ${hw.model} (${hw.androidVersion}, ${hw.abi})")
                appendLine("RAM: ${hw.availableRamMb}/${hw.totalRamMb} MB | Disk Free: ${hw.freeStorageGb} GB | Thermal: ${hw.thermalStatus}")
                appendLine("Vosk Wake Word Ready: $voskReady | Speaker Biometric Ready: $speakerReady")
                appendLine("Memories Count: ${memories.size} (Pending Sync: ${memorySync.pendingSyncCount}) | SAF Workspaces: ${workspaces.length()}")
                appendLine("MCP Hub Enabled: ${mcpHub.isEnabled.value} | Server Running: ${mcpHub.isServerRunning.value} (Port: ${mcpHub.serverPort.value}) | Clients: ${mcpClientsArr.length()} | Desktops: ${desktopArr.length()}")
            }
        )
        root.put("diagnostics", diagText)

        return root.toString()
    }

    private fun evalToast(msg: String) {
        val q = JSONObject.quote(msg)
        webView.post {
            webView.evaluateJavascript("window.showToast && window.showToast($q)", null)
        }
    }

    private fun evalJs(call: String) {
        webView.post {
            webView.evaluateJavascript(call, null)
        }
    }

    inner class HubBridge {
        @JavascriptInterface
        fun openWorkspace() {
            runOnUiThread {
                webView.loadUrl(HeadingWebViewHelper.assetUrl("workspace/index.html"))
            }
        }

        @JavascriptInterface
        fun openHome() {
            runOnUiThread { finish() }
        }

        @JavascriptInterface
        fun openChat() {
            runOnUiThread {
                startActivity(Intent(this@HeadingHubActivity, heading.ai.ztra.ui.chat.ChatActivity::class.java))
            }
        }

        @JavascriptInterface
        fun openFeature(pageId: String?) {
            val id = pageId?.trim()?.lowercase().orEmpty()
            val settingsPages = setOf(
                "settings_home", "ai_settings", "voice_settings", "device_settings",
                "privacy_security", "notifications"
            )
            if (id in settingsPages) {
                runOnUiThread {
                    startActivity(Intent(this@HeadingHubActivity, SettingsActivity::class.java))
                }
                return
            }
            if (id == "home" || id == "screen_context") {
                runOnUiThread {
                    if (id == "screen_context") {
                        Toast.makeText(
                            this@HeadingHubActivity,
                            "Start Screen Context from the Home Vision control to approve Android screen-capture consent.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    finish()
                }
                return
            }
            val tab = when (id) {
                "voice", "voice_studio" -> "voice"
                "agent_hub", "task_manager", "automation_schedule" -> "tasks"
                "models_hub", "offline_ai_center", "projects_workspace" -> "offline"
                "device_intelligence", "device" -> "device"
                "memory_center" -> "memory"
                "tools_mcp_hub", "heading_browser" -> "tools"
                "ubuntu_system_agent", "desktop_connection", "desktop_agent", "mcp" -> "mcp"
                "skills" -> "skills"
                "diagnostics" -> "diagnostics"
                else -> null
            }
            if (tab != null) {
                runOnUiThread {
                    webView.loadUrl(
                        HeadingWebViewHelper.assetUrl("hub/hub.html?tab=" + Uri.encode(tab))
                    )
                }
            } else {
                evalToast("This page is a local workspace view; no native module is connected for it yet.")
            }
        }

        @JavascriptInterface fun onBackClicked() { runOnUiThread { finish() } }
        @JavascriptInterface fun openSettings() { runOnUiThread { startActivity(Intent(this@HeadingHubActivity, SettingsActivity::class.java)) } }
        @JavascriptInterface fun refresh() { pushHubSnapshot() }

        @JavascriptInterface
        fun setNetworkMode(modeName: String) {
            val mode = NetworkMode.fromString(modeName)
            ProviderRouter.instance.setNetworkMode(mode, prefs)
            evalToast("Network Mode: ${mode.label}")
            pushHubSnapshot()
        }

        // --- Tools, Auto-Clicker, Visual Pointer & Browser ---
        @JavascriptInterface
        fun startAutoClicker(x: Float, y: Float, intervalMs: Long, repeats: Int, confirmed: Boolean) {
            val config = AutoClickerConfig(
                targetX = x,
                targetY = y,
                intervalMs = intervalMs,
                maxRepeats = repeats,
                maxDurationMs = 60_000L
            )
            val res = autoClicker.start(config, confirmed)
            lifecycleScope.launch(Dispatchers.IO) {
                HeadingToolRegistry.recordExecution(
                    app.memoryDatabase.toolExecutionLogDao(),
                    "auto_clicker_start",
                    res.isSuccess,
                    if (res.isSuccess) "Started bounded auto-clicker ($repeats taps @ ${intervalMs}ms)" else (res.exceptionOrNull()?.message ?: "Blocked")
                )
            }
            evalToast(res.fold({ "Auto-Clicker started ($repeats taps @ ${intervalMs}ms)" }, { it.message ?: "Blocked" }))
            pushHubSnapshot()
        }

        @JavascriptInterface fun pauseAutoClicker() { autoClicker.pause(); evalToast("Auto-Clicker paused"); pushHubSnapshot() }
        @JavascriptInterface fun resumeAutoClicker() { autoClicker.resume(); evalToast("Auto-Clicker resumed"); pushHubSnapshot() }
        @JavascriptInterface
        fun stopAutoClicker() {
            autoClicker.emergencyStop()
            lifecycleScope.launch(Dispatchers.IO) {
                HeadingToolRegistry.recordExecution(app.memoryDatabase.toolExecutionLogDao(), "auto_clicker_stop", true, "Emergency stop executed")
            }
            evalToast("Auto-Clicker Emergency Stopped")
            pushHubSnapshot()
        }

        @JavascriptInterface
        fun controlPointer(action: String, x: Float, y: Float) {
            when (action.lowercase()) {
                "show" -> pointerController.showPointer(x, y)
                "move" -> pointerController.moveCursorTo(x, y)
                "tap" -> pointerController.showTapAt(x, y, "TAP")
                "double_tap" -> pointerController.showTapAt(x, y, "DOUBLE TAP")
                "long_press" -> pointerController.showTapAt(x, y, "LONG PRESS")
                "type", "focus_type" -> pointerController.showTypingAt(x, y, "TYPING")
                "hide" -> pointerController.hidePointer()
                else -> pointerController.refreshHardwarePointerDevices()
            }
            lifecycleScope.launch(Dispatchers.IO) {
                HeadingToolRegistry.recordExecution(app.memoryDatabase.toolExecutionLogDao(), "pointer_control", true, "Action '$action' at ($x, $y)")
            }
            pushHubSnapshot()
        }

        @JavascriptInterface
        fun browserOpen(url: String) {
            val res = browserController.openTab(url, mode = prefs.networkMode)
            lifecycleScope.launch(Dispatchers.IO) {
                HeadingToolRegistry.recordExecution(
                    app.memoryDatabase.toolExecutionLogDao(),
                    "browser_open",
                    res.isSuccess,
                    res.getOrNull()?.url ?: (res.exceptionOrNull()?.message ?: "Blocked")
                )
            }
            res.onSuccess { tab ->
                runOnUiThread { openIsolatedBrowserDialog(tab.url) }
                pushHubSnapshot()
            }.onFailure { err ->
                evalToast(err.message ?: "Browser open blocked")
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun browserCloseTab(tabId: String?) {
            browserController.closeTab(tabId?.takeIf { it.isNotBlank() })
            runOnUiThread { isolatedBrowserDialog?.dismiss() }
            evalToast("Browser tab closed")
            pushHubSnapshot()
        }

        @JavascriptInterface
        fun browserHandoffDone() {
            browserController.clearUserHandoff()
            evalToast("Browser handoff cleared")
            pushHubSnapshot()
        }

        @JavascriptInterface
        fun clearToolLogs() {
            lifecycleScope.launch(Dispatchers.IO) {
                app.memoryDatabase.toolExecutionLogDao().clearAllLogs()
                evalToast("Persisted tool execution logs cleared")
                pushHubSnapshot()
            }
        }

        // --- Markdown Skills Engine ---
        @JavascriptInterface
        fun saveSkillMarkdown(markdown: String, changeNote: String?) {
            lifecycleScope.launch(Dispatchers.IO) {
                val res = skillManager.saveSkillMarkdown(
                    rawMarkdown = markdown,
                    sourceType = SkillEntity.SOURCE_USER,
                    changeNote = changeNote?.takeIf { it.isNotBlank() } ?: "Edited in Skills Studio",
                    userApprovedSave = true
                )
                res.onSuccess { saved ->
                    HeadingToolRegistry.recordExecution(app.memoryDatabase.toolExecutionLogDao(), "skill_save", true, "Saved skill '${saved.slug}' v${saved.version}")
                    evalToast("Saved skill '${saved.name}' (v${saved.version})")
                    pushHubSnapshot()
                }.onFailure { err ->
                    evalToast("Skill error: ${err.message}")
                }
            }
        }

        @JavascriptInterface
        fun generateSkillDraft(goalPrompt: String) {
            val validation = skillManager.generateDraftFromNaturalLanguage(goalPrompt)
            val payload = JSONObject().apply {
                put("valid", validation.valid)
                put("markdown", validation.parsed?.let {
                    // Return the formatted draft inside parsed or regenerate cleanly
                    val lines = goalPrompt
                    validation.parsed.rawMarkdown
                } ?: "")
                put("errors", JSONArray(validation.errors))
            }.toString()
            evalJs("window.onSkillDraftGenerated && window.onSkillDraftGenerated(${JSONObject.quote(payload)})")
        }

        @JavascriptInterface
        fun duplicateSkill(slug: String, newName: String) {
            lifecycleScope.launch(Dispatchers.IO) {
                val res = skillManager.duplicateSkill(slug, newName)
                evalToast(res.fold({ "Duplicated skill as '${it.name}'" }, { it.message ?: "Duplicate failed" }))
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun getSkillVersions(slug: String) {
            lifecycleScope.launch(Dispatchers.IO) {
                val versions = skillManager.getVersionHistory(slug)
                val arr = JSONArray()
                versions.forEach { v ->
                    arr.put(JSONObject().apply {
                        put("id", v.id)
                        put("skillSlug", v.skillSlug)
                        put("version", v.version)
                        put("changeNote", v.changeNote)
                        put("createdAtMs", v.savedAtMs)
                        put("markdownSnapshot", v.markdownSnapshot)
                    })
                }
                evalJs("window.onSkillVersions && window.onSkillVersions(${JSONObject.quote(arr.toString())})")
            }
        }

        @JavascriptInterface
        fun restoreSkillVersion(slug: String, versionId: Long) {
            lifecycleScope.launch(Dispatchers.IO) {
                val res = skillManager.restoreSkillVersion(slug, versionId)
                evalToast(res.fold({ "Restored ${it.name} to v${it.version}" }, { it.message ?: "Restore failed" }))
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun toggleSkillEnabled(slug: String, enabled: Boolean) {
            lifecycleScope.launch(Dispatchers.IO) {
                val res = skillManager.toggleSkillEnabled(slug, enabled)
                evalToast(res.fold({ "${it.name}: ${if (it.enabled) "Enabled" else "Disabled"}" }, { it.message ?: "Toggle failed" }))
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun deleteSkill(slug: String, confirmed: Boolean) {
            lifecycleScope.launch(Dispatchers.IO) {
                val res = skillManager.deleteSkill(slug, confirmed)
                evalToast(res.fold({ "Deleted custom skill '$slug'" }, { it.message ?: "Delete blocked" }))
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun executeSkill(slug: String) {
            lifecycleScope.launch(Dispatchers.IO) {
                val report = skillManager.executeSkill(slug, userConfirmedExecution = true)
                val stepsArr = JSONArray()
                report.stepReports.forEach { st ->
                    stepsArr.put(JSONObject().apply {
                        put("stepOrder", st.stepOrder)
                        put("toolId", st.toolId)
                        put("status", st.status)
                        put("outputSummary", st.outputSummary)
                    })
                }
                val reportJson = JSONObject().apply {
                    put("skillSlug", report.skillSlug)
                    put("skillName", report.skillName)
                    put("status", report.status)
                    put("summary", report.summary)
                    put("steps", stepsArr)
                }.toString()
                evalJs("window.onSkillExecuted && window.onSkillExecuted(${JSONObject.quote(reportJson)})")
                pushHubSnapshot()
            }
        }

        // --- Voice Library & BYOK ElevenLabs ---
        @JavascriptInterface
        fun saveElevenLabsKey(apiKey: String) {
            val clean = apiKey.trim()
            if (clean.isEmpty()) {
                prefs.clearProviderApiKey("elevenlabs")
                evalToast("ElevenLabs BYOK key cleared from Keystore")
            } else {
                prefs.setProviderApiKey("elevenlabs", clean)
                evalToast("ElevenLabs BYOK key saved in Android Keystore")
            }
            pushHubSnapshot()
        }

        @JavascriptInterface
        fun pasteElevenLabsKey() {
            runOnUiThread {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip
                val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).text?.toString()?.trim().orEmpty() else ""
                if (text.isNotEmpty()) {
                    prefs.setProviderApiKey("elevenlabs", text)
                    evalToast("Pasted ElevenLabs BYOK key to Keystore")
                    pushHubSnapshot()
                } else {
                    evalToast("Clipboard is empty")
                }
            }
        }

        @JavascriptInterface
        fun testElevenLabsConnection() {
            lifecycleScope.launch {
                val key = prefs.getProviderApiKey("elevenlabs")
                val res = elevenLabsClient.fetchSubscriptionStatus(key, prefs.networkMode)
                res.onSuccess { sub ->
                    lastVoiceQuotaNote = sub.statusNote
                    evalToast(sub.statusNote)
                    pushHubSnapshot()
                }.onFailure { err ->
                    lastVoiceQuotaNote = err.message ?: "Connection check failed"
                    evalToast(lastVoiceQuotaNote)
                    pushHubSnapshot()
                }
            }
        }

        @JavascriptInterface
        fun pickVoiceSample(displayName: String, languageTag: String, consentChecked: Boolean) {
            if (!consentChecked) {
                evalToast("Check the consent box confirming this is your own or explicitly authorized voice.")
                return
            }
            pendingVoiceName = displayName.trim().ifBlank { "Consented Voice" }
            pendingVoiceLanguage = languageTag.trim().ifBlank { "en-US" }
            pendingVoiceConsent = true
            runOnUiThread {
                try {
                    pickVoiceSampleLauncher.launch(arrayOf("audio/*"))
                } catch (e: Exception) {
                    evalToast("Unable to launch audio picker: ${e.message}")
                }
            }
        }

        @JavascriptInterface
        fun selectVoiceProfile(profileId: String, remoteVoiceId: String, provider: String) {
            lifecycleScope.launch {
                val netConnected = telemetryManager.getNetworkMetrics().isConnected
                val plan = voiceLibraryManager.resolvePlaybackPlan(profileId, prefs.networkMode, netConnected)
                if (provider == "GEMINI_LIVE") {
                    prefs.voice = remoteVoiceId
                } else {
                    prefs.voice = profileId
                }
                evalToast(plan.notice)
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun deleteVoiceProfile(profileId: String) {
            lifecycleScope.launch(Dispatchers.IO) {
                val ok = voiceLibraryManager.deleteVoiceProfile(profileId)
                evalToast(if (ok) "Deleted custom voice profile" else "Built-in voices cannot be deleted")
                pushHubSnapshot()
            }
        }

        // --- Full SAF Workspace File Operations ---
        @JavascriptInterface
        fun authorizeSafFolder() {
            runOnUiThread {
                try {
                    openTreeLauncher.launch(null)
                } catch (e: Exception) {
                    evalToast("Unable to launch folder picker: ${e.message}")
                }
            }
        }

        @JavascriptInterface
        fun removeSafWorkspace(workspaceId: String) {
            safManager.removeWorkspace(workspaceId)
            evalToast("Workspace access removed")
            pushHubSnapshot()
        }

        @JavascriptInterface
        fun listSafFiles(workspaceId: String): String = searchSafFiles(workspaceId, "")

        @JavascriptInterface
        fun searchSafFiles(workspaceId: String, query: String): String {
            val res = if (query.isBlank()) safManager.listFiles(workspaceId)
            else safManager.searchFiles(workspaceId, query)
            return if (res.isSuccess) {
                val arr = JSONArray()
                res.getOrNull().orEmpty().forEach { item ->
                    arr.put(JSONObject().apply {
                        put("name", item.name)
                        put("uriString", item.uriString)
                        put("mimeType", item.mimeType)
                        put("sizeBytes", item.sizeBytes)
                        put("isDirectory", item.isDirectory)
                    })
                }
                JSONObject().put("ok", true).put("files", arr).toString()
            } else {
                JSONObject().put("ok", false).put("error", res.exceptionOrNull()?.message ?: "Failed to read folder").toString()
            }
        }

        @JavascriptInterface
        fun readSafFile(documentUriString: String): String {
            val res = safManager.readDocumentText(Uri.parse(documentUriString), 12000)
            return if (res.isSuccess) {
                JSONObject().put("ok", true).put("content", res.getOrNull().orEmpty()).toString()
            } else {
                JSONObject().put("ok", false).put("error", res.exceptionOrNull()?.message ?: "Failed to read document").toString()
            }
        }

        @JavascriptInterface
        fun writeSafNote(workspaceId: String, fileName: String, content: String) {
            editSafFile(workspaceId, fileName, content, false)
        }

        @JavascriptInterface
        fun editSafFile(workspaceId: String, fileName: String, content: String, confirmedOverwrite: Boolean) {
            lifecycleScope.launch(Dispatchers.IO) {
                val res = safManager.writeOrEditTextFile(workspaceId, fileName, content, confirmedOverwrite)
                evalToast(res.getOrElse { it.message ?: "Write failed" })
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun renameSafFile(documentUriString: String, newName: String) {
            lifecycleScope.launch(Dispatchers.IO) {
                val res = safManager.renameDocument(documentUriString, newName)
                evalToast(res.fold({ "Renamed to $newName" }, { it.message ?: "Rename failed" }))
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun deleteSafFile(documentUriString: String, confirmed: Boolean) {
            lifecycleScope.launch(Dispatchers.IO) {
                val res = safManager.deleteDocument(documentUriString, confirmed)
                evalToast(res.fold({ "Document deleted" }, { it.message ?: "Delete blocked" }))
                pushHubSnapshot()
            }
        }

        // --- Tasks, Memory Core v2, Telemetry, MCP & Diagnostics ---
        @JavascriptInterface fun resumeActiveTask() { taskStore.startOrResume("Resume active task", allowNeedsUserResume = true); evalToast("Task resumed"); pushHubSnapshot() }
        @JavascriptInterface fun cancelActiveTask() { taskStore.cancel("Cancelled by user from Control Hub"); evalToast("Task cancelled and recorded in history"); pushHubSnapshot() }
        @JavascriptInterface fun clearTaskHistory() { taskStore.clearTaskHistory(); evalToast("Task history cleared"); pushHubSnapshot() }

        @JavascriptInterface
        fun addMemory(rawFact: String) {
            lifecycleScope.launch(Dispatchers.IO) {
                val reply = app.memoryManager.rememberFact(rawFact)
                evalToast(reply)
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun deleteMemory(id: Long) {
            lifecycleScope.launch(Dispatchers.IO) {
                app.memoryRepository.deleteMemoryById(id)
                evalToast("Memory deleted")
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun deleteMemoriesBatch(idsJsonArray: String) {
            lifecycleScope.launch(Dispatchers.IO) {
                val ids = mutableListOf<Long>()
                val arr = runCatching { JSONArray(idsJsonArray) }.getOrNull()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        ids.add(arr.optLong(i))
                    }
                }
                val deleted = app.memoryRepository.deleteMemoriesByIds(ids.filter { it > 0L })
                evalToast("Deleted $deleted selected memory record(s)")
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun flushMemorySync() {
            lifecycleScope.launch(Dispatchers.IO) {
                val count = app.memoryRepository.flushPendingLocalQueueToSynced()
                evalToast("Reconciled $count queued memory record(s)")
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun exportMemories() {
            lifecycleScope.launch(Dispatchers.IO) {
                val json = app.memoryManager.exportRedactedMemoriesJson()
                withContext(Dispatchers.Main) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("HEADING Memories JSON", json))
                    evalToast("Redacted memories JSON copied to clipboard")
                }
            }
        }

        @JavascriptInterface
        fun clearAllMemories() {
            runOnUiThread {
                MaterialAlertDialogBuilder(this@HeadingHubActivity)
                    .setTitle("Clear All Memories")
                    .setMessage("Permanently erase all saved facts and preferences from Memory Core?")
                    .setPositiveButton("CLEAR ALL") { _, _ ->
                        lifecycleScope.launch(Dispatchers.IO) {
                            app.memoryRepository.clearAll()
                            evalToast("Memory database cleared")
                            pushHubSnapshot()
                        }
                    }
                    .setNegativeButton("CANCEL", null)
                    .show()
            }
        }

        @JavascriptInterface
        fun measurePing() {
            if (prefs.networkMode == NetworkMode.OFFLINE_ONLY || prefs.networkMode == NetworkMode.LAN_ONLY) {
                lastPingLatencyMs = null
                lastPingNote = "Blocked by ${prefs.networkMode.label}"
                evalToast(lastPingNote)
                pushHubSnapshot()
                return
            }
            lifecycleScope.launch {
                val ms = telemetryManager.measurePingLatency()
                lastPingLatencyMs = ms
                lastPingNote = if (ms != null) "Measured ${ms}ms to google.com/generate_204" else "Endpoint unreachable / timed out"
                evalToast(lastPingNote)
                pushHubSnapshot()
            }
        }

        @JavascriptInterface fun openAccessibilitySettings() { runOnUiThread { PermissionHelper.openAccessibilitySettings(this@HeadingHubActivity) } }

        @JavascriptInterface fun toggleMcp(enabled: Boolean) { mcpHub.setEnabled(enabled); evalToast(if (enabled) "MCP Hub enabled (LAN authenticated)" else "MCP Hub disabled"); pushHubSnapshot() }
        @JavascriptInterface fun generateMcpPin() { val pin = mcpHub.generatePairingPin(); evalToast("MCP Pairing PIN: ${pin.pin} (expires in 2m)"); pushHubSnapshot() }
        @JavascriptInterface fun revokeMcpClient(clientId: String) { mcpHub.revokeClient(clientId); evalToast("MCP client revoked"); pushHubSnapshot() }

        @JavascriptInterface
        fun startMcpServer(bindMode: String?) {
            val bindAddress = if (bindMode.equals("adb", ignoreCase = true) || bindMode == "127.0.0.1") "127.0.0.1" else "0.0.0.0"
            lifecycleScope.launch(Dispatchers.IO) {
                val res = mcpHub.enableAndStartServer(bindAddress = bindAddress)
                res.onSuccess { port ->
                    evalToast("MCP HTTP/SSE server active on $bindAddress:$port")
                }.onFailure { err ->
                    evalToast(err.message ?: "Failed starting MCP server")
                }
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun stopMcpServer() {
            mcpHub.stopServer()
            evalToast("MCP HTTP/SSE listener stopped")
            pushHubSnapshot()
        }

        @JavascriptInterface
        fun setMcpClientScope(clientId: String, scopeName: String, granted: Boolean) {
            val existing = mcpHub.pairedClients.value.firstOrNull { it.clientId == clientId } ?: return
            val updated = if (granted) existing.allowedScopes + scopeName else existing.allowedScopes - scopeName
            mcpHub.updateClientScopes(clientId, updated)
            evalToast("Updated scope '$scopeName' for ${existing.clientName}")
            pushHubSnapshot()
        }

        @JavascriptInterface
        fun copyHubText(label: String, text: String) {
            runOnUiThread {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText(label, text))
                evalToast("$label copied to clipboard")
            }
        }

        @JavascriptInterface
        fun scanLanDesktops() {
            if (prefs.networkMode == NetworkMode.OFFLINE_ONLY) {
                evalToast("LAN discovery blocked in Offline-Only mode")
                return
            }
            isScanningLan = true
            pushHubSnapshot()
            lifecycleScope.launch {
                discoveredHosts = LanDesktopDiscovery.discoverLocalHosts(this@HeadingHubActivity, prefs.networkMode)
                isScanningLan = false
                evalToast(
                    if (discoveredHosts.isEmpty()) "No active HEADING desktop hosts detected on LAN"
                    else "Found ${discoveredHosts.size} HEADING desktop host(s) on LAN"
                )
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun pairDesktopSmart(urlOrUri: String, manualPin: String) {
            val parsed = LanDesktopDiscovery.parsePairingPayload(urlOrUri)
            val targetUrl = parsed?.url ?: urlOrUri.trim()
            val targetPin = manualPin.trim().ifBlank { parsed?.pin.orEmpty() }
            if (targetUrl.isBlank() || targetPin.length != 6) {
                evalToast("Provide a valid Desktop URL (or heading-pair:// URI) and 6-digit PIN")
                return
            }
            lifecycleScope.launch {
                val res = ubuntuAgentManager.pairUbuntuHost(targetUrl, targetPin)
                res.onSuccess { dev ->
                    evalToast("Paired & linked with ${dev.name} (${dev.os})")
                    pushHubSnapshot()
                }.onFailure { err ->
                    evalToast(err.message ?: "Desktop pairing failed")
                }
            }
        }

        @JavascriptInterface
        fun pairDesktop(baseUrl: String, pin: String) {
            pairDesktopSmart(baseUrl, pin)
        }

        @JavascriptInterface fun refreshUbuntuStatus() { lifecycleScope.launch { ubuntuAgentManager.refreshConnectionNow(); pushHubSnapshot() } }
        @JavascriptInterface fun selectUbuntuDevice(deviceId: String) { ubuntuAgentManager.selectDevice(deviceId); pushHubSnapshot() }
        @JavascriptInterface fun refreshUbuntuResources() { lifecycleScope.launch { ubuntuAgentManager.refreshResources(); pushHubSnapshot() } }
        @JavascriptInterface fun browseUbuntuDir(relativePath: String) { lifecycleScope.launch { ubuntuAgentManager.browseDirectory(relativePath); pushHubSnapshot() } }
        @JavascriptInterface fun readUbuntuFile(relativePath: String) { lifecycleScope.launch { ubuntuAgentManager.readFile(relativePath); pushHubSnapshot() } }
        @JavascriptInterface fun writeUbuntuFile(relativePath: String, content: String) { ubuntuAgentManager.requestWriteFile(relativePath, content) }
        @JavascriptInterface fun deleteUbuntuFile(relativePath: String) { ubuntuAgentManager.requestDeleteFile(relativePath) }
        @JavascriptInterface fun execUbuntuTerminal(command: String, cwd: String) { lifecycleScope.launch { ubuntuAgentManager.submitTerminalCommand(command, cwd); pushHubSnapshot() } }
        @JavascriptInterface fun refreshUbuntuProcesses(query: String) { lifecycleScope.launch { ubuntuAgentManager.refreshProcesses(query); pushHubSnapshot() } }
        @JavascriptInterface
        fun signalUbuntuProcess(pid: Int, signal: String) {
            val proc = ubuntuAgentManager.processes.value.firstOrNull { it.pid == pid }
            if (proc != null) {
                ubuntuAgentManager.requestManageProcess(proc, signal)
            } else {
                evalToast("Process PID $pid not in current snapshot; refresh processes first")
            }
        }

        @JavascriptInterface
        fun fetchDesktopCapabilities(deviceId: String) {
            lifecycleScope.launch {
                val res = desktopClient.fetchCapabilities(deviceId)
                res.onSuccess { json ->
                    val summary = DiagnosticRedactor.redact(json.toString(2))
                    withContext(Dispatchers.Main) {
                        MaterialAlertDialogBuilder(this@HeadingHubActivity)
                            .setTitle("Desktop Agent Capabilities")
                            .setMessage(summary.take(1500))
                            .setPositiveButton("OK", null)
                            .show()
                    }
                }.onFailure { err ->
                    evalToast(err.message ?: "Failed to query desktop capabilities")
                }
            }
        }

        @JavascriptInterface
        fun discoverDesktopApps(deviceId: String) {
            lifecycleScope.launch {
                val res = desktopClient.discoverApps(deviceId)
                res.onSuccess { json ->
                    discoveredAppsArr = json.optJSONArray("apps") ?: JSONArray()
                    evalToast("Loaded ${discoveredAppsArr.length()} installed desktop app(s)")
                    pushHubSnapshot()
                }.onFailure { err ->
                    evalToast(err.message ?: "Failed to query desktop apps")
                }
            }
        }

        @JavascriptInterface
        fun revokeDesktop(deviceId: String) {
            lifecycleScope.launch {
                ubuntuAgentManager.revokeDevice(deviceId)
                discoveredAppsArr = JSONArray()
                pushHubSnapshot()
            }
        }

        @JavascriptInterface
        fun copyDiagnostics() {
            lifecycleScope.launch {
                val snapshot = withContext(Dispatchers.IO) {
                    JSONObject(buildSnapshotJson()).optString("diagnostics", "")
                }
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("HEADING Diagnostics", snapshot))
                evalToast("Redacted diagnostic snapshot copied")
            }
        }
    }
}

