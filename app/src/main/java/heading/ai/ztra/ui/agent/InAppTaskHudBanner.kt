package heading.ai.ztra.ui.agent

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import heading.ai.ztra.HeadingApp
import heading.ai.ztra.agent.AgentTaskSnapshot
import heading.ai.ztra.agent.AgentTaskStatus
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.util.PermissionHelper

/**
 * In-app Cyber Robo & Remaining-Task HUD Banner displayed inside MainActivity, ChatActivity,
 * and HeadingHubActivity whenever overlay permission is not granted (or user confirmation is needed).
 * Shows the animated HeadingRoboView and clearly displays what remains of the active task.
 */
class InAppTaskHudBanner(
    context: Context,
    private val onPause: () -> Unit,
    private val onResume: () -> Unit,
    private val onCancel: () -> Unit,
    private val onDismiss: () -> Unit,
    private val onPauseStore: () -> Unit = {},
    private val onResumeStore: () -> Unit = {},
    private val onCancelStore: () -> Unit = {},
    private val onStopSession: () -> Unit = {}
) : LinearLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val roboView: HeadingRoboView
    private val titleView: TextView
    private val subtitleView: TextView
    private val pauseResumeBtn: TextView
    private val cancelBtn: TextView
    private val grantOverlayBtn: TextView
    private val dismissBtn: TextView
    private val stopSessionBtn: TextView

    private var lastUiState: RoboHudUiState? = null
    private var dismissedStoreTaskId: String? = null

    init {
        orientation = VERTICAL
        visibility = GONE
        val pad = dp(10)
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#E6070F1E"))
            cornerRadius = 16f * density
            setStroke(dp(1), Color.parseColor("#7700D8FF"))
        }

        val topRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        roboView = HeadingRoboView(context).apply {
            val size = dp(42)
            layoutParams = LayoutParams(size, size).apply { marginEnd = dp(10) }
            contentDescription = "HEADING In-App Robo"
        }

        val textCol = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        titleView = TextView(context).apply {
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 12.5f
            setTypeface(Typeface.DEFAULT_BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        subtitleView = TextView(context).apply {
            setTextColor(Color.parseColor("#7DD3FC"))
            textSize = 11f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(titleView)
        textCol.addView(subtitleView)

        topRow.addView(roboView)
        topRow.addView(textCol)
        addView(topRow)

        val btnRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }

        pauseResumeBtn = makeChip("Pause", "#0E7490") {
            when (lastUiState?.taskSource) {
                RoboTaskSource.ORCHESTRATOR -> if (lastUiState?.isPaused == true) onResume() else onPause()
                RoboTaskSource.EXECUTION_STORE -> if (lastUiState?.isPaused == true) onResumeStore() else onPauseStore()
                else -> Unit
            }
        }
        cancelBtn = makeChip("Stop", "#991B1B") {
            when (lastUiState?.taskSource) {
                RoboTaskSource.ORCHESTRATOR -> onCancel()
                RoboTaskSource.EXECUTION_STORE -> onCancelStore()
                else -> Unit
            }
        }
        grantOverlayBtn = makeChip("Float Robo", "#0369A1") {
            PermissionHelper.requestOverlayPermission(context)
        }
        dismissBtn = makeChip("Dismiss", "#334155") {
            when (lastUiState?.taskSource) {
                RoboTaskSource.ORCHESTRATOR -> onDismiss()
                RoboTaskSource.EXECUTION_STORE -> {
                    dismissedStoreTaskId = lastUiState?.taskId
                    visibility = GONE
                }
                else -> visibility = GONE
            }
        }
        stopSessionBtn = makeChip("Turn Off", "#7F1D1D") {
            onStopSession()
        }

        btnRow.addView(pauseResumeBtn)
        btnRow.addView(cancelBtn)
        btnRow.addView(grantOverlayBtn)
        btnRow.addView(dismissBtn)
        btnRow.addView(stopSessionBtn)
        addView(btnRow)
    }

    fun bind(snapshot: AgentTaskSnapshot?) {
        bindState(
            snapshot = snapshot,
            storeState = null,
            isSessionOn = false,
            isStandby = false,
            conversationState = ConversationState.IDLE,
            audioLevel = 0f
        )
    }

    fun bindState(
        snapshot: AgentTaskSnapshot?,
        storeState: TaskExecutionStore.State?,
        isSessionOn: Boolean,
        isStandby: Boolean,
        conversationState: ConversationState,
        audioLevel: Float = 0f
    ) {
        val hasOverlay = PermissionHelper.hasOverlayPermission(context)
        val reducedMotion = (context.applicationContext as? HeadingApp)?.preferences?.reducedMotion == true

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

        if (!resolved.shouldDisplay) {
            visibility = GONE
            return
        }

        val waitingConfirm = snapshot?.status == AgentTaskStatus.WAITING_CONFIRMATION
        val taskHudEnabled = (context.applicationContext as? HeadingApp)?.preferences?.taskHudEnabled ?: true
        // When floating overlay permission is granted & Task HUD is enabled, the floating Overlay Robo handles display.
        if (hasOverlay && taskHudEnabled && !waitingConfirm) {
            visibility = GONE
            return
        }

        visibility = VISIBLE
        roboView.updateVisualState(resolved, audioLevel, reducedMotion)
        titleView.text = resolved.headline
        subtitleView.text = resolved.remainingSummary

        val accentInt = try {
            Color.parseColor(resolved.accentHex)
        } catch (_: Exception) {
            Color.parseColor("#00D8FF")
        }
        (background as? GradientDrawable)?.setStroke(
            dp(1),
            Color.argb(130, Color.red(accentInt), Color.green(accentInt), Color.blue(accentInt))
        )

        val hasTask = resolved.taskSource != RoboTaskSource.NONE
        tag = resolved.isPaused

        pauseResumeBtn.visibility = if (hasTask && !resolved.isTerminal) VISIBLE else GONE
        pauseResumeBtn.text = if (resolved.isPaused) "Resume" else "Pause"
        cancelBtn.visibility = if (hasTask && !resolved.isTerminal) VISIBLE else GONE
        grantOverlayBtn.visibility = if (!hasOverlay) VISIBLE else GONE
        dismissBtn.visibility = if (hasTask && resolved.isTerminal) VISIBLE else GONE
        stopSessionBtn.visibility = if (!hasTask && (isSessionOn || isStandby)) VISIBLE else GONE
    }

    private fun makeChip(label: String, bgHex: String, action: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 11f
            setTypeface(Typeface.DEFAULT_BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(38)
            minWidth = dp(48)
            setPadding(dp(11), dp(5), dp(11), dp(5))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 10f * density
            }
            setOnClickListener { action() }
        }
    }

    private fun dp(v: Int): Int = (v * density).toInt()
}
