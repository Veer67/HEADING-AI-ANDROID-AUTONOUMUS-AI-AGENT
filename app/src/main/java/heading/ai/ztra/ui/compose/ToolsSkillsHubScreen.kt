package heading.ai.ztra.ui.compose

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ui.components.HeadingAdaptiveGrid
import heading.ai.ztra.ui.components.HeadingResponsiveBody
import heading.ai.ztra.ui.theme.HeadingBrushes
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingHudShape
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec

private data class QuickToolHubTile(
    val title: String,
    val icon: ImageVector,
    val tag: String,
    val onTap: () -> Unit
)

/**
 * Screen 9: Tools & Skills Hub matching Reference Image 1 (col 4 row 2) with adaptive grid columns.
 * Every tile routes to a live feature (no placeholder or dead buttons).
 */
@Composable
fun ToolsSkillsHubScreen(
    onOpenToolsRegistry: () -> Unit,
    onOpenSkillsManager: () -> Unit,
    onOpenTasks: () -> Unit,
    onPickDocument: () -> Unit,
    onPrefillChat: (String) -> Unit,
    onBack: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    extensions: HeadingAppExtensions = HeadingAppExtensions()
) {
    BackHandler(onBack = onBack)
    val layout = LocalHeadingLayoutSpec.current
    var showCalculatorDialog by remember { mutableStateOf(false) }

    val tiles = listOf(
        QuickToolHubTile("File Manager", Icons.Default.FolderOpen, "tool_tile_files", onOpenToolsRegistry),
        QuickToolHubTile("Web Tools", Icons.Default.Public, "tool_tile_web") {
            onPrefillChat("Search and verify online information about: ")
        },
        QuickToolHubTile("App Controls", Icons.Default.PhoneAndroid, "tool_tile_app_ctrl", onOpenTasks),
        QuickToolHubTile("Calculator", Icons.Default.Calculate, "tool_tile_calc") {
            showCalculatorDialog = true
        },
        QuickToolHubTile("Search", Icons.Default.Search, "tool_tile_search") {
            onPrefillChat("Search web sources and summarize: ")
        },
        QuickToolHubTile("Image Gen", Icons.Default.Image, "tool_tile_image") {
            onPrefillChat("Create a detailed visual concept or image prompt for: ")
        },
        QuickToolHubTile("Code Tools", Icons.Default.Code, "tool_tile_code") {
            onPrefillChat("Review or write runnable Kotlin/Python code for: ")
        },
        QuickToolHubTile("PDF Tools", Icons.Default.Description, "tool_tile_pdf", onPickDocument),
        QuickToolHubTile("More Tools", Icons.Default.MoreHoriz, "tool_tile_more", onOpenSkillsManager)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 18.dp)
    ) {
        HeadingTopBar(
            title = "Tools & Skills",
            showBack = true,
            showOrbBadge = false,
            onLeadingClick = onBack,
            onOrbClick = onOpenVoiceOverlay,
            trailingContent = {
                IconButton(onClick = onOpenSkillsManager, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Skills Manager", tint = HeadingColors.CyanBright)
                }
            }
        )

        HeadingResponsiveBody(verticalSpacing = 10.dp) {
            HeadingAdaptiveGrid(
                items = tiles,
                columns = layout.toolsGridColumns,
                horizontalSpacing = 10.dp,
                verticalSpacing = 10.dp
            ) { tile, cellModifier ->
                val shape = HeadingHudShape(10.dp)
                Box(
                    modifier = cellModifier
                        .defaultMinSize(minHeight = 102.dp)
                        .clip(shape)
                        .background(HeadingBrushes.CardBackgroundGradient)
                        .border(1.25.dp, HeadingColors.BorderCyan, shape)
                        .hudFrameDecoration(chamferDp = 10.dp, accentColor = HeadingColors.CyanGlow)
                        .clickable(onClick = tile.onTap)
                        .testTag(tile.tag)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(
                                    androidx.compose.ui.graphics.Brush.radialGradient(
                                        listOf(HeadingColors.CyanGlow.copy(alpha = 0.28f), androidx.compose.ui.graphics.Color.Transparent)
                                    ),
                                    androidx.compose.foundation.shape.CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = tile.title,
                                tint = HeadingColors.CyanBright,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tile.title,
                            color = HeadingColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            lineHeight = 14.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            HeadingPrimaryButton(
                text = "Explore All Tools >",
                testTag = "tools_hub_explore_all_btn",
                onClick = onOpenToolsRegistry
            )

            HudCard(onClick = onOpenSkillsManager, modifier = Modifier.testTag("tools_hub_skills_btn")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Markdown Skills Engine", color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("Create, draft, version & execute verified SKILL.md plans", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                    Text("Open >", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showCalculatorDialog) {
        CalculatorDialog(
            onSendResultToChat = onPrefillChat,
            onDismiss = { showCalculatorDialog = false }
        )
    }

    val pdf = extensions.lastInspectedPdf
    if (pdf != null) {
        PdfInspectorDialog(
            pdfResult = pdf,
            onSummarizeInChat = { prompt ->
                extensions.onClearInspectedPdf()
                onPrefillChat(prompt)
            },
            onDismiss = { extensions.onClearInspectedPdf() }
        )
    }
}
