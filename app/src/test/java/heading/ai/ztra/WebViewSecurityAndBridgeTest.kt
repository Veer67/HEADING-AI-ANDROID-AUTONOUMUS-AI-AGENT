package heading.ai.ztra

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.ui.home.MainActivity
import heading.ai.ztra.ui.webview.HeadingWebViewHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebViewSecurityAndBridgeTest {

    @Test
    fun appPreferences_defaultsToUnifiedComposeCyberJarvisHud() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        assertTrue("Primary UI must default to Unified Compose Cyber-Jarvis HUD", prefs.useComposeUi)
        assertTrue("Task Progress HUD should be enabled by default", prefs.taskHudEnabled)
    }

    @Test
    fun headingWebViewHelper_disablesFileAccessAndEnforcesTrustedOrigins() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val webView = WebView(context)
        HeadingWebViewHelper.configureSecureWebView(webView, Color.BLACK)

        assertTrue(webView.settings.javaScriptEnabled)
        assertTrue(webView.settings.domStorageEnabled)
        assertFalse(webView.settings.allowFileAccess)
        assertFalse(webView.settings.allowContentAccess)
        @Suppress("DEPRECATION")
        assertFalse(webView.settings.allowFileAccessFromFileURLs)
        @Suppress("DEPRECATION")
        assertFalse(webView.settings.allowUniversalAccessFromFileURLs)

        assertEquals(
            "https://appassets.androidplatform.net/assets/hub/hub.html",
            HeadingWebViewHelper.assetUrl("hub/hub.html")
        )
        assertTrue(HeadingWebViewHelper.isTrustedAssetUri(Uri.parse("https://appassets.androidplatform.net/assets/hud/index.html")))
        assertFalse(HeadingWebViewHelper.isTrustedAssetUri(Uri.parse("file:///android_asset/hud/index.html")))
        assertFalse(HeadingWebViewHelper.isTrustedAssetUri(Uri.parse("javascript:alert(1)")))

        assertTrue(HeadingWebViewHelper.isAllowedExternalUri(Uri.parse("https://www.instagram.com/build.with.veer/")))
        assertFalse(HeadingWebViewHelper.isAllowedExternalUri(Uri.parse("file:///etc/passwd")))
        assertFalse(HeadingWebViewHelper.isAllowedExternalUri(Uri.parse("javascript:alert(1)")))
    }

    @Test
    fun webViewAssetLoader_resolvesAllRestoredMilestone2HtmlScreens() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val loader = HeadingWebViewHelper.createAssetLoader(context)

        val pages = listOf(
            "hud/index.html",
            "chat/chat.html",
            "settings/settings.html",
            "hub/hub.html"
        )
        pages.forEach { relPath ->
            val resp = loader.shouldInterceptRequest(Uri.parse(HeadingWebViewHelper.assetUrl(relPath)))
            assertNotNull("Expected WebViewAssetLoader response for $relPath", resp)
            assertEquals("text/html", resp?.mimeType)
        }
    }

    @Test
    fun mainActivity_mountsUnifiedComposeHudVisiblyByDefaultAndHidesWebView() {
        val prefs = AppPreferences(ApplicationProvider.getApplicationContext())
        val prevReduced = prefs.reducedMotion
        val prevCompose = prefs.useComposeUi
        prefs.useComposeUi = true
        prefs.reducedMotion = true
        try {
            val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
            val activity = controller.get()

            val orbWebView = activity.findViewById<WebView>(R.id.webViewOrb)
            val composeView = activity.findViewById<View>(R.id.composeView)

            assertNotNull(composeView)
            assertEquals(View.VISIBLE, composeView.visibility)
            assertNotNull(orbWebView)
            assertEquals(View.GONE, orbWebView.visibility)
        } finally {
            prefs.reducedMotion = prevReduced
            prefs.useComposeUi = prevCompose
        }
    }

    @Test
    fun mainActivity_mountsMilestone2WebViewHudWhenLegacyFallbackEnabled() {
        val prefs = AppPreferences(ApplicationProvider.getApplicationContext())
        val prevReduced = prefs.reducedMotion
        val prevCompose = prefs.useComposeUi
        prefs.useComposeUi = false
        prefs.reducedMotion = true
        try {
            val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
            val activity = controller.get()

            val orbWebView = activity.findViewById<WebView>(R.id.webViewOrb)
            val composeView = activity.findViewById<View>(R.id.composeView)

            assertNotNull(orbWebView)
            assertEquals(View.VISIBLE, orbWebView.visibility)
            assertNotNull(composeView)
            assertEquals(View.GONE, composeView.visibility)
        } finally {
            prefs.reducedMotion = prevReduced
            prefs.useComposeUi = prevCompose
        }
    }
}
