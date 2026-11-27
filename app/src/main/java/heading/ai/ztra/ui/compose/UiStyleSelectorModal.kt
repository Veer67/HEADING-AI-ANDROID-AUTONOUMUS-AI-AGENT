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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingThemeRegistry
import heading.ai.ztra.ui.theme.HeadingUiStyle

/**
 * Interactive UI Style & Appearance Studio allowing live selection among curated UI presets.
 */
@Composable
fun UiStyleSelectorModal(
    currentStyle: HeadingUiStyle,
    reducedMotion: Boolean,
    networkMode: NetworkMode,
    onSelectStyle: (HeadingUiStyle) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onChangeNetworkMode: (NetworkMode) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD801050D))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        HudCard(
            borderColor = HeadingColors.BorderCyanBright,
            chamferDp = 16,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .clickable(enabled = false, onClick = {})
                .testTag("ui_style_selector_dialog")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = "UI Style Studio",
                        tint = HeadingColors.CyanGlow,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "UI Style Studio",
                        color = HeadingColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ui_style_close_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close UI Style Studio", tint = HeadingColors.CyanBright)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Select a visual interface preset. Changes preview and save immediately across all screens.",
                    color = HeadingColors.TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )

                HeadingUiStyle.entries.forEach { style ->
                    UiStylePreviewCard(
                        style = style,
                        selected = style == currentStyle,
                        onSelect = { onSelectStyle(style) }
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reduced Motion", color = HeadingColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Pause continuous orb rotation for battery or comfort", color = HeadingColors.TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = reducedMotion,
                        onCheckedChange = onToggleReducedMotion,
                        colors = SwitchDefaults.colors(checkedThumbColor = HeadingColors.CyanGlow),
                        modifier = Modifier.testTag("appearance_reduced_motion_switch")
                    )
                }

                Text("Network Execution Policy", color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                NetworkMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onChangeNetworkMode(mode) }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (networkMode == mode) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                            contentDescription = mode.label,
                            tint = if (networkMode == mode) HeadingColors.CyanGlow else HeadingColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(mode.label, color = HeadingColors.TextPrimary, fontSize = 13.sp)
                            Text(mode.description, color = HeadingColors.TextMuted, fontSize = 10.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HeadingColors.CyanCore,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("ui_style_done_btn")
            ) {
                Text("Apply & Close", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun UiStylePreviewCard(
    style: HeadingUiStyle,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val previewPalette = HeadingThemeRegistry.paletteFor(style)
    val previewShape = if (style.useCutCorners) CutCornerShape(10.dp) else RoundedCornerShape(12.dp)
    val borderColor = if (selected) previewPalette.cyanGlow else previewPalette.borderCyan

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 82.dp)
            .clip(previewShape)
            .background(
                Brush.horizontalGradient(
                    listOf(previewPalette.voidBackground, previewPalette.surfaceCard, previewPalette.radialCenter.copy(alpha = 0.55f))
                )
            )
            .border(BorderStroke(if (selected) 1.8.dp else 1.1.dp, borderColor), previewShape)
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .testTag("ui_style_option_${style.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Mini visual swatch & core orb preview
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                if (style == HeadingUiStyle.ARC_REACTOR_TACTICAL) previewPalette.telemetryGold else previewPalette.cyanBright,
                                previewPalette.cyanCore,
                                previewPalette.voidBackground
                            )
                        )
                    )
                    .border(1.5.dp, previewPalette.cyanGlow, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.AutoAwesome,
                    contentDescription = style.displayName,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = style.displayName,
                        color = previewPalette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = previewPalette.cyanCore.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(0.8.dp, previewPalette.cyanGlow.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = style.badge,
                            color = previewPalette.cyanBright,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = style.recommendation,
                    color = previewPalette.telemetryGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = style.summary,
                    color = previewPalette.textMuted,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
