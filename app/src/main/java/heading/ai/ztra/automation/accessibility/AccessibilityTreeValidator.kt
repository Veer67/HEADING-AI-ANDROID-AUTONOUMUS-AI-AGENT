package heading.ai.ztra.automation.accessibility

import android.graphics.Rect

data class TreeValidationResult(
    val isValid: Boolean,
    val totalNodes: Int,
    val validBoundsNodes: Int,
    val validBoundsRatio: Float,
    val reason: String
)

/**
 * Validates whether an extracted accessibility hierarchy represents a meaningful rendered screen
 * rather than a blank transition frame or collapsed WebView container.
 */
object AccessibilityTreeValidator {

    const val DEFAULT_MIN_MEANINGFUL_NODES = 2
    const val DEFAULT_MIN_VALID_BOUNDS_RATIO = 0.25f

    fun validate(
        nodeBounds: List<Rect>,
        screenWidth: Int,
        screenHeight: Int,
        minMeaningfulNodes: Int = DEFAULT_MIN_MEANINGFUL_NODES,
        minValidBoundsRatio: Float = DEFAULT_MIN_VALID_BOUNDS_RATIO
    ): TreeValidationResult {
        val total = nodeBounds.size
        if (total < minMeaningfulNodes) {
            return TreeValidationResult(
                isValid = false,
                totalNodes = total,
                validBoundsNodes = 0,
                validBoundsRatio = 0f,
                reason = "Insufficient visible nodes ($total < $minMeaningfulNodes)"
            )
        }

        val validCount = nodeBounds.count { rect ->
            VisibleBoundsFilter.isVisibleOnScreen(rect, screenWidth, screenHeight)
        }
        val ratio = validCount.toFloat() / total.toFloat()
        val ratioOk = total <= 4 || ratio >= minValidBoundsRatio

        return TreeValidationResult(
            isValid = validCount >= minMeaningfulNodes && ratioOk,
            totalNodes = total,
            validBoundsNodes = validCount,
            validBoundsRatio = ratio,
            reason = when {
                validCount < minMeaningfulNodes -> "Too few visible bounded elements ($validCount)"
                !ratioOk -> "Valid bounds ratio too low (${"%.2f".format(ratio)})"
                else -> "Valid UI tree ($validCount/$total bounded nodes)"
            }
        )
    }
}
