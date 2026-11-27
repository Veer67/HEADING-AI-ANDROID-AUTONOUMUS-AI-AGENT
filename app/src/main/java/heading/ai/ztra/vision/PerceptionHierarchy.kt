package heading.ai.ztra.vision

import android.graphics.Rect
import java.util.Locale
import kotlin.math.abs

enum class PerceptionTier(val tierNumber: Int, val label: String) {
    TIER_1_ACCESSIBILITY(1, "Accessibility Node Tree"),
    TIER_2_ON_DEVICE_OCR(2, "On-Device OCR (MediaProjection)"),
    TIER_3_STRUCTURAL_HEURISTIC(3, "Structural & Spatial Heuristic"),
    TIER_4_USER_CONFIRMATION(4, "Ambiguous — Ask User Confirmation")
}

data class GroundedTargetResult(
    val resolved: Boolean,
    val tierUsed: PerceptionTier,
    val label: String,
    val bounds: Rect?,
    val accessibilityElement: UiElementInfo? = null,
    val ocrBlock: OcrTextBlock? = null,
    val confidence: Float = 0f,
    val requiresUserConfirmation: Boolean = false,
    val reason: String
)

/**
 * 4-Tier Perception & Grounding Pipeline:
 * Tier 1 -> Verified AccessibilityNodeInfo tree
 * Tier 2 -> On-device ML Kit OCR text bounding boxes (when Accessibility lacks label or coverage)
 * Tier 3 -> Structural / spatial UI element heuristics (adjacent switches, spatial grid)
 * Tier 4 -> Ambiguity gate asking the user for clarification/confirmation instead of guessing
 */
class PerceptionHierarchy(
    private val groundingEngine: UiGroundingEngine = UiGroundingEngine()
) {
    fun resolveTarget(
        targetName: String,
        accessibilityElements: List<UiElementInfo>,
        ocrBlocks: List<OcrTextBlock>,
        isToggleIntent: Boolean = false,
        elementId: Int? = null,
        screenWidth: Int = 1080,
        screenHeight: Int = 2400
    ): GroundedTargetResult {
        val cleanQuery = targetName.trim()
        if (cleanQuery.isBlank()) {
            return GroundedTargetResult(
                resolved = false,
                tierUsed = PerceptionTier.TIER_4_USER_CONFIRMATION,
                label = "",
                bounds = null,
                requiresUserConfirmation = true,
                reason = "Target label is empty; ask user to clarify."
            )
        }

        // Tier 1: Exact / Direct Accessibility UI Tree
        val directA11yMatches = findAllAccessibilityMatches(accessibilityElements, cleanQuery)
        if (elementId != null) {
            val byId = accessibilityElements.firstOrNull { it.id == elementId }
            if (byId != null) {
                return GroundedTargetResult(
                    resolved = true,
                    tierUsed = PerceptionTier.TIER_1_ACCESSIBILITY,
                    label = byId.primaryLabel,
                    bounds = byId.bounds,
                    accessibilityElement = byId,
                    confidence = 0.99f,
                    reason = "Matched exact Accessibility node #$elementId"
                )
            }
        }

        if (!isToggleIntent && directA11yMatches.size == 1) {
            val match = directA11yMatches.first()
            return GroundedTargetResult(
                resolved = true,
                tierUsed = PerceptionTier.TIER_1_ACCESSIBILITY,
                label = match.primaryLabel,
                bounds = match.bounds,
                accessibilityElement = match,
                confidence = 0.95f,
                reason = "Unique Accessibility node match '${match.primaryLabel}'"
            )
        }

        // Tier 2: On-Device OCR fallback over consented MediaProjection frame
        val ocrMatches = findOcrMatches(ocrBlocks, cleanQuery)
        if (ocrMatches.size == 1) {
            val ocr = ocrMatches.first()
            return GroundedTargetResult(
                resolved = true,
                tierUsed = PerceptionTier.TIER_2_ON_DEVICE_OCR,
                label = ocr.text,
                bounds = ocr.bounds,
                ocrBlock = ocr,
                confidence = ocr.confidence,
                reason = "Resolved via Tier-2 on-device OCR text '${ocr.text}'"
            )
        }

        // Tier 3: Structural & Spatial Heuristics (toggles adjacent to labels, spatial zones, thumbnails)
        val structuralElement = groundingEngine.findTargetElement(
            elements = accessibilityElements,
            targetName = cleanQuery,
            isToggleIntent = isToggleIntent,
            elementId = elementId
        )
        if (structuralElement != null) {
            // Check ambiguity across multiple identical clickable siblings when not spatial/toggle
            if (!isToggleIntent && directA11yMatches.size > 2) {
                val distinctPositions = directA11yMatches.map {
                    groundingEngine.getSpatialPosition(it.bounds, screenWidth, screenHeight)
                }.distinct()
                if (distinctPositions.size > 1 && !hasSpatialQualifier(cleanQuery)) {
                    return GroundedTargetResult(
                        resolved = false,
                        tierUsed = PerceptionTier.TIER_4_USER_CONFIRMATION,
                        label = structuralElement.primaryLabel,
                        bounds = structuralElement.bounds,
                        accessibilityElement = structuralElement,
                        confidence = 0.45f,
                        requiresUserConfirmation = true,
                        reason = "Multiple matching targets found for '$cleanQuery' (${distinctPositions.joinToString(", ")}). Clarify position before tapping."
                    )
                }
            }
            return GroundedTargetResult(
                resolved = true,
                tierUsed = PerceptionTier.TIER_3_STRUCTURAL_HEURISTIC,
                label = structuralElement.primaryLabel,
                bounds = structuralElement.bounds,
                accessibilityElement = structuralElement,
                confidence = 0.82f,
                reason = "Resolved via Tier-3 structural/spatial heuristic '${structuralElement.primaryLabel}'"
            )
        }

        // Handle OCR ambiguous multi-match
        if (ocrMatches.size > 1) {
            val first = ocrMatches.first()
            return GroundedTargetResult(
                resolved = false,
                tierUsed = PerceptionTier.TIER_4_USER_CONFIRMATION,
                label = first.text,
                bounds = first.bounds,
                ocrBlock = first,
                confidence = 0.42f,
                requiresUserConfirmation = true,
                reason = "OCR found ${ocrMatches.size} occurrences of '$cleanQuery'. Ask user which one to select."
            )
        }

        // Tier 4: Cannot verify safely — require user guidance/confirmation
        return GroundedTargetResult(
            resolved = false,
            tierUsed = PerceptionTier.TIER_4_USER_CONFIRMATION,
            label = cleanQuery,
            bounds = null,
            confidence = 0f,
            requiresUserConfirmation = true,
            reason = "Target '$cleanQuery' not verified in Accessibility tree, OCR, or structural heuristics."
        )
    }

    private fun findAllAccessibilityMatches(
        elements: List<UiElementInfo>,
        query: String
    ): List<UiElementInfo> {
        val q = query.lowercase(Locale.ROOT)
        return elements.filter { el ->
            val t = el.text.lowercase(Locale.ROOT)
            val d = el.contentDescription.lowercase(Locale.ROOT)
            (t == q || d == q) && !el.isGenericContainer
        }
    }

    private fun findOcrMatches(
        blocks: List<OcrTextBlock>,
        query: String
    ): List<OcrTextBlock> {
        val q = query.lowercase(Locale.ROOT)
        val exact = blocks.filter { it.text.lowercase(Locale.ROOT) == q }
        if (exact.isNotEmpty()) return exact
        return blocks.filter {
            val t = it.text.lowercase(Locale.ROOT)
            q.length >= 3 && (t.contains(q) || (t.length >= 3 && q.contains(t)))
        }.sortedBy { abs(it.text.length - q.length) }
    }

    private fun hasSpatialQualifier(query: String): Boolean {
        val q = query.lowercase(Locale.ROOT)
        return listOf("top", "bottom", "left", "right", "first", "second", "center").any { q.contains(it) }
    }
}
