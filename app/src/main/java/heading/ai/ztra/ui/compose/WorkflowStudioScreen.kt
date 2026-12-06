package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.automation.skills.SkillExecutionReport
import heading.ai.ztra.automation.skills.SkillParser
import heading.ai.ztra.data.memory.SkillEntity
import heading.ai.ztra.ui.components.EmptyState
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors

/**
 * Screen 05: Workflow Studio inspecting multi-step Skill pipelines, dependency order,
 * pending human approvals, pause/resume/cancel controls, and execution logs.
 */
@Composable
fun WorkflowStudioScreen(
    skills: List<SkillEntity>,
    lastExecutionReport: SkillExecutionReport?,
    extensions: HeadingAppExtensions,
    onRunWorkflow: (String) -> Unit,
    onNavigate: (HeadingScreen) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("workflow_studio_screen")
    ) {
        HeadingTopBar(
            title = "Workflow Studio",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 820.dp) {
            extensions.pendingConfirmation?.let { req ->
                PendingConfirmationCard(
                    request = req,
                    onApprove = extensions.onApprovePendingAction,
                    onDeny = extensions.onDenyPendingAction
                )
            }

            extensions.agentSnapshot?.let { snap ->
                ClosedLoopAgentCard(
                    snapshot = snap,
                    onPause = extensions.onPauseAgent,
                    onResume = extensions.onResumeAgent,
                    onCancel = extensions.onCancelAgent
                )
            }

            HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HudSquareIconBadge(icon = Icons.Default.AccountTree, contentDescription = "Workflows", size = 40.dp, iconSize = 22.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Automated Workflows", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${skills.size} validated pipelines • Every step checks permissions & risk tier.",
                            color = HeadingColors.TextMuted,
                            fontSize = 11.5.sp
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onNavigate(HeadingScreen.SKILLS) },
                        border = BorderStroke(1.dp, HeadingColors.CyanBright),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("workflow_open_skills_btn")
                    ) {
                        Icon(Icons.Default.EditNote, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Skill Editor", color = HeadingColors.CyanBright, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onNavigate(HeadingScreen.AUTOMATION_SCHEDULE) },
                        border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("workflow_open_schedule_btn")
                    ) {
                        Icon(Icons.Default.Schedule, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Schedules", color = HeadingColors.TextPrimary, fontSize = 12.sp)
                    }
                }
            }

            if (lastExecutionReport != null) {
                val reportCompleted = lastExecutionReport.status == "COMPLETED"
                HudCard(
                    borderColor = if (reportCompleted) HeadingColors.NeonGreen else HeadingColors.TelemetryGold,
                    chamferDp = 12,
                    modifier = Modifier.testTag("workflow_last_report_card")
                ) {
                    Text(
                        text = "Last Run: ${lastExecutionReport.skillName} (${lastExecutionReport.status})",
                        color = if (reportCompleted) HeadingColors.NeonGreen else HeadingColors.TelemetryGold,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(lastExecutionReport.summary, color = HeadingColors.TextPrimary, fontSize = 12.sp)
                    lastExecutionReport.stepReports.forEach { step ->
                        Text("• #${step.stepOrder} [${step.toolId}] ${step.status}: ${step.outputSummary}", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                }
            }

            if (skills.isEmpty()) {
                EmptyState(
                    title = "No Workflows Created Yet",
                    message = "Open the Skill Editor to draft and validate your first multi-step automation pipeline."
                )
            } else {
                skills.forEach { skill ->
                    val parsed = SkillParser.parseAndValidate(skill.markdownContent)
                    val steps = parsed.parsed?.steps.orEmpty()
                    HudCard(
                        borderColor = if (skill.enabled) HeadingColors.BorderCyan else HeadingColors.BorderCyan.copy(alpha = 0.4f),
                        chamferDp = 12,
                        modifier = Modifier.testTag("workflow_card_${skill.slug}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(skill.name, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(skill.description, color = HeadingColors.TextMuted, fontSize = 11.5.sp)
                            }
                            HeadingStatusPill(
                                text = "${steps.size} step(s)",
                                accent = if (skill.enabled) HeadingColors.CyanBright else HeadingColors.TextSubtle
                            )
                        }
                        if (steps.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            steps.forEachIndexed { idx, step ->
                                Text(
                                    text = "${idx + 1}. [${step.toolId}] ${step.title}${if (step.argsSummary.isNotBlank()) " — ${step.argsSummary}" else ""}",
                                    color = HeadingColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onRunWorkflow(skill.slug) },
                            enabled = skill.enabled,
                            colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("workflow_run_${skill.slug}")
                        ) {
                            Icon(Icons.Default.PlayArrow, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (skill.enabled) "Execute Workflow" else "Disabled in Skill Editor",
                                color = HeadingColors.VoidBackground,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            RecentTaskReportsCard(reports = extensions.recentTaskReports)
        }
    }
}
