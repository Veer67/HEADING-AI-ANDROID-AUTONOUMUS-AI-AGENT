package heading.ai.ztra.ui.compose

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.ui.theme.DevicePerformanceTier
import heading.ai.ztra.ui.theme.HeadingBrushes
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingHudShape
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec
import heading.ai.ztra.ui.theme.LocalHeadingPerformanceProfile
import heading.ai.ztra.ui.theme.LocalHeadingUiStyle

@Composable
fun HomeWelcomeBanner(
    displayUser: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val perf = LocalHeadingPerformanceProfile.current
    val currentStyle = LocalHeadingUiStyle.current
    val useCutCorners = currentStyle.useCutCorners
    val isMinimal = currentStyle == heading.ai.ztra.ui.theme.HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL
    val glassShape = RoundedCornerShape(if (isMinimal) 12.dp else 16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .then(
                if (!useCutCorners) {
                    Modifier
                        .clip(glassShape)
                        .background(HeadingBrushes.CardBackgroundGradient)
                        .border(if (isMinimal) 1.dp else 1.25.dp, if (isMinimal) HeadingColors.BorderCyan else HeadingColors.BorderCyanBright, glassShape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .testTag("home_welcome_card")
            .drawWithCache {
                val w = size.width
                val h = size.height
                val wing = 18.dp.toPx()
                val hexPath = Path().apply {
                    moveTo(wing, 0f)
                    lineTo(w - wing, 0f)
                    lineTo(w, h / 2f)
                    lineTo(w - wing, h)
                    lineTo(wing, h)
                    lineTo(0f, h / 2f)
                    close()
                }
                val hexInset = 3.5.dp.toPx()
                val innerWing = wing - hexInset * 0.6f
                val innerHex = Path().apply {
                    moveTo(hexInset + innerWing, hexInset)
                    lineTo(w - hexInset - innerWing, hexInset)
                    lineTo(w - hexInset, h / 2f)
                    lineTo(w - hexInset - innerWing, h - hexInset)
                    lineTo(hexInset + innerWing, h - hexInset)
                    lineTo(hexInset, h / 2f)
                    close()
                }
                val bgBrush = Brush.verticalGradient(
                    listOf(HeadingColors.SurfaceElevated.copy(alpha = 0.94f), HeadingColors.DeepNavy.copy(alpha = 0.96f))
                )
                val haloStroke = Stroke(width = 5.dp.toPx())
                val mainStroke = Stroke(width = 1.6.dp.toPx())
                val innerStroke = Stroke(width = 0.9.dp.toPx())
                val topY = 0.8.dp.toPx()
                val botY = h - 0.8.dp.toPx()
                val flareStroke = 1.8.dp.toPx()

                onDrawBehind {
                    if (useCutCorners) {
                        drawPath(path = hexPath, brush = bgBrush)
                        if (perf.enableMultiLayerGlow && perf.tier != DevicePerformanceTier.LOW) {
                            drawPath(path = hexPath, color = HeadingColors.CyanCore.copy(alpha = 0.32f), style = haloStroke)
                        }
                        drawPath(path = hexPath, color = HeadingColors.BorderCyanBright, style = mainStroke)
                        drawPath(path = innerHex, color = HeadingColors.BorderInnerHairline, style = innerStroke)
                        drawLine(Color.White.copy(alpha = 0.85f), Offset(w * 0.34f, topY), Offset(w * 0.66f, topY), flareStroke, StrokeCap.Round)
                        drawLine(HeadingColors.CyanGlow, Offset(w * 0.36f, botY), Offset(w * 0.64f, botY), flareStroke, StrokeCap.Round)
                    } else if (!isMinimal) {
                        drawLine(HeadingColors.CyanBright.copy(alpha = 0.72f), Offset(w * 0.22f, topY), Offset(w * 0.78f, topY), 1.3.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
            .padding(horizontal = if (useCutCorners) 24.dp else 18.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Hello $displayUser",
                color = HeadingColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "How can I help you today?",
                color = HeadingColors.TextMuted,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Open Chat",
            tint = HeadingColors.CyanBright,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(22.dp)
        )
    }
}

@Composable
fun HomeQuickTile(
    label: String,
    icon: ImageVector,
    badge: String?,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val layout = LocalHeadingLayoutSpec.current
    val isMinimal = LocalHeadingUiStyle.current == heading.ai.ztra.ui.theme.HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL
    val shape = HeadingHudShape(10.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = HeadingColors.SurfaceCard,
        border = BorderStroke(if (isMinimal) 1.dp else 1.25.dp, HeadingColors.BorderCyan),
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(HeadingBrushes.CardBackgroundGradient)
                .hudFrameDecoration(chamferDp = 10.dp, accentColor = HeadingColors.CyanGlow)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(
                            if (isMinimal) Brush.radialGradient(listOf(HeadingColors.SurfaceElevated, HeadingColors.SurfaceElevated))
                            else Brush.radialGradient(listOf(HeadingColors.CyanGlow.copy(alpha = 0.25f), Color.Transparent)),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = label, tint = if (isMinimal) HeadingColors.CyanGlow else HeadingColors.CyanBright, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = label,
                    color = HeadingColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = if (layout.isLargeFontScale) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            if (badge != null) {
                Text(
                    text = badge,
                    color = HeadingColors.NeonGreen,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(7.dp)
                )
            }
        }
    }
}

@Composable
internal fun ScreenVisionLiveBanner(onStopScreenSharing: () -> Unit) {
    Surface(
        color = HeadingColors.NeonRed.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, HeadingColors.NeonRed),
        shape = HeadingHudShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = "Screen sharing active",
                    tint = HeadingColors.NeonRed,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("SCREEN VISION LIVE", color = HeadingColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Surface(
                onClick = onStopScreenSharing,
                color = HeadingColors.NeonRed,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("stop_screen_share_banner_btn")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text("STOP", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun HomeInputComposerPill(
    homeInput: String,
    onValueChange: (String) -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    onSubmit: (String) -> Unit,
    onEmptySubmit: () -> Unit
) {
    val isMinimal = LocalHeadingUiStyle.current == heading.ai.ztra.ui.theme.HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL
    Surface(
        color = HeadingColors.SurfaceCard,
        border = BorderStroke(if (isMinimal) 1.dp else 1.3.dp, if (isMinimal) HeadingColors.BorderCyanBright else HeadingColors.BorderCyanBright),
        shape = RoundedCornerShape(if (isMinimal) 16.dp else 30.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isMinimal) Brush.verticalGradient(listOf(HeadingColors.SurfaceCard, HeadingColors.SurfaceCard))
                    else Brush.verticalGradient(listOf(HeadingColors.SurfaceElevated.copy(alpha = 0.85f), HeadingColors.DeepNavy.copy(alpha = 0.95f)))
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenVoiceOverlay,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("home_mic_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .then(
                            if (isMinimal) Modifier
                            else Modifier.drawBehind {
                                drawCircle(
                                    Brush.radialGradient(listOf(HeadingColors.CyanGlow.copy(alpha = 0.5f), Color.Transparent)),
                                    radius = size.minDimension * 0.68f
                                )
                            }
                        )
                        .clip(CircleShape)
                        .background(
                            if (isMinimal) Brush.radialGradient(listOf(HeadingColors.CyanCore, HeadingColors.CyanDeep))
                            else Brush.radialGradient(listOf(HeadingColors.CyanGlow, HeadingColors.CyanCore, HeadingColors.CyanDeep))
                        )
                        .border(1.dp, if (isMinimal) HeadingColors.CyanGlow.copy(alpha = 0.6f) else HeadingColors.CyanBright, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "Speak to HEADING", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (homeInput.isEmpty()) {
                    Text(
                        text = "Tap to speak or type...",
                        color = HeadingColors.TextMuted,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = homeInput,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(color = HeadingColors.TextPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(HeadingColors.CyanGlow),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            val trimmed = homeInput.trim()
                            if (trimmed.isNotEmpty()) {
                                onSubmit(trimmed)
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_input_field")
                )
            }

            IconButton(
                onClick = {
                    val trimmed = homeInput.trim()
                    if (trimmed.isNotEmpty()) {
                        onSubmit(trimmed)
                    } else {
                        onEmptySubmit()
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("home_send_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(HeadingColors.CyanCore.copy(alpha = 0.28f))
                        .border(1.2.dp, HeadingColors.CyanGlow, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Submit prompt", tint = HeadingColors.CyanBright, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}
