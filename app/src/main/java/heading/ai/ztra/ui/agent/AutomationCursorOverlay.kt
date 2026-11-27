package heading.ai.ztra.ui.agent

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import heading.ai.ztra.automation.device.CursorActionState
import heading.ai.ztra.automation.device.PointerOverlayState
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.util.PermissionHelper

/**
 * Full-screen pass-through Milestone 2 cyan HUD cursor overlay for task automation.
 * Uses TYPE_ACCESSIBILITY_OVERLAY when hosted by HeadingAccessibilityService
 * (works across all apps & IME keyboards with zero extra overlay prompt) or
 * TYPE_APPLICATION_OVERLAY when SYSTEM_ALERT_WINDOW is granted.
 */
class AutomationCursorOverlay(
    private val context: Context,
    private val preferences: AppPreferences,
    private val preferAccessibilityOverlay: Boolean = false
) {
    companion object {
        private const val TAG = "AutomationCursorOverlay"
        private const val AUTO_IDLE_HIDE_MS = 4500L
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var canvasView: CursorCanvasView? = null
    private var lastState: PointerOverlayState = PointerOverlayState()
    private val autoHideRunnable = Runnable {
        if (!lastState.pinnedVisible && isAttached) {
            detach()
        }
    }

    val isAttached: Boolean
        get() = canvasView != null

    fun renderState(state: PointerOverlayState) {
        lastState = state
        mainHandler.removeCallbacks(autoHideRunnable)

        if (!state.cursorEnabled || !preferences.automationCursorEnabled || !state.visible) {
            detach()
            return
        }

        if (!canAttachOverlay()) {
            return
        }

        if (canvasView == null) {
            attachInternal()
        }
        canvasView?.applyState(state, preferences.reducedMotion)

        if (!state.pinnedVisible) {
            mainHandler.postDelayed(autoHideRunnable, AUTO_IDLE_HIDE_MS)
        }
    }

    fun detach() {
        mainHandler.removeCallbacks(autoHideRunnable)
        val view = canvasView ?: return
        try {
            view.cancelAnimations()
            windowManager?.removeView(view)
        } catch (e: Exception) {
            Log.w(TAG, "Failed removing cursor overlay cleanly: ${e.message}")
        } finally {
            canvasView = null
        }
    }

    private fun canAttachOverlay(): Boolean {
        if (windowManager == null) return false
        return if (preferAccessibilityOverlay && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            true
        } else {
            PermissionHelper.hasOverlayPermission(context)
        }
    }

    private fun attachInternal() {
        val wm = windowManager ?: return
        val overlayType = when {
            preferAccessibilityOverlay && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1 ->
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ->
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else -> {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
        }

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val view = CursorCanvasView(context)
        try {
            wm.addView(view, params)
            canvasView = view
        } catch (e: Exception) {
            Log.w(TAG, "Unable to attach AutomationCursorOverlay: ${e.message}")
            canvasView = null
        }
    }

    private class CursorCanvasView(context: Context) : View(context) {
        private val density = context.resources.displayMetrics.density
        private var currentX = 0f
        private var currentY = 0f
        private var hasPositioned = false
        private var state = PointerOverlayState()
        private var lastPulseSeq = -1L
        private var pulseProgress = 1f

        private var moveAnimator: ValueAnimator? = null
        private var pulseAnimator: ValueAnimator? = null

        private val cursorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00D8FF")
            style = Paint.Style.FILL
        }
        private val cursorGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5500D8FF")
            style = Paint.Style.STROKE
            strokeWidth = 5f * density
        }
        private val cursorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#03101E")
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
            strokeJoin = Paint.Join.ROUND
        }
        private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * density
        }
        private val highlightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A00D8FF")
            style = Paint.Style.FILL
        }
        private val highlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC00D8FF")
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        private val swipeLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC22D3EE")
            style = Paint.Style.STROKE
            strokeWidth = 3f * density
            pathEffect = DashPathEffect(floatArrayOf(10f * density, 6f * density), 0f)
        }
        private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EB041122")
            style = Paint.Style.FILL
        }
        private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#AA00D8FF")
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
        }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6F7FF")
            textSize = 10.5f * density
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
        }
        private val typingBeamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
            strokeCap = Paint.Cap.ROUND
        }

        private val pointerPath = Path()
        private val badgeRect = RectF()
        private val highlightRectF = RectF()

        fun cancelAnimations() {
            moveAnimator?.cancel()
            pulseAnimator?.cancel()
        }

        fun applyState(newState: PointerOverlayState, reducedMotion: Boolean) {
            val prevX = if (hasPositioned) currentX else newState.x
            val prevY = if (hasPositioned) currentY else newState.y
            state = newState
            hasPositioned = true

            if (reducedMotion || (prevX == newState.x && prevY == newState.y)) {
                moveAnimator?.cancel()
                currentX = newState.x
                currentY = newState.y
            } else {
                moveAnimator?.cancel()
                moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 170L
                    interpolator = DecelerateInterpolator()
                    addUpdateListener { anim ->
                        val t = anim.animatedValue as Float
                        currentX = prevX + (newState.x - prevX) * t
                        currentY = prevY + (newState.y - prevY) * t
                        invalidate()
                    }
                    start()
                }
            }

            if (newState.pulseSeq != lastPulseSeq) {
                lastPulseSeq = newState.pulseSeq
                pulseAnimator?.cancel()
                if (reducedMotion || newState.actionState == CursorActionState.IDLE) {
                    pulseProgress = 1f
                } else {
                    pulseProgress = 0f
                    pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = if (newState.actionState == CursorActionState.LONG_PRESSING) 650L else 380L
                        interpolator = DecelerateInterpolator()
                        addUpdateListener { anim ->
                            pulseProgress = anim.animatedValue as Float
                            invalidate()
                        }
                        start()
                    }
                }
            }

            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (!state.visible) return

            // 1. Target input field or element highlight reticle
            val bounds: Rect? = state.highlightBounds
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                highlightRectF.set(
                    bounds.left.toFloat() - 3f * density,
                    bounds.top.toFloat() - 3f * density,
                    bounds.right.toFloat() + 3f * density,
                    bounds.bottom.toFloat() + 3f * density
                )
                val radius = 10f * density
                highlightStrokePaint.color = if (state.actionState == CursorActionState.TYPING) {
                    Color.parseColor("#E622D3EE")
                } else {
                    Color.parseColor("#B300D8FF")
                }
                canvas.drawRoundRect(highlightRectF, radius, radius, highlightFillPaint)
                canvas.drawRoundRect(highlightRectF, radius, radius, highlightStrokePaint)
            }

            // 2. Swipe trail when scrolling
            if (state.actionState == CursorActionState.SCROLLING) {
                canvas.drawLine(state.x, state.y, state.endX, state.endY, swipeLinePaint)
                canvas.drawCircle(state.endX, state.endY, 5f * density, cursorFillPaint)
            }

            // 3. Expanding ripple ring on tap / hold / typing
            if (pulseProgress < 1f && state.actionState != CursorActionState.IDLE) {
                val maxR = when (state.actionState) {
                    CursorActionState.LONG_PRESSING -> 36f * density
                    CursorActionState.TYPING -> 26f * density
                    else -> 28f * density
                }
                val r = (8f * density) + (maxR - 8f * density) * pulseProgress
                ripplePaint.alpha = ((1f - pulseProgress) * 220f).toInt().coerceIn(0, 255)
                canvas.drawCircle(currentX, currentY, r, ripplePaint)
            }

            // 4. Cursor arrow + subtle glow
            val s = 22f * density
            pointerPath.reset()
            pointerPath.moveTo(currentX, currentY)
            pointerPath.lineTo(currentX, currentY + s)
            pointerPath.lineTo(currentX + s * 0.34f, currentY + s * 0.72f)
            pointerPath.lineTo(currentX + s * 0.62f, currentY + s * 1.12f)
            pointerPath.lineTo(currentX + s * 0.78f, currentY + s * 1.03f)
            pointerPath.lineTo(currentX + s * 0.50f, currentY + s * 0.64f)
            pointerPath.lineTo(currentX + s * 0.86f, currentY + s * 0.60f)
            pointerPath.close()

            canvas.drawPath(pointerPath, cursorGlowPaint)
            canvas.drawPath(pointerPath, cursorFillPaint)
            canvas.drawPath(pointerPath, cursorStrokePaint)

            // 5. Typing I-beam indicator next to cursor
            if (state.actionState == CursorActionState.TYPING) {
                val ix = currentX + 18f * density
                val iyTop = currentY - 6f * density
                val iyBot = currentY + 12f * density
                canvas.drawLine(ix, iyTop, ix, iyBot, typingBeamPaint)
                canvas.drawLine(ix - 3.5f * density, iyTop, ix + 3.5f * density, iyTop, typingBeamPaint)
                canvas.drawLine(ix - 3.5f * density, iyBot, ix + 3.5f * density, iyBot, typingBeamPaint)
            }

            // 6. Action badge pill
            val label = state.actionBadge.trim()
            if (label.isNotEmpty()) {
                val padH = 8f * density
                val padV = 4f * density
                val textW = badgeTextPaint.measureText(label)
                val bx = (currentX + 22f * density).coerceAtMost((width - textW - padH * 2 - 8f * density).coerceAtLeast(8f * density))
                val by = (currentY + 18f * density).coerceAtMost((height - 26f * density).coerceAtLeast(8f * density))
                badgeRect.set(bx, by, bx + textW + padH * 2, by + 18f * density + padV)
                canvas.drawRoundRect(badgeRect, 8f * density, 8f * density, badgeBgPaint)
                canvas.drawRoundRect(badgeRect, 8f * density, 8f * density, badgeBorderPaint)
                canvas.drawText(label, bx + padH, by + 14.5f * density, badgeTextPaint)
            }
        }
    }
}
