package heading.ai.ztra.ui.agent

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import heading.ai.ztra.agent.AgentTaskSnapshot
import heading.ai.ztra.agent.AgentTaskStatus
import heading.ai.ztra.agent.TaskStepStatus
import heading.ai.ztra.util.PermissionHelper

/**
 * In-app Task Progress HUD Banner displayed inside MainActivity and ChatActivity whenever
 * an agent workflow is active or just completed while SYSTEM_ALERT_WINDOW overlay permission
 * is not granted (or overlay is unavailable).
 */
class InAppTaskHudBanner(
    context: Context,
    private val onPause: () -> Unit,
    private val onResume: () -> Unit,
    private val onCancel: () -> Unit,
    private val onDismiss: () -> Unit
) : LinearLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val dotView: View
    private val titleView: TextView
    private val subtitleView: TextView
    private val pauseResumeBtn: TextView
    private val cancelBtn: TextView
    private val grantOverlayBtn: TextView
    private val dismissBtn: TextView

    init {
        orientation = VERTICAL
        visibility = GONE
        val pad = dp(10)
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#E60B1324"))
            cornerRadius = 14f * density
            setStroke(dp(1), Color.parseColor("#6638BDF8"))
        }

        val topRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        dotView = View(context).apply {
            val size = dp(9)
            layoutParams = LayoutParams(size, size).apply { marginEnd = dp(8) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#38BDF8"))
            }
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
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 11f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(titleView)
        textCol.addView(subtitleView)

        topRow.addView(dotView)
        topRow.addView(textCol)
        addView(topRow)

        val btnRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }

        pauseResumeBtn = makeChip("Pause", "#0E7490") {
            val isPaused = (tag as? Boolean) == true
            if (isPaused) onResume() else onPause()
        }
        cancelBtn = makeChip("Stop", "#991B1B") { onCancel() }
        grantOverlayBtn = makeChip("Grant Overlay", "#1D4ED8") {
            PermissionHelper.requestOverlayPermission(context)
        }
        dismissBtn = makeChip("Dismiss", "#334155") { onDismiss() }

        btnRow.addView(pauseResumeBtn)
        btnRow.addView(cancelBtn)
        btnRow.addView(grantOverlayBtn)
        btnRow.addView(dismissBtn)
        addView(btnRow)
    }

    fun bind(snapshot: AgentTaskSnapshot?) {
        val hasOverlay = PermissionHelper.hasOverlayPermission(context)
        if (snapshot == null || snapshot.status == AgentTaskStatus.IDLE) {
            visibility = GONE
            return
        }
        // Only take over in-app banner when floating overlay is unavailable or paused permission-wise
        if (hasOverlay && snapshot.status != AgentTaskStatus.WAITING_CONFIRMATION) {
            visibility = GONE
            return
        }

        visibility = VISIBLE
        val total = snapshot.steps.size.coerceAtLeast(1)
        val completed = snapshot.steps.count { it.status == TaskStepStatus.COMPLETED }
        val stepNum = snapshot.currentStepIndex.coerceAtLeast(if (completed > 0) completed else 1).coerceAtMost(total)

        titleView.text = snapshot.objective.ifBlank { "HEADING Agent Task" }
        subtitleView.text = buildString {
            append("Step $stepNum/$total • ${snapshot.status.label} (${snapshot.currentStepStatus.label})")
            if (snapshot.isRecovering) append(" • Recovering")
        }

        val dotColor = when {
            snapshot.status == AgentTaskStatus.FAILED || snapshot.status == AgentTaskStatus.CANCELLED -> "#EF4444"
            snapshot.status == AgentTaskStatus.COMPLETED -> "#10B981"
            snapshot.isRecovering || snapshot.status == AgentTaskStatus.PAUSED -> "#F59E0B"
            else -> "#38BDF8"
        }
        (dotView.background as? GradientDrawable)?.setColor(Color.parseColor(dotColor))

        val isTerminal = snapshot.status == AgentTaskStatus.COMPLETED ||
            snapshot.status == AgentTaskStatus.FAILED ||
            snapshot.status == AgentTaskStatus.CANCELLED
        val isPaused = snapshot.isPaused || snapshot.status == AgentTaskStatus.PAUSED
        tag = isPaused

        pauseResumeBtn.visibility = if (isTerminal) GONE else VISIBLE
        pauseResumeBtn.text = if (isPaused) "Resume" else "Pause"
        cancelBtn.visibility = if (isTerminal) GONE else VISIBLE
        grantOverlayBtn.visibility = if (!hasOverlay) VISIBLE else GONE
        dismissBtn.visibility = if (isTerminal) VISIBLE else GONE
    }

    private fun makeChip(label: String, bgHex: String, action: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 11f
            setTypeface(Typeface.DEFAULT_BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(34)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 8f * density
            }
            setOnClickListener { action() }
        }
    }

    private fun dp(v: Int): Int = (v * density).toInt()
}
