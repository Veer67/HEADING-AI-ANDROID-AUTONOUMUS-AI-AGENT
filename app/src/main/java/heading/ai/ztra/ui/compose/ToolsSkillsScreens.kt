package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.automation.browser.BrowserSessionSnapshot
import heading.ai.ztra.automation.device.AutoClickerState
import heading.ai.ztra.automation.skills.SkillExecutionReport
import heading.ai.ztra.automation.skills.SkillValidationResult
import heading.ai.ztra.automation.tools.ToolAccessType
import heading.ai.ztra.automation.tools.ToolInspectRecord
import heading.ai.ztra.data.memory.SkillEntity
import heading.ai.ztra.data.memory.SkillVersionEntity
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    records: List<ToolInspectRecord>,
    autoClickerState: AutoClickerState = AutoClickerState(),
    browserSession: BrowserSessionSnapshot = BrowserSessionSnapshot(),
    onEmergencyStopAutoClicker: () -> Unit = {},
    onResumeBrowserHandoff: () -> Unit = {},
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var activeFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var inspectedTool by remember { mutableStateOf<ToolInspectRecord?>(null) }

    val readCount = remember(records) { records.count { it.definition.accessType == ToolAccessType.READ } }
    val writeCount = remember(records) { records.count { it.definition.accessType != ToolAccessType.READ } }

    val filtered = remember(records, activeFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        records.filter { rec ->
            val d = rec.definition
            val matchesTab = when (activeFilter) {
                "READ" -> d.accessType == ToolAccessType.READ
                "WRITE" -> d.accessType == ToolAccessType.WRITE || d.accessType == ToolAccessType.AGENT
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                d.title.lowercase().contains(q) ||
                d.toolId.lowercase().contains(q) ||
                d.category.lowercase().contains(q) ||
                d.description.lowercase().contains(q)
            matchesTab && matchesQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 18.dp)
    ) {
        HeadingTopBar(
            subtitle = "TOOLS REGISTRY",
            showBack = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 12.dp, overrideMaxWidth = 900.dp) {
            Text(
                text = "Tools",
                color = HeadingColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${records.size} tools the agent can call",
                color = HeadingColors.CyanBright,
                fontSize = 13.sp,
                modifier = Modifier.testTag("tools_header_count")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolFilterChip(
                    label = "All (${records.size})",
                    selected = activeFilter == "ALL",
                    testTag = "tools_tab_all",
                    onClick = { activeFilter = "ALL" }
                )
                ToolFilterChip(
                    label = "Read ($readCount)",
                    selected = activeFilter == "READ",
                    testTag = "tools_tab_read",
                    onClick = { activeFilter = "READ" }
                )
                ToolFilterChip(
                    label = "Write ($writeCount)",
                    selected = activeFilter == "WRITE",
                    testTag = "tools_tab_write",
                    onClick = { activeFilter = "WRITE" }
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search tools by name, category, or ID...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search tools", tint = HeadingColors.CyanBright) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeadingColors.CyanGlow,
                    unfocusedBorderColor = HeadingColors.BorderCyan,
                    focusedTextColor = HeadingColors.TextPrimary,
                    unfocusedTextColor = HeadingColors.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tool_search_input")
            )

            if (autoClickerState.activeIndicatorVisible || browserSession.tabs.isNotEmpty() || browserSession.pendingHandoffReason != null) {
                HudCard(borderColor = HeadingColors.BorderCyanBright) {
                    Text(
                        "Controlled Automation & Browser Status",
                        color = HeadingColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Auto-Clicker: ${autoClickerState.status.name} (${autoClickerState.completedTaps}/${autoClickerState.maxRepeats} taps, >=100ms bound)",
                        color = HeadingColors.TextMuted,
                        fontSize = 12.sp
                    )
                    if (autoClickerState.activeIndicatorVisible) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = onEmergencyStopAutoClicker,
                            colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.NeonRed),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("autoclicker_emergency_stop")
                        ) {
                            Text("Emergency Stop Auto-Clicker", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Isolated Browser Tabs: ${browserSession.tabs.size} • ${browserSession.lastActionLog}",
                        color = HeadingColors.TextMuted,
                        fontSize = 12.sp
                    )
                    browserSession.pendingHandoffReason?.let { reason ->
                        Spacer(Modifier.height(8.dp))
                        Text("User Handoff Needed: $reason", color = HeadingColors.TelemetryGold, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onResumeBrowserHandoff,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Resume After User Handoff", color = HeadingColors.CyanBright)
                        }
                    }
                }
            }

            HudCard {
                if (filtered.isEmpty()) {
                    Text(
                        text = "No tools match '$searchQuery' in $activeFilter.",
                        color = HeadingColors.TextMuted,
                        fontSize = 13.sp
                    )
                } else {
                    filtered.forEachIndexed { idx, rec ->
                        val def = rec.definition
                        Surface(
                            onClick = { inspectedTool = rec },
                            color = androidx.compose.ui.graphics.Color.Transparent,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .testTag("tool_row_${def.toolId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text(
                                        text = def.title,
                                        color = HeadingColors.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${def.toolId} • ${def.category} • ${rec.availability.label}",
                                        color = HeadingColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    text = def.accessType.badge,
                                    color = if (def.accessType == ToolAccessType.READ) HeadingColors.NeonGreen else HeadingColors.CyanBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (idx < filtered.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = HeadingColors.BorderCyan.copy(alpha = 0.55f))
                        }
                    }
                }
            }
        }
    }

    inspectedTool?.let { rec ->
        val d = rec.definition
        AlertDialog(
            onDismissRequest = { inspectedTool = null },
            containerColor = HeadingColors.SurfaceCard,
            title = {
                Text("${d.title} (${d.accessType.badge})", color = HeadingColors.TextPrimary, fontSize = 16.sp)
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("tool_detail_dialog")
                ) {
                    Text(d.description, color = HeadingColors.TextPrimary, fontSize = 13.sp)
                    Text("Tool ID: ${d.toolId}", color = HeadingColors.CyanBright, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Text("Availability: ${rec.availability.label}", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    Text("Permission: ${d.requiredPermission}", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    Text("Risk Tier: ${d.riskTier.code} • Confirm: ${d.requiresConfirmation}", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    Text("Offline: ${d.supportsOffline} • Online: ${d.supportsOnline}", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    if (d.parameters.isNotEmpty()) {
                        Text("Parameters:", color = HeadingColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        d.parameters.forEach { p ->
                            Text("• ${p.name} (${p.type}${if (p.required) ", required" else ""}): ${p.description}", color = HeadingColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    Text("Last Run: ${rec.lastStatus} — ${rec.lastSummary}", color = HeadingColors.TextMuted, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { inspectedTool = null },
                    modifier = Modifier.testTag("tool_detail_close")
                ) {
                    Text("Close", color = HeadingColors.CyanGlow)
                }
            }
        )
    }
}

@Composable
internal fun ToolFilterChip(label: String, selected: Boolean, testTag: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 12.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.25f),
            selectedLabelColor = HeadingColors.CyanGlow,
            labelColor = HeadingColors.TextMuted
        ),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag(testTag)
    )
}
