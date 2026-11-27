package heading.ai.ztra.ui.chat

import android.Manifest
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

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val desc = safManager.describePickedUri(uri)
            pendingAttachmentName = desc
            pendingAttachmentContext = "[Attached Visual Media: $desc]"
            eval("window.setAttachmentBadge && window.setAttachmentBadge(${JSONObject.quote(desc)})")
        }
    }

    private val documentPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val desc = safManager.describePickedUri(uri)
            val textPreview = if (desc.contains("text", ignoreCase = true) || desc.contains("json", ignoreCase = true) || desc.contains(".md", ignoreCase = true)) {
                safManager.readDocumentText(uri, 2400).getOrNull().orEmpty()
            } else ""
            pendingAttachmentName = desc
            pendingAttachmentContext = buildString {
                append("[Attached Document: ").append(desc).append("]")
                if (textPreview.isNotBlank()) {
                    append("\nExcerpt:\n").append(textPreview.take(1500))
                }
            }
            eval("window.setAttachmentBadge && window.setAttachmentBadge(${JSONObject.quote(desc)})")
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
            onDismiss = { app.agentOrchestrator.dismissTaskHud() }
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
            inAppTaskHudBanner.bind(app.agentOrchestrator.taskSnapshot.value)
        }
        if (pageLoaded) {
            eval("window.initChat && window.initChat(${initialDataJson()})")
        }
    }

    override fun onDestroy() {
        stopInlineDictation()
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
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
        return JSONObject().apply {
            put("history", turns)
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
        }.toString()
    }

    private fun turnJson(turn: ChatTurn): JSONObject = JSONObject().apply {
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
                    }
                }
                launch {
                    app.agentOrchestrator.taskSnapshot.collect { snap ->
                        inAppTaskHudBanner.bind(snap)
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
        if (clean.isBlank()) return

        val finalPrompt = if (pendingAttachmentContext.isNotBlank()) {
            "$pendingAttachmentContext\n\n$clean"
        } else {
            clean
        }
        pendingAttachmentContext = ""
        pendingAttachmentName = ""
        eval("window.setAttachmentBadge && window.setAttachmentBadge('')")

        val mode = prefs.networkMode
        val activeProvider = ProviderRouter.instance.activeProviderId.value
        val activeModel = ProviderRouter.instance.activeModelId.value

        if (mode == NetworkMode.OFFLINE_ONLY || mode == NetworkMode.LAN_ONLY) {
            app.chatRepository.addTurn(
                finalPrompt,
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

        if (activeProvider == "gemini" && HeadingConversationService.isSessionOn.value) {
            val sent = HeadingConversationService.sendTextMessage(finalPrompt)
            eval("window.setSendingState && window.setSendingState(false)")
            if (sent) return
        }

        val apiKey = prefs.getProviderApiKey(activeProvider)
        if (apiKey.isBlank()) {
            app.chatRepository.addTurn(
                finalPrompt,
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
            ) + recent + ProviderMessage("user", finalPrompt)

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
            app.chatRepository.addTurn(finalPrompt, reply)
            app.memoryManager.learnPreferencesFromConversation(finalPrompt)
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
        @JavascriptInterface fun clearAttachment() {
            pendingAttachmentContext = ""
            pendingAttachmentName = ""
            runOnUiThread { eval("window.setAttachmentBadge && window.setAttachmentBadge('')") }
        }
        @JavascriptInterface fun showHistory() {
            runOnUiThread {
                ChatHistoryBottomSheet.newInstance().show(supportFragmentManager, ChatHistoryBottomSheet.TAG)
            }
        }
    }
}
