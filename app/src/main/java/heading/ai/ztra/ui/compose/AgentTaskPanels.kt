package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.agent.AgentRunSnapshot
import heading.ai.ztra.agent.AgentTaskStatus
import heading.ai.ztra.agent.PendingConfirmationRequest
import heading.ai.ztra.agent.StepOutcome
import heading.ai.ztra.agent.TaskReport
import heading.ai.ztra.ui.theme.HeadingColors

@Composable
internal fun PendingConfirmationCard(
    request: PendingConfirmationRequest,
    onApprove: (String) -> Unit,
    onDeny: (String) -> Unit
) {
    HudCard(
        borderColor = HeadingColors.TelemetryGold,
        modifier = Modifier.testTag("agent_pending_confirmation_card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Security, contentDescription = null, tint = HeadingColors.TelemetryGold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "Confirmation Required (${request.riskTier.code})",
                color = HeadingColors.TelemetryGold,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        Text("Tool: ${request.toolId}", color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(request.reason, color = HeadingColors.TextMuted, fontSize = 11.sp)
        if (request.argsSummary.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(request.argsSummary, color = HeadingColors.CyanBright, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { onApprove(request.requestId) },
                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.NeonGreen),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("agent_confirm_approve_btn")
            ) {
                Text("Approve", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { onDeny(request.requestId) },
                border = BorderStroke(1.dp, HeadingColors.NeonRed),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("agent_confirm_deny_btn")
            ) {
                Text("Deny", color = HeadingColors.NeonRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun ClosedLoopAgentCard(
    snapshot: AgentRunSnapshot,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    if (snapshot.status == AgentTaskStatus.IDLE && snapshot.objective.isBlank()) return
    val isRunning = snapshot.status == AgentTaskStatus.RUNNING ||
        snapshot.status == AgentTaskStatus.PLANNING ||
        snapshot.status == AgentTaskStatus.VERIFYING
    val isPaused = snapshot.status == AgentTaskStatus.PAUSED

    HudCard(
        borderColor = HeadingColors.CyanBright,
        modifier = Modifier.testTag("agent_closed_loop_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Agent Engine • ${snapshot.status.label}",
                    color = HeadingColors.CyanBright,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    snapshot.objective.ifBlank { "Closed-loop execution" },
                    color = HeadingColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HeadingStatusPill(
                text = "${snapshot.steps.count { it.outcome == StepOutcome.VERIFIED }}/${snapshot.steps.size}",
                accent = if (snapshot.status == AgentTaskStatus.FAILED) HeadingColors.NeonRed else HeadingColors.NeonGreen
            )
        }
        snapshot.loopWarning?.let { warning ->
            Spacer(Modifier.height(4.dp))
            Text(warning, color = HeadingColors.NeonRed, fontSize = 11.sp)
        }
        if (isRunning || isPaused) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = if (isPaused) onResume else onPause,
                    border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("agent_pause_resume_btn")
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        tint = HeadingColors.CyanBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPaused) "Resume" else "Pause", color = HeadingColors.CyanBright, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, HeadingColors.NeonRed),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("agent_cancel_btn")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Cancel", color = HeadingColors.NeonRed, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
internal fun RecentTaskReportsCard(reports: List<TaskReport>) {
    if (reports.isEmpty()) return
    HudCard(modifier = Modifier.testTag("task_reports_card")) {
        Text(
            "Verified Agent Reports (${reports.size})",
            color = HeadingColors.CyanBright,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        reports.take(5).forEach { report ->
            Column(modifier = Modifier.padding(vertical = 3.dp)) {
                Text(
                    "${report.finalOutcome}: ${report.objective} (${report.durationMs}ms)",
                    color = HeadingColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Verified ${report.verifiedActions.size} • Failed ${report.failedActions.size} — ${report.verificationSummary}",
                    color = if (report.failedActions.isNotEmpty()) HeadingColors.TelemetryGold else HeadingColors.NeonGreen,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
