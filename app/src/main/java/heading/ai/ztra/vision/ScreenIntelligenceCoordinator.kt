package heading.ai.ztra.vision

import heading.ai.ztra.automation.accessibility.HeadingAccessibilityService
import heading.ai.ztra.automation.safety.OtpTracker
import heading.ai.ztra.automation.safety.PiiRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class ScreenIntelligenceSnapshot(
    val timestampMs: Long = 0L,
    val mediaProjectionActive: Boolean = false,
    val accessibilityActive: Boolean = false,
    val foregroundPackage: String = "",
    val screenTitle: String = "",
    val tierUsed: PerceptionTier = PerceptionTier.TIER_1_ACCESSIBILITY,
    val accessibleElementCount: Int = 0,
    val ocrBlockCount: Int = 0,
    val summaryText: String = "No active screen capture session.",
    val ocrTextPreview: String = "",
    val suggestedFollowUps: List<String> = emptyList()
)

/**
 * Coordinates consented Screen Vision (MediaProjection + Accessibility + On-Device OCR).
 * Never runs pixel capture or claims visibility without an active MediaProjection session,
 * never persists screenshots or raw OCR images to disk, and enforces PiiRedactor + OtpTracker.
 */
class ScreenIntelligenceCoordinator(
    private val screenCaptureManager: ScreenCaptureManager = ScreenCaptureManager.getInstance(),
    private val groundingEngine: UiGroundingEngine = UiGroundingEngine(),
    private val ocrEngine: ScreenOcrEngine = ScreenOcrEngine(),
    private val perceptionHierarchy: PerceptionHierarchy = PerceptionHierarchy(groundingEngine)
) {
    companion object {
        @Volatile
        private var instance: ScreenIntelligenceCoordinator? = null

        fun getInstance(): ScreenIntelligenceCoordinator {
            return instance ?: synchronized(this) {
                instance ?: ScreenIntelligenceCoordinator().also { instance = it }
            }
        }
    }

    private val _latestSnapshot = MutableStateFlow(ScreenIntelligenceSnapshot())
    val latestSnapshot: StateFlow<ScreenIntelligenceSnapshot> = _latestSnapshot.asStateFlow()

    suspend fun inspectCurrentContext(runOcrIfSharing: Boolean = true): ScreenIntelligenceSnapshot = withContext(Dispatchers.IO) {
        val isSharing = screenCaptureManager.isScreenShareActive()
        val a11yService = HeadingAccessibilityService.instance
        val a11yActive = a11yService != null

        val root = a11yService?.getActiveRootNode()
        val elements = if (root != null) groundingEngine.scanScreen(root) else emptyList()
        val (pkg, title) = groundingEngine.extractScreenContext(root, elements)

        var ocrBlocks: List<OcrTextBlock> = emptyList()
        var ocrFullText = ""
        if (isSharing && runOcrIfSharing) {
            val bitmapCopy = screenCaptureManager.copyLatestBitmapSafe()
            if (bitmapCopy != null) {
                try {
                    val ocr = ocrEngine.extractTextFromBitmap(bitmapCopy)
                    ocrBlocks = ocr.blocks
                    if (ocr.fullText.isNotBlank()) {
                        OtpTracker.observeScreenText(ocr.fullText)
                    }
                    ocrFullText = PiiRedactor.redact(ocr.fullText)
                } finally {
                    if (!bitmapCopy.isRecycled) {
                        bitmapCopy.recycle()
                    }
                }
            }
        }

        val tier = when {
            elements.isNotEmpty() -> PerceptionTier.TIER_1_ACCESSIBILITY
            isSharing && ocrBlocks.isNotEmpty() -> PerceptionTier.TIER_2_ON_DEVICE_OCR
            else -> PerceptionTier.TIER_4_USER_CONFIRMATION
        }

        val summary = PiiRedactor.redact(
            buildString {
                if (!isSharing && !a11yActive) {
                    append("No active screen awareness session. Start Screen Sharing or enable Accessibility Service to inspect context.")
                } else {
                    if (pkg.isNotBlank()) append("Foreground App: $pkg\n")
                    if (title.isNotBlank()) append("Screen Title: \"$title\"\n")
                    val treeValidLabel = groundingEngine.lastTreeValidation?.let { if (it.isValid) "valid" else it.reason } ?: "n/a"
                    append("Accessibility Nodes: ${elements.size} ($treeValidLabel) | On-Device OCR Lines: ${ocrBlocks.size}\n")
                    if (elements.isNotEmpty()) {
                        append(groundingEngine.formatElementsSummary(elements, root).take(1200))
                    } else if (ocrFullText.isNotBlank()) {
                        append("OCR Visible Text:\n").append(ocrFullText.take(1200))
                    }
                }
            }.trim()
        )

        val suggestions = buildFollowUpSuggestions(pkg, title, elements, ocrBlocks, isSharing)
        val snap = ScreenIntelligenceSnapshot(
            timestampMs = System.currentTimeMillis(),
            mediaProjectionActive = isSharing,
            accessibilityActive = a11yActive,
            foregroundPackage = pkg,
            screenTitle = PiiRedactor.redact(title),
            tierUsed = tier,
            accessibleElementCount = elements.size,
            ocrBlockCount = ocrBlocks.size,
            summaryText = summary,
            ocrTextPreview = PiiRedactor.redact(ocrFullText).take(600),
            suggestedFollowUps = suggestions
        )
        _latestSnapshot.value = snap
        snap
    }

    suspend fun resolveVisualTarget(
        targetName: String,
        isToggleIntent: Boolean = false,
        elementId: Int? = null
    ): GroundedTargetResult = withContext(Dispatchers.IO) {
        val a11yService = HeadingAccessibilityService.instance
        val root = a11yService?.getActiveRootNode()
        val elements = if (root != null) groundingEngine.scanScreen(root) else emptyList()

        val ocrBlocks = if (screenCaptureManager.isScreenShareActive()) {
            val bmp = screenCaptureManager.copyLatestBitmapSafe()
            if (bmp != null) {
                try {
                    val res = ocrEngine.extractTextFromBitmap(bmp)
                    if (res.fullText.isNotBlank()) OtpTracker.observeScreenText(res.fullText)
                    res.blocks
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            } else emptyList()
        } else {
            emptyList()
        }

        perceptionHierarchy.resolveTarget(
            targetName = targetName,
            accessibilityElements = elements,
            ocrBlocks = ocrBlocks,
            isToggleIntent = isToggleIntent,
            elementId = elementId
        )
    }

    private fun buildFollowUpSuggestions(
        pkg: String,
        title: String,
        elements: List<UiElementInfo>,
        ocrBlocks: List<OcrTextBlock>,
        isSharing: Boolean
    ): List<String> {
        val list = mutableListOf<String>()
        if (isSharing || elements.isNotEmpty()) {
            list.add("Summarize what's on screen")
        }
        if (ocrBlocks.isNotEmpty() || elements.any { it.text.length > 40 }) {
            list.add("Read visible text aloud")
        }
        if (pkg.contains("chrome", ignoreCase = true) || pkg.contains("browser", ignoreCase = true)) {
            list.add("Extract key links or form inputs")
        }
        if (title.isNotBlank()) {
            list.add("Inspect interactive controls in $title")
        }
        return list.distinct().take(4)
    }
}
