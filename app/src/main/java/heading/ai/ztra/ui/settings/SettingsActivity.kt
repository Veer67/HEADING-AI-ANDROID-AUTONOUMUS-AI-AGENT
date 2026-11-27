package heading.ai.ztra.ui.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.background.HeadingConversationService
import heading.ai.ztra.data.model.GeminiConstants
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.databinding.ActivitySettingsBinding
import heading.ai.ztra.network.provider.ProviderRouter
import heading.ai.ztra.ui.hub.HeadingHubActivity
import heading.ai.ztra.ui.memory.MemoryActivity
import heading.ai.ztra.ui.voice.VoiceEnrollmentActivity
import heading.ai.ztra.ui.webview.HeadingWebViewHelper
import heading.ai.ztra.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val preferences by lazy { HeadingApp.instance.preferences }
    private val youTubePrefs by lazy { HeadingApp.instance.youTubePreferences }
    private val youTubeManager by lazy { HeadingApp.instance.youTubeAutomationManager }
    private val memoryRepo by lazy { HeadingApp.instance.memoryRepository }
    private val memoryManager by lazy { HeadingApp.instance.memoryManager }

    private var isWebPageLoaded = false

    private val requestMicLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> updatePermissionsInWeb() }

    private val requestNotificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> updatePermissionsInWeb() }

    private val requestContactsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> updatePermissionsInWeb() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        HeadingWebViewHelper.applySystemAndImeInsets(binding.root)

        ProviderRouter.instance.syncFromPreferences(preferences)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finish()
            }
        })

        setupWebView()
    }

    override fun onResume() {
        super.onResume()
        if (isWebPageLoaded) {
            updatePermissionsInWeb()
            val quoted = JSONObject.quote(getInitialSettingsJson())
            binding.webViewSettings.evaluateJavascript("if(window.updateSettings){window.updateSettings($quoted);}", null)
        }
    }

    private fun setupWebView() {
        val webView = binding.webViewSettings
        HeadingWebViewHelper.configureSecureWebView(webView, Color.parseColor("#04070a"))
        val assetLoader = HeadingWebViewHelper.createAssetLoader(this)

        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                return HeadingWebViewHelper.shouldInterceptAssetRequest(assetLoader, request)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                if (HeadingWebViewHelper.isTrustedAssetUri(uri)) return false
                HeadingWebViewHelper.openExternalSafely(this@SettingsActivity, uri)
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                isWebPageLoaded = true
                val quoted = JSONObject.quote(getInitialSettingsJson())
                webView.evaluateJavascript("if(window.initSettings){window.initSettings($quoted);}", null)
            }
        }

        webView.addJavascriptInterface(SettingsWebBridge(), "HeadingSettingsBridge")
        webView.loadUrl(HeadingWebViewHelper.assetUrl("settings/settings.html"))
    }

    private fun getPermissionsJsonObject(): JSONObject {
        return JSONObject().apply {
            put("mic", PermissionHelper.hasRecordAudioPermission(this@SettingsActivity))
            put("notification", PermissionHelper.hasNotificationPermission(this@SettingsActivity))
            put("overlay", PermissionHelper.hasOverlayPermission(this@SettingsActivity))
            put("battery", PermissionHelper.hasBatteryOptimizationPermission(this@SettingsActivity))
            put("contacts", PermissionHelper.hasContactsPermission(this@SettingsActivity))
            put("settings", PermissionHelper.hasWriteSettingsPermission(this@SettingsActivity))
            put("accessibility", PermissionHelper.isAccessibilityServiceEnabled(this@SettingsActivity))
        }
    }

    private fun getInitialSettingsJson(): String {
        val providersArr = JSONArray()
        ProviderRouter.instance.getAllProviders().forEach { provider ->
            val modelsArr = JSONArray()
            provider.getModels().forEach { m ->
                modelsArr.put(JSONObject().apply {
                    put("id", m.id)
                    put("displayName", m.displayName)
                    put("supportsStreaming", m.capabilities.supportsStreaming)
                    put("supportsVision", m.capabilities.supportsVision)
                    put("supportsTools", m.capabilities.supportsTools)
                    put("contextWindow", m.contextWindow)
                })
            }
            val pid = provider.providerId
            providersArr.put(JSONObject().apply {
                put("id", pid)
                put("displayName", provider.displayName)
                put("hasKey", preferences.secretStorage.hasProviderApiKey(pid))
                put("maskedKey", preferences.secretStorage.maskedKey(pid))
                put("apiKey", preferences.getProviderApiKey(pid))
                put("models", modelsArr)
                val health = ProviderRouter.instance.healthStates.value[pid]
                put("healthStatus", health?.statusLabel ?: "Untested")
                put("healthReachable", health?.reachable ?: false)
            })
        }

        val usageArr = JSONArray()
        ProviderRouter.instance.usageSnapshots.value.values.forEach { u ->
            usageArr.put(JSONObject().apply {
                put("providerId", u.providerId)
                put("requestCount", u.requestCount)
                put("successCount", u.successCount)
                put("failureCount", u.failureCount)
                put("estimatedTokensTotal", u.estimatedTokensTotal)
                put("lastLatencyMs", u.lastLatencyMs)
            })
        }

        val root = JSONObject().apply {
            put("apiKey", preferences.apiKey)
            put("elevenLabsKey", preferences.getProviderApiKey("elevenlabs"))
            put("hasElevenLabsKey", preferences.secretStorage.hasProviderApiKey("elevenlabs"))
            put("model", preferences.aiModel)
            put("activeProviderId", ProviderRouter.instance.activeProviderId.value)
            put("activeProviderModel", ProviderRouter.instance.activeModelId.value)
            put("networkMode", preferences.networkMode.name)
            put("explicitFallbackConsent", preferences.explicitFallbackConsent)
            put("taskHudEnabled", preferences.taskHudEnabled)
            put("automationCursorEnabled", preferences.automationCursorEnabled)
            put("reducedMotion", preferences.reducedMotion)
            put("providers", providersArr)
            put("providerUsage", usageArr)
            put("voice", preferences.voice)
            put("language", preferences.language)
            put("personality", preferences.personality)
            put("userName", preferences.userName)
            put("youtubeEnabled", youTubePrefs.isYouTubeEnabled)
            put("youtubeApiKey", youTubePrefs.youtubeApiKey)
            put("ownerVoiceEnabled", preferences.isOwnerVoiceEnabled)
            put("ownerVoiceEnrolled", preferences.hasOwnerVoiceProfile())
            put("ownerVoiceSamples", preferences.ownerVoiceSampleCount)
            put("permissions", getPermissionsJsonObject())
        }
        return root.toString()
    }

    private fun updatePermissionsInWeb() {
        val quoted = JSONObject.quote(getPermissionsJsonObject().toString())
        binding.webViewSettings.post {
            binding.webViewSettings.evaluateJavascript("if(window.updatePermissions){window.updatePermissions($quoted);}", null)
        }
    }

    private fun handleRequestPermission(type: String) {
        when (type.lowercase()) {
            "mic" -> {
                if (PermissionHelper.hasRecordAudioPermission(this)) {
                    Toast.makeText(this, "Microphone access is already allowed", Toast.LENGTH_SHORT).show()
                } else {
                    requestMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            "notification", "notifications" -> {
                if (PermissionHelper.hasNotificationPermission(this)) {
                    Toast.makeText(this, "Notification service is already allowed", Toast.LENGTH_SHORT).show()
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    requestNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    Toast.makeText(this, "Notifications are automatically granted on this device", Toast.LENGTH_SHORT).show()
                    updatePermissionsInWeb()
                }
            }
            "battery" -> {
                if (PermissionHelper.hasBatteryOptimizationPermission(this)) {
                    Toast.makeText(this, "Unrestricted battery access is already allowed", Toast.LENGTH_SHORT).show()
                } else {
                    PermissionHelper.requestBatteryOptimization(this)
                }
            }
            "contacts" -> {
                if (PermissionHelper.hasContactsPermission(this)) {
                    Toast.makeText(this, "Contacts access is already allowed", Toast.LENGTH_SHORT).show()
                } else {
                    requestContactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
            }
            "settings", "writesettings" -> {
                if (PermissionHelper.hasWriteSettingsPermission(this)) {
                    Toast.makeText(this, "System Settings permission is already allowed", Toast.LENGTH_SHORT).show()
                } else {
                    PermissionHelper.requestWriteSettings(this)
                }
            }
            "overlay", "hud" -> {
                if (PermissionHelper.hasOverlayPermission(this)) {
                    Toast.makeText(this, "Floating Task HUD overlay permission is already allowed", Toast.LENGTH_SHORT).show()
                } else {
                    PermissionHelper.requestOverlayPermission(this)
                }
            }
            "accessibility" -> {
                if (PermissionHelper.isAccessibilityServiceEnabled(this)) {
                    Toast.makeText(this, "Accessibility automation is active", Toast.LENGTH_SHORT).show()
                } else {
                    PermissionHelper.openAccessibilitySettings(this)
                }
            }
        }
    }

    private fun handleRequestAllPermissions() {
        if (!PermissionHelper.hasRecordAudioPermission(this)) {
            requestMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!PermissionHelper.hasNotificationPermission(this)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        if (!PermissionHelper.hasOverlayPermission(this)) {
            PermissionHelper.requestOverlayPermission(this)
            return
        }
        if (!PermissionHelper.hasContactsPermission(this)) {
            requestContactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            return
        }
        if (!PermissionHelper.hasBatteryOptimizationPermission(this)) {
            PermissionHelper.requestBatteryOptimization(this)
            return
        }
        if (!PermissionHelper.hasWriteSettingsPermission(this)) {
            PermissionHelper.requestWriteSettings(this)
            return
        }
        if (!PermissionHelper.isAccessibilityServiceEnabled(this)) {
            PermissionHelper.openAccessibilitySettings(this)
            return
        }
        Toast.makeText(this, "All permissions are already granted", Toast.LENGTH_SHORT).show()
        updatePermissionsInWeb()
    }

    private fun getClipboardText(): String {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = clipboard.primaryClip
        return if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).text?.toString()?.trim() ?: ""
        } else {
            ""
        }
    }

    private fun showClearMemoriesDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Clear All Memories")
            .setMessage("Are you sure you want to permanently erase all facts, routines, and preferences from HEADING?")
            .setPositiveButton("CLEAR ALL") { _, _ ->
                lifecycleScope.launch {
                    memoryRepo.clearAll()
                    Toast.makeText(this@SettingsActivity, "Memory database cleared", Toast.LENGTH_SHORT).show()
                    binding.webViewSettings.evaluateJavascript("if(window.showToast){ window.showToast('Memory database cleared'); }", null)
                }
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    inner class SettingsWebBridge {

        @JavascriptInterface
        fun getInitialSettings(): String = getInitialSettingsJson()

        @JavascriptInterface
        fun onBackClicked() {
            runOnUiThread { finish() }
        }

        @JavascriptInterface
        fun openHub(tab: String?) {
            runOnUiThread {
                startActivity(
                    Intent(this@SettingsActivity, HeadingHubActivity::class.java)
                        .putExtra(HeadingHubActivity.EXTRA_INITIAL_TAB, tab ?: "tools")
                )
            }
        }

        @JavascriptInterface
        fun pasteApiKey() {
            pasteProviderKey("gemini")
        }

        @JavascriptInterface
        fun pasteProviderKey(providerId: String) {
            runOnUiThread {
                val clipText = getClipboardText()
                if (clipText.isNotEmpty()) {
                    val qPid = JSONObject.quote(providerId)
                    val qKey = JSONObject.quote(clipText)
                    binding.webViewSettings.evaluateJavascript("if(window.setProviderKeyInput){window.setProviderKeyInput($qPid,$qKey);}else if(window.setApiKey){window.setApiKey($qKey);}", null)
                } else {
                    Toast.makeText(this@SettingsActivity, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun testProviderConnection(providerId: String, candidateKey: String?) {
            val keyToUse = candidateKey?.trim().takeUnless { it.isNullOrEmpty() }
                ?: preferences.getProviderApiKey(providerId)
            lifecycleScope.launch {
                val health = ProviderRouter.instance.testConnection(providerId, keyToUse, preferences.networkMode)
                val payload = JSONObject().apply {
                    put("providerId", health.providerId)
                    put("reachable", health.reachable)
                    put("statusLabel", health.statusLabel)
                    put("latencyMs", health.latencyMs ?: JSONObject.NULL)
                    put("errorMessage", health.errorMessage ?: "")
                }
                val q = JSONObject.quote(payload.toString())
                binding.webViewSettings.post {
                    binding.webViewSettings.evaluateJavascript("window.onProviderTested && window.onProviderTested($q)", null)
                }
            }
        }

        @JavascriptInterface
        fun requestPermission(type: String) {
            runOnUiThread { handleRequestPermission(type) }
        }

        @JavascriptInterface
        fun requestAllPermissions() {
            runOnUiThread { handleRequestAllPermissions() }
        }

        @JavascriptInterface
        fun clearMemories() {
            runOnUiThread { showClearMemoriesDialog() }
        }

        @JavascriptInterface
        fun viewMemories() {
            runOnUiThread {
                startActivity(Intent(this@SettingsActivity, MemoryActivity::class.java))
            }
        }

        @JavascriptInterface
        fun exportMemories() {
            lifecycleScope.launch(Dispatchers.IO) {
                val json = memoryManager.exportRedactedMemoriesJson()
                withContext(Dispatchers.Main) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("HEADING Memories JSON", json))
                    binding.webViewSettings.evaluateJavascript("window.showToast && window.showToast('Redacted memories JSON copied to clipboard')", null)
                }
            }
        }

        @JavascriptInterface
        fun openVoiceEnrollment() {
            runOnUiThread {
                startActivity(Intent(this@SettingsActivity, VoiceEnrollmentActivity::class.java))
            }
        }

        @JavascriptInterface
        fun validateYouTubeKey(key: String) {
            lifecycleScope.launch {
                val (isValid, msg) = youTubeManager.validateApiKey(key)
                if (isValid) {
                    youTubePrefs.youtubeApiKey = key
                }
                val escapedMsg = JSONObject.quote(msg)
                binding.webViewSettings.post {
                    binding.webViewSettings.evaluateJavascript(
                        "onYouTubeKeyValidated($isValid, $escapedMsg)",
                        null
                    )
                }
            }
        }

        @JavascriptInterface
        fun saveSettings(payloadJson: String) {
            try {
                val json = JSONObject(payloadJson)
                val apiKey = json.optString("apiKey", "").trim()
                val liveModel = json.optString("model", GeminiConstants.DEFAULT_MODEL)
                val activeProviderId = json.optString("activeProviderId", "gemini")
                val activeProviderModel = json.optString("activeProviderModel", "gemini-2.5-flash")
                val networkModeName = json.optString("networkMode", preferences.networkMode.name)
                val explicitFallback = json.optBoolean("explicitFallbackConsent", preferences.explicitFallbackConsent)
                val voice = json.optString("voice", GeminiConstants.DEFAULT_VOICE)
                val language = json.optString("language", GeminiConstants.DEFAULT_LANGUAGE)
                val personality = json.optString("personality", GeminiConstants.PERSONALITY_ASSISTANT)
                val userName = json.optString("userName", "").trim()
                val youtubeEnabled = json.optBoolean("youtubeEnabled", true)

                val providerKeysObj = json.optJSONObject("providerKeys")
                if (providerKeysObj != null) {
                    val keysIter = providerKeysObj.keys()
                    while (keysIter.hasNext()) {
                        val pid = keysIter.next()
                        val keyVal = providerKeysObj.optString(pid, "").trim()
                        if (keyVal.isNotEmpty()) {
                            preferences.setProviderApiKey(pid, keyVal)
                        } else {
                            preferences.clearProviderApiKey(pid)
                        }
                    }
                } else {
                    preferences.apiKey = apiKey
                }

                if (json.has("elevenLabsKey")) {
                    val elKey = json.optString("elevenLabsKey", "").trim()
                    if (elKey.isNotEmpty()) {
                        preferences.setProviderApiKey("elevenlabs", elKey)
                    } else {
                        preferences.clearProviderApiKey("elevenlabs")
                    }
                }
                if (json.has("taskHudEnabled")) {
                    preferences.taskHudEnabled = json.optBoolean("taskHudEnabled", true)
                }
                if (json.has("automationCursorEnabled")) {
                    val cursorEnabled = json.optBoolean("automationCursorEnabled", true)
                    preferences.automationCursorEnabled = cursorEnabled
                    HeadingApp.instance.pointerOverlayController.setCursorEnabled(cursorEnabled)
                }
                if (json.has("reducedMotion")) {
                    preferences.reducedMotion = json.optBoolean("reducedMotion", false)
                }

                preferences.aiModel = liveModel
                preferences.voice = voice
                preferences.language = language
                preferences.personality = personality
                preferences.userName = userName
                preferences.explicitFallbackConsent = explicitFallback

                val resolvedMode = NetworkMode.fromString(networkModeName)
                ProviderRouter.instance.setNetworkMode(resolvedMode, preferences)
                ProviderRouter.instance.setActiveProvider(activeProviderId, activeProviderModel, preferences)

                if (json.has("ownerVoiceEnabled")) {
                    preferences.isOwnerVoiceEnabled = json.optBoolean("ownerVoiceEnabled", false)
                }

                youTubePrefs.isYouTubeEnabled = youtubeEnabled
                if (json.has("youtubeApiKey")) {
                    youTubePrefs.youtubeApiKey = json.optString("youtubeApiKey", "").trim()
                }

                val activeSession = HeadingConversationService.isSessionOn.value
                if (activeSession && resolvedMode == NetworkMode.ONLINE_ALLOWED) {
                    HeadingConversationService.refreshActiveSessionAfterSettingsSave()
                }

                runOnUiThread {
                    val message = if (activeSession && resolvedMode == NetworkMode.ONLINE_ALLOWED) {
                        "Settings saved. Updating Gemini Live…"
                    } else {
                        "Settings saved (${resolvedMode.label})"
                    }
                    Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_SHORT).show()
                    finish()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this@SettingsActivity, "Failed to save settings: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
