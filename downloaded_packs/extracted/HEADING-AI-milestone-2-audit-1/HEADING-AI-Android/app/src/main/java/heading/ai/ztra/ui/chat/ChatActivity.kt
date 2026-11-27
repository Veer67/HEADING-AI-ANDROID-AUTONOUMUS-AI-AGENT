package heading.ai.ztra.ui.chat

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.background.HeadingConversationService
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.ui.settings.SettingsActivity
import heading.ai.ztra.ui.remote.RemoteDesktopActivity
import android.content.Intent
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class ChatActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private var pageLoaded = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        webView = WebView(this)
        webView.setBackgroundColor(Color.parseColor("#020914"))
        webView.setLayerType(WebView.LAYER_TYPE_HARDWARE, null)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            loadWithOverviewMode = true
            useWideViewPort = true
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        webView.addJavascriptInterface(ChatBridge(), "HeadingChatBridge")
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                pageLoaded = true
                webView.evaluateJavascript("window.initChat && window.initChat(${initialDataJson()})", null)
            }
        }
        setContentView(webView)
        webView.loadUrl("file:///android_asset/chat/chat.html")
        observeLiveConversation()
    }

    private fun initialDataJson(): String {
        val app = HeadingApp.instance
        val turns = JSONArray()
        app.chatRepository.turns.value.forEach { turns.put(turnJson(it)) }
        return JSONObject().apply {
            put("history", turns)
            put("model", app.preferences.aiModel)
            put("voice", app.preferences.voice)
            put("sessionOn", HeadingConversationService.isSessionOn.value)
            put("connectionStatus", HeadingConversationService.connectionStatus.value)
            put("conversationState", HeadingConversationService.conversationState.value.name)
            put("micMuted", app.preferences.isMicMuted)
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
                    HeadingApp.instance.chatRepository.turns.collect { turns ->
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
            }
        }
    }

    inner class ChatBridge {
        @JavascriptInterface fun onBackClicked() { runOnUiThread { finish() } }
        @JavascriptInterface fun openSettings() { runOnUiThread { startActivity(Intent(this@ChatActivity, SettingsActivity::class.java)) } }
        @JavascriptInterface fun openRemoteDesktop() { runOnUiThread { startActivity(Intent(this@ChatActivity, RemoteDesktopActivity::class.java)) } }
        @JavascriptInterface fun sendTextMessage(text: String): Boolean {
            return HeadingConversationService.sendTextMessage(text)
        }
        @JavascriptInterface fun toggleMicrophone(): Boolean {
            val prefs = HeadingApp.instance.preferences
            if (!HeadingConversationService.isSessionOn.value) return false
            val newMuted = !prefs.isMicMuted
            prefs.isMicMuted = newMuted
            HeadingConversationService.setMicMuted(newMuted)
            runOnUiThread { eval("window.setMicMuted && window.setMicMuted($newMuted)") }
            return true
        }
        @JavascriptInterface fun showHistory() {
            runOnUiThread {
                Toast.makeText(this@ChatActivity, "Recent conversations are shown in this chat when available.", Toast.LENGTH_SHORT).show()
            }
        }
        @JavascriptInterface fun showAttachmentInfo() {
            runOnUiThread {
                Toast.makeText(this@ChatActivity, "File and image upload is not connected to the Gemini Live text transport in this build.", Toast.LENGTH_LONG).show()
            }
        }
    }
}
