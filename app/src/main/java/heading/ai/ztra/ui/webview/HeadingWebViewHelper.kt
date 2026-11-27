package heading.ai.ztra.ui.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader

/**
 * Security-hardened WebView helper using AndroidX WebViewAssetLoader.
 *
 * All HEADING HTML5/CSS3/Vanilla JS pages load over https://appassets.androidplatform.net/assets/...
 * File URLs, universal file access, mixed content, and untrusted remote origins in privileged
 * JavaScript-bridged WebViews are disabled.
 */
object HeadingWebViewHelper {

    const val ASSET_HOST = "appassets.androidplatform.net"
    const val ASSET_BASE_URL = "https://$ASSET_HOST/assets/"

    fun assetUrl(relativePath: String): String {
        val clean = relativePath.trimStart('/')
        return "$ASSET_BASE_URL$clean"
    }

    fun createAssetLoader(context: Context): WebViewAssetLoader {
        return WebViewAssetLoader.Builder()
            .setDomain(ASSET_HOST)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context.applicationContext))
            .build()
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configureSecureWebView(webView: WebView, backgroundColor: Int) {
        val isDebuggable = (webView.context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        WebView.setWebContentsDebuggingEnabled(isDebuggable)

        webView.setBackgroundColor(backgroundColor)
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
    }

    fun shouldInterceptAssetRequest(
        assetLoader: WebViewAssetLoader,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        val uri = request?.url ?: return null
        return if (isTrustedAssetUri(uri)) {
            assetLoader.shouldInterceptRequest(uri)
        } else {
            null
        }
    }

    fun isTrustedAssetUri(uri: Uri?): Boolean {
        if (uri == null) return false
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals(ASSET_HOST, ignoreCase = true)
    }

    fun isAllowedExternalUri(uri: Uri?): Boolean {
        if (uri == null) return false
        return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    }

    fun openExternalSafely(context: Context, uri: Uri?): Boolean {
        if (!isAllowedExternalUri(uri)) {
            Toast.makeText(context, "Blocked unsafe URL navigation", Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            Toast.makeText(context, "No browser app available to open ${uri?.host}", Toast.LENGTH_SHORT).show()
            false
        }
    }

    /**
     * Applies edge-to-edge system bar and IME keyboard padding cleanly for primary WebViews.
     */
    fun applySystemAndImeInsets(target: View) {
        ViewCompat.setOnApplyWindowInsetsListener(target) { view, insets ->
            val barsAndIme = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            view.setPadding(barsAndIme.left, barsAndIme.top, barsAndIme.right, barsAndIme.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(target)
    }
}
