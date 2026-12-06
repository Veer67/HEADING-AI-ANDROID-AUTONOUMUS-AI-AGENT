package heading.ai.ztra.automation.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.View
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.ui.agent.AutomationCursorOverlay
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.hypot

class HeadingAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "HeadingAccessibility"

        @Volatile
        var instance: HeadingAccessibilityService? = null
            private set

        fun isRunning(): Boolean = instance != null
        fun isEnabled(): Boolean = instance != null

        fun triggerWhatsAppSend(targetText: String? = null) {
            instance?.armWhatsAppSend(targetText)
        }

        fun triggerWhatsAppCall(isVideo: Boolean) {
            instance?.armWhatsAppCall(isVideo)
        }

        fun triggerYouTubeAutoPlay() {
            instance?.armYouTubePlay()
        }

        fun triggerYouTubeSubscribe() {
            instance?.armYouTubeSubscribe()
        }

        fun triggerYouTubeFullscreen() {
            instance?.armYouTubeFullscreen()
        }

        fun triggerWhatsAppDelete(forEveryone: Boolean) {
            instance?.armWhatsAppDelete(forEveryone)
        }
    }

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    var lastSelfActionTimestampMs: Long = 0L
        private set

    @Volatile
    var lastUiEventTimestampMs: Long = 0L
        private set

    private val pendingGestureContinuations = Collections.synchronizedSet(mutableSetOf<CancellableContinuation<Boolean>>())

    fun recordSelfAction() {
        lastSelfActionTimestampMs = System.currentTimeMillis()
    }

    fun isRecentSelfAction(windowMs: Long = 800L): Boolean =
        (System.currentTimeMillis() - lastSelfActionTimestampMs) <= windowMs

    /**
     * Event-driven transition wait: resolves immediately once the Accessibility tree emits a new
     * window/content/focus update after [baselineEventMs] (once [minDelayMs] has elapsed), rather
     * than burning full fixed sleeps.
     */
    suspend fun awaitUiTransition(
        baselineEventMs: Long,
        minDelayMs: Long = 50L,
        maxWaitMs: Long = 260L,
        expectedPackageSubstring: String? = null
    ): Boolean {
        val started = System.currentTimeMillis()
        if (minDelayMs > 0L) {
            kotlinx.coroutines.delay(minDelayMs)
        }
        while (true) {
            val eventChanged = lastUiEventTimestampMs > baselineEventMs
            val pkgMatches = if (expectedPackageSubstring.isNullOrBlank()) {
                true
            } else {
                currentForegroundPackage()?.contains(expectedPackageSubstring, ignoreCase = true) == true
            }
            if (eventChanged && pkgMatches) {
                return true
            }
            val elapsed = System.currentTimeMillis() - started
            if (elapsed >= maxWaitMs) {
                return eventChanged
            }
            kotlinx.coroutines.delay(25L)
        }
    }

    private var isWaitingForWhatsAppSend = false
    private var pendingWhatsAppMessage: String? = null
    private var whatsAppArmTime = 0L
    private var whatsAppSendTaps = 0

    private var isWaitingForWhatsAppCall = false
    private var isVideoCall = false
    private var whatsAppCallArmTime = 0L
    private var whatsAppCallTaps = 0

    private var isWaitingForYouTubePlay = false
    private var youTubeArmTime = 0L

    private var isWaitingForYouTubeSubscribe = false
    private var youTubeSubscribeArmTime = 0L

    private var isWaitingForYouTubeFullscreen = false
    private var youTubeFullscreenArmTime = 0L

    private var isWaitingForWhatsAppDelete = false
    private var deleteForEveryone = false
    private var whatsAppDeleteArmTime = 0L
    private var deleteStage = 0

    private var cursorOverlay: AutomationCursorOverlay? = null
    private var cursorScope: CoroutineScope? = null

    private fun pointerControllerOrNull() = runCatching { HeadingApp.instance.pointerOverlayController }.getOrNull()

    private fun notifyCursorTap(x: Float, y: Float, label: String = "TAP", bounds: Rect? = null) {
        pointerControllerOrNull()?.showTapAt(x, y, label, bounds)
    }

    private fun notifyCursorLongPress(x: Float, y: Float, label: String = "HOLD", bounds: Rect? = null) {
        pointerControllerOrNull()?.showLongPressAt(x, y, label, bounds)
    }

    private fun notifyCursorTyping(x: Float, y: Float, label: String = "TYPING", bounds: Rect? = null) {
        pointerControllerOrNull()?.showTypingAt(x, y, label, bounds)
    }

    private fun notifyCursorSwipe(sx: Float, sy: Float, ex: Float, ey: Float, label: String = "SCROLL") {
        pointerControllerOrNull()?.showSwipe(sx, sy, ex, ey, label)
    }

    private fun notifyCursorBlocked(x: Float, y: Float, label: String = "BLOCKED", bounds: Rect? = null) {
        pointerControllerOrNull()?.showBlockedAt(x, y, label, bounds)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AccessibilityCommandBridge.markServiceConnected(true)
        Log.i(TAG, "HeadingAccessibilityService connected and active")
        initAutomationCursorOverlay()
        ensureHeadingServiceActive()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        AccessibilityCommandBridge.markServiceConnected(false)
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    private fun initAutomationCursorOverlay() {
        val app = runCatching { HeadingApp.instance }.getOrNull() ?: return
        cursorScope?.cancel()
        cursorOverlay?.detach()
        val overlay = AutomationCursorOverlay(
            context = this,
            preferences = app.preferences,
            preferAccessibilityOverlay = app.preferences.cursorUseAccessibilityOverlay
        )
        cursorOverlay = overlay
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        cursorScope = scope
        scope.launch {
            app.pointerOverlayController.state.collect { state ->
                overlay.renderState(state)
            }
        }
    }

    private fun ensureHeadingServiceActive() {
        try {
            if (!heading.ai.ztra.background.HeadingConversationService.isSessionOn.value &&
                !heading.ai.ztra.background.HeadingConversationService.isStandby.value) {
                val intent = Intent(this, heading.ai.ztra.background.HeadingConversationService::class.java).apply {
                    action = heading.ai.ztra.background.HeadingConversationService.ACTION_ENTER_STANDBY
                }
                androidx.core.content.ContextCompat.startForegroundService(this, intent)
                Log.i(TAG, "HeadingAccessibilityService ensured HeadingConversationService is running in standby")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start HeadingConversationService from accessibility service: ${e.message}")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val eventType = event?.eventType ?: 0
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
            eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_CLICKED
        ) {
            lastUiEventTimestampMs = System.currentTimeMillis()
        }
        val pkg = event?.packageName?.toString() ?: return

        if (isWaitingForWhatsAppSend && (pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b")) {
            if (System.currentTimeMillis() - whatsAppArmTime < 14000) {
                attemptWhatsAppSendAction(0)
            } else {
                isWaitingForWhatsAppSend = false
            }
        }

        if (isWaitingForWhatsAppCall && (pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b")) {
            if (System.currentTimeMillis() - whatsAppCallArmTime < 14000) {
                attemptWhatsAppCallAction(0)
            } else {
                isWaitingForWhatsAppCall = false
            }
        }

        if (isWaitingForYouTubePlay && (pkg == "com.google.android.youtube" || pkg == "app.revanced.android.youtube")) {
            if (System.currentTimeMillis() - youTubeArmTime < 10000) {
                attemptClickFirstYouTubeVideo(0)
            } else {
                isWaitingForYouTubePlay = false
            }
        }

        if (isWaitingForYouTubeSubscribe && (pkg == "com.google.android.youtube" || pkg == "app.revanced.android.youtube")) {
            if (System.currentTimeMillis() - youTubeSubscribeArmTime < 10000) {
                attemptYouTubeSubscribe()
            } else {
                isWaitingForYouTubeSubscribe = false
            }
        }

        if (isWaitingForYouTubeFullscreen && (pkg == "com.google.android.youtube" || pkg == "app.revanced.android.youtube")) {
            if (System.currentTimeMillis() - youTubeFullscreenArmTime < 8000) {
                attemptYouTubeFullscreen(1)
            } else {
                isWaitingForYouTubeFullscreen = false
            }
        }

        if (isWaitingForWhatsAppDelete && (pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b")) {
            if (System.currentTimeMillis() - whatsAppDeleteArmTime < 15000) {
                attemptWhatsAppDeleteAction()
            } else {
                isWaitingForWhatsAppDelete = false
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "HeadingAccessibilityService interrupted")
    }

    override fun onDestroy() {
        cursorScope?.cancel()
        cursorScope = null
        cursorOverlay?.detach()
        cursorOverlay = null
        AccessibilityCommandBridge.markServiceConnected(false)
        if (instance === this) instance = null
        super.onDestroy()
    }

    // -------------------------------------------------------------
    // WhatsApp Send & Text Injection
    // -------------------------------------------------------------

    fun armWhatsAppSend(targetText: String?) {
        isWaitingForWhatsAppSend = true
        pendingWhatsAppMessage = targetText
        whatsAppArmTime = System.currentTimeMillis()
        whatsAppSendTaps = 0
        Log.i(TAG, "Armed for WhatsApp auto-send (has text=${!targetText.isNullOrBlank()})")

        // Rapid polling to catch WhatsApp UI as soon as it renders
        handler.postDelayed({ pollWhatsAppSend(1) }, 160)
    }

    private fun pollWhatsAppSend(attempt: Int) {
        if (!isWaitingForWhatsAppSend || attempt > 16) {
            isWaitingForWhatsAppSend = false
            pendingWhatsAppMessage = null
            return
        }

        val success = attemptWhatsAppSendAction(attempt)
        if (success && whatsAppSendTaps >= 1) {
            // Check if message sent and entry is cleared
            val root = rootInActiveWindow ?: windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }?.root
            val entryText = root?.let { getWhatsAppEntryText(it) }
            if (entryText.isNullOrBlank()) {
                Log.i(TAG, "WhatsApp message sent! Entry field cleared. Ending auto-send polling.")
                isWaitingForWhatsAppSend = false
                pendingWhatsAppMessage = null
                return
            }
        }

        val delay = if (attempt < 5) 140L else 220L
        handler.postDelayed({ pollWhatsAppSend(attempt + 1) }, delay)
    }

    private fun attemptWhatsAppSendAction(attempt: Int): Boolean {
        val rootNode = rootInActiveWindow ?: windows.firstOrNull { 
            it.type == AccessibilityWindowInfo.TYPE_APPLICATION 
        }?.root ?: return false

        val currentEntryText = getWhatsAppEntryText(rootNode)

        // If we already tapped send once:
        if (whatsAppSendTaps >= 1) {
            if (currentEntryText.isNullOrBlank()) {
                Log.i(TAG, "WhatsApp message sent successfully (entry is empty). Disarming.")
                isWaitingForWhatsAppSend = false
                pendingWhatsAppMessage = null
                return true
            }
            // If entry is not empty yet, wait for WhatsApp to process. DO NOT tap mic.
            Log.d(TAG, "Send already tapped once, waiting for entry to clear (attempt $attempt)")
            return false
        }

        // 1. Text injection check: if text field is empty and we have a message, inject it
        if (currentEntryText.isNullOrBlank()) {
            injectTextIfEmpty(rootNode)
        }

        // Ensure entry actually has text before attempting to click send!
        // When entry is empty, the button is guaranteed to be a microphone/voice note button.
        val textAfterInject = getWhatsAppEntryText(rootNode)
        if (textAfterInject.isNullOrBlank()) {
            Log.d(TAG, "Entry field is empty; skipping send click to prevent clicking mic (attempt $attempt)")
            return false
        }

        // 2. Find and click ONLY the actual Send button (never send_container which holds the mic)
        var clicked = false
        val sendButtonIds = listOf(
            "com.whatsapp:id/send",
            "com.whatsapp.w4b:id/send",
            "com.whatsapp:id/send_btn",
            "com.whatsapp:id/send_media_button",
            "com.whatsapp.w4b:id/send_btn"
        )
        for (id in sendButtonIds) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
            for (node in nodes) {
                if (isVoiceOrMicNode(node)) {
                    Log.d(TAG, "Ignoring voice/mic node with ID $id")
                    continue
                }
                if (clickNodeAndTap(node)) {
                    Log.i(TAG, "Successfully clicked WhatsApp send button by ID: $id (attempt $attempt)")
                    clicked = true
                    whatsAppSendTaps++
                    break
                }
            }
            if (clicked) break
        }

        if (!clicked) {
            clicked = findAndClickSendInTree(rootNode)
            if (clicked) whatsAppSendTaps++
        }

        if (clicked) {
            // Schedule an immediate verification check
            handler.postDelayed({
                val checkRoot = rootInActiveWindow ?: windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }?.root
                if (checkRoot != null && getWhatsAppEntryText(checkRoot).isNullOrBlank()) {
                    Log.i(TAG, "Verified: WhatsApp entry field is clear. Disarming send.")
                    isWaitingForWhatsAppSend = false
                    pendingWhatsAppMessage = null
                }
            }, 120)
        }

        return clicked
    }

    private fun isVoiceOrMicNode(node: AccessibilityNodeInfo): Boolean {
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        val viewId = node.viewIdResourceName?.lowercase() ?: ""
        val className = node.className?.toString()?.lowercase() ?: ""

        if (desc.contains("voice") || desc.contains("record") || desc.contains("audio") ||
            desc.contains("mic") || desc.contains("microphone") || desc.contains("ptt") ||
            desc.contains("hold to") || desc.contains("ध्वनि") || desc.contains("बोलकर")) {
            return true
        }
        if (viewId.contains("voice") || viewId.contains("record") || viewId.contains("mic") || viewId.contains("ptt")) {
            return true
        }
        // Inspect child elements
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val cDesc = child.contentDescription?.toString()?.lowercase() ?: ""
            val cId = child.viewIdResourceName?.lowercase() ?: ""
            if (cDesc.contains("voice") || cDesc.contains("record") || cDesc.contains("audio") ||
                cDesc.contains("mic") || cDesc.contains("ptt") || cId.contains("mic") || cId.contains("voice")) {
                return true
            }
        }
        return false
    }

    private fun getWhatsAppEntryText(root: AccessibilityNodeInfo): String? {
        val entryIds = listOf("com.whatsapp:id/entry", "com.whatsapp.w4b:id/entry")
        for (id in entryIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            for (node in nodes) {
                val text = node.text?.toString()
                if (text != null) return text.trim()
            }
        }
        // Fallback: search EditText
        return findFirstEditTextContent(root)
    }

    private fun findFirstEditTextContent(node: AccessibilityNodeInfo): String? {
        if (node.className?.toString()?.contains("EditText") == true) {
            return node.text?.toString()?.trim()
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findFirstEditTextContent(child)
            if (result != null) return result
        }
        return null
    }

    private fun injectTextIfEmpty(root: AccessibilityNodeInfo) {
        val targetText = pendingWhatsAppMessage
        if (targetText.isNullOrBlank()) return

        val entryIds = listOf(
            "com.whatsapp:id/entry",
            "com.whatsapp.w4b:id/entry"
        )
        for (id in entryIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            for (node in nodes) {
                val currentText = node.text?.toString()?.trim() ?: ""
                if (currentText.isBlank()) {
                    val args = Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, targetText)
                    }
                    val set = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                    Log.i(TAG, "Injected text into WhatsApp entry field: success=$set")
                    return
                }
            }
        }

        // Fallback: check all EditTexts in the active tree
        findAndInjectEditText(root, targetText)
    }

    private fun findAndInjectEditText(node: AccessibilityNodeInfo, text: String): Boolean {
        if (node.className?.toString()?.contains("EditText") == true) {
            val currentText = node.text?.toString()?.trim() ?: ""
            if (currentText.isBlank()) {
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                }
                val set = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                Log.i(TAG, "Injected text into generic EditText: success=$set")
                return true
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (findAndInjectEditText(child, text)) return true
        }
        return false
    }

    private fun findAndClickSendInTree(node: AccessibilityNodeInfo): Boolean {
        if (isVoiceOrMicNode(node)) return false

        val contentDesc = node.contentDescription?.toString()?.lowercase() ?: ""
        val viewId = node.viewIdResourceName?.lowercase() ?: ""

        // If content description is send
        if (contentDesc == "send" || contentDesc == "send message" || contentDesc == "enviar" || contentDesc == "भेजें") {
            if (clickNodeAndTap(node)) return true
        }

        // Strictly match send button IDs (never containers)
        if (viewId.endsWith("/send") || viewId.endsWith("/send_btn") || viewId.endsWith("/send_button") || viewId.endsWith("/send_media_button")) {
            if (clickNodeAndTap(node)) return true
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (findAndClickSendInTree(child)) return true
        }

        return false
    }

    // -------------------------------------------------------------
    // WhatsApp Voice & Video Calling
    // -------------------------------------------------------------

    fun armWhatsAppCall(video: Boolean) {
        isWaitingForWhatsAppCall = true
        isVideoCall = video
        whatsAppCallArmTime = System.currentTimeMillis()
        whatsAppCallTaps = 0
        Log.i(TAG, "Armed for WhatsApp auto-call (video=$video)")
        handler.postDelayed({ pollWhatsAppCall(1) }, 700)
    }

    private fun pollWhatsAppCall(attempt: Int) {
        if (!isWaitingForWhatsAppCall || attempt > 16) {
            isWaitingForWhatsAppCall = false
            return
        }

        val clicked = attemptWhatsAppCallAction(attempt)
        if (clicked && whatsAppCallTaps >= 2) {
            isWaitingForWhatsAppCall = false
            return
        }

        val delay = if (attempt < 4) 400L else 700L
        handler.postDelayed({ pollWhatsAppCall(attempt + 1) }, delay)
    }

    private fun attemptWhatsAppCallAction(attempt: Int): Boolean {
        val rootNode = rootInActiveWindow ?: windows.firstOrNull { 
            it.type == AccessibilityWindowInfo.TYPE_APPLICATION 
        }?.root ?: return false

        var clicked = false

        // 1. Check for system/app confirmation dialog ("Start voice call?", "Call", etc.)
        val dialogButtons = listOf("android:id/button1", "com.whatsapp:id/ok", "com.whatsapp:id/call_button")
        for (btnId in dialogButtons) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(btnId)
            for (node in nodes) {
                if (clickNodeAndTap(node)) {
                    Log.i(TAG, "Clicked call confirmation dialog button: $btnId")
                    whatsAppCallTaps++
                    clicked = true
                    break
                }
            }
            if (clicked) break
        }

        // Also check confirmation dialog text
        if (!clicked) {
            val callConfirmNodes = rootNode.findAccessibilityNodeInfosByText("Call")
            for (node in callConfirmNodes) {
                if (node.isClickable || node.parent?.isClickable == true) {
                    if (clickNodeAndTap(node)) {
                        Log.i(TAG, "Clicked confirmation dialog button by text 'Call'")
                        whatsAppCallTaps++
                        clicked = true
                        break
                    }
                }
            }
        }

        // 2. Click Top Action Bar Call Button (Video or Voice)
        val targetIds = if (isVideoCall) {
            listOf(
                "com.whatsapp:id/video_call",
                "com.whatsapp.w4b:id/video_call",
                "com.whatsapp:id/menuitem_conversations_call_video"
            )
        } else {
            listOf(
                "com.whatsapp:id/voice_call",
                "com.whatsapp.w4b:id/voice_call",
                "com.whatsapp:id/menuitem_conversations_call_voice"
            )
        }

        for (id in targetIds) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
            for (node in nodes) {
                if (clickNodeAndTap(node)) {
                    Log.i(TAG, "Clicked WhatsApp call button by ID: $id (video=$isVideoCall)")
                    whatsAppCallTaps++
                    clicked = true
                    break
                }
            }
            if (clicked) break
        }

        // Fallback by content description in tree
        if (!clicked) {
            clicked = findAndClickCallButtonInTree(rootNode, isVideoCall)
            if (clicked) whatsAppCallTaps++
        }

        return clicked
    }

    private fun findAndClickCallButtonInTree(node: AccessibilityNodeInfo, isVideo: Boolean): Boolean {
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        val targetPhrase = if (isVideo) "video call" else "voice call"

        if (desc.contains(targetPhrase) || (!isVideo && (desc == "call" || desc.contains("audio call")))) {
            if (clickNodeAndTap(node)) {
                Log.i(TAG, "Clicked call button by content description: $desc")
                return true
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (findAndClickCallButtonInTree(child, isVideo)) return true
        }

        return false
    }

    // -------------------------------------------------------------
    // YouTube Auto Play
    // -------------------------------------------------------------

    fun armYouTubePlay() {
        isWaitingForYouTubePlay = true
        youTubeArmTime = System.currentTimeMillis()
        Log.i(TAG, "Armed for YouTube auto-play")
        handler.postDelayed({ pollYouTubePlay(1) }, 1000)
    }

    private fun pollYouTubePlay(attempt: Int) {
        if (!isWaitingForYouTubePlay || attempt > 10) {
            isWaitingForYouTubePlay = false
            return
        }
        val clicked = attemptClickFirstYouTubeVideo(attempt)
        if (!clicked) {
            handler.postDelayed({ pollYouTubePlay(attempt + 1) }, 600)
        }
    }

    private fun attemptClickFirstYouTubeVideo(attempt: Int): Boolean {
        val rootNode = rootInActiveWindow ?: return false

        val videoViewIds = listOf(
            "com.google.android.youtube:id/thumbnail",
            "com.google.android.youtube:id/video_info",
            "com.google.android.youtube:id/title",
            "com.google.android.youtube:id/compact_renderer",
            "app.revanced.android.youtube:id/thumbnail",
            "app.revanced.android.youtube:id/title"
        )

        for (id in videoViewIds) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
            for (node in nodes) {
                if (clickNodeAndTap(node)) {
                    Log.i(TAG, "Clicked first YouTube video item by ID: $id (attempt $attempt)")
                    isWaitingForYouTubePlay = false
                    return true
                }
            }
        }

        return false
    }

    // -------------------------------------------------------------
    // YouTube Subscribe
    // -------------------------------------------------------------

    fun armYouTubeSubscribe() {
        isWaitingForYouTubeSubscribe = true
        youTubeSubscribeArmTime = System.currentTimeMillis()
        Log.i(TAG, "Armed for YouTube subscribe")
        handler.postDelayed({ pollYouTubeSubscribe(1) }, 500)
    }

    private fun pollYouTubeSubscribe(attempt: Int) {
        if (!isWaitingForYouTubeSubscribe || attempt > 12) {
            isWaitingForYouTubeSubscribe = false
            return
        }
        if (!attemptYouTubeSubscribe()) {
            handler.postDelayed({ pollYouTubeSubscribe(attempt + 1) }, 500)
        }
    }

    private fun attemptYouTubeSubscribe(): Boolean {
        val rootNode = rootInActiveWindow ?: return false

        val subIds = listOf(
            "com.google.android.youtube:id/subscribe_button",
            "app.revanced.android.youtube:id/subscribe_button"
        )
        for (id in subIds) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
            for (node in nodes) {
                val text = node.text?.toString()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                if (text.contains("subscribed") || desc.contains("subscribed")) {
                    Log.i(TAG, "Already subscribed to this channel; nothing to do.")
                    isWaitingForYouTubeSubscribe = false
                    return true
                }
                if (clickNodeAndTap(node)) {
                    Log.i(TAG, "Clicked YouTube subscribe button by ID: $id")
                    isWaitingForYouTubeSubscribe = false
                    return true
                }
            }
        }

        // Fallback: find any clickable node whose text/description says "Subscribe"
        // (but never one that already reads "Subscribed", to avoid accidentally unsubscribing).
        val fallback = findSubscribeNodeInTree(rootNode)
        if (fallback != null && clickNodeAndTap(fallback)) {
            Log.i(TAG, "Clicked YouTube subscribe button via tree fallback")
            isWaitingForYouTubeSubscribe = false
            return true
        }

        return false
    }

    private fun findSubscribeNodeInTree(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val text = node.text?.toString()?.lowercase() ?: ""
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        val looksSubscribed = text.contains("subscribed") || desc.contains("subscribed")
        val looksLikeSubscribeButton = (text == "subscribe" || desc == "subscribe") && !looksSubscribed
        if (looksLikeSubscribeButton && (node.isClickable || node.parent?.isClickable == true)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findSubscribeNodeInTree(child)
            if (result != null) return result
        }
        return null
    }

    // -------------------------------------------------------------
    // YouTube Fullscreen Toggle
    // -------------------------------------------------------------

    fun armYouTubeFullscreen() {
        isWaitingForYouTubeFullscreen = true
        youTubeFullscreenArmTime = System.currentTimeMillis()
        Log.i(TAG, "Armed for YouTube fullscreen toggle")
        handler.postDelayed({ pollYouTubeFullscreen(1) }, 400)
    }

    private fun pollYouTubeFullscreen(attempt: Int) {
        if (!isWaitingForYouTubeFullscreen || attempt > 8) {
            isWaitingForYouTubeFullscreen = false
            return
        }
        if (!attemptYouTubeFullscreen(attempt)) {
            handler.postDelayed({ pollYouTubeFullscreen(attempt + 1) }, 450)
        }
    }

    private fun attemptYouTubeFullscreen(attempt: Int): Boolean {
        val rootNode = rootInActiveWindow ?: return false

        val fsIds = listOf(
            "com.google.android.youtube:id/fullscreen_button",
            "app.revanced.android.youtube:id/fullscreen_button"
        )
        for (id in fsIds) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
            for (node in nodes) {
                if (clickNodeAndTap(node)) {
                    Log.i(TAG, "Clicked YouTube fullscreen button by ID: $id")
                    isWaitingForYouTubeFullscreen = false
                    return true
                }
            }
        }

        val descMatch = findByContentDescriptionContains(
            rootNode,
            listOf("enter full screen", "full screen", "fullscreen")
        )
        if (descMatch != null && clickNodeAndTap(descMatch)) {
            Log.i(TAG, "Clicked YouTube fullscreen via content description fallback")
            isWaitingForYouTubeFullscreen = false
            return true
        }

        // The fullscreen control is usually hidden until the player controls are revealed.
        // Tap the center of the screen on the first couple attempts to reveal them, then retry.
        if (attempt <= 3) {
            val rect = Rect()
            rootNode.getBoundsInScreen(rect)
            if (rect.width() > 0 && rect.height() > 0) {
                clickAt(rect.centerX().toFloat(), rect.centerY().toFloat())
            }
        }

        return false
    }

    private fun findByContentDescriptionContains(node: AccessibilityNodeInfo, phrases: List<String>): AccessibilityNodeInfo? {
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        if (desc.isNotBlank() && phrases.any { desc.contains(it) }) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findByContentDescriptionContains(child, phrases)
            if (result != null) return result
        }
        return null
    }

    // -------------------------------------------------------------
    // WhatsApp Delete Message (Delete for Everyone / Delete for Me)
    // -------------------------------------------------------------

    fun armWhatsAppDelete(forEveryone: Boolean) {
        isWaitingForWhatsAppDelete = true
        deleteForEveryone = forEveryone
        whatsAppDeleteArmTime = System.currentTimeMillis()
        deleteStage = 0
        Log.i(TAG, "Armed for WhatsApp delete message (forEveryone=$forEveryone)")
        handler.postDelayed({ pollWhatsAppDelete(1) }, 900)
    }

    private fun pollWhatsAppDelete(attempt: Int) {
        if (!isWaitingForWhatsAppDelete || attempt > 20) {
            isWaitingForWhatsAppDelete = false
            return
        }
        val done = attemptWhatsAppDeleteAction()
        if (!done) {
            handler.postDelayed({ pollWhatsAppDelete(attempt + 1) }, 550)
        }
    }

    private fun attemptWhatsAppDeleteAction(): Boolean {
        val rootNode = rootInActiveWindow ?: windows.firstOrNull {
            it.type == AccessibilityWindowInfo.TYPE_APPLICATION
        }?.root ?: return false

        return when (deleteStage) {
            0 -> {
                // Stage 0: long-press the most recent message bubble to open the selection menu.
                val messageIds = listOf(
                    "com.whatsapp:id/message_text",
                    "com.whatsapp.w4b:id/message_text",
                    "com.whatsapp:id/conversation_text_row",
                    "com.whatsapp.w4b:id/conversation_text_row"
                )
                var target: AccessibilityNodeInfo? = null
                for (id in messageIds) {
                    val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
                    if (nodes.isNotEmpty()) target = nodes.last()
                }
                if (target == null) {
                    target = findLastMessageBubble(rootNode)
                }
                if (target != null) {
                    var longPressed = target.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
                    if (!longPressed) {
                        val rect = Rect()
                        target.getBoundsInScreen(rect)
                        if (rect.width() > 0 && rect.height() > 0) {
                            longPressAt(rect.centerX().toFloat(), rect.centerY().toFloat())
                            longPressed = true
                        }
                    }
                    if (longPressed) {
                        Log.i(TAG, "Long-pressed last WhatsApp message bubble")
                        deleteStage = 1
                    }
                }
                false
            }
            1 -> {
                // Stage 1: tap the delete (trash) icon in the selection action bar.
                val deleteIds = listOf(
                    "com.whatsapp:id/menuitem_delete",
                    "com.whatsapp.w4b:id/menuitem_delete"
                )
                var clicked = false
                for (id in deleteIds) {
                    val nodes = rootNode.findAccessibilityNodeInfosByViewId(id)
                    for (node in nodes) {
                        if (clickNodeAndTap(node)) {
                            Log.i(TAG, "Clicked WhatsApp delete icon")
                            clicked = true
                            break
                        }
                    }
                    if (clicked) break
                }
                if (!clicked) {
                    val descNode = findByContentDescriptionContains(rootNode, listOf("delete"))
                    if (descNode != null && clickNodeAndTap(descNode)) {
                        Log.i(TAG, "Clicked WhatsApp delete icon via content description")
                        clicked = true
                    }
                }
                if (clicked) deleteStage = 2
                false
            }
            2 -> {
                // Stage 2: choose "Delete for everyone" or "Delete for me" in the dialog.
                val optionText = if (deleteForEveryone) "Delete for everyone" else "Delete for me"
                var clicked = clickFirstMatchingText(rootNode, optionText)
                if (!clicked && deleteForEveryone) {
                    // Some WhatsApp versions phrase it slightly differently.
                    clicked = clickFirstMatchingText(rootNode, "everyone")
                }
                if (!clicked && !deleteForEveryone) {
                    clicked = clickFirstMatchingText(rootNode, "delete for me")
                }
                if (clicked) {
                    Log.i(TAG, "Selected WhatsApp delete option: $optionText")
                    deleteStage = 3
                }
                false
            }
            3 -> {
                // Stage 3: some versions show one more confirmation ("Delete") button.
                val confirmed = clickFirstMatchingText(rootNode, "delete") ||
                    rootNode.findAccessibilityNodeInfosByViewId("android:id/button1").any { clickNodeAndTap(it) }
                if (confirmed) {
                    Log.i(TAG, "Confirmed WhatsApp message deletion")
                }
                isWaitingForWhatsAppDelete = false
                true
            }
            else -> {
                isWaitingForWhatsAppDelete = false
                true
            }
        }
    }

    private fun findLastMessageBubble(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var result: AccessibilityNodeInfo? = null
        val viewId = node.viewIdResourceName ?: ""
        if (viewId.contains("message_text") || viewId.contains("conversation_text_row")) {
            result = node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val childResult = findLastMessageBubble(child)
            if (childResult != null) result = childResult
        }
        return result
    }

    private fun clickFirstMatchingText(root: AccessibilityNodeInfo, text: String): Boolean {
        val nodes = root.findAccessibilityNodeInfosByText(text)
        for (node in nodes) {
            if (node.isClickable || node.parent?.isClickable == true) {
                if (clickNodeAndTap(node)) return true
            }
        }
        return false
    }

    private fun longPressAt(x: Float, y: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                val path = Path().apply { moveTo(x, y) }
                val gesture = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0, 700))
                    .build()
                dispatchGesture(gesture, null, null)
            } catch (e: Exception) {
                Log.d(TAG, "Long-press gesture failed: ${e.message}")
            }
        }
    }

    // -------------------------------------------------------------
    // Click & Touch Helpers
    // -------------------------------------------------------------

    private fun clickNodeAndTap(node: AccessibilityNodeInfo): Boolean {
        var clicked = false

        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            clicked = true
        }

        if (!clicked) {
            val parent = node.parent
            if (parent != null && parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                clicked = true
            }
        }

        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() > 0 && rect.height() > 0) {
            clickAt(rect.centerX().toFloat(), rect.centerY().toFloat())
            clicked = true
        }

        return clicked
    }

    private fun clickAt(x: Float, y: Float, label: String = "TAP", bounds: Rect? = null) {
        notifyCursorTap(x, y, label, bounds)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                recordSelfAction()
                val path = Path().apply { moveTo(x, y) }
                val gesture = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0, 32))
                    .build()
                dispatchGesture(gesture, null, null)
            } catch (e: Exception) {
                Log.d(TAG, "Gesture click failed: ${e.message}")
            }
        }
    }

    // ---------------------------------------------------------------
    // Reference YouTube & Accessibility Actions
    // ---------------------------------------------------------------

    /** Taps the "Skip Ad" / "Skip Ads" button if currently visible. Returns true if found and tapped. */
    fun skipAd(): Boolean = clickNodeMatching("skip ad")

    /** Taps the Like button on the currently open video. */
    fun likeVideo(): Boolean = clickNodeMatching("like", exclude = "dislike")

    /** Taps the Subscribe button on the current channel/video. */
    fun subscribeChannel(): Boolean = clickNodeMatching("subscribe")

    /**
     * Opens the channel page by tapping the channel avatar/name row under the
     * video (NOT the "Subscribe" button).
     */
    fun openChannel(): Boolean {
        val root = rootInActiveWindow ?: return false
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectByResourceId(root, "channel", candidates)
        val target = candidates
            .filter { it.isClickable }
            .minByOrNull { nodeLabel(it).length }
        if (target != null) return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        return clickNodeMatching("channel", exclude = "subscribe")
    }

    /**
     * Taps the fullscreen toggle button (works for both entering and exiting fullscreen).
     */
    fun toggleFullscreen(): Boolean {
        if (clickNodeMatching("full screen", "fullscreen")) return true

        val root = rootInActiveWindow ?: return false
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectByResourceId(root, "fullscreen", candidates)
        val target = candidates.firstOrNull { it.isClickable } ?: return false
        return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    /** Auto-clicks first video result when YouTube search opens. */
    fun clickFirstVideoResult(): Boolean {
        val root = rootInActiveWindow ?: return false
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectClickableVideoNodes(root, candidates)
        if (candidates.isNotEmpty()) {
            return candidates.first().performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        return tapAtPercentage(50f, 30f)
    }

    private fun collectClickableVideoNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<AccessibilityNodeInfo>
    ) {
        if (node.isClickable && (node.className?.contains("ViewGroup") == true || node.className?.contains("RelativeLayout") == true || node.className?.contains("FrameLayout") == true)) {
            val label = nodeLabel(node)
            if (label.length > 20) out.add(node)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectClickableVideoNodes(child, out)
        }
    }

    private fun clickNodeMatching(vararg keywords: String, exclude: String? = null): Boolean {
        return try {
            val root = rootInActiveWindow ?: return false
            val lowerKeywords = keywords.map { it.lowercase() }
            val lowerExclude = exclude?.lowercase()

            val candidates = mutableListOf<AccessibilityNodeInfo>()
            collectMatches(root, lowerKeywords, lowerExclude, candidates)
            if (candidates.isEmpty()) return false

            val target = candidates.minByOrNull { nodeLabel(it).length } ?: return false
            target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (e: Exception) {
            Log.w(TAG, "clickNodeMatching exception", e)
            false
        }
    }

    private fun nodeLabel(node: AccessibilityNodeInfo): String =
        node.text?.toString() ?: node.contentDescription?.toString() ?: ""

    private fun collectMatches(
        node: AccessibilityNodeInfo,
        keywords: List<String>,
        exclude: String?,
        out: MutableList<AccessibilityNodeInfo>
    ) {
        try {
            val label = nodeLabel(node).lowercase()
            if (label.isNotBlank()) {
                val matches = keywords.any { label.contains(it) } && (exclude == null || !label.contains(exclude))
                if (matches && (node.isClickable || node.isCheckable)) {
                    out.add(node)
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                collectMatches(child, keywords, exclude, out)
            }
        } catch (e: Exception) {
            Log.w(TAG, "collectMatches exception", e)
        }
    }

    private fun collectByResourceId(
        node: AccessibilityNodeInfo,
        needle: String,
        out: MutableList<AccessibilityNodeInfo>
    ) {
        try {
            val id = node.viewIdResourceName?.lowercase() ?: ""
            if (id.contains(needle)) out.add(node)
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                collectByResourceId(child, needle, out)
            }
        } catch (e: Exception) {
            Log.w(TAG, "collectByResourceId exception", e)
        }
    }

    // ---------------------------------------------------------------
    // WhatsApp Clean Automation (Fixed: Immediately stops, never clicks mic)
    // ---------------------------------------------------------------

    /**
     * Monitors the screen after a WhatsApp deep-link is launched and automatically taps the Send button
     * (content-desc="Send" or id="send" or send icon) for hands-free message delivery.
     * Stops polling immediately after clicking to avoid clicking the microphone icon.
     */
    fun scheduleWhatsAppAutoSend() {
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.postDelayed(object : Runnable {
            var attempts = 0
            override fun run() {
                val root = rootInActiveWindow
                if (root != null) {
                    val sendNode = findWhatsAppSendButton(root)
                    if (sendNode != null) {
                        tapNodeOrParent(sendNode)
                        Log.d(TAG, "Successfully tapped WhatsApp send button on attempt $attempts. Disarming.")
                        return
                    }
                }

                attempts++
                if (attempts < 20) {
                    mainHandler.postDelayed(this, 140)
                }
            }
        }, 160)
    }

    private fun findWhatsAppSendButton(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        val text = node.text?.toString()?.lowercase() ?: ""
        val viewId = node.viewIdResourceName?.lowercase() ?: ""

        if (desc == "send" || desc == "send message" || text == "send" || viewId.endsWith(":id/send")) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findWhatsAppSendButton(child)
            if (result != null) return result
        }
        return null
    }

    fun scheduleWhatsAppCallAutoTap(callType: String) {
        val isVideo = callType.lowercase().contains("video")
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.postDelayed(object : Runnable {
            var attempts = 0
            var callButtonTapped = false

            override fun run() {
                val root = rootInActiveWindow
                if (root != null) {
                    if (!callButtonTapped) {
                        val callNode = findWhatsAppCallButton(root, isVideo)
                        if (callNode != null) {
                            val success = tapDirectOrImmediateClickable(callNode)
                            if (success) {
                                callButtonTapped = true
                                Log.d(TAG, "Tapped WhatsApp call button, watching for confirmation dialog...")
                            }
                        }
                    } else {
                        val confirmNode = findWhatsAppCallConfirmButton(root)
                        if (confirmNode != null) {
                            tapNodeOrParent(confirmNode)
                            Log.d(TAG, "Tapped WhatsApp Call confirmation dialog button!")
                            return
                        }
                    }
                }

                attempts++
                if (attempts < 22) {
                    mainHandler.postDelayed(this, 160)
                }
            }
        }, 180)
    }

    private fun tapDirectOrImmediateClickable(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable) {
            val ok = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            if (ok) return true
        }
        val parent = node.parent
        if (parent != null && parent.isClickable) {
            val parentId = parent.viewIdResourceName?.lowercase() ?: ""
            if (!parentId.contains("header") && !parentId.contains("action_bar") && !parentId.contains("toolbar")) {
                val ok = parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (ok) return true
            }
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() > 0 && bounds.height() > 0) {
            return tapAtAbsoluteCoordinates(bounds.centerX().toFloat(), bounds.centerY().toFloat())
        }
        return false
    }

    private fun findWhatsAppCallConfirmButton(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val text = node.text?.toString()?.trim()?.lowercase() ?: ""
        val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
        val viewId = node.viewIdResourceName?.lowercase() ?: ""

        if (viewId.endsWith(":id/button1") ||
            text == "call" || text == "video call" || text == "start call" || text == "कॉल करें" || text == "कॉल" ||
            desc == "call" || desc == "video call" || desc == "start call") {
            if (node.isClickable || node.parent?.isClickable == true) {
                return node
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val res = findWhatsAppCallConfirmButton(child)
            if (res != null) return res
        }
        return null
    }

    private fun findWhatsAppCallButton(node: AccessibilityNodeInfo, isVideo: Boolean): AccessibilityNodeInfo? {
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        val viewId = node.viewIdResourceName?.lowercase() ?: ""

        if (desc.contains("profile") || desc.contains("photo") || desc.contains("picture") ||
            desc.contains("avatar") || desc.contains("header") || desc.contains("navigate up") ||
            desc.contains("back") || viewId.contains("picture") || viewId.contains("avatar")) {
            return null
        }

        val isTarget = if (isVideo) {
            (desc.contains("video call") || viewId.endsWith(":id/video_call") || viewId.endsWith(":id/menuitem_video_call")) &&
                    !desc.contains("voice")
        } else {
            (desc == "voice call" || desc == "call" || desc.startsWith("voice call") ||
                    viewId.endsWith(":id/voice_call") || viewId.endsWith(":id/menuitem_call")) &&
                    !desc.contains("video")
        }

        if (isTarget && (node.isClickable || node.parent?.isClickable == true)) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findWhatsAppCallButton(child, isVideo)
            if (result != null) return result
        }
        return null
    }

    private fun tapNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable) {
                val ok = current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (ok) return true
            }
            current = current.parent
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() > 0 && bounds.height() > 0) {
            return tapAtAbsoluteCoordinates(bounds.centerX().toFloat(), bounds.centerY().toFloat())
        }
        return false
    }

    fun tapAtPercentage(xPercent: Float, yPercent: Float): Boolean {
        val dm = resources.displayMetrics
        val x = (xPercent / 100f) * dm.widthPixels
        val y = (yPercent / 100f) * dm.heightPixels
        clickAt(x, y)
        return true
    }

    fun tapAtAbsoluteCoordinates(x: Float, y: Float): Boolean {
        clickAt(x, y)
        return true
    }

    fun clickNodeWithText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        return clickFirstMatchingText(root, text)
    }

    fun typeText(textToType: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.isEditable) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToType)
            }
            return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }
        return false
    }

    fun getAppRootNode(): AccessibilityNodeInfo? {
        return AccessibilityWindowSelector.selectBestRootNode(this)
    }

    fun getActiveRootNode(): AccessibilityNodeInfo? {
        return AccessibilityWindowSelector.selectBestRootNode(this)
    }

    fun performClickAtRect(rect: Rect, label: String = "TAP"): Boolean {
        if (rect.width() <= 0 || rect.height() <= 0) return false
        val cx = rect.exactCenterX()
        val cy = rect.exactCenterY()
        Log.i(TAG, "Tapping element at center ($cx, $cy) [bounds: $rect]")
        clickAt(cx, cy, label, rect)
        return true
    }

    fun performSmartScroll(direction: String, distance: String = "small"): Boolean {
        val dm = resources.displayMetrics
        val width = dm.widthPixels.toFloat()
        val height = dm.heightPixels.toFloat()

        // Calculate delta based on distance:
        // "small" = gentle line-by-line scroll (~18% of screen height, moving 1-2 rows at a time with 0 fling)
        // "medium" = ~30% of screen height
        // "large" = ~45% of screen height
        val deltaY = when (distance.lowercase()) {
            "small" -> height * 0.18f
            "large" -> height * 0.45f
            else -> height * 0.28f
        }
        val durationMs = when (distance.lowercase()) {
            "small" -> 250L  // Crisp controlled drag with minimal overshoot
            "large" -> 180L
            else -> 220L
        }

        val (startX, startY, endX, endY) = when (direction.lowercase()) {
            "down" -> listOf(width * 0.5f, height * 0.58f, width * 0.5f, height * 0.58f - deltaY)
            "up" -> listOf(width * 0.5f, height * 0.42f, width * 0.5f, height * 0.42f + deltaY)
            "left" -> listOf(width * 0.75f, height * 0.5f, width * 0.25f, height * 0.5f)
            "right" -> listOf(width * 0.25f, height * 0.5f, width * 0.75f, height * 0.5f)
            else -> listOf(width * 0.5f, height * 0.58f, width * 0.5f, height * 0.58f - deltaY)
        }

        notifyCursorSwipe(startX, startY, endX, endY, "SCROLL ${direction.uppercase(Locale.ROOT)}")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                recordSelfAction()
                val path = Path().apply {
                    moveTo(startX, startY)
                    lineTo(endX, endY)
                }
                val gesture = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
                    .build()
                val dispatched = dispatchGesture(gesture, null, null)
                Log.i(TAG, "Dispatched scroll $direction gesture (distance=$distance, deltaY=$deltaY, duration=${durationMs}ms): $dispatched")
                return dispatched
            } catch (e: Exception) {
                Log.e(TAG, "Scroll gesture failed: ${e.message}")
            }
        }
        return false
    }

    private fun findNodeCoveringRect(root: AccessibilityNodeInfo, targetRect: Rect): AccessibilityNodeInfo? {
        val temp = Rect()
        fun search(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            node.getBoundsInScreen(temp)
            if (Rect.intersects(temp, targetRect)) {
                for (i in (node.childCount - 1) downTo 0) {
                    val child = node.getChild(i) ?: continue
                    val deep = search(child)
                    if (deep != null) return deep
                }
                return node
            }
            return null
        }
        return search(root)
    }

    private fun findNodeWithInputFocus(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isFocused) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val res = findNodeWithInputFocus(child)
            if (res != null) return res
        }
        return null
    }

    private fun isNodeInputCapable(node: AccessibilityNodeInfo): Boolean {
        val hasTextAction = node.actionList.any {
            it.id == AccessibilityNodeInfo.ACTION_SET_TEXT || it.id == AccessibilityNodeInfo.ACTION_PASTE
        }
        return node.isEditable ||
            hasTextAction ||
            node.className?.toString()?.contains("EditText", ignoreCase = true) == true
    }

    private fun collectEditableNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val out = mutableListOf<AccessibilityNodeInfo>()
        fun dfs(node: AccessibilityNodeInfo) {
            if (isNodeInputCapable(node)) {
                val r = Rect()
                node.getBoundsInScreen(r)
                if (r.width() > 4 && r.height() > 4) {
                    out.add(node)
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                dfs(child)
            }
        }
        dfs(root)
        return out
    }

    private fun findBestEditableNearRect(root: AccessibilityNodeInfo, targetRect: Rect): AccessibilityNodeInfo? {
        val nodeAtRect = findNodeCoveringRect(root, targetRect)
        var curr = nodeAtRect
        while (curr != null) {
            if (isNodeInputCapable(curr)) return curr
            curr = curr.parent
        }

        val editables = collectEditableNodes(root)
        if (editables.isEmpty()) return nodeAtRect

        val tx = targetRect.exactCenterX()
        val ty = targetRect.exactCenterY()
        val boundsTemp = Rect()
        val intersecting = editables.firstOrNull { node ->
            node.getBoundsInScreen(boundsTemp)
            Rect.intersects(boundsTemp, targetRect) || boundsTemp.contains(tx.toInt(), ty.toInt())
        }
        if (intersecting != null) return intersecting

        return editables.minByOrNull { node ->
            node.getBoundsInScreen(boundsTemp)
            hypot((boundsTemp.exactCenterX() - tx).toDouble(), (boundsTemp.exactCenterY() - ty).toDouble())
        }
    }

    private fun setClipboardTextSync(text: String): ClipData? {
        var previousClip: ClipData? = null
        val latch = CountDownLatch(1)
        val applyClip = {
            try {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                previousClip = try {
                    cm?.primaryClip
                } catch (_: Exception) {
                    null
                }
                cm?.setPrimaryClip(ClipData.newPlainText("heading_automation_input", text))
            } catch (e: Exception) {
                Log.w(TAG, "Clipboard copy failed: ${e.message}")
            } finally {
                latch.countDown()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            applyClip()
        } else {
            handler.post { applyClip() }
            latch.await(600, TimeUnit.MILLISECONDS)
        }
        return previousClip
    }

    private fun restoreClipboardDelayed(previousClip: ClipData?) {
        handler.postDelayed({
            try {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return@postDelayed
                if (previousClip != null) {
                    cm.setPrimaryClip(previousClip)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    cm.clearPrimaryClip()
                } else {
                    cm.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            } catch (_: Exception) {
            }
        }, 700L)
    }

    private fun verifyNodeHasText(node: AccessibilityNodeInfo?, expected: String): Boolean {
        if (node == null) return false
        try {
            node.refresh()
        } catch (_: Exception) {
        }
        val actual = node.text?.toString()?.trim().orEmpty()
        val want = expected.trim()
        if (want.isEmpty()) return actual.isEmpty()
        return actual == want || actual.contains(want, ignoreCase = false)
    }

    fun smartTypeText(
        textToType: String,
        targetRect: Rect? = null,
        submit: Boolean = false,
        clearFirst: Boolean = false
    ): Boolean = smartTypeTextDetailed(textToType, targetRect, submit, clearFirst).success

    fun smartTypeTextDetailed(
        textToType: String,
        targetRect: Rect? = null,
        submit: Boolean = false,
        clearFirst: Boolean = false
    ): TextInputOutcome {
        Log.i(TAG, "smartTypeTextDetailed starting len=${textToType.length}, targetRect=$targetRect, submit=$submit, clearFirst=$clearFirst")

        // Step 1: Resolve/focus input field immediately, tapping target only when needed
        if (targetRect != null && targetRect.width() > 0 && targetRect.height() > 0) {
            val rootBeforeFocus = getAppRootNode()
            val directHit = rootBeforeFocus?.let { findBestEditableNearRect(it, targetRect) ?: findNodeCoveringRect(it, targetRect) }
            if (directHit != null && AccessibilityCommandBridge.isSecureOrSensitiveNode(directHit)) {
                val blockedBounds = Rect().also { directHit.getBoundsInScreen(it) }
                    .takeIf { it.width() > 0 && it.height() > 0 } ?: targetRect
                notifyCursorBlocked(blockedBounds.exactCenterX(), blockedBounds.exactCenterY(), "BLOCKED", blockedBounds)
                return TextInputOutcome(
                    success = false,
                    failureCode = "BLOCKED_SECURE_FIELD",
                    message = "Refused text entry: password, PIN, OTP, and payment fields are never filled automatically.",
                    fieldLabel = AccessibilityCommandBridge.describeNodeLabel(directHit),
                    isEditable = false
                )
            }
            val alreadyFocused = directHit?.isFocused == true
            if (!alreadyFocused) {
                val baselineEvent = lastUiEventTimestampMs
                performClickAtRect(targetRect, "FOCUS")
                if (directHit != null) {
                    runCatching {
                        directHit.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        directHit.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    }
                }
                val waitDeadline = System.currentTimeMillis() + 150L
                while (System.currentTimeMillis() < waitDeadline) {
                    Thread.sleep(30)
                    if (lastUiEventTimestampMs > baselineEvent || directHit?.isFocused == true) {
                        break
                    }
                }
            }
        }

        // Step 2: Re-resolve the live application window & editable node AFTER focus tap
        val appRoot = getAppRootNode() ?: getActiveRootNode()
            ?: return TextInputOutcome(false, "NO_ACTIVE_WINDOW", "No accessible application window is currently available.")
        var candidateNode: AccessibilityNodeInfo?

        val liveFocused = appRoot.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (targetRect != null && targetRect.width() > 0) {
            val rectEditable = findBestEditableNearRect(appRoot, targetRect)
            candidateNode = when {
                rectEditable != null && isNodeInputCapable(rectEditable) -> rectEditable
                liveFocused != null && isNodeInputCapable(liveFocused) -> liveFocused
                else -> rectEditable ?: liveFocused
            }
        } else {
            candidateNode = when {
                liveFocused != null && isNodeInputCapable(liveFocused) -> liveFocused
                else -> findNodeWithInputFocus(appRoot)?.takeIf { isNodeInputCapable(it) }
                    ?: findFirstEditableNode(appRoot)
            }
        }

        if (candidateNode == null && targetRect == null) {
            return TextInputOutcome(
                success = false,
                failureCode = "NO_EDITABLE_FIELD",
                message = "No editable or focused text field was detected in the active window.",
                isEditable = false
            )
        }

        val fieldLabel = AccessibilityCommandBridge.describeNodeLabel(candidateNode)
        if (candidateNode != null && AccessibilityCommandBridge.isSecureOrSensitiveNode(candidateNode)) {
            val blockedBounds = Rect().also { candidateNode.getBoundsInScreen(it) }
                .takeIf { it.width() > 0 && it.height() > 0 } ?: targetRect
            if (blockedBounds != null) {
                notifyCursorBlocked(blockedBounds.exactCenterX(), blockedBounds.exactCenterY(), "BLOCKED", blockedBounds)
            }
            return TextInputOutcome(
                success = false,
                failureCode = "BLOCKED_SECURE_FIELD",
                message = "Refused text entry: password, PIN, OTP, and payment fields are never automated.",
                fieldLabel = fieldLabel,
                isEditable = false
            )
        }
        if (candidateNode != null && !candidateNode.isEnabled) {
            return TextInputOutcome(
                success = false,
                failureCode = "FIELD_DISABLED",
                message = "Target field '$fieldLabel' is disabled and cannot accept input.",
                fieldLabel = fieldLabel,
                isEditable = false
            )
        }
        val editableCapable = candidateNode?.let { isNodeInputCapable(it) } ?: false
        if (candidateNode != null && !editableCapable && targetRect == null) {
            return TextInputOutcome(
                success = false,
                failureCode = "NOT_EDITABLE",
                message = "Focused node '$fieldLabel' is read-only and does not accept text input.",
                fieldLabel = fieldLabel,
                isEditable = false
            )
        }

        // Compute live screen rect for the Automation Cursor typing highlight
        val liveRect = Rect()
        if (candidateNode != null) {
            candidateNode.getBoundsInScreen(liveRect)
            if (!candidateNode.isFocused) {
                runCatching {
                    candidateNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    candidateNode.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
                }
                Thread.sleep(25)
            }
        } else if (targetRect != null) {
            liveRect.set(targetRect)
        }
        if (liveRect.width() > 0 && liveRect.height() > 0) {
            notifyCursorTyping(liveRect.exactCenterX(), liveRect.exactCenterY(), "TYPING", liveRect)
        }

        if (clearFirst && candidateNode != null) {
            runCatching {
                val clearArgs = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
                }
                candidateNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, clearArgs)
                Thread.sleep(20)
            }
        }

        var textSetSuccessfully = false
        var methodUsed = ""
        var readBackVerified = false

        // Step 3: Tier 1 - ACTION_SET_TEXT + read-back verification (never bypass password checks)
        if (candidateNode != null && !AccessibilityCommandBridge.isSecureOrSensitiveNode(candidateNode)) {
            try {
                val beforeText = candidateNode.text?.toString()?.trim().orEmpty()
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToType)
                }
                val setRes = candidateNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                if (setRes) {
                    Thread.sleep(25)
                    var verified = verifyNodeHasText(candidateNode, textToType)
                    if (!verified) {
                        Thread.sleep(30)
                        verified = verifyNodeHasText(candidateNode, textToType)
                    }
                    if (verified || beforeText != candidateNode.text?.toString()?.trim().orEmpty()) {
                        textSetSuccessfully = true
                        readBackVerified = verified
                        methodUsed = "ACTION_SET_TEXT"
                        Log.i(TAG, "ACTION_SET_TEXT verified for '$textToType' (verified=$verified)")
                    } else {
                        Log.w(TAG, "ACTION_SET_TEXT returned true but node text stayed unchanged; falling back to Clipboard Paste")
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "ACTION_SET_TEXT exception: ${e.message}")
            }
        }

        // Step 4: Tier 2 - Put text onto Clipboard FIRST, then ACTION_PASTE
        var usedTempClipboard = false
        var previousClip: ClipData? = null
        val candidateIsSafe = candidateNode == null || !AccessibilityCommandBridge.isSecureOrSensitiveNode(candidateNode)
        if (!textSetSuccessfully && candidateIsSafe) {
            previousClip = setClipboardTextSync(textToType)
            usedTempClipboard = true
            Thread.sleep(25)
            try {
                var pasteRes = candidateNode?.performAction(AccessibilityNodeInfo.ACTION_PASTE) == true
                if (!pasteRes && candidateNode != null) {
                    pasteRes = candidateNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_PASTE.id)
                }

                if (!pasteRes) {
                    val freshRoot = getAppRootNode() ?: getActiveRootNode()
                    val focused = freshRoot?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                        ?: freshRoot?.let { findNodeWithInputFocus(it) }
                    if (focused != null && focused != candidateNode && !AccessibilityCommandBridge.isSecureOrSensitiveNode(focused)) {
                        pasteRes = focused.performAction(AccessibilityNodeInfo.ACTION_PASTE) ||
                            focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_PASTE.id)
                        if (pasteRes) candidateNode = focused
                    }
                }

                if (pasteRes) {
                    Thread.sleep(35)
                    textSetSuccessfully = true
                    readBackVerified = verifyNodeHasText(candidateNode, textToType)
                    methodUsed = "CLIPBOARD_PASTE"
                    Log.i(TAG, "Clipboard + ACTION_PASTE succeeded for '$textToType'")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Clipboard paste exception: ${e.message}")
            }
        }

        // Step 5: Tier 3 - Keyboard / IME clipboard suggestion chip across all windows
        if (!textSetSuccessfully && candidateIsSafe) {
            try {
                val chipNode = findClipboardSuggestionChipAcrossWindows(textToType)
                if (chipNode != null) {
                    val chipRect = Rect()
                    chipNode.getBoundsInScreen(chipRect)
                    if (chipRect.width() > 0 && chipRect.height() > 0) {
                        notifyCursorTap(chipRect.exactCenterX(), chipRect.exactCenterY(), "PASTE CHIP", chipRect)
                    }
                    Log.i(TAG, "Found keyboard clipboard chip. Clicking to paste...")
                    if (clickNodeAndTap(chipNode)) {
                        textSetSuccessfully = true
                        methodUsed = "IME_CLIPBOARD_CHIP"
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Keyboard chip check error: ${e.message}")
            }
        }

        // Step 6: Tier 4 - Long-press target input rect to trigger native floating Paste popup
        val fallbackRect = liveRect.takeIf { it.width() > 0 && it.height() > 0 } ?: targetRect
        if (!textSetSuccessfully && candidateIsSafe && fallbackRect != null && fallbackRect.width() > 0) {
            Log.i(TAG, "Attempting long-press gesture on $fallbackRect to trigger floating Paste menu...")
            if (performLongPressAndPaste(fallbackRect)) {
                textSetSuccessfully = true
                methodUsed = "LONG_PRESS_PASTE"
            }
        }

        if (usedTempClipboard) {
            restoreClipboardDelayed(previousClip)
        }

        Log.i(TAG, "smartTypeTextDetailed overall outcome: success=$textSetSuccessfully method=$methodUsed for '${fieldLabel.ifBlank { "field" }}'")

        // Step 7: Submit if requested and text landed
        if (submit && textSetSuccessfully) {
            var submittedViaIme = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    submittedViaIme = candidateNode?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) == true
                } catch (e: Exception) {
                    Log.d(TAG, "IME_ENTER action error: ${e.message}")
                }
            }

            if (!submittedViaIme) {
                handler.postDelayed({
                    val rootNow = getAppRootNode() ?: getActiveRootNode() ?: return@postDelayed
                    val submitNode = findSearchOrSubmitButton(rootNow)
                    if (submitNode != null) {
                        val sRect = Rect()
                        submitNode.getBoundsInScreen(sRect)
                        if (sRect.width() > 0 && sRect.height() > 0) {
                            notifyCursorTap(sRect.exactCenterX(), sRect.exactCenterY(), "SUBMIT", sRect)
                        }
                        clickNodeAndTap(submitNode)
                    }
                }, 110)
            }
        }

        return if (textSetSuccessfully) {
            TextInputOutcome(
                success = true,
                failureCode = "",
                message = "Entered text into '${fieldLabel.ifBlank { "editable field" }}' via $methodUsed.",
                fieldLabel = fieldLabel,
                isEditable = true,
                methodUsed = methodUsed,
                readBackVerified = readBackVerified
            )
        } else {
            TextInputOutcome(
                success = false,
                failureCode = "APP_BLOCKED_INPUT",
                message = "Target application blocked accessibility text input on '${fieldLabel.ifBlank { "input control" }}'.",
                fieldLabel = fieldLabel,
                isEditable = editableCapable,
                methodUsed = methodUsed,
                readBackVerified = false
            )
        }
    }

    private fun findClipboardSuggestionChipAcrossWindows(textToType: String): AccessibilityNodeInfo? {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                for (window in windows) {
                    val root = window.root ?: continue
                    val found = findClipboardSuggestionChip(root, textToType)
                    if (found != null) return found
                }
            }
        } catch (_: Exception) {
        }
        val appRoot = getAppRootNode() ?: getActiveRootNode() ?: return null
        return findClipboardSuggestionChip(appRoot, textToType)
    }

    private fun performLongPressAndPaste(targetRect: Rect): Boolean {
        val clickX = targetRect.centerX().toFloat()
        val clickY = targetRect.centerY().toFloat()
        notifyCursorLongPress(clickX, clickY, "HOLD PASTE", targetRect)
        val path = Path().apply { moveTo(clickX, clickY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 520))
            .build()
        try {
            recordSelfAction()
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            Log.e(TAG, "Long-press gesture dispatch failed: ${e.message}")
            return false
        }

        // Poll quickly for native floating text selection toolbar instead of fixed 600ms sleep
        Thread.sleep(240)
        var pasteNode = findPasteButtonAcrossWindows()
        var waitLoops = 0
        while (pasteNode == null && waitLoops < 6) {
            Thread.sleep(60)
            pasteNode = findPasteButtonAcrossWindows()
            waitLoops++
        }
        if (pasteNode != null) {
            val pasteRect = Rect()
            pasteNode.getBoundsInScreen(pasteRect)
            if (pasteRect.width() > 0 && pasteRect.height() > 0) {
                notifyCursorTap(pasteRect.exactCenterX(), pasteRect.exactCenterY(), "PASTE", pasteRect)
            }
            Log.i(TAG, "Found native Paste popup menu item: ${pasteNode.text ?: pasteNode.contentDescription}")
            val clicked = clickNodeAndTap(pasteNode)
            Thread.sleep(90)
            return clicked
        }
        return false
    }

    private fun findPasteButtonAcrossWindows(): AccessibilityNodeInfo? {
        val pasteKeywords = listOf("paste", "चिपकाएं", "पेस्ट")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                for (window in windows) {
                    val root = window.root ?: continue
                    val found = searchNodeForKeywords(root, pasteKeywords)
                    if (found != null) return found
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Error inspecting windows for paste button: ${e.message}")
        }
        val appRoot = getAppRootNode() ?: getActiveRootNode() ?: return null
        return searchNodeForKeywords(appRoot, pasteKeywords)
    }

    private fun searchNodeForKeywords(node: AccessibilityNodeInfo, keywords: List<String>): AccessibilityNodeInfo? {
        val text = node.text?.toString()?.lowercase(Locale.ROOT) ?: ""
        val desc = node.contentDescription?.toString()?.lowercase(Locale.ROOT) ?: ""
        val vid = node.viewIdResourceName?.lowercase(Locale.ROOT) ?: ""

        for (kw in keywords) {
            if (text == kw || desc == kw || text.contains(kw) || desc.contains(kw) || vid.contains(kw)) {
                if (node.isClickable || node.parent?.isClickable == true) {
                    return if (node.isClickable) node else node.parent
                }
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = searchNodeForKeywords(child, keywords)
            if (found != null) return found
        }
        return null
    }

    private fun findClipboardSuggestionChip(node: AccessibilityNodeInfo, textToType: String): AccessibilityNodeInfo? {
        val snippet = textToType.take(12).lowercase(Locale.ROOT)
        val text = node.text?.toString()?.lowercase(Locale.ROOT) ?: ""
        val desc = node.contentDescription?.toString()?.lowercase(Locale.ROOT) ?: ""
        val vid = node.viewIdResourceName?.lowercase(Locale.ROOT) ?: ""

        if (vid.contains("clipboard") || vid.contains("suggestion") ||
            (snippet.length >= 4 && (text.contains(snippet) || desc.contains(snippet)))) {
            if (node.isClickable || node.parent?.isClickable == true) {
                return if (node.isClickable) node else node.parent
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findClipboardSuggestionChip(child, textToType)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val editables = collectEditableNodes(node)
        val nonUrl = editables.firstOrNull {
            val vid = it.viewIdResourceName?.lowercase(Locale.ROOT).orEmpty()
            !vid.contains("url_bar") && !vid.contains("omnibox")
        }
        return nonUrl ?: editables.firstOrNull()
    }

    private fun findSearchOrSubmitButton(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        val text = node.text?.toString()?.lowercase() ?: ""
        val vid = node.viewIdResourceName?.lowercase() ?: ""

        val isMatch = desc.contains("search") || desc.contains("submit") || desc.contains("go") ||
                      desc.contains("generate") || desc.contains("create") || desc.contains("send") ||
                      text == "search" || text == "go" || text == "generate" || text == "create" ||
                      text == "submit" || text == "send" ||
                      vid.contains("search_button") || vid.contains("search_go_btn") || vid.contains("send_button")

        if (isMatch) {
            if (node.isClickable || node.parent?.isClickable == true) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findSearchOrSubmitButton(child)
            if (found != null) return found
        }
        return null
    }

    /**
     * Handles system navigation plus accessibility-backed keyboard navigation.
     * This is not arbitrary hardware-key injection: it only uses actions Android exposes.
     */
    fun performSystemGesture(gesture: String): Boolean {
        return when (gesture.trim().lowercase()) {
            "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "back", "escape", "esc" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "recents", "recent apps" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            "notifications", "notification shade" -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            "enter", "return", "done", "submit" -> performImeEnterOrSubmit()
            "tab", "next" -> moveInputFocus(View.FOCUS_FORWARD)
            "shift+tab", "shift_tab", "previous" -> moveInputFocus(View.FOCUS_BACKWARD)
            "up", "arrow_up" -> moveInputFocus(View.FOCUS_UP)
            "down", "arrow_down" -> moveInputFocus(View.FOCUS_DOWN)
            "left", "arrow_left" -> moveInputFocus(View.FOCUS_LEFT)
            "right", "arrow_right" -> moveInputFocus(View.FOCUS_RIGHT)
            else -> false
        }
    }

    private fun moveInputFocus(direction: Int): Boolean {
        val root = getAppRootNode() ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findNodeWithInputFocus(root)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?: return false
        val next = try { focused.focusSearch(direction) } catch (_: Exception) { null } ?: return false
        return try {
            val inputFocused = next.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            if (inputFocused) true else next.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        } catch (_: Exception) {
            false
        }
    }

    private fun performImeEnterOrSubmit(): Boolean {
        val root = getAppRootNode() ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findNodeWithInputFocus(root)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && focused != null) {
            try {
                if (focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) return true
            } catch (_: Exception) {
                Log.w(TAG, "IME_ENTER action was not available for the focused control")
            }
        }
        // Fallback is limited to a visible, accessibility-labelled submit/search control.
        val submit = findSearchOrSubmitButton(root) ?: return false
        return clickNodeAndTap(submit)
    }

    fun dispatchCoordinateTap(x: Float, y: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        notifyCursorTap(x, y, "TAP")
        return try {
            recordSelfAction()
            val path = Path().apply { moveTo(x, y) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 32))
                .build()
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Coordinate tap failed: ${e.message}")
            false
        }
    }

    fun dispatchLongPress(x: Float, y: Float, durationMs: Long = 520L): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        notifyCursorLongPress(x, y, "HOLD")
        return try {
            recordSelfAction()
            val safeDuration = durationMs.coerceIn(450L, 2500L)
            val path = Path().apply { moveTo(x, y) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, safeDuration))
                .build()
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Long press gesture failed: ${e.message}")
            false
        }
    }

    suspend fun dispatchTapSuspended(x: Float, y: Float, timeoutMs: Long = 1000L): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        notifyCursorTap(x, y, "TAP")
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 32L))
            .build()
        return dispatchGestureSuspended(gesture, timeoutMs)
    }

    suspend fun dispatchLongPressSuspended(
        x: Float,
        y: Float,
        durationMs: Long = 700L,
        timeoutMs: Long = 2200L
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        notifyCursorLongPress(x, y, "HOLD")
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(450L, 2500L)))
            .build()
        return dispatchGestureSuspended(gesture, timeoutMs)
    }

    suspend fun dispatchSwipeSuspended(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 500L,
        timeoutMs: Long = 2200L
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        notifyCursorSwipe(startX, startY, endX, endY, "DRAG")
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(120L, 2000L)))
            .build()
        return dispatchGestureSuspended(gesture, timeoutMs)
    }

    private suspend fun dispatchGestureSuspended(
        gesture: GestureDescription,
        timeoutMs: Long
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        recordSelfAction()
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Boolean> { cont ->
                pendingGestureContinuations.add(cont)
                cont.invokeOnCancellation { pendingGestureContinuations.remove(cont) }
                val callback = object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        pendingGestureContinuations.remove(cont)
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        pendingGestureContinuations.remove(cont)
                        if (cont.isActive) cont.resume(false)
                    }
                }
                val accepted = try {
                    dispatchGesture(gesture, callback, handler)
                } catch (e: Exception) {
                    Log.w(TAG, "Suspend gesture dispatch failed: ${e.message}")
                    false
                }
                if (!accepted) {
                    pendingGestureContinuations.remove(cont)
                    if (cont.isActive) cont.resume(false)
                }
            }
        } ?: false
    }

    fun cancelAllPendingActions() {
        isWaitingForWhatsAppSend = false
        pendingWhatsAppMessage = null
        isWaitingForWhatsAppCall = false
        isWaitingForYouTubePlay = false
        isWaitingForYouTubeSubscribe = false
        isWaitingForYouTubeFullscreen = false
        isWaitingForWhatsAppDelete = false
        handler.removeCallbacksAndMessages(null)
        val snapshot = synchronized(pendingGestureContinuations) {
            pendingGestureContinuations.toList()
        }
        snapshot.forEach { cont ->
            if (cont.isActive) {
                cont.resume(false)
            }
        }
        pendingGestureContinuations.clear()
        Log.i(TAG, "Cancelled all pending accessibility timers and gesture waits.")
    }

    /**
     * Finds the best matching node by text, contentDescription, or descendant label borrowing
     * (when a clickable container owns no direct text but wraps descriptive TextViews).
     */
    fun findNodeByTextOrDesc(root: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (root == null || query.isBlank()) return null
        val needle = query.trim().lowercase(Locale.ROOT)
        fun collectDescendantText(node: AccessibilityNodeInfo, depth: Int = 0): String {
            if (depth > 3 || node.isPassword) return ""
            val sb = StringBuilder()
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                if (c.isPassword) continue
                val t = c.text?.toString()?.trim().orEmpty()
                val d = c.contentDescription?.toString()?.trim().orEmpty()
                if (t.isNotEmpty()) sb.append(t).append(' ')
                if (d.isNotEmpty()) sb.append(d).append(' ')
                if (c.childCount > 0) sb.append(collectDescendantText(c, depth + 1)).append(' ')
            }
            return sb.toString().trim()
        }

        fun dfs(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (!node.isPassword) {
                val ownLabel = (node.text?.toString() ?: node.contentDescription?.toString() ?: "").trim()
                val borrowedLabel = if (ownLabel.isEmpty() && node.isClickable) collectDescendantText(node) else ""
                val effective = ownLabel.ifEmpty { borrowedLabel }.lowercase(Locale.ROOT)
                if (effective.isNotEmpty() && effective.contains(needle)) {
                    return node
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val found = dfs(child)
                if (found != null) return found
            }
            return null
        }
        return dfs(root)
    }

    fun currentForegroundPackage(): String? {
        return try {
            AccessibilityWindowSelector.selectBestRootNode(this)?.packageName?.toString()
                ?: rootInActiveWindow?.packageName?.toString()
        } catch (_: Exception) {
            null
        }
    }
}
