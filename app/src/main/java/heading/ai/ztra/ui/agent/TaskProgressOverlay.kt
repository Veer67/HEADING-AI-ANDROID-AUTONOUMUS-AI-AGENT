package heading.ai.ztra.ui.agent

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import heading.ai.ztra.agent.AgentTaskSnapshot
import heading.ai.ztra.agent.AgentTaskStatus
import heading.ai.ztra.agent.TaskStepStatus
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.util.PermissionHelper
import kotlin.math.abs

/**
 * Floating TYPE_APPLICATION_OVERLAY Task Progress HUD.
 * - Starts as a compact draggable pill showing goal + step progress + status dot.
 * - Expands on tap into a clean live checklist with Pause/Resume, Cancel, and Dismiss controls.
 * - Persists dragged (x, y) coordinates to AppPreferences and degrades safely when
 *   SYSTEM_ALERT_WINDOW is revoked or unavailable.
 */
class TaskProgressOverlay(
    private val context: Context,
    private val preferences: AppPreferences,
    private val onPause: () -> Unit,
    private val onResume: () -> Unit,
    private val onCancel: () -> Unit,
    private val onDismiss: () -> Unit
) {
    companion object {
        private const val TAG = "TaskProgressOverlay"
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isExpanded = false
    private var lastSnapshot: AgentTaskSnapshot? = null

    private var statusDotView: View? = null
    private var compactTitleView: TextView? = null
    private var compactStepView: TextView? = null
    private var toggleExpandView: TextView? = null
    private var expandedPanel: LinearLayout? = null
    private var expandedStatusView: TextView? = null
    private var stepsContainer: LinearLayout? = null
    private var pauseResumeButton: TextView? = null
    private var cancelButton: TextView? = null
    private var dismissButton: TextView? = null

    val isAttached: Boolean
        get() = rootView != null

    fun renderSnapshot(snapshot: AgentTaskSnapshot?) {
        if (snapshot == null || !preferences.taskHudEnabled || !PermissionHelper.hasOverlayPermission(context)) {
            detach()
            return
        }
        lastSnapshot = snapshot
        if (rootView == null) {
            attachInternal()
        }
        if (rootView == null) return
        bindUi(snapshot)
    }

    fun detach() {
        val view = rootView ?: return
        try {
            windowManager?.removeView(view)
        } catch (e: Exception) {
            Log.w(TAG, "Failed removing task overlay cleanly: ${e.message}")
        } finally {
            rootView = null
            layoutParams = null
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachInternal() {
        val wm = windowManager ?: return
        if (!PermissionHelper.hasOverlayPermission(context)) return

        val dm = context.resources.displayMetrics
        val density = dm.density
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = preferences.overlayX.coerceIn(0, (dm.widthPixels - (180 * density).toInt()).coerceAtLeast(0))
            y = preferences.overlayY.coerceIn(0, (dm.heightPixels - (80 * density).toInt()).coerceAtLeast(0))
        }

        val card = buildCardView(density)
        var initialX = 0
        var initialY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        var moved = false

        card.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    moved = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchStartX).toInt()
                    val dy = (event.rawY - touchStartY).toInt()
                    if (abs(dx) > (6 * density) || abs(dy) > (6 * density)) {
                        moved = true
                        val maxX = (dm.widthPixels - card.width.coerceAtLeast((160 * density).toInt())).coerceAtLeast(0)
                        val maxY = (dm.heightPixels - card.height.coerceAtLeast((64 * density).toInt())).coerceAtLeast(0)
                        params.x = (initialX + dx).coerceIn(0, maxX)
                        params.y = (initialY + dy).coerceIn(0, maxY)
                        try {
                            wm.updateViewLayout(card, params)
                        } catch (_: Exception) {
                        }
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        preferences.overlayX = params.x
                        preferences.overlayY = params.y
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }

        try {
            wm.addView(card, params)
            rootView = card
            layoutParams = params
        } catch (e: Exception) {
            Log.e(TAG, "Unable to attach TaskProgressOverlay: ${e.message}")
            rootView = null
            layoutParams = null
        }
    }

    private fun buildCardView(density: Float): LinearLayout {
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE0B1324"))
                cornerRadius = 18f * density
                setStroke(dp(1), Color.parseColor("#6638BDF8"))
            }
            elevation = 8f * density
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(36)
            setOnClickListener {
                isExpanded = !isExpanded
                lastSnapshot?.let { bindUi(it) }
            }
        }

        val dot = View(context).apply {
            val size = dp(10)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#38BDF8"))
            }
        }
        statusDotView = dot

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(dp(180), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val titleTv = TextView(context).apply {
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 12f
            setTypeface(Typeface.DEFAULT_BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        compactTitleView = titleTv

        val stepTv = TextView(context).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 10.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        compactStepView = stepTv

        titleCol.addView(titleTv)
        titleCol.addView(stepTv)

        val expandTv = TextView(context).apply {
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(dp(8), dp(4), dp(2), dp(4))
            text = "▾"
        }
        toggleExpandView = expandTv

        headerRow.addView(dot)
        headerRow.addView(titleCol)
        headerRow.addView(expandTv)
        root.addView(headerRow)

        val expanded = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(8), 0, 0)
        }
        expandedPanel = expanded

        val statusTv = TextView(context).apply {
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 10.5f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(0, 0, 0, dp(6))
        }
        expandedStatusView = statusTv
        expanded.addView(statusTv)

        val stepsWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        stepsContainer = stepsWrap
        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(250), LinearLayout.LayoutParams.WRAP_CONTENT)
            isVerticalScrollBarEnabled = true
            addView(stepsWrap)
        }
        expanded.addView(scroll)

        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }

        val pauseBtn = createActionChip(density, "Pause", "#0E7490") {
            if (lastSnapshot?.isPaused == true || lastSnapshot?.status == AgentTaskStatus.PAUSED) {
                onResume()
            } else {
                onPause()
            }
        }
        pauseResumeButton = pauseBtn

        val cancelBtn = createActionChip(density, "Stop", "#991B1B") {
            onCancel()
        }
        cancelButton = cancelBtn

        val dismissBtn = createActionChip(density, "Close", "#334155") {
            onDismiss()
        }
        dismissButton = dismissBtn

        actionsRow.addView(pauseBtn)
        actionsRow.addView(cancelBtn)
        actionsRow.addView(dismissBtn)
        expanded.addView(actionsRow)

        root.addView(expanded)
        return root
    }

    private fun createActionChip(density: Float, label: String, bgHex: String, onClick: () -> Unit): TextView {
        fun dp(v: Int): Int = (v * density).toInt()
        return TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 11f
            setTypeface(Typeface.DEFAULT_BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(36)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 10f * density
            }
            setOnClickListener { onClick() }
        }
    }

    private fun bindUi(snapshot: AgentTaskSnapshot) {
        val density = context.resources.displayMetrics.density
        val total = snapshot.steps.size.coerceAtLeast(1)
        val completed = snapshot.steps.count { it.status == TaskStepStatus.COMPLETED }
        val stepNum = snapshot.currentStepIndex.coerceAtLeast(if (completed > 0) completed else 1).coerceAtMost(total)

        compactTitleView?.text = snapshot.objective.ifBlank { "HEADING Task" }
        val stepBadge = buildString {
            append("Step $stepNum/$total • ${snapshot.status.label}")
            if (snapshot.isRecovering) append(" (Recovering)")
        }
        compactStepView?.text = stepBadge
        toggleExpandView?.text = if (isExpanded) "▴" else "▾"

        val dotColor = when {
            snapshot.status == AgentTaskStatus.FAILED || snapshot.status == AgentTaskStatus.CANCELLED -> "#EF4444"
            snapshot.status == AgentTaskStatus.COMPLETED -> "#10B981"
            snapshot.isRecovering || snapshot.status == AgentTaskStatus.PAUSED -> "#F59E0B"
            else -> "#38BDF8"
        }
        (statusDotView?.background as? GradientDrawable)?.setColor(Color.parseColor(dotColor))

        expandedPanel?.visibility = if (isExpanded) View.VISIBLE else View.GONE
        expandedStatusView?.text = "State: ${snapshot.currentStepStatus.label} • ${snapshot.lastObservation.take(90)}"

        val container = stepsContainer
        if (container != null) {
            container.removeAllViews()
            snapshot.steps.take(10).forEach { step ->
                val marker = when (step.status) {
                    TaskStepStatus.COMPLETED -> "✓"
                    TaskStepStatus.RUNNING, TaskStepStatus.WAITING_FOR_UI, TaskStepStatus.VERIFYING -> "►"
                    TaskStepStatus.RECOVERING -> "↻"
                    TaskStepStatus.BLOCKED, TaskStepStatus.FAILED -> "✕"
                    TaskStepStatus.CANCELLED -> "⊘"
                    TaskStepStatus.READY, TaskStepStatus.PENDING -> "○"
                }
                val colorHex = when (step.status) {
                    TaskStepStatus.COMPLETED -> "#34D399"
                    TaskStepStatus.FAILED, TaskStepStatus.BLOCKED, TaskStepStatus.CANCELLED -> "#F87171"
                    TaskStepStatus.RECOVERING -> "#FBBF24"
                    TaskStepStatus.RUNNING, TaskStepStatus.WAITING_FOR_UI, TaskStepStatus.VERIFYING -> "#38BDF8"
                    else -> "#CBD5E1"
                }
                val row = TextView(context).apply {
                    text = "$marker ${step.stepIndex}. ${step.title}"
                    setTextColor(Color.parseColor(colorHex))
                    textSize = 11f
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, (2 * density).toInt(), 0, (2 * density).toInt())
                }
                container.addView(row)
            }
        }

        val isTerminal = snapshot.status == AgentTaskStatus.COMPLETED ||
            snapshot.status == AgentTaskStatus.FAILED ||
            snapshot.status == AgentTaskStatus.CANCELLED ||
            snapshot.status == AgentTaskStatus.IDLE
        pauseResumeButton?.visibility = if (isTerminal) View.GONE else View.VISIBLE
        pauseResumeButton?.text = if (snapshot.isPaused || snapshot.status == AgentTaskStatus.PAUSED) "Resume" else "Pause"
        cancelButton?.visibility = if (isTerminal) View.GONE else View.VISIBLE
        dismissButton?.visibility = if (isTerminal) View.VISIBLE else View.GONE
    }
}
