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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.repository.ChatSession
import heading.ai.ztra.ui.components.EmptyState
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ChatFilterTab(val label: String) {
    ALL("All"),
    RECENT("Recent"),
    FAVORITES("Favorites")
}

/**
 * Panel 2: Conversation List / Chat Landing with All | Recent | Favorites filtering,
 * search bar, session actions (open, favorite, delete), New Conversation CTA, and FAB.
 */
@Composable
fun ChatLandingScreen(
    sessions: List<ChatSession>,
    activeSessionId: String,
    activeProviderLabel: String,
    onSelectSession: (String) -> Unit,
    onNewConversation: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onClearAllSessions: () -> Unit,
    onBack: () -> Unit,
    onOpenVoiceAssistant: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var searchQuery by remember { mutableStateOf("") }
    var searchVisible by remember { mutableStateOf(false) }
    var activeFilter by remember { mutableStateOf(ChatFilterTab.ALL) }
    var showOverflow by remember { mutableStateOf(false) }
    var pendingDeleteSession by remember { mutableStateOf<ChatSession?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }
    val layout = LocalHeadingLayoutSpec.current

    val filteredSessions = remember(sessions, searchQuery, activeFilter) {
        val base = when (activeFilter) {
            ChatFilterTab.ALL -> sessions
            ChatFilterTab.RECENT -> sessions.sortedByDescending { it.updatedAt }.take(8)
            ChatFilterTab.FAVORITES -> sessions.filter { it.isFavorite }
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) base else base.filter { s ->
            s.title.lowercase().contains(q) || s.turns.any {
                it.userTranscript.lowercase().contains(q) || it.headingResponse.lowercase().contains(q)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HeadingTopBar(
                title = "Chat",
                showBack = true,
                showOrbBadge = false,
                onLeadingClick = onBack,
                onOrbClick = onOpenVoiceAssistant,
                trailingContent = {
                    IconButton(
                        onClick = { searchVisible = !searchVisible },
                        modifier = Modifier.size(48.dp).testTag("chat_landing_search_toggle")
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Search conversations", tint = HeadingColors.CyanBright)
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflow = true },
                            modifier = Modifier.size(48.dp).testTag("chat_landing_overflow_btn")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Conversation actions", tint = HeadingColors.CyanBright)
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false },
                            containerColor = HeadingColors.DeepNavy
                        ) {
                            DropdownMenuItem(
                                text = { Text("New Conversation", color = HeadingColors.TextPrimary) },
                                leadingIcon = { Icon(Icons.Default.AddComment, null, tint = HeadingColors.CyanGlow) },
                                onClick = {
                                    showOverflow = false
                                    onNewConversation()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Clear All Conversations", color = HeadingColors.NeonRed) },
                                leadingIcon = { Icon(Icons.Default.DeleteSweep, null, tint = HeadingColors.NeonRed) },
                                onClick = {
                                    showOverflow = false
                                    confirmClearAll = true
                                }
                            )
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .padding(horizontal = layout.horizontalPadding)
                    .testTag("chat_landing_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (searchVisible) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search conversations...", color = HeadingColors.TextMuted) },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.Search, null, tint = HeadingColors.CyanGlow) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, "Clear search", tint = HeadingColors.TextMuted)
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HeadingColors.CyanGlow,
                                unfocusedBorderColor = HeadingColors.BorderCyan,
                                focusedTextColor = HeadingColors.TextPrimary,
                                unfocusedTextColor = HeadingColors.TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("chat_landing_search_input")
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChatFilterTab.entries.forEach { tab ->
                            FilterChip(
                                selected = activeFilter == tab,
                                onClick = { activeFilter = tab },
                                label = { Text(tab.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = HeadingColors.CyanCore.copy(alpha = 0.28f),
                                    selectedLabelColor = HeadingColors.CyanBright,
                                    labelColor = HeadingColors.TextMuted
                                ),
                                modifier = Modifier.testTag("chat_filter_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                item {
                    HudCard(
                        borderColor = HeadingColors.BorderCyanBright,
                        chamferDp = 14,
                        onClick = onNewConversation,
                        modifier = Modifier.testTag("chat_landing_new_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HudSquareIconBadge(
                                icon = Icons.Default.AddComment,
                                contentDescription = "Start new conversation",
                                size = 44.dp,
                                iconSize = 22.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "New Conversation",
                                    color = HeadingColors.TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Start a fresh chat with HEADING • ${activeProviderLabel.substringBefore("•").trim()}",
                                    color = HeadingColors.TextMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (filteredSessions.isEmpty()) {
                    item {
                        EmptyState(
                            title = if (searchQuery.isNotBlank()) "No Matching Conversations" else if (activeFilter == ChatFilterTab.FAVORITES) "No Favorites Yet" else "No Conversations Yet",
                            message = if (searchQuery.isNotBlank()) {
                                "Try a different keyword or clear search."
                            } else if (activeFilter == ChatFilterTab.FAVORITES) {
                                "Star important chats to keep them pinned under Favorites."
                            } else {
                                "Tap New Conversation above to begin chatting with HEADING AI."
                            }
                        )
                    }
                } else {
                    items(filteredSessions, key = { it.id }) { session ->
                        ChatSessionItemCard(
                            session = session,
                            isCurrent = session.id == activeSessionId,
                            onClick = { onSelectSession(session.id) },
                            onToggleFavorite = { onToggleFavorite(session.id) },
                            onRequestDelete = { pendingDeleteSession = session }
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(78.dp)) }
            }
        }

        FloatingActionButton(
            onClick = onNewConversation,
            containerColor = HeadingColors.CyanCore,
            contentColor = HeadingColors.VoidBackground,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 18.dp)
                .testTag("chat_landing_fab")
        ) {
            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "New Chat")
        }
    }

    pendingDeleteSession?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSession = null },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Delete Conversation?", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = {
                Text(
                    "Remove \"${target.title}\" (${target.turns.size} turns) permanently from local chat storage?",
                    color = HeadingColors.TextMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSession(target.id)
                        pendingDeleteSession = null
                    },
                    modifier = Modifier.testTag("confirm_delete_session_yes")
                ) {
                    Text("Delete", color = HeadingColors.NeonRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSession = null }) {
                    Text("Cancel", color = HeadingColors.TextMuted)
                }
            }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            containerColor = HeadingColors.SurfaceCard,
            title = { Text("Clear All Conversations?", color = HeadingColors.TextPrimary, fontSize = 16.sp) },
            text = {
                Text(
                    "All locally saved conversations will be deleted. Memory Core facts stay intact.",
                    color = HeadingColors.TextMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        onClearAllSessions()
                    },
                    modifier = Modifier.testTag("confirm_clear_all_sessions_yes")
                ) {
                    Text("Clear All", color = HeadingColors.NeonRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text("Cancel", color = HeadingColors.TextMuted)
                }
            }
        )
    }
}

@Composable
private fun ChatSessionItemCard(
    session: ChatSession,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val lastTurn = session.turns.lastOrNull()
    val preview = lastTurn?.headingResponse?.takeIf { it.isNotBlank() }
        ?: lastTurn?.userTranscript?.takeIf { it.isNotBlank() }
        ?: "Empty session — tap to continue"
    val timeLabel = remember(session.updatedAt) {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(session.updatedAt))
    }

    HudCard(
        borderColor = if (isCurrent) HeadingColors.BorderCyanBright else HeadingColors.BorderCyan,
        chamferDp = 12,
        onClick = onClick,
        modifier = Modifier.testTag("chat_landing_session_${session.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeadingBrandLogoMark(size = 40.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = session.title,
                        color = HeadingColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = timeLabel,
                        color = HeadingColors.TextSubtle,
                        fontSize = 10.sp
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = preview,
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${session.turns.size} turns${if (isCurrent) " • Active" else ""}",
                    color = if (isCurrent) HeadingColors.CyanBright else HeadingColors.TextSubtle,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(44.dp).testTag("fav_session_${session.id}")
            ) {
                Icon(
                    imageVector = if (session.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = if (session.isFavorite) "Remove favorite" else "Favorite conversation",
                    tint = if (session.isFavorite) HeadingColors.TelemetryGold else HeadingColors.TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onRequestDelete,
                modifier = Modifier.size(44.dp).testTag("delete_session_${session.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete conversation",
                    tint = HeadingColors.TextMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}
