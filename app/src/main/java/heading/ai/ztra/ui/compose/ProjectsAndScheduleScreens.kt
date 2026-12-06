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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.automation.task.BackgroundTaskStatus
import heading.ai.ztra.data.repository.ProjectWorkspaceItem
import heading.ai.ztra.ui.components.EmptyState
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors

/**
 * Screen 18: Projects Workspace — organize saved chats, SAF document notes, assigned agent roles,
 * and workflow instructions inside persisted local project spaces.
 */
@Composable
fun ProjectsWorkspaceScreen(
    extensions: HeadingAppExtensions,
    onOpenLinkedChat: (String) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("projects_workspace_screen")
    ) {
        HeadingTopBar(
            title = "Projects Workspace",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 820.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        HudSquareIconBadge(icon = Icons.Default.FolderSpecial, contentDescription = "Projects", size = 40.dp, iconSize = 22.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Personal AI Projects", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "${extensions.projectWorkspaces.size} saved project(s) • Link sessions, agents & notes",
                                color = HeadingColors.TextMuted,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showCreateDialog = true },
                        border = BorderStroke(1.dp, HeadingColors.CyanBright),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("project_create_btn")
                    ) {
                        Icon(Icons.Default.Add, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (extensions.projectWorkspaces.isEmpty()) {
                EmptyState(
                    title = "No Projects Created Yet",
                    message = "Create a project workspace to group related conversations, an assigned specialist agent, and workflow notes."
                )
            } else {
                extensions.projectWorkspaces.forEach { project ->
                    val agentName = extensions.agentProfiles.firstOrNull { it.id == project.assignedAgentId }?.name ?: "Orchestrator Agent"
                    HudCard(
                        borderColor = HeadingColors.BorderCyan,
                        chamferDp = 12,
                        modifier = Modifier.testTag("project_card_${project.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(project.name, color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text("Agent: $agentName • ${project.linkedSessionIds.size} linked chat(s)", color = HeadingColors.CyanBright, fontSize = 11.sp)
                            }
                            IconButton(
                                onClick = { extensions.onDeleteProjectWorkspace(project.id) },
                                modifier = Modifier.size(48.dp).testTag("project_delete_${project.id}")
                            ) {
                                Icon(Icons.Default.DeleteOutline, "Delete project", tint = HeadingColors.NeonRed)
                            }
                        }
                        if (project.summary.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(project.summary, color = HeadingColors.TextMuted, fontSize = 12.sp)
                        }
                        if (project.workflowNote.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Workflow Note: ${project.workflowNote}", color = HeadingColors.TextSubtle, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val targetId = project.linkedSessionIds.firstOrNull() ?: extensions.activeChatSessionId
                                    onOpenLinkedChat(targetId)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("project_open_chat_${project.id}")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Chat, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Chat", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { extensions.onLinkSessionToProject(project.id, extensions.activeChatSessionId) },
                                border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("project_link_active_${project.id}")
                            ) {
                                Text("Link Active Chat", color = HeadingColors.CyanBright, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var summary by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var assignedAgentId by remember {
            mutableStateOf(extensions.agentProfiles.firstOrNull()?.id ?: "agent-orchestrator")
        }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Create Project Workspace", color = HeadingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("project_create_dialog")) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Project Name", color = HeadingColors.TextMuted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("project_name_input")
                    )
                    OutlinedTextField(
                        value = summary,
                        onValueChange = { summary = it },
                        label = { Text("Summary", color = HeadingColors.TextMuted) },
                        modifier = Modifier.fillMaxWidth().testTag("project_summary_input")
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Workflow Note", color = HeadingColors.TextMuted) },
                        modifier = Modifier.fillMaxWidth().testTag("project_note_input")
                    )
                    Text("Primary Agent", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        extensions.agentProfiles.take(3).forEach { agent ->
                            FilterChip(
                                selected = assignedAgentId == agent.id,
                                onClick = { assignedAgentId = agent.id },
                                label = { Text(agent.name.substringBefore(" "), fontSize = 10.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        extensions.onSaveProjectWorkspace(
                            ProjectWorkspaceItem(
                                name = name,
                                summary = summary,
                                assignedAgentId = assignedAgentId,
                                linkedSessionIds = listOf(extensions.activeChatSessionId),
                                workflowNote = note
                            )
                        )
                        showCreateDialog = false
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.testTag("project_save_btn")
                ) {
                    Text("Save Project", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel", color = HeadingColors.TextMuted) } }
        )
    }
}

/**
 * Screen 19: Automation & Schedule — backed by HeadingBackgroundTaskManager (WorkManager + AlarmManager).
 */
@Composable
fun AutomationScheduleScreen(
    extensions: HeadingAppExtensions,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var titleInput by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("health_snapshot") }
    var selectedDelaySec by remember { mutableLongStateOf(60L) }
    var useExactAlarm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("automation_schedule_screen")
    ) {
        HeadingTopBar(
            title = "Automation & Schedule",
            showBack = true,
            showOrbBadge = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp, overrideMaxWidth = 820.dp) {
            HudCard(borderColor = HeadingColors.BorderCyanBright, chamferDp = 12) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Schedule, null, tint = HeadingColors.CyanGlow, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Schedule Background Job", color = HeadingColors.CyanBright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Job Title", color = HeadingColors.TextMuted) },
                    placeholder = { Text("e.g., Daily battery & storage check", color = HeadingColors.TextSubtle) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("schedule_title_input")
                )
                Spacer(Modifier.height(8.dp))
                Text("Job Type", color = HeadingColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "health_snapshot" to "Health Check",
                        "reminder_notify" to "Reminder",
                        "memory_cleanup" to "Memory Prune"
                    ).forEach { (typeId, label) ->
                        FilterChip(
                            selected = selectedType == typeId,
                            onClick = { selectedType = typeId },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.22f),
                                selectedLabelColor = HeadingColors.CyanBright,
                                labelColor = HeadingColors.TextMuted
                            )
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Trigger Delay", color = HeadingColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0L to "Now", 30L to "30s", 300L to "5m", 900L to "15m").forEach { (sec, label) ->
                        FilterChip(
                            selected = selectedDelaySec == sec,
                            onClick = { selectedDelaySec = sec },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Timed Alarm Trigger (AlarmManager)", color = HeadingColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        Text("Off uses battery-friendly WorkManager queue", color = HeadingColors.TextMuted, fontSize = 10.5.sp)
                    }
                    Switch(
                        checked = useExactAlarm,
                        onCheckedChange = { useExactAlarm = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        extensions.onQueueBackgroundTask(
                            titleInput.ifBlank { "Scheduled HEADING Job" },
                            selectedType,
                            selectedDelaySec,
                            useExactAlarm && selectedDelaySec > 0L
                        )
                        titleInput = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("schedule_create_btn")
                ) {
                    Text("Enqueue / Schedule Task", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Scheduled Jobs (${extensions.backgroundTasks.size})", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                if (extensions.backgroundTasks.isNotEmpty()) {
                    TextButton(
                        onClick = extensions.onClearCompletedBackgroundTasks,
                        modifier = Modifier.testTag("schedule_clear_completed_btn")
                    ) {
                        Icon(Icons.Default.DeleteSweep, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Done", color = HeadingColors.CyanBright, fontSize = 12.sp)
                    }
                }
            }

            if (extensions.backgroundTasks.isEmpty()) {
                EmptyState(
                    title = "No Scheduled Automations",
                    message = "Create a background task above to run via WorkManager or timed AlarmManager triggers."
                )
            } else {
                extensions.backgroundTasks.forEach { task ->
                    val canCancel = task.status == BackgroundTaskStatus.ENQUEUED ||
                        task.status == BackgroundTaskStatus.SCHEDULED_ALARM ||
                        task.status == BackgroundTaskStatus.RUNNING
                    HudCard(borderColor = HeadingColors.BorderCyan, chamferDp = 12, modifier = Modifier.testTag("schedule_job_card_${task.taskId}")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(task.title, color = HeadingColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                Text("${task.scheduler} • ${task.summary}", color = HeadingColors.TextMuted, fontSize = 11.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                HeadingStatusPill(
                                    text = task.status.label,
                                    accent = when (task.status) {
                                        BackgroundTaskStatus.COMPLETED -> HeadingColors.NeonGreen
                                        BackgroundTaskStatus.FAILED, BackgroundTaskStatus.CANCELLED -> HeadingColors.NeonRed
                                        else -> HeadingColors.CyanBright
                                    }
                                )
                                if (canCancel) {
                                    IconButton(
                                        onClick = { extensions.onCancelBackgroundTask(task.taskId) },
                                        modifier = Modifier.size(48.dp).testTag("schedule_cancel_${task.taskId}")
                                    ) {
                                        Icon(Icons.Default.Cancel, "Cancel task", tint = HeadingColors.NeonRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
