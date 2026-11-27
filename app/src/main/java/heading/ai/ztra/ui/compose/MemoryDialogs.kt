package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryEditDialog(
    memory: MemoryEntity,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var textDraft by remember(memory.id) { mutableStateOf(memory.rawText) }
    var categoryDraft by remember(memory.id) { mutableStateOf(memory.category) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HeadingColors.SurfaceCard,
        title = {
            Text(
                text = "Edit Memory Entry",
                color = HeadingColors.CyanBright,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memory_edit_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    label = { Text("Memory Content", color = HeadingColors.TextMuted) },
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeadingColors.CyanGlow,
                        unfocusedBorderColor = HeadingColors.BorderCyan,
                        focusedTextColor = HeadingColors.TextPrimary,
                        unfocusedTextColor = HeadingColors.TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_edit_input")
                )
                Text("Category", color = HeadingColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MemoryEntity.ALL_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = categoryDraft.equals(cat, ignoreCase = true),
                            onClick = { categoryDraft = cat },
                            label = { Text(cat, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.24f),
                                selectedLabelColor = HeadingColors.CyanBright,
                                labelColor = HeadingColors.TextMuted
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val clean = textDraft.trim()
                    if (clean.isNotEmpty()) {
                        onSave(clean, categoryDraft)
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("memory_edit_save_btn")
            ) {
                Text("Save", color = HeadingColors.CyanGlow, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text("Cancel", color = HeadingColors.TextMuted)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryRetentionCard(
    retentionDays: Int = 0,
    onSelectRetentionDays: (Int) -> Unit = {},
    onPurgeExpired: suspend () -> Int = { 0 },
    onPurgeResult: (Int) -> Unit = {}
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    HudCard(
        borderColor = HeadingColors.BorderCyan,
        modifier = Modifier.testTag("memory_retention_card")
    ) {
        Text(
            text = "Data Retention & Privacy Policy",
            color = HeadingColors.CyanBright,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "• Storage: Stored strictly on-device in Room SQLite.\n" +
                "• Secret Guard: Passwords, OTP codes, and API keys are automatically blocked from Memory.\n" +
                "• Auto-TTL: Configure expiration for newly saved memories or purge expired records now.",
            color = HeadingColors.TextMuted,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(0 to "Never Expire", 7 to "7 Days", 30 to "30 Days", 90 to "90 Days").forEach { (days, label) ->
                FilterChip(
                    selected = retentionDays == days,
                    onClick = { onSelectRetentionDays(days) },
                    label = { Text(label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.24f),
                        selectedLabelColor = HeadingColors.CyanBright,
                        labelColor = HeadingColors.TextMuted
                    ),
                    modifier = Modifier.testTag("mem_ttl_chip_$days")
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        androidx.compose.material3.OutlinedButton(
            onClick = {
                scope.launch {
                    val removed = onPurgeExpired()
                    onPurgeResult(removed)
                }
            },
            border = BorderStroke(1.dp, HeadingColors.BorderCyan),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("mem_purge_expired_btn")
        ) {
            Text("Purge Expired Entries Now", color = HeadingColors.CyanBright, fontSize = 12.sp)
        }
    }
}

@Composable
fun MemoryClearConfirmDialog(
    count: Int,
    onConfirmClear: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HeadingColors.SurfaceCard,
        title = { Text("Clear All Memories?", color = HeadingColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "All $count saved entries will be removed from local Room storage.",
                color = HeadingColors.TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.testTag("memory_clear_confirm_dialog")
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirmClear, modifier = Modifier.testTag("memory_clear_confirm_yes")) {
                Text("Clear All", color = HeadingColors.NeonRed, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = HeadingColors.TextMuted)
            }
        }
    )
}
