package heading.ai.ztra.ui.agent

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import heading.ai.ztra.agent.AgentTaskSnapshot
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.data.preferences.AppPreferences
import heading.ai.ztra.util.PermissionHelper
import kotlin.math.abs

/**
 * Floating TYPE_APPLICATION_OVERLAY Cyber Robo & Remaining-Task Progress HUD.
 * - Displays automatically whenever HEADING is turned on (Active / Standby / Listening / Thinking / Speaking)
 *   or whenever an agent/voice task is running.
 * - Highlights clearly what remains of the task ("N left: Next step") in both the compact capsule
 *   and the expandable holographic checklist drawer.
 * - Features HeadingRoboView motion graphics, magnetic screen-edge snap physics, and safe degradation
 *   when SYSTEM_ALERT_WINDOW permission is absent.
 */
class TaskProgressOverlay(
    private val context: Context,
    private val preferences: AppPreferences,
    private val onPause: () -> Unit,
    private val onResume: () -> Unit,
    private val onCancel: () -> Unit,
    private val onDismiss: () -> Unit,
    private val onPauseStore: () -> Unit = {},
    private val onResumeStore: () -> Unit = {},
    private val onCancelStore: () -> Unit = {},
    private val onStopSession: () -> Unit = {}
) {
    companion object {
        private const val TAG = "TaskProgressOverlay"
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var edgeSnapAnimator: ValueAnimator? = null

    private var isExpanded = false
    private var dismissedStoreTaskId: String? = null

    private var lastSnapshot: AgentTaskSnapshot? = null
    private var lastStoreState: TaskExecutionStore.State? = null
    private var lastIsSessionOn: Boolean = false
    private var lastIsStandby: Boolean = false
    private var lastConversationState: ConversationState = ConversationState.IDLE
    private var lastAudioLevel: Float = 0f
    private var lastUiState: RoboHudUiState? = null

    private var roboView: HeadingRoboView? = null
    private var compactTitleView: TextView? = null
    private var compactRemainingView: TextView? = null
    private var compactProgressBar: ProgressBar? = null
    private var toggleExpandView: TextView? = null

    private var expandedPanel: LinearLayout? = null
    private var expandedStatusView: TextView? = null
    private var blockerBannerView: TextView? = null
    private var remainingHeaderView: TextView? = null
    private var stepsContainer: LinearLayout? = null
    private var completedSummaryView: TextView? = null
    private var pauseResumeButton: TextView? = null
    private var cancelButton: TextView? = null
    private var dismissButton: TextView? = null
    private var stopSessionButton: TextView? = null

    val isAttached: Boolean
        get() = rootView != null

    val currentUiState: RoboHudUiState?
        get() = lastUiState

    fun renderSnapshot(snapshot: AgentTaskSnapshot?) {
        renderState(
            snapshot = snapshot,
            storeState = null,
            isSessionOn = false,
            isStandby = false,
            conversationState = ConversationState.IDLE,
            audioLevel = 0f
        )
    }

    fun renderState(
        snapshot: AgentTaskSnapshot?,
        storeState: TaskExecutionStore.State?,
        isSessionOn: Boolean,
        isStandby: Boolean,
        conversationState: ConversationState,
        audioLevel: Float = 0f
    ) {
        lastSnapshot = snapshot
        lastStoreState = storeState
        lastIsSessionOn = isSessionOn
        lastIsStandby = isStandby
        lastConversationState = conversationState
        lastAudioLevel = audioLevel

        if (storeState != null && storeState.isActive && dismissedStoreTaskId == storeState.taskId) {
            dismissedStoreTaskId = null
        }

        val resolved = RoboHudStateResolver.resolve(
            snapshot = snapshot,
            storeState = storeState,
            isSessionOn = isSessionOn,
            isStandby = isStandby,
            conversationState = conversationState,
            dismissedStoreTaskId = dismissedStoreTaskId
        )
        lastUiState = resolved

        if (!resolved.shouldDisplay || !preferences.taskHudEnabled || !PermissionHelper.hasOverlayPermission(context)) {
            detach()
            return
        }

        if (rootView == null) {
            attachInternal()
        }
        if (rootView == null) return
        bindUi(resolved, audioLevel)
    }

    fun updateAudioLevel(audioLevel: Float) {
        lastAudioLevel = audioLevel.coerceIn(0f, 1f)
        val uiState = lastUiState ?: return
        if (!isAttached) return
        roboView?.updateVisualState(uiState, lastAudioLevel, preferences.reducedMotion)
    }

    fun detach() {
        edgeSnapAnimator?.cancel()
        edgeSnapAnimator = null
        val view = rootView ?: return
        try {
            windowManager?.removeView(view)
        } catch (e: Exception) {
            Log.w(TAG, "Failed removing task overlay cleanly: ${e.message}")
        } finally {
            rootView = null
            layoutParams = null
            roboView = null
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
            x = preferences.overlayX.coerceIn(0, (dm.widthPixels - (220 * density).toInt()).coerceAtLeast(0))
            y = preferences.overlayY.coerceIn(0, (dm.heightPixels - (96 * density).toInt()).coerceAtLeast(0))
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
                    edgeSnapAnimator?.cancel()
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
                        val maxX = (dm.widthPixels - card.width.coerceAtLeast((180 * density).toInt())).coerceAtLeast(0)
                        val maxY = (dm.heightPixels - card.height.coerceAtLeast((72 * density).toInt())).coerceAtLeast(0)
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
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) {
                        snapToScreenEdge(wm, card, params, dm.widthPixels, density)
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
            if (!preferences.reducedMotion) {
                card.alpha = 0f
                card.scaleX = 0.9f
                card.scaleY = 0.9f
                card.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to attach TaskProgressOverlay: ${e.message}")
            rootView = null
            layoutParams = null
        }
    }

    private fun snapToScreenEdge(
        wm: WindowManager,
        card: View,
        params: WindowManager.LayoutParams,
        screenWidth: Int,
        density: Float
    ) {
        val margin = (8 * density).toInt()
        val cardW = card.width.coerceAtLeast((210 * density).toInt())
        val maxX = (screenWidth - cardW - margin).coerceAtLeast(margin)
        val center = params.x + cardW / 2
        val targetX = if (center <= screenWidth / 2) margin else maxX

        if (preferences.reducedMotion) {
            params.x = targetX
            preferences.overlayX = targetX
            preferences.overlayY = params.y
            try {
                wm.updateViewLayout(card, params)
            } catch (_: Exception) {
            }
            return
        }

        edgeSnapAnimator?.cancel()
        val startX = params.x
        edgeSnapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                if (!isAttached) return@addUpdateListener
                params.x = anim.animatedValue as Int
                try {
                    wm.updateViewLayout(card, params)
                } catch (_: Exception) {
                }
            }
            start()
        }
        preferences.overlayX = targetX
        preferences.overlayY = params.y
    }

    private fun buildCardView(density: Float): LinearLayout {
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE070F1E"))
                cornerRadius = 22f * density
                setStroke(dp(1), Color.parseColor("#8800D8FF"))
            }
            elevation = 10f * density
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setOnClickListener {
                isExpanded = !isExpanded
                roboView?.triggerPulse()
                lastUiState?.let { bindUi(it, lastAudioLevel) }
            }
        }

        val robo = HeadingRoboView(context).apply {
            val size = dp(52)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = dp(10)
            }
            contentDescription = "HEADING Overlay Robo"
        }
        roboView = robo

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(dp(186), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val titleTv = TextView(context).apply {
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 12.5f
            setTypeface(Typeface.DEFAULT_BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        compactTitleView = titleTv

        val remainingTv = TextView(context).apply {
            setTextColor(Color.parseColor("#7DD3FC"))
            textSize = 11f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        compactRemainingView = remainingTv

        val progressBg = GradientDrawable().apply {
            setColor(Color.parseColor("#1E293B"))
            cornerRadius = 3f * density
        }
        val progressFill = GradientDrawable().apply {
            setColor(Color.parseColor("#00D8FF"))
            cornerRadius = 3f * density
        }
        val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(4)
            ).apply {
                topMargin = dp(5)
            }
            progressDrawable = LayerDrawable(
                arrayOf(
                    progressBg,
                    ClipDrawable(progressFill, Gravity.START, ClipDrawable.HORIZONTAL)
                )
            ).apply {
                setId(0, android.R.id.background)
                setId(1, android.R.id.progress)
            }
        }
        compactProgressBar = bar

        titleCol.addView(titleTv)
        titleCol.addView(remainingTv)
        titleCol.addView(bar)

        val expandTv = TextView(context).apply {
            setTextColor(Color.parseColor("#00D8FF"))
            textSize = 14f
            setTypeface(Typeface.DEFAULT_BOLD)
            gravity = Gravity.CENTER
            minWidth = dp(28)
            minHeight = dp(48)
            setPadding(dp(6), 0, dp(2), 0)
            text = "▾"
        }
        toggleExpandView = expandTv

        headerRow.addView(robo)
        headerRow.addView(titleCol)
        headerRow.addView(expandTv)
        root.addView(headerRow)

        val expanded = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(2), dp(8), dp(2), dp(2))
        }
        expandedPanel = expanded

        val statusTv = TextView(context).apply {
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 11f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(0, 0, 0, dp(4))
        }
        expandedStatusView = statusTv
        expanded.addView(statusTv)

        val blockerTv = TextView(context).apply {
            setTextColor(Color.parseColor("#FCD34D"))
            textSize = 10.5f
            visibility = View.GONE
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A1E0A"))
                cornerRadius = 8f * density
                setStroke(dp(1), Color.parseColor("#66F59E0B"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }
        blockerBannerView = blockerTv
        expanded.addView(blockerTv)

        val remHeader = TextView(context).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 10f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(0, dp(2), 0, dp(4))
        }
        remainingHeaderView = remHeader
        expanded.addView(remHeader)

        val stepsWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        stepsContainer = stepsWrap
        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(258), LinearLayout.LayoutParams.WRAP_CONTENT)
            isVerticalScrollBarEnabled = true
            addView(stepsWrap)
        }
        expanded.addView(scroll)

        val completedTv = TextView(context).apply {
            setTextColor(Color.parseColor("#34D399"))
            textSize = 10.5f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(5), 0, 0)
            visibility = View.GONE
        }
        completedSummaryView = completedTv
        expanded.addView(completedTv)

        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }

        val pauseBtn = createActionChip(density, "Pause", "#0E7490") {
            when (lastUiState?.taskSource) {
                RoboTaskSource.ORCHESTRATOR -> if (lastUiState?.isPaused == true) onResume() else onPause()
                RoboTaskSource.EXECUTION_STORE -> if (lastUiState?.isPaused == true) onResumeStore() else onPauseStore()
                else -> Unit
            }
        }
        pauseResumeButton = pauseBtn

        val cancelBtn = createActionChip(density, "Stop Task", "#991B1B") {
            when (lastUiState?.taskSource) {
                RoboTaskSource.ORCHESTRATOR -> onCancel()
                RoboTaskSource.EXECUTION_STORE -> onCancelStore()
                else -> Unit
            }
        }
        cancelButton = cancelBtn

        val dismissBtn = createActionChip(density, "Dismiss", "#334155") {
            when (lastUiState?.taskSource) {
                RoboTaskSource.ORCHESTRATOR -> onDismiss()
                RoboTaskSource.EXECUTION_STORE -> {
                    dismissedStoreTaskId = lastUiState?.taskId
                    renderState(
                        snapshot = lastSnapshot,
                        storeState = lastStoreState,
                        isSessionOn = lastIsSessionOn,
                        isStandby = lastIsStandby,
                        conversationState = lastConversationState,
                        audioLevel = lastAudioLevel
                    )
                }
                else -> {
                    isExpanded = false
                    lastUiState?.let { bindUi(it, lastAudioLevel) }
                }
            }
        }
        dismissButton = dismissBtn

        val stopSessionBtn = createActionChip(density, "Turn Off", "#7F1D1D") {
            onStopSession()
        }
        stopSessionButton = stopSessionBtn

        actionsRow.addView(pauseBtn)
        actionsRow.addView(cancelBtn)
        actionsRow.addView(dismissBtn)
        actionsRow.addView(stopSessionBtn)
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
            minHeight = dp(48)
            minWidth = dp(48)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 12f * density
            }
            setOnClickListener { onClick() }
        }
    }

    private fun bindUi(uiState: RoboHudUiState, audioLevel: Float) {
        val density = context.resources.displayMetrics.density
        val accentInt = try {
            Color.parseColor(uiState.accentHex)
        } catch (_: Exception) {
            Color.parseColor("#00D8FF")
        }

        // Outer neon stroke tracks active state color
        (rootView?.background as? GradientDrawable)?.setStroke(
            (1.2f * density).toInt().coerceAtLeast(1),
            Color.argb(145, Color.red(accentInt), Color.green(accentInt), Color.blue(accentInt))
        )

        roboView?.updateVisualState(uiState, audioLevel, preferences.reducedMotion)

        compactTitleView?.text = uiState.headline
        compactRemainingView?.text = uiState.remainingSummary
        compactRemainingView?.setTextColor(
            if (uiState.mode == RoboVisualMode.TASK_COMPLETED) Color.parseColor("#34D399")
            else if (uiState.mode == RoboVisualMode.TASK_ERROR) Color.parseColor("#FCA5A5")
            else if (uiState.mode == RoboVisualMode.TASK_PAUSED || uiState.mode == RoboVisualMode.TASK_NEEDS_USER) Color.parseColor("#FCD34D")
            else Color.parseColor("#7DD3FC")
        )
        toggleExpandView?.text = if (isExpanded) "▴" else "▾"
        toggleExpandView?.setTextColor(accentInt)

        val showProgressBar = uiState.taskSource != RoboTaskSource.NONE
        compactProgressBar?.visibility = if (showProgressBar) View.VISIBLE else View.GONE
        compactProgressBar?.progress = (uiState.progressFraction * 100f).toInt().coerceIn(0, 100)

        val panel = expandedPanel
        if (panel != null) {
            val wantVisible = isExpanded
            if (wantVisible && panel.visibility != View.VISIBLE) {
                panel.visibility = View.VISIBLE
                if (!preferences.reducedMotion) {
                    panel.alpha = 0f
                    panel.animate().alpha(1f).setDuration(180L).start()
                }
            } else if (!wantVisible && panel.visibility != View.GONE) {
                panel.visibility = View.GONE
            }
        }

        expandedStatusView?.text = uiState.progressLabel
        expandedStatusView?.setTextColor(accentInt)

        val blockerTv = blockerBannerView
        if (blockerTv != null) {
            if (uiState.blockerNote.isNotBlank() && (uiState.isPaused || uiState.mode == RoboVisualMode.TASK_ERROR)) {
                blockerTv.visibility = View.VISIBLE
                blockerTv.text = uiState.blockerNote
            } else {
                blockerTv.visibility = View.GONE
            }
        }

        remainingHeaderView?.text = when {
            uiState.taskSource == RoboTaskSource.NONE -> "SESSION STATUS"
            uiState.remainingCount > 0 -> "REMAINING (${uiState.remainingCount} LEFT)"
            else -> "REMAINING (0 LEFT)"
        }

        val container = stepsContainer
        if (container != null) {
            container.removeAllViews()
            if (uiState.remainingSteps.isNotEmpty()) {
                uiState.remainingSteps.take(8).forEach { item ->
                    val (marker, colorHex) = when (item.kind) {
                        RemainingStepKind.ACTIVE -> "►" to "#38BDF8"
                        RemainingStepKind.RECOVERING -> "↻" to "#FBBF24"
                        RemainingStepKind.BLOCKED -> "⏸" to "#F59E0B"
                        RemainingStepKind.PENDING -> "○" to "#CBD5E1"
                    }
                    val row = TextView(context).apply {
                        text = "$marker ${item.stepNumber}. ${item.title}"
                        setTextColor(Color.parseColor(colorHex))
                        textSize = 11f
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, (2 * density).toInt(), 0, (2 * density).toInt())
                    }
                    container.addView(row)
                }
            } else if (uiState.taskSource == RoboTaskSource.NONE) {
                val idleInfo = TextView(context).apply {
                    text = "• Overlay Robo active across apps\n• Speak any multi-step task to track what's left here"
                    setTextColor(Color.parseColor("#CBD5E1"))
                    textSize = 11f
                    setPadding(0, (2 * density).toInt(), 0, (4 * density).toInt())
                }
                container.addView(idleInfo)
            } else {
                val doneInfo = TextView(context).apply {
                    text = "✓ Nothing remaining — task complete"
                    setTextColor(Color.parseColor("#34D399"))
                    textSize = 11f
                    setPadding(0, (2 * density).toInt(), 0, (2 * density).toInt())
                }
                container.addView(doneInfo)
            }
        }

        val compTv = completedSummaryView
        if (compTv != null) {
            if (uiState.completedCount > 0) {
                compTv.visibility = View.VISIBLE
                val lastCompleted = uiState.completedSteps.lastOrNull()?.take(48)
                compTv.text = if (lastCompleted != null) {
                    "✓ Completed ${uiState.completedCount}/${uiState.totalCount} (Last: $lastCompleted)"
                } else {
                    "✓ Completed ${uiState.completedCount}/${uiState.totalCount}"
                }
            } else {
                compTv.visibility = View.GONE
            }
        }

        val hasTask = uiState.taskSource != RoboTaskSource.NONE
        pauseResumeButton?.visibility = if (hasTask && !uiState.isTerminal) View.VISIBLE else View.GONE
        pauseResumeButton?.text = if (uiState.isPaused) "Resume" else "Pause"
        cancelButton?.visibility = if (hasTask && !uiState.isTerminal) View.VISIBLE else View.GONE
        dismissButton?.visibility = if (!hasTask || uiState.isTerminal) View.VISIBLE else View.GONE
        dismissButton?.text = if (hasTask) "Dismiss" else "Collapse"
        stopSessionButton?.visibility = if (!hasTask && (lastIsSessionOn || lastIsStandby)) View.VISIBLE else View.GONE
    }
}
