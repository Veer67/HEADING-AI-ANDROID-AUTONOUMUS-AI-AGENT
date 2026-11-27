package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TaskAlt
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.memory.MemoryEntity
import heading.ai.ztra.ui.components.EmptyState
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingHudShape
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec
import kotlinx.coroutines.launch

private fun MemoryEntity.belongsToConversationGroup(): Boolean =
    category.equals(MemoryEntity.CATEGORY_PERSONAL, ignoreCase = true) ||
        category.equals(MemoryEntity.CATEGORY_CONTACTS, ignoreCase = true) ||
        category.equals(MemoryEntity.CATEGORY_NOTES, ignoreCase = true) ||
        category.contains("fact", ignoreCase = true) ||
        category.contains("project", ignoreCase = true) ||
        category.contains("identity", ignoreCase = true)

private fun MemoryEntity.belongsToTaskGroup(): Boolean =
    category.equals(MemoryEntity.CATEGORY_ROUTINES, ignoreCase = true) ||
        category.contains("task", ignoreCase = true) ||
        category.contains("routine", ignoreCase = true) ||
        category.contains("habit", ignoreCase = true)

private fun MemoryEntity.belongsToPreferenceGroup(): Boolean =
    category.equals(MemoryEntity.CATEGORY_PREFERENCES, ignoreCase = true) ||
        category.contains("pref", ignoreCase = true) ||
        category.contains("favorite", ignoreCase = true)

/**
 * Screen 10: Memory Center matching Reference Image 1 (col 5 row 2) with cybernetic brain visual,
 * truthful local Room database counts, logical group/category filters, and full CRUD/export controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryCenterScreen(
    memories: List<MemoryEntity>,
    onSearchChanged: (String) -> Unit,
    onAddMemory: suspend (String) -> String,
    onDeleteMemory: (Long) -> Unit,
    onExportJson: suspend () -> String,
    onClearAll: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions()
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var newMemoryText by remember { mutableStateOf("") }
    var showManagerControls by remember { mutableStateOf(true) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var editingMemory by remember { mutableStateOf<MemoryEntity?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filtered = remember(memories, searchQuery, selectedCategory) {
        memories.filter { item ->
            val catOk = when (selectedCategory) {
                "All" -> true
                "Conversation" -> item.belongsToConversationGroup()
                "Tasks" -> item.belongsToTaskGroup()
                "Preferences" -> item.belongsToPreferenceGroup()
                else -> item.category.equals(selectedCategory, ignoreCase = true)
            }
            val qOk = searchQuery.isBlank() ||
                item.rawText.contains(searchQuery, ignoreCase = true) ||
                item.category.contains(searchQuery, ignoreCase = true)
            catOk && qOk
        }
    }

    val conversationCount = remember(memories) { memories.count { it.belongsToConversationGroup() } }
    val taskCount = remember(memories) { memories.count { it.belongsToTaskGroup() } }
    val prefCount = remember(memories) { memories.count { it.belongsToPreferenceGroup() } }

    val layout = LocalHeadingLayoutSpec.current

    Column(modifier = Modifier.fillMaxSize()) {
        HeadingTopBar(
            title = "Memory Center",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(onClick = { showManagerControls = !showManagerControls }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Toggle memory tools", tint = HeadingColors.CyanBright)
                }
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxSize()
                    .padding(horizontal = layout.horizontalPadding)
                    .testTag("memory_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HeadingBrainGraphic()
                }
            }

            // Honest Local Memory Store Card (real count, never hardcoded fake percentages)
            item {
                val fillRatio = (memories.size.coerceAtMost(100) / 100f).coerceAtLeast(if (memories.isEmpty()) 0.05f else 0.14f)
                HudCard(borderColor = HeadingColors.BorderCyanBright) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Local Room Memory", color = HeadingColors.TextMuted, fontSize = 12.sp)
                            Text("${memories.size} Entries", color = HeadingColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                        HeadingStatusPill(
                            text = if (memories.isEmpty()) "Ready" else "Room Synced",
                            accent = HeadingColors.NeonGreen
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(HeadingHudShape(5.dp))
                            .background(HeadingColors.DeepNavy)
                            .border(1.dp, HeadingColors.BorderCyanBright, HeadingHudShape(5.dp))
                            .padding(2.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val barW = (size.width * fillRatio).coerceAtLeast(10.dp.toPx())
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    listOf(HeadingColors.CyanCore, HeadingColors.CyanGlow, HeadingColors.CyanBright)
                                ),
                                size = Size(barW, size.height),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                    }
                }
            }

            // 3 Visual Category Cards matching Image 1 col 5 row 2 (tap toggles group filter & scrolls to items)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsRowCard(
                        icon = Icons.Default.ChatBubbleOutline,
                        title = "Conversation Memory",
                        subtitle = "$conversationCount personal, contact & chat notes",
                        testTag = "mem_cat_conversation",
                        onClick = {
                            selectedCategory = if (selectedCategory == "Conversation") "All" else "Conversation"
                            showManagerControls = true
                            scope.launch { listState.animateScrollToItem(4) }
                        }
                    )
                    SettingsRowCard(
                        icon = Icons.Default.TaskAlt,
                        title = "Task Memory",
                        subtitle = "$taskCount routine, habit & task notes",
                        testTag = "mem_cat_task",
                        onClick = {
                            selectedCategory = if (selectedCategory == "Tasks") "All" else "Tasks"
                            showManagerControls = true
                            scope.launch { listState.animateScrollToItem(4) }
                        }
                    )
                    SettingsRowCard(
                        icon = Icons.Default.Settings,
                        title = "Saved Preferences",
                        subtitle = "$prefCount user preferences & favorites",
                        testTag = "mem_cat_prefs",
                        onClick = {
                            selectedCategory = if (selectedCategory == "Preferences") "All" else "Preferences"
                            showManagerControls = true
                            scope.launch { listState.animateScrollToItem(4) }
                        }
                    )
                }
            }

            item {
                HeadingPrimaryButton(
                    text = "Manage Memory >",
                    testTag = "memory_manage_toggle_btn",
                    onClick = {
                        showManagerControls = !showManagerControls
                        if (showManagerControls) {
                            scope.launch { listState.animateScrollToItem(4) }
                        }
                    }
                )
            }

            if (showManagerControls) {
                item {
                    HudCard {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                onSearchChanged(it)
                            },
                            label = { Text("Search Room memories...", color = HeadingColors.TextMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HeadingColors.CyanGlow,
                                unfocusedBorderColor = HeadingColors.BorderCyan,
                                focusedTextColor = HeadingColors.TextPrimary,
                                unfocusedTextColor = HeadingColors.TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("memory_search_input")
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        val categories = listOf("All", "Conversation", "Tasks") + MemoryEntity.ALL_CATEGORIES
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            categories.distinct().forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.24f),
                                        selectedLabelColor = HeadingColors.CyanBright,
                                        labelColor = HeadingColors.TextMuted
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newMemoryText,
                                onValueChange = { newMemoryText = it },
                                label = { Text("Add fact or preference (no OTPs)", color = HeadingColors.TextMuted) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = HeadingColors.CyanGlow,
                                    unfocusedBorderColor = HeadingColors.BorderCyan,
                                    focusedTextColor = HeadingColors.TextPrimary,
                                    unfocusedTextColor = HeadingColors.TextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("memory_add_input")
                            )
                            Button(
                                onClick = {
                                    val text = newMemoryText.trim()
                                    if (text.isNotEmpty()) {
                                        scope.launch {
                                            val result = onAddMemory(text)
                                            feedbackMessage = result
                                            if (!result.startsWith("Blocked")) {
                                                newMemoryText = ""
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = HeadingColors.CyanCore),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("memory_add_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Save memory", tint = HeadingColors.VoidBackground)
                            }
                        }

                        if (!feedbackMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = feedbackMessage!!,
                                color = if (feedbackMessage!!.startsWith("Blocked")) HeadingColors.NeonRed else HeadingColors.NeonGreen,
                                fontSize = 12.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val json = onExportJson()
                                        clipboard.setText(AnnotatedString(json))
                                        feedbackMessage = "Copied redacted JSON export (${memories.size} items)"
                                    }
                                },
                                border = BorderStroke(1.dp, HeadingColors.BorderCyan),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("memory_export_btn")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export JSON", color = HeadingColors.CyanBright, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { showClearConfirm = true },
                                border = BorderStroke(1.dp, HeadingColors.NeonRed),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("memory_clear_all_btn")
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, tint = HeadingColors.NeonRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear", color = HeadingColors.NeonRed, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyState(
                        title = "No Memories Found",
                        message = if (memories.isEmpty()) {
                            "Room SQLite Memory Core is ready. Save your first preference or note above."
                        } else {
                            "No stored memories match '$searchQuery' in $selectedCategory."
                        },
                        actionLabel = if (selectedCategory != "All" || searchQuery.isNotBlank()) "Reset Filters" else null,
                        onAction = {
                            selectedCategory = "All"
                            searchQuery = ""
                            onSearchChanged("")
                        }
                    )
                }
            } else {
                items(filtered, key = { it.id }) { mem ->
                    HudCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${mem.category.uppercase()} • ${mem.formattedDate}",
                                    color = HeadingColors.CyanBright,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(text = mem.rawText, color = HeadingColors.TextPrimary, fontSize = 13.sp)
                            }
                            Row {
                                IconButton(
                                    onClick = { editingMemory = mem },
                                    modifier = Modifier.size(48.dp).testTag("mem_edit_btn_${mem.id}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit memory", tint = HeadingColors.CyanBright)
                                }
                                IconButton(onClick = { onDeleteMemory(mem.id) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete memory", tint = HeadingColors.NeonRed)
                                }
                            }
                        }
                    }
                }
            }
            item {
                MemoryRetentionCard(
                    retentionDays = extensions.memoryRetentionDays,
                    onSelectRetentionDays = extensions.onChangeMemoryRetentionDays,
                    onPurgeExpired = extensions.onPurgeExpiredMemories,
                    onPurgeResult = { count ->
                        feedbackMessage = "Purged $count expired memory item(s)."
                    }
                )
            }
        }
        }
    }

    editingMemory?.let { target ->
        MemoryEditDialog(
            memory = target,
            onSave = { updatedText, updatedCategory ->
                extensions.onUpdateMemory(target, updatedText, updatedCategory)
                feedbackMessage = "Memory updated"
            },
            onDismiss = { editingMemory = null }
        )
    }

    if (showClearConfirm) {
        MemoryClearConfirmDialog(
            count = memories.size,
            onConfirmClear = {
                showClearConfirm = false
                onClearAll()
                feedbackMessage = "Memory Core cleared"
            },
            onDismiss = { showClearConfirm = false }
        )
    }
}
