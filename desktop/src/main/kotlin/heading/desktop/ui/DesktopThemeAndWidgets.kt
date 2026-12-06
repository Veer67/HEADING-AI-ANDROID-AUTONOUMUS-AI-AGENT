package heading.desktop.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.desktop.state.OrbMode

object HeadingDesktopColors {
    val VoidBg = Color(0xFF070D18)
    val SecondaryBg = Color(0xFF0B1322)
    val RadialCenter = Color(0xFF101D33)
    val CardBg = Color(0xFF0F1829)
    val SurfaceElevated = Color(0xFF152238)
    val NeonCyan = Color(0xFF0EA5E9)
    val SoftBlue = Color(0xFF38BDF8)
    val CyanBright = Color(0xFFE0F2FE)
    val CyanDeep = Color(0xFF0369A1)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextMuted = Color(0xFF94A3B8)
    val SuccessGreen = Color(0xFF10B981)
    val ErrorRed = Color(0xFFF43F5E)
    val WarningGold = Color(0xFFF59E0B)
    val BorderCyan = Color(0xFF1F304D)
    val BorderCyanBright = Color(0xFF2B466F)
}

private val HeadingDarkScheme = darkColorScheme(
    primary = HeadingDesktopColors.NeonCyan,
    onPrimary = HeadingDesktopColors.VoidBg,
    primaryContainer = HeadingDesktopColors.SurfaceElevated,
    onPrimaryContainer = HeadingDesktopColors.CyanBright,
    secondary = HeadingDesktopColors.SoftBlue,
    onSecondary = HeadingDesktopColors.VoidBg,
    background = HeadingDesktopColors.VoidBg,
    surface = HeadingDesktopColors.CardBg,
    surfaceVariant = HeadingDesktopColors.SecondaryBg,
    onBackground = HeadingDesktopColors.TextPrimary,
    onSurface = HeadingDesktopColors.TextPrimary,
    onSurfaceVariant = HeadingDesktopColors.TextMuted,
    outline = HeadingDesktopColors.BorderCyan,
    error = HeadingDesktopColors.ErrorRed
)

@Composable
fun HeadingDesktopTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = HeadingDarkScheme, content = content)
}

@Composable
fun HudPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = HeadingDesktopColors.BorderCyan,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(HeadingDesktopColors.CardBg)
            .border(1.dp, borderColor, shape)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
fun StatusPill(text: String, accent: Color) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun HeadingDesktopOrb(
    mode: OrbMode,
    reducedMotion: Boolean,
    size: Dp = 148.dp
) {
    val pulse: Float
    val rotation: Float
    if (reducedMotion) {
        pulse = 1.0f
        rotation = 0f
    } else {
        val transition = rememberInfiniteTransition()
        val animatedPulse by transition.animateFloat(
            initialValue = 0.97f,
            targetValue = 1.03f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (mode == OrbMode.THINKING) 900 else 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            )
        )
        val animatedRot by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            )
        )
        pulse = animatedPulse
        rotation = animatedRot
    }

    val coreColor = when (mode) {
        OrbMode.IDLE -> HeadingDesktopColors.SoftBlue
        OrbMode.LISTENING -> HeadingDesktopColors.SuccessGreen
        OrbMode.THINKING -> HeadingDesktopColors.WarningGold
        OrbMode.SPEAKING -> HeadingDesktopColors.CyanBright
        OrbMode.OFFLINE -> Color(0xFF475569)
        OrbMode.ERROR -> HeadingDesktopColors.ErrorRed
    }

    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (this.size.minDimension / 2f) * 0.72f * pulse
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * 1.35f
                ),
                radius = radius * 1.35f,
                center = center
            )

            drawCircle(
                color = HeadingDesktopColors.BorderCyanBright,
                radius = radius * 0.92f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            rotate(degrees = rotation, pivot = center) {
                drawArc(
                    color = coreColor.copy(alpha = 0.85f),
                    startAngle = 15f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius * 0.82f, center.y - radius * 0.82f),
                    size = Size(radius * 1.64f, radius * 1.64f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            drawCircle(
                color = HeadingDesktopColors.SurfaceElevated,
                radius = radius * 0.58f,
                center = center
            )
            drawCircle(
                color = coreColor.copy(alpha = 0.75f),
                radius = radius * 0.58f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "HEADING",
                color = HeadingDesktopColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = mode.label,
                color = HeadingDesktopColors.SoftBlue,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun DesktopHeaderRow(title: String, subtitle: String, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(title, color = HeadingDesktopColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = HeadingDesktopColors.TextMuted, fontSize = 12.sp)
        }
        trailing()
    }
}
