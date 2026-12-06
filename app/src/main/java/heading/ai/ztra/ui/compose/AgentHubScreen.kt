package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.repository.AgentProfileItem
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors

/**
 * Screen 04: Agent Hub with 9 built-in specialized agent roles, custom agent builder,
 * scoped permission chips, and direct objective execution via AgentOrchestrator.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgentHubScreen(
    extensions: HeadingAppExtensions,
    onNavigate: (HeadingScreen) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var filterMode by remember { mutableStateOf("ALL") }
    var selectedAgentId by remember(extensions.agentProfiles.size) {
        mutableStateOf(extensions.agentProfiles.firstOrNull()?.id ?: "agent-orchestrator")
    }
    var objectiveDraft by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filteredAgents = extensions.agentProfiles.filter {
        when (filterMode) {
            "BUILTIN" -> it.isBuiltIn
            "CUSTOM" -> !it.isBuiltIn
            else -> true
        }
    }
    val selectedAgent = extensions.agentProfiles.firstOrNull { it.id == selectedAgentId }
        ?: extensions.agentProfiles.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("agent_hub_screen")
    ) {
        HeadingTopBar(
            title = "Agent Hub",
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Multi-Agent Coordinator", color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${extensions.agentProfiles.count { it.isBuiltIn }} built-in roles • ${extensions.agentProfiles.count { !it.isBuiltIn }} custom agents",
                            color = HeadingColors.TextMuted,
                            fontSize = 11.5.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { showCreateDialog = true },
                        border = BorderStroke(1.dp, HeadingColors.CyanBright),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("agent_create_btn")
                    ) {
                        Icon(Icons.Default.Add, null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Custom", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf("ALL" to "All Roles", "BUILTIN" to "Built-In (9)", "CUSTOM" to "Custom").forEach { (key, label) ->
                        FilterChip(
                            selected = filterMode == key,
                            onClick = { filterMode = key },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.22f),
                                selectedLabelColor = HeadingColors.CyanBright,
                                labelColor = HeadingColors.TextMuted
                            ),
                            modifier = Modifier.testTag("agent_filter_${key.lowercase()}")
                        )
                    }
                }
            }

            if (selectedAgent != null) {
                HudCard(borderColor = HeadingColors.CyanGlow, chamferDp = 12, modifier = Modifier.testTag("agent_dispatch_card")) {
                    Text(
                        text = "Dispatch to ${selectedAgent.name}",
                        color = HeadingColors.CyanBright,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(selectedAgent.systemPrompt, color = HeadingColors.TextMuted, fontSize = 11.5.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = objectiveDraft,
                        onValueChange = { objectiveDraft = it },
                        label = { Text("Task objective for ${selectedAgent.name}", color = HeadingColors.TextMuted) },
                        placeholder = { Text("e.g., Check battery health and summarize status", color = HeadingColors.TextSubtle) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HeadingColors.CyanGlow,
                            unfocusedBorderColor = HeadingColors.BorderCyan,
                            focusedTextColor = HeadingColors.TextPrimary,
                            unfocusedTextColor = HeadingColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("agent_objective_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (objectiveDraft.isNotBlank()) {
                                    extensions.onLaunchAgentTask(selectedAgent.name, objectiveDraft.trim())
                                    objectiveDraft = ""
                                }
                            },
                            enabled = objectiveDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("agent_launch_btn")
                        ) {
                            Icon(Icons.Default.PlayArrow, null, tint = HeadingColors.VoidBackground, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Assign & Run", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onNavigate(HeadingScreen.WORKFLOW_STUDIO) },
                            border = BorderStroke(1.dp, HeadingColors.BorderCyanBright),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("agent_open_workflows_btn")
                        ) {
                            Text("Workflows", color = HeadingColors.CyanBright, fontSize = 12.sp)
                        }
                    }
                }
            }

            filteredAgents.forEach { agent ->
                val isSelected = agent.id == selectedAgentId
                HudCard(
                    borderColor = if (isSelected) HeadingColors.CyanBright else HeadingColors.BorderCyan,
                    chamferDp = 12,
                    onClick = { selectedAgentId = agent.id },
                    modifier = Modifier.testTag("agent_card_${agent.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            HudSquareIconBadge(icon = Icons.Default.SmartToy, contentDescription = agent.name, size = 38.dp, iconSize = 20.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(agent.name, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(agent.roleTitle, color = HeadingColors.CyanBright, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            HeadingStatusPill(
                                text = if (agent.isBuiltIn) "Built-In" else "Custom",
                                accent = if (agent.isBuiltIn) HeadingColors.CyanGlow else HeadingColors.NeonGreen
                            )
                            if (!agent.isBuiltIn) {
                                IconButton(
                                    onClick = { extensions.onDeleteCustomAgent(agent.id) },
                                    modifier = Modifier.size(48.dp).testTag("agent_delete_${agent.id}")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, "Delete custom agent", tint = HeadingColors.NeonRed)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(agent.description, color = HeadingColors.TextMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        agent.scopes.forEach { scope ->
                            HeadingStatusPill(text = scope, accent = HeadingColors.TextMuted)
                        }
                    }
                }
            }

            RecentTaskReportsCard(reports = extensions.recentTaskReports)
        }
    }

    if (showCreateDialog) {
        CreateCustomAgentDialog(
            onDismiss = { showCreateDialog = false },
            onSave = { name, role, desc, prompt, scopes ->
                extensions.onSaveCustomAgent(null, name, role, desc, prompt, scopes)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun CreateCustomAgentDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, role: String, desc: String, prompt: String, scopes: List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    val allScopes = listOf("Planning", "Safe Browser", "Tools", "Memory", "Desktop", "SAF", "Skills")
    var selectedScopes by remember { mutableStateOf(setOf("Planning", "Memory")) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HeadingColors.SurfaceCard,
        title = { Text("Create Custom Agent", color = HeadingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).testTag("agent_create_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Agent Name", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("agent_dialog_name_input")
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Specialization / Role", color = HeadingColors.TextMuted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("agent_dialog_role_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Short Description", color = HeadingColors.TextMuted) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Behavior Instructions", color = HeadingColors.TextMuted) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Permission Scopes", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                allScopes.chunked(3).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowItems.forEach { sc ->
                            val picked = sc in selectedScopes
                            FilterChip(
                                selected = picked,
                                onClick = { selectedScopes = if (picked) selectedScopes - sc else selectedScopes + sc },
                                label = { Text(sc, fontSize = 10.sp) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, role, description, prompt, selectedScopes.toList()) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                modifier = Modifier.testTag("agent_dialog_save_btn")
            ) {
                Text("Save Agent", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = HeadingColors.TextMuted) }
        }
    )
}
