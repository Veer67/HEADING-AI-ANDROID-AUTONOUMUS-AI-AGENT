package heading.ai.ztra.ui.remote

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
import heading.ai.ztra.ui.settings.SettingsActivity
import heading.ai.ztra.ui.chat.ChatActivity
import heading.ai.ztra.background.HeadingConversationService
import android.content.Intent

class RemoteDesktopActivity : AppCompatActivity() {
    private lateinit var webView: WebView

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
        }
        webView.addJavascriptInterface(RemoteBridge(), "HeadingRemoteBridge")
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = WebViewClient()
        setContentView(webView)
        webView.loadUrl("file:///android_asset/remote/remote.html")
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    inner class RemoteBridge {
        @JavascriptInterface fun onBackClicked() { runOnUiThread { finish() } }
        @JavascriptInterface fun openSettings() { runOnUiThread { startActivity(Intent(this@RemoteDesktopActivity, SettingsActivity::class.java)) } }
        @JavascriptInterface fun openHistory() { runOnUiThread { startActivity(Intent(this@RemoteDesktopActivity, ChatActivity::class.java)) } }
        @JavascriptInterface fun getAppStatus(): String = if (HeadingConversationService.isSessionOn.value) "ONLINE" else "OFFLINE"
        @JavascriptInterface fun showActionInfo(action: String) {
            runOnUiThread { toast("$action is managed from the Home screen. It is not started silently from Remote Desktop.") }
        }
        @JavascriptInterface fun connect(type: String) {
            runOnUiThread {
                toast("$type is not connected. This source contains no VNC/SSH/RDP transport client, so no connection has been attempted.")
            }
        }
        @JavascriptInterface fun controlUnavailable(action: String) {
            runOnUiThread { toast("$action is disabled until a real remote desktop session is connected.") }
        }
    }
}
