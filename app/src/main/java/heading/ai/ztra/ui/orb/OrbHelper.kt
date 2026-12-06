package heading.ai.ztra.ui.orb

import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.ui.webview.HeadingWebViewHelper
import org.json.JSONArray
import org.json.JSONObject

class OrbHelper(
    private val webView: WebView,
    private val listener: OrbListener? = null
) {

    interface OrbListener {
        fun onOrbClicked()
        fun onMicClicked()
        fun onPowerClicked()
        fun onSettingsClicked()
        fun onHistoryClicked()
        fun onChatClicked()
        fun onScreenShareClicked()
        fun onDesktopClicked()
        fun onHubClicked(initialTab: String = "tools")
    }

    private val assetLoader = HeadingWebViewHelper.createAssetLoader(webView.context)
    private var isLoaded = false
    private var pendingState: ConversationState? = null
    private var pendingAudioLevel: Float? = null
    private var pendingTime: String? = null
    private var pendingStatus: String? = null
    private var pendingPower: Boolean? = null
    private var pendingMicMuted: Boolean? = null
    private var pendingTurns: List<ChatTurn>? = null
    private var pendingScreenShare: Boolean? = null
    private var pendingNetworkMode: String? = null
    private var pendingReducedMotion: Boolean? = null
    private var pendingAutoClicker: Triple<Boolean, Int, Int>? = null

    fun setup() {
        HeadingWebViewHelper.configureSecureWebView(webView, android.graphics.Color.TRANSPARENT)

        webView.addJavascriptInterface(object {
            @JavascriptInterface
            fun onOrbClicked() {
                webView.post { listener?.onOrbClicked() }
            }

            @JavascriptInterface
            fun onMicClicked() {
                webView.post { listener?.onMicClicked() }
            }

            @JavascriptInterface
            fun onPowerClicked() {
                webView.post { listener?.onPowerClicked() }
            }

            @JavascriptInterface
            fun onSettingsClicked() {
                webView.post { listener?.onSettingsClicked() }
            }

            @JavascriptInterface
            fun onHistoryClicked() {
                webView.post { listener?.onHistoryClicked() }
            }

            @JavascriptInterface
            fun onChatClicked() {
                webView.post { listener?.onChatClicked() }
            }

            @JavascriptInterface
            fun onScreenShareClicked() {
                webView.post { listener?.onScreenShareClicked() }
            }

            @JavascriptInterface
            fun onDesktopClicked() {
                webView.post { listener?.onDesktopClicked() }
            }

            @JavascriptInterface
            fun onHubClicked(tab: String?) {
                webView.post { listener?.onHubClicked(tab?.takeIf { it.isNotBlank() } ?: "tools") }
            }
        }, "HeadingBridge")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                return HeadingWebViewHelper.shouldInterceptAssetRequest(assetLoader, request)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                if (HeadingWebViewHelper.isTrustedAssetUri(uri)) return false
                HeadingWebViewHelper.openExternalSafely(webView.context, uri)
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                isLoaded = true

                pendingTime?.let { updateLiveTime(it) }
                pendingStatus?.let { updateConnectionStatus(it) }
                pendingNetworkMode?.let { updateNetworkModeLabel(it) }
                pendingPower?.let { updatePowerState(it) }
                pendingMicMuted?.let { updateMicMuted(it) }
                pendingScreenShare?.let { updateScreenShareState(it) }
                pendingState?.let { updateState(it, pendingAudioLevel ?: 0f) }
                pendingTurns?.let { updateChatTurns(it) }
                pendingReducedMotion?.let { updateReducedMotion(it) }
                pendingAutoClicker?.let { updateAutoClickerBadge(it.first, it.second, it.third) }

                pendingTime = null
                pendingStatus = null
                pendingNetworkMode = null
                pendingPower = null
                pendingMicMuted = null
                pendingScreenShare = null
                pendingState = null
                pendingAudioLevel = null
                pendingTurns = null
                pendingReducedMotion = null
                pendingAutoClicker = null
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: android.webkit.ConsoleMessage?): Boolean {
                android.util.Log.d("HeadingHudWebView", "${message?.message()} -- line ${message?.lineNumber()}")
                return true
            }
        }

        webView.loadUrl(HeadingWebViewHelper.assetUrl("hud/index.html"))
    }

    fun updateNetworkMode(mode: NetworkMode) {
        updateNetworkModeLabel(mode.name)
    }

    private fun updateNetworkModeLabel(modeName: String) {
        if (!isLoaded) {
            pendingNetworkMode = modeName
            return
        }
        val quoted = JSONObject.quote(modeName)
        webView.post {
            webView.evaluateJavascript("if(window.setNetworkMode){window.setNetworkMode($quoted);}", null)
        }
    }

    fun updateState(state: ConversationState, audioLevel: Float = 0f) {
        if (!isLoaded) {
            pendingState = state
            pendingAudioLevel = audioLevel
            return
        }
        val orbKey = state.orbKey
        val level = audioLevel.coerceIn(0f, 1f)
        val js = "if(window.setOrbState){window.setOrbState('$orbKey', $level);}"
        webView.post {
            webView.evaluateJavascript(js, null)
        }
    }

    fun updateAudioLevel(level: Float) {
        if (!isLoaded) return
        val clamped = level.coerceIn(0f, 1f)
        webView.post {
            webView.evaluateJavascript("if(window.setAudioLevel){window.setAudioLevel($clamped);}", null)
        }
    }

    fun updateAudioFrequency(amp: Float, pitchHz: Float, bass: Float, mid: Float, high: Float) {
        if (!isLoaded) return
        val clampedAmp = amp.coerceIn(0f, 1f)
        val clampedPitch = pitchHz.coerceIn(0f, 4000f)
        val clampedBass = bass.coerceIn(0f, 1f)
        val clampedMid = mid.coerceIn(0f, 1f)
        val clampedHigh = high.coerceIn(0f, 1f)
        webView.post {
            webView.evaluateJavascript(
                "if(window.setAudioFrequency){window.setAudioFrequency($clampedAmp,$clampedPitch,$clampedBass,$clampedMid,$clampedHigh);}",
                null
            )
        }
    }

    fun updateScreenShareState(isSharing: Boolean) {
        if (!isLoaded) {
            pendingScreenShare = isSharing
            return
        }
        webView.post {
            webView.evaluateJavascript("if(window.setScreenShareState){window.setScreenShareState($isSharing);}", null)
        }
    }

    fun updateLiveTime(time: String) {
        if (!isLoaded) {
            pendingTime = time
            return
        }
        val quoted = JSONObject.quote(time)
        webView.post {
            webView.evaluateJavascript("if(window.setLiveTime){window.setLiveTime($quoted);}", null)
        }
    }

    fun updateConnectionStatus(status: String) {
        if (!isLoaded) {
            pendingStatus = status
            return
        }
        val quoted = JSONObject.quote(status)
        webView.post {
            webView.evaluateJavascript("if(window.setConnectionStatus){window.setConnectionStatus($quoted);}", null)
        }
    }

    fun updatePowerState(isOn: Boolean) {
        if (!isLoaded) {
            pendingPower = isOn
            return
        }
        webView.post {
            webView.evaluateJavascript("if(window.setPowerState){window.setPowerState($isOn);}", null)
        }
    }

    fun updateMicMuted(isMuted: Boolean) {
        if (!isLoaded) {
            pendingMicMuted = isMuted
            return
        }
        webView.post {
            webView.evaluateJavascript("if(window.setMicMuted){window.setMicMuted($isMuted);}", null)
        }
    }

    fun updateChatTurns(turns: List<ChatTurn>) {
        if (!isLoaded) {
            pendingTurns = turns
            return
        }
        try {
            val jsonArray = JSONArray()
            for (turn in turns) {
                val obj = JSONObject()
                obj.put("userTranscript", turn.userTranscript)
                obj.put("headingResponse", turn.headingResponse)
                obj.put("formattedTime", turn.formattedTime)
                jsonArray.put(obj)
            }
            val quoted = JSONObject.quote(jsonArray.toString())
            webView.post {
                webView.evaluateJavascript("if(window.syncChatTurns){window.syncChatTurns($quoted);}", null)
            }
        } catch (e: Exception) {
            android.util.Log.e("OrbHelper", "Failed to update chat turns in HUD", e)
        }
    }

    fun updateLiveUserTranscript(text: String) {
        if (!isLoaded) return
        val quoted = JSONObject.quote(text)
        webView.post {
            webView.evaluateJavascript("if(window.updateLiveUserTranscript){window.updateLiveUserTranscript($quoted);}", null)
        }
    }

    fun updateLiveAssistantResponse(text: String) {
        if (!isLoaded) return
        val quoted = JSONObject.quote(text)
        webView.post {
            webView.evaluateJavascript("if(window.updateLiveAssistantResponse){window.updateLiveAssistantResponse($quoted);}", null)
        }
    }

    fun finalizeLiveTurn() {
        if (!isLoaded) return
        webView.post {
            webView.evaluateJavascript("if(window.finalizeLiveTurn){window.finalizeLiveTurn();}", null)
        }
    }

    fun updateReducedMotion(reduced: Boolean) {
        if (!isLoaded) {
            pendingReducedMotion = reduced
            return
        }
        webView.post {
            webView.evaluateJavascript("if(window.setReducedMotion){window.setReducedMotion($reduced);}", null)
        }
    }

    fun updateAutoClickerBadge(active: Boolean, taps: Int, maxRepeats: Int) {
        if (!isLoaded) {
            pendingAutoClicker = Triple(active, taps, maxRepeats)
            return
        }
        webView.post {
            webView.evaluateJavascript("if(window.setAutoClickerBadge){window.setAutoClickerBadge($active,$taps,$maxRepeats);}", null)
        }
    }
}
