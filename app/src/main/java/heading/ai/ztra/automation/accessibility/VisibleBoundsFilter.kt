package heading.ai.ztra.automation.accessibility

import android.graphics.Rect

/**
 * Clips accessibility node bounding rectangles to the active display viewport and rejects
 * collapsed or offscreen nodes (for example, scrolled-out carousel items or zero-area views).
 */
object VisibleBoundsFilter {

    private const val MIN_VISIBLE_DIMENSION_PX = 2

    fun clampToScreenBounds(
        nodeBounds: Rect,
        screenWidth: Int,
        screenHeight: Int,
        minDimensionPx: Int = MIN_VISIBLE_DIMENSION_PX
    ): Rect? {
        if (screenWidth <= 0 || screenHeight <= 0) return null
        if (nodeBounds.width() < minDimensionPx || nodeBounds.height() < minDimensionPx) {
            return null
        }

        val left = nodeBounds.left.coerceIn(0, screenWidth)
        val top = nodeBounds.top.coerceIn(0, screenHeight)
        val right = nodeBounds.right.coerceIn(0, screenWidth)
        val bottom = nodeBounds.bottom.coerceIn(0, screenHeight)

        if (right - left < minDimensionPx || bottom - top < minDimensionPx) {
            return null
        }
        return Rect(left, top, right, bottom)
    }

    fun isVisibleOnScreen(
        nodeBounds: Rect,
        screenWidth: Int,
        screenHeight: Int,
        minDimensionPx: Int = MIN_VISIBLE_DIMENSION_PX
    ): Boolean = clampToScreenBounds(nodeBounds, screenWidth, screenHeight, minDimensionPx) != null
}
