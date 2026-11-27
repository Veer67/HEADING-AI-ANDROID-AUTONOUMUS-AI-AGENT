package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.automation.safety.SafetyPolicyEngine
import heading.ai.ztra.automation.task.TaskExecutionStore
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.ui.components.HeadingAdaptiveGrid
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec

private data class TaskWorkflowItem(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * Screen 6: Task Execution matching Reference Image 1 (col 1 row 2) with adaptive 1/2-col workflows.
 */
@Composable
fun TasksAndSafetyScreen(
    activeTaskState: TaskExecutionStore.State?,
    accessibilityEnabled: Boolean,
    networkMode: NetworkMode,
    onChangeNetworkMode: (NetworkMode) -> Unit,
    onResumeTask: () -> Unit,
    onCancelTask: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onNavigate: (HeadingScreen) -> Unit,
    onLaunchTaskPrompt: (String) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions()
) {
    BackHandler(onBack = onBack)
    val scroll = rememberScrollState()
    val layout = LocalHeadingLayoutSpec.current
    var showResumeConfirm by remember { mutableStateOf(false) }
    var executionTab by remember(networkMode) {
        mutableStateOf(
            when (networkMode) {
                NetworkMode.OFFLINE_ONLY, NetworkMode.LAN_ONLY -> "OFFLINE"
                NetworkMode.ASK_BEFORE_CLOUD -> "HYBRID"
                NetworkMode.ONLINE_ALLOWED -> "ONLINE"
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(bottom = 20.dp)
    ) {
        HeadingTopBar(
            title = "Task Execution",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(onClick = { onNavigate(HeadingScreen.TOOLS) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Task options", tint = HeadingColors.CyanBright)
                }
            }
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 860.dp) {
            HeadingSegmentedTabBar(
                tabs = listOf(
                    Triple("Online", executionTab == "ONLINE", "task_mode_online"),
                    Triple("Hybrid", executionTab == "HYBRID", "task_mode_hybrid"),
                    Triple("Offline", executionTab == "OFFLINE", "task_mode_offline")
                ),
                onSelectIndex = { idx ->
                    when (idx) {
                        0 -> {
                            executionTab = "ONLINE"
                            onChangeNetworkMode(NetworkMode.ONLINE_ALLOWED)
                        }
                        1 -> {
                            executionTab = "HYBRID"
                            onChangeNetworkMode(NetworkMode.ASK_BEFORE_CLOUD)
                        }
                        else -> {
                            executionTab = "OFFLINE"
                            onChangeNetworkMode(NetworkMode.OFFLINE_ONLY)
                        }
                    }
                }
            )

            val workflowItems = listOf(
                TaskWorkflowItem(
                    icon = Icons.Default.Smartphone,
                    title = "App Navigation",
                    subtitle = "Open and perform actions",
                    testTag = "task_cat_app_nav",
                    onClick = { onLaunchTaskPrompt("Plan step-by-step navigation to open and use: ") }
                ),
                TaskWorkflowItem(
                    icon = Icons.Default.SettingsApplications,
                    title = "Local Tasks",
                    subtitle = "Manage files, settings & more",
                    testTag = "task_cat_local",
                    onClick = { onNavigate(HeadingScreen.SKILLS) }
                ),
                TaskWorkflowItem(
                    icon = Icons.Default.Language,
                    title = "Web Actions",
                    subtitle = "Search, browse & interact",
                    testTag = "task_cat_web",
                    onClick = { onLaunchTaskPrompt("Plan a safe web lookup or browser task for: ") }
                ),
                TaskWorkflowItem(
                    icon = Icons.Default.FolderOpen,
                    title = "File Operations",
                    subtitle = "Read, write & manage files",
                    testTag = "task_cat_files",
                    onClick = { onNavigate(HeadingScreen.TOOLS) }
                )
            )

            HeadingAdaptiveGrid(
                items = workflowItems,
                columns = if (layout.useTwoColumnCards) 2 else 1,
                horizontalSpacing = 10.dp,
                verticalSpacing = 10.dp
            ) { item, cellModifier ->
                Box(modifier = cellModifier) {
                    SettingsRowCard(
                        icon = item.icon,
                        title = item.title,
                        subtitle = item.subtitle,
                        testTag = item.testTag,
                        onClick = item.onClick
                    )
                }
            }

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

            RecentTaskReportsCard(reports = extensions.recentTaskReports)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Active Tasks", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "View All >",
                    color = HeadingColors.CyanBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable { onNavigate(HeadingScreen.TOOLS) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            HudCard(
                borderColor = HeadingColors.BorderCyanBright,
                onClick = if (activeTaskState == null) ({ onNavigate(HeadingScreen.TOOLS) }) else null
            ) {
                if (activeTaskState == null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(HeadingColors.NeonGreen.copy(alpha = 0.22f))
                                .border(1.dp, HeadingColors.NeonGreen, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = HeadingColors.NeonGreen, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ready for Multi-Step Tasks", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Select a workflow above or speak a command", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = HeadingColors.CyanBright)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = HeadingColors.NeonGreen, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(activeTaskState.goal, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("${activeTaskState.status} • ${activeTaskState.totalDeviceActions} device actions", color = HeadingColors.CyanBright, fontSize = 11.sp)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = HeadingColors.CyanBright)
                    }
                    if (activeTaskState.blocker.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Blocker: ${activeTaskState.blocker}", color = HeadingColors.TelemetryGold, fontSize = 12.sp)
                    }
                    if (activeTaskState.plan.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        activeTaskState.plan.forEachIndexed { idx, step ->
                            val done = idx < activeTaskState.completedSteps.size
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (done) HeadingColors.NeonGreen else HeadingColors.TextSubtle,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("${idx + 1}. $step", color = if (done) HeadingColors.TextPrimary else HeadingColors.TextMuted, fontSize = 12.sp)
                            }
                        }
                    }
                    if (activeTaskState.failedActions > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${activeTaskState.failedActions} failed action(s) recorded — review blocker before retrying.",
                            color = HeadingColors.NeonRed,
                            fontSize = 11.sp
                        )
                    }
                    if (activeTaskState.completedActions.isNotEmpty() || activeTaskState.notes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Execution Logs", color = HeadingColors.CyanBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        (activeTaskState.completedActions.takeLast(3) + activeTaskState.notes.takeLast(3)).forEach { logLine ->
                            Text("• $logLine", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    if (activeTaskState.isActive) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showResumeConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("task_resume_btn")
                            ) {
                                Text(if (activeTaskState.failedActions > 0) "Confirm & Retry" else "Approve / Resume", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onCancelTask,
                                border = BorderStroke(1.dp, HeadingColors.NeonRed),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("task_cancel_btn")
                            ) {
                                Text("Cancel", color = HeadingColors.NeonRed, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (extensions.taskHistory.isNotEmpty()) {
                HudCard(modifier = Modifier.testTag("task_history_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Task History (${extensions.taskHistory.size})", color = HeadingColors.CyanBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = extensions.onClearTaskHistory, modifier = Modifier.testTag("task_history_clear_btn")) {
                            Text("Clear", color = HeadingColors.NeonRed, fontSize = 11.sp)
                        }
                    }
                    extensions.taskHistory.take(5).forEach { hist ->
                        Text(
                            text = "${hist.status}: ${hist.goal} (${hist.stepsCompleted}/${hist.totalSteps} steps)",
                            color = HeadingColors.TextPrimary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hist.verificationNote.isNotBlank()) {
                            Text(hist.verificationNote, color = HeadingColors.TextMuted, fontSize = 10.sp)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }

            HudCard(borderColor = if (accessibilityEnabled) HeadingColors.NeonGreen else HeadingColors.BorderCyan) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Default.Security,
                            contentDescription = null,
                            tint = if (accessibilityEnabled) HeadingColors.NeonGreen else HeadingColors.CyanGlow,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.padding(end = 8.dp)) {
                            Text(
                                "Accessibility & Financial Safety",
                                color = HeadingColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (accessibilityEnabled) "Active • Banking/OTP apps hard-blocked" else "Optional • Disabled until granted by user",
                                color = HeadingColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenAccessibilitySettings,
                        border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("tasks_accessibility_btn")
                    ) {
                        Text(if (accessibilityEnabled) "Manage" else "Enable", color = HeadingColors.CyanBright, fontSize = 12.sp)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Hard-blocked (${SafetyPolicyEngine.toolCatalog.size} guarded tools): banking, UPI, passwords & OTPs.",
                    color = HeadingColors.NeonRed,
                    fontSize = 11.sp
                )
            }
        }
    }

    if (showResumeConfirm && activeTaskState != null) {
        AlertDialog(
            onDismissRequest = { showResumeConfirm = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Confirm Task Execution?", color = HeadingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Resume automation for '${activeTaskState.goal}'? Banking/OTP screens remain hard-blocked.",
                    color = HeadingColors.TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.testTag("task_resume_confirm_dialog")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResumeConfirm = false
                        onResumeTask()
                    },
                    modifier = Modifier.testTag("task_resume_confirm_yes")
                ) {
                    Text("Approve", color = HeadingColors.CyanGlow, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResumeConfirm = false }) {
                    Text("Cancel", color = HeadingColors.TextMuted)
                }
            }
        )
    }
}
