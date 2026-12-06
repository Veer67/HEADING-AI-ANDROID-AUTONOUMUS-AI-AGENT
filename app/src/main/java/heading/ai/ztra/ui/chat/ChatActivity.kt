package heading.ai.ztra.ui.chat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.automation.tools.HeadingToolRegistry
import heading.ai.ztra.background.HeadingConversationService
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.model.GeminiConstants
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.network.provider.CloudBlockedByNetworkModeException
import heading.ai.ztra.network.provider.CloudConsentRequiredException
import heading.ai.ztra.network.provider.ProviderMessage
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.ui.agent.InAppTaskHudBanner
import heading.ai.ztra.ui.hub.HeadingHubActivity
import heading.ai.ztra.ui.settings.SettingsActivity
import heading.ai.ztra.ui.webview.HeadingWebViewHelper
import heading.ai.ztra.util.CameraCaptureBus
import heading.ai.ztra.util.CameraCaptureHelper
import heading.ai.ztra.util.PdfInspector
import heading.ai.ztra.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class ChatActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var inAppTaskHudBanner: InAppTaskHudBanner
    private var pageLoaded = false

    private val app by lazy { HeadingApp.instance }
    private val prefs by lazy { app.preferences }
    private val safManager by lazy { app.safWorkspaceManager }

    private var pendingAttachmentContext: String = ""
    private var pendingAttachmentName: String = ""
    private var pendingImageBase64: String? = null
    private var pendingImageMimeType: String? = null
    private var pendingCameraUri: Uri? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var isDictating = false

    private val requestMicLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startInlineDictation()
        } else {
            Toast.makeText(this, "Microphone permission is required for voice input.", Toast.LENGTH_SHORT).show()
        }
    }

    private val requestCameraLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCaptureInternal()
        } else {
            Toast.makeText(this, "Camera permission is required to capture photos.", Toast.LENGTH_SHORT).show()
        }
    }

    private val cameraCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { saved: Boolean ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (saved && uri != null) {
            lifecycleScope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    CameraCaptureHelper.encodeImageUriForVision(this@ChatActivity, uri, "Camera Snapshot")
                }
                if (encoded != null) {
                    pendingAttachmentName = "Camera Photo (${encoded.width}×${encoded.height})"
                    pendingImageBase64 = encoded.base64Data
                    pendingImageMimeType = encoded.mimeType
                    pendingAttachmentContext = "[Camera Photo Captured: ${encoded.displayName}]"
                    eval("window.setAttachmentBadge && window.setAttachmentBadge(${JSONObject.quote(pendingAttachmentName)})")
                }
            }
        }
    }

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val desc = safManager.describePickedUri(uri)
            pendingAttachmentName = desc
            lifecycleScope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    CameraCaptureHelper.encodeImageUriForVision(this@ChatActivity, uri, desc)
                }
                if (encoded != null) {
                    pendingImageBase64 = encoded.base64Data
                    pendingImageMimeType = encoded.mimeType
                    pendingAttachmentContext = "[Attached Photo: ${encoded.displayName}, ${encoded.width}×${encoded.height}]"
                } else {
                    pendingImageBase64 = null
                    pendingImageMimeType = null
                    pendingAttachmentContext = "[Attached Visual Media: $desc]"
                }
                eval("window.setAttachmentBadge && window.setAttachmentBadge(${JSONObject.quote(desc)})")
            }
        }
    }

    private val documentPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val inspected = PdfInspector.inspect(this, uri)
            pendingImageBase64 = null
            pendingImageMimeType = null
            pendingAttachmentName = inspected.displayName
            pendingAttachmentContext = buildString {
                append("[Uploaded File: ").append(inspected.displayName).append("]")
                if (inspected.extractedTextPreview.isNotBlank()) {
                    append("\nContent Summary / Excerpt:\n").append(inspected.extractedTextPreview)
                }
            }
            eval("window.setAttachmentBadge && window.setAttachmentBadge(${JSONObject.quote(inspected.displayName)})")
        }
    }

    private fun launchCameraCapture() {
        if (!PermissionHelper.hasCameraPermission(this)) {
            requestCameraLauncher.launch(Manifest.permission.CAMERA)
        } else {
            launchCameraCaptureInternal()
        }
    }

    private fun launchCameraCaptureInternal() {
        try {
            val (uri, _) = CameraCaptureHelper.createCaptureUri(this)
            pendingCameraUri = uri
            cameraCaptureLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(this, "Unable to open camera: ${e.message ?: "error"}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        ProviderRouter.instance.syncFromPreferences(prefs)

        val container = FrameLayout(this)
        webView = WebView(this)
        HeadingWebViewHelper.configureSecureWebView(webView, Color.parseColor("#020914"))
        container.addView(
            webView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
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
            leftMargin = (12 * density).toInt()
            rightMargin = (12 * density).toInt()
            topMargin = (78 * density).toInt()
        }
        container.addView(inAppTaskHudBanner, hudLp)
        HeadingWebViewHelper.applySystemAndImeInsets(container)

        val assetLoader = HeadingWebViewHelper.createAssetLoader(this)
        webView.addJavascriptInterface(ChatBridge(), "HeadingChatBridge")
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
                HeadingWebViewHelper.openExternalSafely(this@ChatActivity, uri)
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                pageLoaded = true
                webView.evaluateJavascript("window.initChat && window.initChat(${initialDataJson()})", null)
                pushSkillsToWeb()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript("window.handleAndroidBack ? window.handleAndroidBack() : false") { handled ->
                    if (handled != "true") {
                        finish()
                    }
                }
            }
        })

        setContentView(container)
        webView.loadUrl(HeadingWebViewHelper.assetUrl("chat/chat.html"))
        observeLiveConversation()
    }

    override fun onResume() {
        super.onResume()
        ProviderRouter.instance.syncFromPreferences(prefs)
        if (::inAppTaskHudBanner.isInitialized) {
            bindBannerState()
        }
        HeadingConversationService.refreshTaskOverlay()
        if (pageLoaded) {
            eval("window.initChat && window.initChat(${initialDataJson()})")
        }
    }

    private fun bindBannerState() {
        inAppTaskHudBanner.bindState(
            snapshot = app.agentOrchestrator.taskSnapshot.value,
            storeState = app.taskExecutionStore.stateFlow.value,
            isSessionOn = HeadingConversationService.isSessionOn.value,
            isStandby = HeadingConversationService.isStandby.value,
            conversationState = HeadingConversationService.conversationState.value,
            audioLevel = HeadingConversationService.audioLevel.value
        )
    }

    override fun onDestroy() {
        stopInlineDictation()
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
    }

    private fun sessionsJsonArray(): JSONArray {
        val arr = JSONArray()
        app.chatRepository.sessions.value.forEach { session ->
            arr.put(JSONObject().apply {
                put("id", session.id)
                put("title", session.title)
                put("updatedAt", session.updatedAt)
                put("turnCount", session.turns.size)
                put("isFavorite", session.isFavorite)
            })
        }
        return arr
    }

    private fun pushSkillsToWeb() {
        lifecycleScope.launch(Dispatchers.IO) {
            val skillsArr = runCatching { app.skillManager.toSkillsJson() }.getOrElse { JSONArray() }
            eval("window.syncChatSkills && window.syncChatSkills($skillsArr)")
        }
    }

    private fun initialDataJson(): String {
        val turns = JSONArray()
        app.chatRepository.turns.value.forEach { turns.put(turnJson(it)) }
        val activeProvider = ProviderRouter.instance.activeProviderId.value
        val activeModel = if (activeProvider == "gemini" && HeadingConversationService.isSessionOn.value) {
            GeminiConstants.displayNameForLiveModel(prefs.aiModel)
        } else {
            ProviderRouter.instance.activeModelId.value
        }
        val desktopConn = app.ubuntuAgentManager.connectionState.value
        val toolsArray = runCatching {
            HeadingToolRegistry.toToolsJson(this).optJSONArray("tools") ?: JSONArray()
        }.getOrElse { JSONArray() }

        return JSONObject().apply {
            put("history", turns)
            put("sessions", sessionsJsonArray())
            put("activeSessionId", app.chatRepository.activeSessionId.value)
            put("providerId", activeProvider)
            put("model", activeModel)
            put("liveModel", prefs.aiModel)
            put("voice", prefs.voice)
            put("reducedMotion", prefs.reducedMotion)
            put("offlineSpeechAvailable", app.voiceLibraryManager.isOnDeviceSpeechRecognizerAvailable())
            put("networkMode", prefs.networkMode.name)
            put("networkModeLabel", prefs.networkMode.label)
            put("sessionOn", HeadingConversationService.isSessionOn.value)
            put("connectionStatus", HeadingConversationService.connectionStatus.value)
            put("conversationState", HeadingConversationService.conversationState.value.name)
            put("micMuted", prefs.isMicMuted)
            put("attachmentLabel", pendingAttachmentName)
            put("cursorEnabled", prefs.automationCursorEnabled)
            put("accessibilityEnabled", PermissionHelper.isAccessibilityServiceEnabled(this@ChatActivity))
            put("desktopStatus", desktopConn.status.label)
            put("desktopDevice", desktopConn.activeDevice?.name ?: "")
            put("tools", toolsArray)
        }.toString()
    }

    private fun turnJson(turn: ChatTurn): JSONObject = JSONObject().apply {
        put("id", turn.id)
        put("userTranscript", turn.userTranscript)
        put("headingResponse", turn.headingResponse)
        put("formattedTime", turn.formattedTime)
    }

    private fun eval(script: String) {
        if (!pageLoaded) return
        webView.post { webView.evaluateJavascript(script, null) }
    }

    private fun observeLiveConversation() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    app.chatRepository.turns.collect { turns ->
                        val json = JSONArray()
                        turns.forEach { json.put(turnJson(it)) }
                        eval("window.syncChatTurns && window.syncChatTurns($json)")
                    }
                }
                launch {
                    HeadingConversationService.liveAssistantResponse.collect { response ->
                        eval("window.updateAssistantResponse && window.updateAssistantResponse(${JSONObject.quote(response)})")
                    }
                }
                launch {
                    HeadingConversationService.liveUserTranscript.collect { transcript ->
                        eval("window.updateUserTranscript && window.updateUserTranscript(${JSONObject.quote(transcript)})")
                    }
                }
                launch {
                    HeadingConversationService.connectionStatus.collect { status ->
                        eval("window.updateConnection && window.updateConnection(${JSONObject.quote(status)}, ${HeadingConversationService.isSessionOn.value})")
                    }
                }
                launch {
                    HeadingConversationService.conversationState.collect { state: ConversationState ->
                        eval("window.updateConversationState && window.updateConversationState(${JSONObject.quote(state.name)})")
                        if (::inAppTaskHudBanner.isInitialized) bindBannerState()
                    }
                }
                launch {
                    app.agentOrchestrator.taskSnapshot.collect {
                        if (::inAppTaskHudBanner.isInitialized) bindBannerState()
                    }
                }
                launch {
                    app.taskExecutionStore.stateFlow.collect {
                        if (::inAppTaskHudBanner.isInitialized) bindBannerState()
                    }
                }
                launch {
                    HeadingConversationService.isSessionOn.collect {
                        if (::inAppTaskHudBanner.isInitialized) bindBannerState()
                    }
                }
                launch {
                    HeadingConversationService.isStandby.collect {
                        if (::inAppTaskHudBanner.isInitialized) bindBannerState()
                    }
                }
                launch {
                    CameraCaptureBus.requests.collect {
                        launchCameraCapture()
                    }
                }
                launch {
                    app.memoryRepository.getAllMemoriesFlow().collect { mems ->
                        eval("window.updateMemoryCount && window.updateMemoryCount(${mems.size})")
                    }
                }
                launch {
                    app.chatRepository.sessions.collect {
                        val sJson = sessionsJsonArray()
                        val activeId = JSONObject.quote(app.chatRepository.activeSessionId.value)
                        eval("window.syncChatSessions && window.syncChatSessions($sJson, $activeId)")
                    }
                }
                launch {
                    app.chatRepository.activeSessionId.collect { activeId ->
                        val sJson = sessionsJsonArray()
                        eval("window.syncChatSessions && window.syncChatSessions($sJson, ${JSONObject.quote(activeId)})")
                    }
                }
                launch {
                    app.pointerOverlayController.state.collect { st ->
                        eval("window.syncCursorState && window.syncCursorState(${prefs.automationCursorEnabled}, ${st.visible})")
                    }
                }
                launch {
                    app.ubuntuAgentManager.connectionState.collect { conn ->
                        eval(
                            "window.syncDesktopStatus && window.syncDesktopStatus(${JSONObject.quote(conn.status.label)}, ${JSONObject.quote(conn.activeDevice?.name ?: "")})"
                        )
                    }
                }
                launch {
                    app.memoryDatabase.skillDao().getAllSkillsFlow().collect {
                        pushSkillsToWeb()
                    }
                }
            }
        }
    }

    private fun startInlineDictation() {
        if (!PermissionHelper.hasRecordAudioPermission(this)) {
            requestMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "On-device SpeechRecognizer unavailable on this device.", Toast.LENGTH_SHORT).show()
            return
        }
        runOnUiThread {
            if (isDictating) {
                stopInlineDictation()
                return@runOnUiThread
            }
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            isDictating = true
                            eval("window.setDictationActive && window.setDictationActive(true)")
                        }
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {
                            isDictating = false
                            eval("window.setDictationActive && window.setDictationActive(false)")
                        }
                        override fun onError(error: Int) {
                            isDictating = false
                            eval("window.setDictationActive && window.setDictationActive(false)")
                        }
                        override fun onResults(results: Bundle?) {
                            isDictating = false
                            eval("window.setDictationActive && window.setDictationActive(false)")
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val spoken = matches?.firstOrNull().orEmpty().trim()
                            if (spoken.isNotBlank()) {
                                eval("window.onSpeechDictationResult && window.onSpeechDictationResult(${JSONObject.quote(spoken)})")
                            }
                        }
                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                            if (partial.isNotBlank()) {
                                eval("window.onSpeechDictationPartial && window.onSpeechDictationPartial(${JSONObject.quote(partial)})")
                            }
                        }
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                if (prefs.networkMode == NetworkMode.OFFLINE_ONLY || prefs.networkMode == NetworkMode.LAN_ONLY) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
            speechRecognizer?.startListening(intent)
        }
    }

    private fun stopInlineDictation() {
        isDictating = false
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {}
        eval("window.setDictationActive && window.setDictationActive(false)")
    }

    private fun dispatchUserTurn(rawPrompt: String, cloudApproved: Boolean = false) {
        val clean = rawPrompt.trim()
        val imgBase64 = pendingImageBase64
        val imgMime = pendingImageMimeType
        if (clean.isBlank() && imgBase64.isNullOrBlank()) return

        val finalPrompt = if (pendingAttachmentContext.isNotBlank()) {
            "$pendingAttachmentContext\n\n${clean.ifBlank { "Please analyze the attached file/photo." }}"
        } else {
            clean
        }
        val displayPrompt = if (pendingAttachmentName.isNotBlank()) {
            "[Attachment: $pendingAttachmentName]\n$clean".trim()
        } else {
            clean
        }
        pendingAttachmentContext = ""
        pendingAttachmentName = ""
        pendingImageBase64 = null
        pendingImageMimeType = null
        eval("window.setAttachmentBadge && window.setAttachmentBadge('')")

        val mode = prefs.networkMode
        val activeProvider = ProviderRouter.instance.activeProviderId.value
        val activeModel = ProviderRouter.instance.activeModelId.value

        if (mode == NetworkMode.OFFLINE_ONLY || mode == NetworkMode.LAN_ONLY) {
            app.memoryManager.learnPreferencesFromConversation(clean)
            app.chatRepository.addTurn(
                displayPrompt,
                "${mode.label} is active. Switch Cloud Consent Mode to Online Allowed or Ask Before Cloud in Settings -> Advanced Settings to chat with your configured online AI provider."
            )
            eval("window.setSendingState && window.setSendingState(false)")
            return
        }

        if (mode == NetworkMode.ASK_BEFORE_CLOUD && !cloudApproved) {
            val targetLabel = if (activeProvider == "gemini" && HeadingConversationService.isSessionOn.value) {
                prefs.aiModel
            } else {
                activeModel
            }
            eval(
                "window.requestCloudConsent && window.requestCloudConsent(${JSONObject.quote(clean)}, ${JSONObject.quote(activeProvider)}, ${JSONObject.quote(targetLabel)})"
            )
            return
        }

        if (activeProvider == "gemini" && HeadingConversationService.isSessionOn.value && imgBase64.isNullOrBlank()) {
            val sent = HeadingConversationService.sendTextMessage(finalPrompt)
            eval("window.setSendingState && window.setSendingState(false)")
            if (sent) return
        }

        val apiKey = prefs.getProviderApiKey(activeProvider)
        if (apiKey.isBlank()) {
            app.memoryManager.learnPreferencesFromConversation(clean)
            app.chatRepository.addTurn(
                displayPrompt,
                "No API key configured for '$activeProvider'. Open Settings to add your encrypted API key for Gemini or another online AI provider."
            )
            eval("window.setSendingState && window.setSendingState(false)")
            return
        }

        val fallbackProviderId = if (prefs.explicitFallbackConsent && activeProvider != "gemini") "gemini" else null
        val fallbackKey = fallbackProviderId?.let { prefs.getProviderApiKey(it) }.orEmpty()

        eval("window.setSendingState && window.setSendingState(true)")
        lifecycleScope.launch {
            val memoryContext = withContext(Dispatchers.IO) { app.memoryManager.getSystemPromptContext() }
            val recent = app.chatRepository.turns.value.takeLast(8).flatMap { t ->
                buildList {
                    if (t.userTranscript.isNotBlank() && t.userTranscript != "(Audio query)") add(ProviderMessage("user", t.userTranscript))
                    if (t.headingResponse.isNotBlank() && t.headingResponse != "(Audio response)") add(ProviderMessage("assistant", t.headingResponse))
                }
            }
            val messages = listOf(
                ProviderMessage(
                    "system",
                    "You are HEADING AI, an Android assistant built for ${prefs.userName.ifBlank { "Veer" }}.\n$memoryContext"
                )
            ) + recent + ProviderMessage("user", finalPrompt, imageBase64 = imgBase64, imageMimeType = imgMime)

            val result = withContext(Dispatchers.IO) {
                ProviderRouter.instance.sendMessage(
                    messages = messages,
                    apiKey = apiKey,
                    mode = mode,
                    approvedForThisTurn = cloudApproved || mode == NetworkMode.ONLINE_ALLOWED,
                    allowExplicitFallback = prefs.explicitFallbackConsent,
                    explicitFallbackProviderId = fallbackProviderId,
                    explicitFallbackApiKey = fallbackKey
                )
            }
            val reply = result.getOrElse { err ->
                when (err) {
                    is CloudBlockedByNetworkModeException -> err.message ?: "Blocked by Network Mode."
                    is CloudConsentRequiredException -> err.message ?: "Cloud consent required."
                    else -> "[$activeProvider/$activeModel Error] ${err.message ?: "Request failed"}"
                }
            }
            app.chatRepository.addTurn(displayPrompt, reply)
            app.memoryManager.learnPreferencesFromConversation(clean)
            eval("window.setSendingState && window.setSendingState(false)")
        }
    }

    inner class ChatBridge {
        @JavascriptInterface fun onBackClicked() { runOnUiThread { finish() } }
        @JavascriptInterface fun openSettings() { runOnUiThread { startActivity(Intent(this@ChatActivity, SettingsActivity::class.java)) } }
        @JavascriptInterface fun openHub(tab: String?) {
            runOnUiThread {
                startActivity(
                    Intent(this@ChatActivity, HeadingHubActivity::class.java)
                        .putExtra(HeadingHubActivity.EXTRA_INITIAL_TAB, tab ?: "tools")
                )
            }
        }
        @JavascriptInterface fun openMcpHub() {
            openHub("mcp")
        }
        @JavascriptInterface fun setNetworkMode(modeName: String) {
            val mode = NetworkMode.fromString(modeName)
            ProviderRouter.instance.setNetworkMode(mode, prefs)
            runOnUiThread {
                eval("window.initChat && window.initChat(${initialDataJson()})")
            }
        }
        @JavascriptInterface fun sendTextMessage(text: String): Boolean {
            runOnUiThread { dispatchUserTurn(text, cloudApproved = false) }
            return true
        }
        @JavascriptInterface fun approveCloudTurnAndSend(text: String): Boolean {
            runOnUiThread { dispatchUserTurn(text, cloudApproved = true) }
            return true
        }
        @JavascriptInterface fun toggleMicrophone(): Boolean {
            if (HeadingConversationService.isSessionOn.value) {
                val newMuted = !prefs.isMicMuted
                prefs.isMicMuted = newMuted
                HeadingConversationService.setMicMuted(newMuted)
                runOnUiThread { eval("window.setMicMuted && window.setMicMuted($newMuted)") }
            } else {
                runOnUiThread { startInlineDictation() }
            }
            return true
        }
        @JavascriptInterface fun pickPhotoAttachment() {
            runOnUiThread {
                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
        @JavascriptInterface fun pickDocumentAttachment() {
            runOnUiThread {
                documentPickerLauncher.launch(arrayOf("application/pdf", "text/*", "*/*"))
            }
        }
        @JavascriptInterface fun captureCameraPhoto() {
            runOnUiThread { launchCameraCapture() }
        }
        @JavascriptInterface fun clearAttachment() {
            pendingAttachmentContext = ""
            pendingAttachmentName = ""
            pendingImageBase64 = null
            pendingImageMimeType = null
            runOnUiThread { eval("window.setAttachmentBadge && window.setAttachmentBadge('')") }
        }
        @JavascriptInterface fun copyText(text: String) {
            runOnUiThread {
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("HEADING AI Output", text))
                Toast.makeText(this@ChatActivity, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }
        }
        @JavascriptInterface fun copyFullChat(): Boolean {
            val turns = app.chatRepository.turns.value
            if (turns.isEmpty()) return false
            val formatted = buildString {
                appendLine("HEADING AI Conversation")
                turns.forEach { t ->
                    if (t.userTranscript.isNotBlank()) appendLine("You: ${t.userTranscript}")
                    if (t.headingResponse.isNotBlank()) appendLine("HEADING AI: ${t.headingResponse}")
                    appendLine()
                }
            }.trim()
            runOnUiThread {
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("HEADING AI Conversation", formatted))
                Toast.makeText(this@ChatActivity, "Full chat copied", Toast.LENGTH_SHORT).show()
            }
            return true
        }
        @JavascriptInterface fun saveToMemory(fact: String) {
            val clean = fact.trim()
            if (clean.isBlank()) return
            lifecycleScope.launch(Dispatchers.IO) {
                val msg = app.memoryManager.rememberFact(clean)
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@ChatActivity, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
        @JavascriptInterface fun showHistory() {
            runOnUiThread {
                ChatHistoryBottomSheet.newInstance().show(supportFragmentManager, ChatHistoryBottomSheet.TAG)
            }
        }
        @JavascriptInterface fun newConversation() {
            runOnUiThread {
                app.chatRepository.startNewConversation()
                Toast.makeText(this@ChatActivity, "Started new conversation", Toast.LENGTH_SHORT).show()
            }
        }
        @JavascriptInterface fun switchSession(sessionId: String) {
            runOnUiThread {
                app.chatRepository.switchSession(sessionId)
            }
        }
        @JavascriptInterface fun deleteSession(sessionId: String) {
            runOnUiThread {
                app.chatRepository.deleteSession(sessionId)
                Toast.makeText(this@ChatActivity, "Conversation deleted", Toast.LENGTH_SHORT).show()
            }
        }
        @JavascriptInterface fun toggleFavoriteSession(sessionId: String) {
            runOnUiThread {
                app.chatRepository.toggleFavoriteSession(sessionId)
            }
        }
        @JavascriptInterface fun clearCurrentSession() {
            runOnUiThread {
                app.chatRepository.clearHistory()
                Toast.makeText(this@ChatActivity, "Cleared current conversation", Toast.LENGTH_SHORT).show()
            }
        }
        @JavascriptInterface fun toggleCursorOverlay(): Boolean {
            val next = !prefs.automationCursorEnabled
            prefs.automationCursorEnabled = next
            app.pointerOverlayController.setCursorEnabled(next)
            runOnUiThread {
                eval("window.syncCursorState && window.syncCursorState($next, ${app.pointerOverlayController.state.value.visible})")
                Toast.makeText(
                    this@ChatActivity,
                    if (next) "Virtual cursor enabled" else "Virtual cursor disabled",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return next
        }
        @JavascriptInterface fun openDesktopPairing() {
            openHub("desktop")
        }
        @JavascriptInterface fun runToolInChat(toolId: String, argsJson: String?) {
            if (toolId == "capture_camera_photo") {
                runOnUiThread { launchCameraCapture() }
                return
            }
            val parsedArgs = try {
                if (argsJson.isNullOrBlank()) JSONObject() else JSONObject(argsJson)
            } catch (_: Exception) {
                JSONObject()
            }
            lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    app.toolExecutor.execute(
                        toolId = toolId,
                        args = parsedArgs,
                        taskId = "chat-tool-${System.currentTimeMillis()}",
                        allowInteractiveConfirmation = true
                    )
                }
                val formatted = buildString {
                    append(if (result.success) "Verified Tool Result ($toolId)" else "Tool Notice ($toolId)")
                    append("\n")
                    append(result.outputSummary.ifBlank { result.error })
                    if (result.evidence.isNotBlank()) {
                        append("\nEvidence: ").append(result.evidence)
                    }
                }
                app.chatRepository.addTurn("Run tool: $toolId", formatted)
                withContext(Dispatchers.Main) {
                    val toolsArr = runCatching {
                        HeadingToolRegistry.toToolsJson(this@ChatActivity).optJSONArray("tools") ?: JSONArray()
                    }.getOrElse { JSONArray() }
                    eval("window.syncChatTools && window.syncChatTools($toolsArr)")
                    eval("window.onToolExecutedInChat && window.onToolExecutedInChat(${JSONObject.quote(toolId)}, ${result.success}, ${JSONObject.quote(result.outputSummary.ifBlank { result.error })})")
                    Toast.makeText(this@ChatActivity, result.outputSummary.ifBlank { result.error }, Toast.LENGTH_SHORT).show()
                }
            }
        }
        @JavascriptInterface fun executeSkillInChat(slug: String) {
            lifecycleScope.launch(Dispatchers.IO) {
                val report = app.skillManager.executeSkill(slug, userConfirmedExecution = true)
                val stepDetails = buildString {
                    append("Workflow: ${report.skillName} (${report.status})\n")
                    append(report.summary)
                    if (report.stepReports.isNotEmpty()) {
                        append("\n\nSteps:\n")
                        report.stepReports.forEach { st ->
                            append("${st.stepOrder}. ${st.toolId} [${st.status}] — ${st.outputSummary}\n")
                        }
                    }
                }.trim()
                app.chatRepository.addTurn("Run workflow: ${report.skillName}", stepDetails)
                val skillsArr = runCatching { app.skillManager.toSkillsJson() }.getOrElse { JSONArray() }
                withContext(Dispatchers.Main) {
                    eval("window.syncChatSkills && window.syncChatSkills($skillsArr)")
                    eval("window.onToolExecutedInChat && window.onToolExecutedInChat(${JSONObject.quote(report.skillName)}, ${report.status == "COMPLETED" || report.status == "SUCCESS"}, ${JSONObject.quote(report.summary)})")
                    Toast.makeText(this@ChatActivity, "${report.skillName}: ${report.status}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
