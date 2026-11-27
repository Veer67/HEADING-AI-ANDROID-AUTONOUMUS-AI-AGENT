package heading.ai.ztra.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.ui.compose.HeadingBottomDock
import heading.ai.ztra.ui.compose.HeadingNavigationRail
import heading.ai.ztra.ui.compose.HeadingOrb
import heading.ai.ztra.ui.compose.HeadingPrimaryButton
import heading.ai.ztra.ui.compose.HeadingScreen
import heading.ai.ztra.ui.compose.HeadingStatusPill
import heading.ai.ztra.ui.compose.HeadingTopBar
import heading.ai.ztra.ui.compose.HudCard
import heading.ai.ztra.ui.compose.HudSquareIconBadge
import heading.ai.ztra.ui.compose.ProviderBrandBadge
import heading.ai.ztra.ui.compose.SettingsRowCard
import heading.ai.ztra.ui.theme.DevicePerformanceTier
import heading.ai.ztra.ui.theme.HeadingBrushes
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingHudShape
import heading.ai.ztra.ui.theme.LocalHeadingPerformanceProfile

/**
 * HEADING AI Reference Design System Library:
 * Reusable, accessible (>= 48dp touch targets), performance-tiered Compose primitives.
 */

@Composable
fun NeonCard(
    modifier: Modifier = Modifier,
    borderColor: Color = HeadingColors.BorderCyan,
    chamferDp: Int = 12,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) = HudCard(
    modifier = modifier,
    borderColor = borderColor,
    chamferDp = chamferDp,
    onClick = onClick,
    content = content
)

@Composable
fun NeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) = HeadingPrimaryButton(
    text = text,
    onClick = onClick,
    modifier = modifier,
    testTag = testTag
)

@Composable
fun NeonOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = HeadingColors.CyanBright,
    icon: ImageVector? = null,
    testTag: String? = null
) {
    val shape = HeadingHudShape(10.dp)
    OutlinedButton(
        onClick = onClick,
        shape = shape,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.85f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun NeonIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = HeadingColors.CyanBright
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(48.dp)
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = tint)
    }
}

@Composable
fun NeonTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = HeadingColors.TextMuted) },
        singleLine = singleLine,
        shape = HeadingHudShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = HeadingColors.CyanGlow,
            unfocusedBorderColor = HeadingColors.BorderCyan,
            focusedTextColor = HeadingColors.TextPrimary,
            unfocusedTextColor = HeadingColors.TextPrimary
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun NeonBottomNavigation(
    currentScreen: HeadingScreen,
    onSelectScreen: (HeadingScreen) -> Unit
) = HeadingBottomDock(currentScreen = currentScreen, onSelectScreen = onSelectScreen)

@Composable
fun NeonNavigationRail(
    currentScreen: HeadingScreen,
    onSelectScreen: (HeadingScreen) -> Unit
) = HeadingNavigationRail(currentScreen = currentScreen, onSelectScreen = onSelectScreen)

@Composable
fun NeonTopBar(
    title: String?,
    showBack: Boolean = false,
    onLeadingClick: () -> Unit,
    onOrbClick: () -> Unit,
    trailingContent: (@Composable () -> Unit)? = null
) = HeadingTopBar(
    title = title,
    showBack = showBack,
    onLeadingClick = onLeadingClick,
    onOrbClick = onOrbClick,
    trailingContent = trailingContent
)

@Composable
fun StatusIndicator(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) = HeadingStatusPill(text = label, accent = accent, modifier = modifier)

@Composable
fun ProviderStatusCard(
    providerId: String,
    displayName: String,
    subtitle: String,
    statusText: String,
    statusColor: Color,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    HudCard(
        borderColor = if (isActive) HeadingColors.BorderCyanBright else HeadingColors.BorderCyan,
        chamferDp = 10,
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                ProviderBrandBadge(providerId = providerId, size = 34.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text(
                        text = displayName,
                        color = HeadingColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        color = HeadingColors.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusIndicator(label = statusText, accent = statusColor)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = HeadingColors.CyanBright, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun FeatureGridItem(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = 92.dp
) {
    val shape = HeadingHudShape(10.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = HeadingColors.SurfaceCard,
        border = BorderStroke(1.25.dp, HeadingColors.BorderCyan),
        modifier = modifier.defaultMinSize(minHeight = minHeight)
    ) {
        Column(
            modifier = Modifier
                .background(HeadingBrushes.CardBackgroundGradient)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            HudSquareIconBadge(icon = icon, contentDescription = title, size = 36.dp, iconSize = 20.dp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                color = HeadingColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SettingsListItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) = SettingsRowCard(
    icon = icon,
    title = title,
    subtitle = subtitle,
    testTag = testTag,
    onClick = onClick
)

@Composable
fun AIOrb(
    conversationState: ConversationState,
    audioLevel: Float,
    isOnline: Boolean,
    hasError: Boolean = false,
    reducedMotion: Boolean = false,
    size: Dp = 224.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) = HeadingOrb(
    conversationState = conversationState,
    audioLevel = audioLevel,
    isOnline = isOnline,
    hasError = hasError,
    reducedMotion = reducedMotion,
    size = size,
    onClick = onClick,
    modifier = modifier
)

/**
 * Performance-aware glowing border modifier using cached Canvas drawing passes.
 */
@Composable
fun Modifier.glowingBorder(
    color: Color = HeadingColors.CyanGlow,
    cornerRadiusDp: Dp = 12.dp,
    strokeDp: Dp = 1.4.dp
): Modifier {
    val tier = LocalHeadingPerformanceProfile.current.tier
    return this.drawWithCache {
        val radius = cornerRadiusDp.toPx()
        val cr = CornerRadius(radius, radius)
        val strokeWidth = strokeDp.toPx()
        val outerStroke = strokeWidth * 3.2f
        onDrawBehind {
            if (tier != DevicePerformanceTier.LOW) {
                drawRoundRect(
                    color = color.copy(alpha = 0.22f),
                    cornerRadius = cr,
                    style = Stroke(width = outerStroke)
                )
            }
            drawRoundRect(
                color = color.copy(alpha = 0.85f),
                cornerRadius = cr,
                style = Stroke(width = strokeWidth)
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    trailingActionText: String? = null,
    onTrailingClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = HeadingColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (trailingActionText != null && onTrailingClick != null) {
            Text(
                text = trailingActionText,
                color = HeadingColors.CyanBright,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    icon: ImageVector = Icons.Default.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    NeonCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(HeadingColors.CyanCore.copy(alpha = 0.16f))
                    .border(1.dp, HeadingColors.BorderCyanBright, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = HeadingColors.CyanBright, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, color = HeadingColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(4.dp))
            Text(message, color = HeadingColors.TextMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(10.dp))
                NeonOutlinedButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun LoadingIndicator(
    label: String = "Processing...",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(HeadingHudShape(10.dp))
            .background(HeadingColors.SurfaceElevated.copy(alpha = 0.85f))
            .border(1.dp, HeadingColors.BorderCyan, HeadingHudShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CircularProgressIndicator(
            color = HeadingColors.CyanGlow,
            trackColor = HeadingColors.DeepNavy,
            strokeWidth = 2.4.dp,
            modifier = Modifier.size(18.dp)
        )
        Text(text = label, color = HeadingColors.CyanBright, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ErrorState(
    title: String = "Operation Unavailable",
    message: String,
    retryLabel: String? = "Retry",
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    NeonCard(
        borderColor = HeadingColors.NeonRed,
        modifier = modifier
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ErrorOutline, contentDescription = title, tint = HeadingColors.NeonRed, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = HeadingColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(message, color = HeadingColors.TextMuted, fontSize = 12.sp)
            }
            if (retryLabel != null && onRetry != null) {
                Spacer(modifier = Modifier.width(8.dp))
                NeonOutlinedButton(text = retryLabel, accent = HeadingColors.NeonRed, onClick = onRetry)
            }
        }
    }
}
