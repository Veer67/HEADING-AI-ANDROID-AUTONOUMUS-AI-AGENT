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
    VOICE, VOICE_ASSISTANT, PROVIDERS, TOOLS_HUB, TOOLS, SKILLS, VOICE_LIBRARY,
    MEMORY, DEVICE_INTEL, PERMISSIONS, SCREEN_AWARENESS, DIAGNOSTICS,
    MCP_HUB, UBUNTU_CONTROL, APPEARANCE, CHAT_DATA, NOTIFICATIONS, APP_INFO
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
                withStyle(SpanStyle(color = HeadingColors.TextPrimary, fontWeight = FontWeight.ExtraBold)) {
                    append(titleLeft)
                }
                withStyle(SpanStyle(color = HeadingColors.CyanGlow, fontWeight = FontWeight.ExtraBold)) {
                    append(titleRight)
                }
            },
            fontSize = 19.sp,
            letterSpacing = 1.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = HeadingColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.8.sp,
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
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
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

/**
 * Custom cached Canvas modifier adding Image 2's double hairline inner HUD contour + corner flare glints.
 */
fun Modifier.hudFrameDecoration(
    chamferDp: Dp = 12.dp,
    accentColor: Color = HeadingColors.CyanBright
): Modifier {
    val useCutCorners = HeadingThemeRegistry.activeStyle.useCutCorners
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

/**
 * Reference Image 2 chamfered octagonal HUD container with luminous cyan edge styling.
 */
@Composable
fun HudCard(
    modifier: Modifier = Modifier,
    borderColor: Color = HeadingColors.BorderCyan,
    chamferDp: Int = 12,
    horizontalPadding: Dp = 13.dp,
    verticalPadding: Dp = 11.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = HeadingHudShape(chamferDp.dp)
    val base = modifier
        .fillMaxWidth()
        .background(HeadingBrushes.CardBackgroundGradient, shape)
        .border(1.3.dp, borderColor, shape)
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

/**
 * Unified chamfered segmented tab bar matching Reference Image 1 (AI Models Installed/Discover & Task Execution Online/Hybrid/Offline).
 */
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
            .background(HeadingColors.SurfaceCard, shape)
            .border(1.25.dp, HeadingColors.BorderCyan, shape)
    ) {
        tabs.forEachIndexed { idx, (label, selected, tag) ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 42.dp)
                    .background(
                        if (selected) HeadingColors.CyanCore.copy(alpha = 0.28f) else Color.Transparent
                    )
                    .drawBehind {
                        if (selected) {
                            drawLine(
                                color = HeadingColors.CyanGlow,
                                start = Offset(6.dp.toPx(), size.height - 1.dp.toPx()),
                                end = Offset(size.width - 6.dp.toPx(), size.height - 1.dp.toPx()),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        if (idx < tabs.lastIndex) {
                            drawLine(
                                color = HeadingColors.BorderCyan.copy(alpha = 0.7f),
                                start = Offset(size.width, 6.dp.toPx()),
                                end = Offset(size.width, size.height - 6.dp.toPx()),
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
                    fontWeight = FontWeight.Bold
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
    val shape = HeadingHudShape(10.dp)
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        shape = shape,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .clip(shape)
            .background(HeadingBrushes.PrimaryCtaGradient)
            .border(1.3.dp, HeadingColors.CyanBright.copy(alpha = 0.92f), shape)
            .hudFrameDecoration(chamferDp = 10.dp, accentColor = Color.White.copy(alpha = 0.88f))
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Text(
            text = text,
            color = HeadingColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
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
        color = accent.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.78f)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(accent, RoundedCornerShape(50))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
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
    val badgeShape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(badgeShape)
            .background(Brush.linearGradient(listOf(Color(0xFF1A8BFF), Color(0xFF0A4EB8), Color(0xFF062C75))))
            .border(1.2.dp, HeadingColors.CyanBright.copy(alpha = 0.85f), badgeShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(iconSize))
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
