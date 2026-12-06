package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ui.theme.HeadingBrushes
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingHudShape
import heading.ai.ztra.ui.theme.HeadingThemeRegistry

enum class HeadingScreen {
    HOME, CHAT_LANDING, CHAT, HUB, SETTINGS, AI_MODELS, TASKS,
    VOICE, VOICE_ASSISTANT, VOICE_ENROLLMENT, PROVIDERS, TOOLS_HUB, TOOLS, SKILLS, VOICE_LIBRARY,
    MEMORY, DEVICE_INTEL, PERMISSIONS, SCREEN_AWARENESS, DIAGNOSTICS,
    MCP_HUB, UBUNTU_CONTROL, BROWSER, IMAGE_STUDIO, TERMUX_BRIDGE,
    APPEARANCE, CHAT_DATA, NOTIFICATIONS, APP_INFO,
    AGENT_HUB, WORKFLOW_STUDIO, OFFLINE_AI, DESKTOP_CONNECTION, DESKTOP_AGENT,
    VIEWER_3D, PROJECTS, AUTOMATION_SCHEDULE, AI_SETTINGS, DEVICE_SETTINGS, PRIVACY_SECURITY
}

@Composable
fun HeadingWordmark(
    titleLeft: String = "HEADING ",
    titleRight: String = "AI",
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = HeadingColors.TextPrimary, fontWeight = FontWeight.Bold)) {
                    append(titleLeft)
                }
                withStyle(SpanStyle(color = HeadingColors.CyanGlow, fontWeight = FontWeight.Bold)) {
                    append(titleRight)
                }
            },
            fontSize = 18.sp,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = HeadingColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HeadingTopBar(
    title: String? = null,
    subtitle: String? = null,
    wordmarkLeft: String = "HEADING ",
    wordmarkRight: String = "AI",
    showBack: Boolean = false,
    showOrbBadge: Boolean = true,
    onLeadingClick: () -> Unit,
    onOrbClick: () -> Unit,
    leadingTestTag: String = if (showBack) "top_back_button" else "top_menu_button",
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onLeadingClick,
            modifier = Modifier.size(48.dp).testTag(leadingTestTag)
        ) {
            Icon(
                imageVector = if (showBack) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Menu,
                contentDescription = if (showBack) "Navigate back" else "Open menu",
                tint = HeadingColors.CyanBright
            )
        }

        Box(
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            if (title != null) {
                Text(
                    text = title,
                    color = HeadingColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                HeadingWordmark(titleLeft = wordmarkLeft, titleRight = wordmarkRight, subtitle = subtitle)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (trailingContent != null) {
                trailingContent()
            }
            if (showOrbBadge) {
                Box(
                    modifier = Modifier.size(48.dp).clickable(onClick = onOrbClick).testTag("top_orb_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    HeadingMiniOrb(size = 34.dp)
                }
            } else if (trailingContent == null) {
                Spacer(modifier = Modifier.size(48.dp))
            }
        }
    }
}

fun Modifier.hudFrameDecoration(
    chamferDp: Dp = 12.dp,
    accentColor: Color = HeadingColors.CyanBright
): Modifier {
    val activeStyle = HeadingThemeRegistry.activeStyle
    if (activeStyle == heading.ai.ztra.ui.theme.HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL) {
        return this
    }
    val useCutCorners = activeStyle.useCutCorners
    return drawWithCache {
        val c = chamferDp.toPx()
        val w = size.width
        val h = size.height
        val inset = 3.5.dp.toPx()
        val ic = (c - inset * 0.65f).coerceAtLeast(3f)

        val innerPath = Path().apply {
            moveTo(inset + ic, inset)
            lineTo(w - inset - ic, inset)
            lineTo(w - inset, inset + ic)
            lineTo(w - inset, h - inset - ic)
            lineTo(w - inset - ic, h - inset)
            lineTo(inset + ic, h - inset)
            lineTo(inset, h - inset - ic)
            lineTo(inset, inset + ic)
            close()
        }
        val innerStroke = Stroke(width = 0.9.dp.toPx())
        val arm = 14.dp.toPx()
        val yTop = 1.dp.toPx()
        val yBot = h - 1.dp.toPx()
        val glintStroke = 1.8.dp.toPx()
        val topRimBrush = Brush.horizontalGradient(listOf(Color.Transparent, accentColor.copy(alpha = 0.65f), Color.Transparent))

        onDrawBehind {
            if (useCutCorners) {
                drawPath(innerPath, color = HeadingColors.BorderInnerHairline, style = innerStroke)
                drawLine(accentColor.copy(alpha = 0.85f), Offset(c, yTop), Offset(c + arm, yTop), glintStroke, StrokeCap.Round)
                drawLine(accentColor.copy(alpha = 0.85f), Offset(w - c - arm, yBot), Offset(w - c, yBot), glintStroke, StrokeCap.Round)
            } else {
                drawLine(topRimBrush, Offset(w * 0.16f, yTop), Offset(w * 0.84f, yTop), 1.3.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
fun HudCard(
    modifier: Modifier = Modifier,
    borderColor: Color = HeadingColors.BorderCyan,
    chamferDp: Int = 12,
    horizontalPadding: Dp = 14.dp,
    verticalPadding: Dp = 12.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = HeadingHudShape(chamferDp.dp)
    val isMinimal = HeadingThemeRegistry.activeStyle == heading.ai.ztra.ui.theme.HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL
    val borderStrokeWidth = if (isMinimal) 1.dp else 1.35.dp
    val base = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(HeadingBrushes.CardBackgroundGradient, shape)
        .border(borderStrokeWidth, borderColor, shape)
        .hudFrameDecoration(chamferDp = chamferDp.dp, accentColor = borderColor)

    val interactive = if (onClick != null) {
        base.clickable(onClick = onClick)
    } else {
        base
    }

    Column(
        modifier = interactive.padding(horizontal = horizontalPadding, vertical = verticalPadding),
        content = content
    )
}

@Composable
fun HeadingSegmentedTabBar(
    tabs: List<Triple<String, Boolean, String>>,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = HeadingHudShape(10.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(HeadingColors.DeepNavy, shape)
            .border(1.dp, HeadingColors.BorderCyan, shape)
    ) {
        tabs.forEachIndexed { idx, (label, selected, tag) ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
                    .background(
                        if (selected) HeadingColors.SurfaceElevated else Color.Transparent
                    )
                    .drawBehind {
                        if (selected) {
                            drawLine(
                                color = HeadingColors.CyanGlow,
                                start = Offset(12.dp.toPx(), size.height - 1.5.dp.toPx()),
                                end = Offset(size.width - 12.dp.toPx(), size.height - 1.5.dp.toPx()),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        if (idx < tabs.lastIndex) {
                            drawLine(
                                color = HeadingColors.BorderCyan.copy(alpha = 0.65f),
                                start = Offset(size.width, 8.dp.toPx()),
                                end = Offset(size.width, size.height - 8.dp.toPx()),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }
                    .clickable { onSelectIndex(idx) }
                    .testTag(tag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) HeadingColors.TextPrimary else HeadingColors.TextMuted,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun HeadingPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val isMinimal = HeadingThemeRegistry.activeStyle == heading.ai.ztra.ui.theme.HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL
    val pillShape = if (isMinimal) RoundedCornerShape(12.dp) else RoundedCornerShape(50)
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        shape = pillShape,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(pillShape)
            .background(HeadingBrushes.PrimaryCtaGradient)
            .border(1.dp, if (isMinimal) HeadingColors.CyanGlow.copy(alpha = 0.45f) else HeadingColors.CyanBright.copy(alpha = 0.94f), pillShape)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Text(
            text = text,
            color = HeadingColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
        )
    }
}

@Composable
fun HeadingStatusPill(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(accent, CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun HudSquareIconBadge(
    icon: ImageVector,
    contentDescription: String?,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val isMinimal = HeadingThemeRegistry.activeStyle == heading.ai.ztra.ui.theme.HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL
    val badgeShape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(badgeShape)
            .background(
                if (isMinimal) {
                    Brush.linearGradient(listOf(HeadingColors.SurfaceElevated, HeadingColors.DeepNavy))
                } else {
                    Brush.linearGradient(listOf(Color(0xFF21A6FF), Color(0xFF0A5CE0), Color(0xFF062C7A)))
                }
            )
            .border(1.dp, if (isMinimal) HeadingColors.BorderCyanBright else HeadingColors.CyanBright.copy(alpha = 0.9f), badgeShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isMinimal) HeadingColors.CyanGlow else Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun HudGreenCheckBadge(
    contentDescription: String?,
    size: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF2BFF9E), Color(0xFF00C86F))))
            .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = Icons.Default.Check, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(size * 0.62f))
    }
}
