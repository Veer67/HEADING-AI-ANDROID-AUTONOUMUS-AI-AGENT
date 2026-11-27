package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.automation.skills.SkillExecutionReport
import heading.ai.ztra.automation.skills.SkillValidationResult
import heading.ai.ztra.data.memory.SkillEntity
import heading.ai.ztra.data.memory.SkillVersionEntity
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SkillsManagerScreen(
    skills: List<SkillEntity>,
    draftValidation: SkillValidationResult? = null,
    lastExecutionReport: SkillExecutionReport? = null,
    onGenerateDraft: (String) -> Unit = {},
    onSaveSkillMarkdown: (String, String) -> Unit = { _, _ -> },
    onDiscardDraft: () -> Unit = {},
    onToggleSkillEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onRunSkill: (String) -> Unit = {},
    onDuplicateSkill: (String, String) -> Unit = { _, _ -> },
    onDeleteSkill: (String) -> Unit = {},
    onLoadVersions: suspend (String) -> List<SkillVersionEntity> = { emptyList() },
    onRestoreVersion: (String, Long) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("ALL") }
    var draftPrompt by remember { mutableStateOf("") }
    var editingSkill by remember { mutableStateOf<SkillEntity?>(null) }
    var editorMarkdown by remember { mutableStateOf("") }
    var deleteCandidate by remember { mutableStateOf<SkillEntity?>(null) }
    var versionTargetSlug by remember { mutableStateOf<String?>(null) }
    var versionList by remember { mutableStateOf<List<SkillVersionEntity>>(emptyList()) }

    val visibleSkills = remember(skills, filter) {
        when (filter) {
            "BUILTIN" -> skills.filter { it.sourceType == SkillEntity.SOURCE_BUILTIN }
            "CUSTOM" -> skills.filter { it.sourceType != SkillEntity.SOURCE_BUILTIN }
            "DISABLED" -> skills.filter { !it.enabled }
            else -> skills
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 18.dp)
    ) {
        HeadingTopBar(
            subtitle = "SKILLS ENGINE",
            showBack = true,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay
        )

        HeadingResponsiveBody(verticalSpacing = 12.dp, overrideMaxWidth = 900.dp) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ToolFilterChip("All (${skills.size})", filter == "ALL", "skills_filter_all") { filter = "ALL" }
                ToolFilterChip("Built-in", filter == "BUILTIN", "skills_filter_builtin") { filter = "BUILTIN" }
                ToolFilterChip("Custom", filter == "CUSTOM", "skills_filter_custom") { filter = "CUSTOM" }
                ToolFilterChip("Disabled", filter == "DISABLED", "skills_filter_disabled") { filter = "DISABLED" }
            }

            HudCard {
                Text("Natural-Language SKILL.md Draft Builder", color = HeadingColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = draftPrompt,
                    onValueChange = { draftPrompt = it },
                    placeholder = { Text("Describe a workflow (e.g. battery & memory health check)...", fontSize = 13.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("skills_draft_prompt_input")
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onGenerateDraft(draftPrompt) },
                    colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("skills_generate_draft_btn")
                ) {
                    Text("Generate Draft (Preview First)", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                }

                if (draftValidation != null) {
                    Spacer(Modifier.height(10.dp))
                    HudCard(
                        borderColor = if (draftValidation.valid) HeadingColors.NeonGreen else HeadingColors.NeonRed,
                        modifier = Modifier.testTag("skills_draft_preview_card")
                    ) {
                        val doc = draftValidation.parsed
                        Text(
                            text = if (draftValidation.valid) "Validated Draft Preview: ${doc?.name ?: "Skill"}" else "Draft Errors: ${draftValidation.errors.joinToString()}",
                            color = if (draftValidation.valid) HeadingColors.NeonGreen else HeadingColors.NeonRed,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        if (doc != null) {
                            Spacer(Modifier.height(4.dp))
                            Text("Tools: ${doc.requiredTools.joinToString()}", color = HeadingColors.CyanBright, fontSize = 11.sp)
                            Text(doc.rawMarkdown, color = HeadingColors.TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (draftValidation.valid) {
                                    Button(
                                        onClick = {
                                            onSaveSkillMarkdown(doc.rawMarkdown, "Saved approved NL draft")
                                            draftPrompt = ""
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.NeonGreen),
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("skills_save_draft_btn")
                                    ) {
                                        Text("Save Validated Skill", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(onClick = onDiscardDraft, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                                    Text("Discard", color = HeadingColors.TextMuted)
                                }
                            }
                        }
                    }
                }
            }

            if (lastExecutionReport != null) {
                HudCard(borderColor = if (lastExecutionReport.status == "COMPLETED") HeadingColors.NeonGreen else HeadingColors.TelemetryGold) {
                    Text(
                        "Last Skill Run: ${lastExecutionReport.skillName} (${lastExecutionReport.status})",
                        color = HeadingColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(lastExecutionReport.summary, color = HeadingColors.CyanBright, fontSize = 12.sp)
                    lastExecutionReport.stepReports.forEach { step ->
                        Text(
                            "${step.stepOrder}. [${step.toolId}] ${step.status}: ${step.outputSummary}",
                            color = HeadingColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            visibleSkills.forEach { skill ->
                HudCard(modifier = Modifier.testTag("skill_card_${skill.slug}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(skill.name, color = HeadingColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text("${skill.sourceType} • v${skill.version} • ${skill.category}", color = HeadingColors.CyanBright, fontSize = 11.sp)
                        }
                        Switch(
                            checked = skill.enabled,
                            onCheckedChange = { onToggleSkillEnabled(skill.slug, it) },
                            modifier = Modifier.testTag("skill_toggle_${skill.slug}")
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(skill.description, color = HeadingColors.TextMuted, fontSize = 12.sp)
                    Text("Tools: ${skill.requiredToolsCsv.ifBlank { "none" }}", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { onRunSkill(skill.slug) },
                            colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("skill_run_${skill.slug}")
                        ) {
                            Text("Run", color = HeadingColors.VoidBackground, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                editingSkill = skill
                                editorMarkdown = skill.markdownContent
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("skill_edit_${skill.slug}")
                        ) {
                            Text("Edit MD", color = HeadingColors.CyanBright)
                        }
                        OutlinedButton(
                            onClick = { onDuplicateSkill(skill.slug, "${skill.name} Copy") },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("skill_dup_${skill.slug}")
                        ) {
                            Text("Duplicate", color = HeadingColors.TextPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    versionList = onLoadVersions(skill.slug)
                                    versionTargetSlug = skill.slug
                                }
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("skill_versions_${skill.slug}")
                        ) {
                            Text("Versions", color = HeadingColors.TextMuted)
                        }
                        if (skill.sourceType != SkillEntity.SOURCE_BUILTIN) {
                            OutlinedButton(
                                onClick = { deleteCandidate = skill },
                                border = BorderStroke(1.dp, HeadingColors.NeonRed),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("skill_delete_${skill.slug}")
                            ) {
                                Text("Delete", color = HeadingColors.NeonRed)
                            }
                        }
                    }
                }
            }
        }
    }

    editingSkill?.let { target ->
        AlertDialog(
            onDismissRequest = { editingSkill = null },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Edit ${target.name} (SKILL.md)", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = {
                OutlinedTextField(
                    value = editorMarkdown,
                    onValueChange = { editorMarkdown = it },
                    minLines = 8,
                    maxLines = 14,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary,
                        focusedBorderColor = HeadingColors.CyanGlow
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSaveSkillMarkdown(editorMarkdown, "Edited SKILL.md via Compose")
                    editingSkill = null
                }) {
                    Text("Save", color = HeadingColors.CyanGlow)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSkill = null }) {
                    Text("Cancel", color = HeadingColors.TextMuted)
                }
            }
        )
    }

    versionTargetSlug?.let { slug ->
        AlertDialog(
            onDismissRequest = { versionTargetSlug = null },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Version History: $slug", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (versionList.isEmpty()) {
                        Text("No saved versions yet.", color = HeadingColors.TextMuted, fontSize = 12.sp)
                    } else {
                        versionList.take(8).forEach { ver ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("v${ver.version}", color = HeadingColors.CyanBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(ver.changeNote.ifBlank { "Snapshot" }, color = HeadingColors.TextMuted, fontSize = 11.sp)
                                }
                                TextButton(onClick = {
                                    onRestoreVersion(slug, ver.id)
                                    versionTargetSlug = null
                                }) {
                                    Text("Restore", color = HeadingColors.CyanGlow)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { versionTargetSlug = null }) {
                    Text("Close", color = HeadingColors.TextMuted)
                }
            }
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Delete '${target.name}'?", color = HeadingColors.TextPrimary) },
            text = { Text("This custom Markdown skill will be removed from Room storage.", color = HeadingColors.TextMuted) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteSkill(target.slug)
                    deleteCandidate = null
                }) {
                    Text("Delete", color = HeadingColors.NeonRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Cancel", color = HeadingColors.TextMuted)
                }
            }
        )
    }
}
