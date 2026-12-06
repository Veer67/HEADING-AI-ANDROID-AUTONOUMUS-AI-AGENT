package heading.ai.ztra.ui.compose

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingOrbStyle
import heading.ai.ztra.ui.theme.HeadingPerformanceProfile
import kotlin.math.cos
import kotlin.math.sin

internal fun DrawScope.drawAlternateOrbStyle(
    orbStyle: HeadingOrbStyle,
    accentColor: Color,
    outerAngle: Float,
    pulseScale: Float,
    levelBoost: Float,
    perf: HeadingPerformanceProfile,
    dashEffect: PathEffect
) {
    when (orbStyle) {
        HeadingOrbStyle.ARC_REACTOR_GOLD -> drawArcReactorCore(accentColor, outerAngle, pulseScale, levelBoost, perf, dashEffect)
        HeadingOrbStyle.GLASS_HALO -> drawGlassHaloCore(accentColor, outerAngle, pulseScale, levelBoost, perf)
        HeadingOrbStyle.SONAR_MATRIX -> drawSonarMatrixCore(accentColor, outerAngle, pulseScale, levelBoost, perf, dashEffect)
        HeadingOrbStyle.NEURAL_PLASMA -> Unit
    }
}

internal fun DrawScope.drawOrbStatusOverlay(
    isOffline: Boolean,
    hasError: Boolean,
    isScreenSharing: Boolean = false,
    isToolExecuting: Boolean = false,
    sweepAngle: Float = 0f
) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val maxRadius = size.minDimension / 2f
    if (hasError) {
        drawCircle(
            color = HeadingColors.NeonRed.copy(alpha = 0.85f),
            radius = maxRadius * 0.96f,
            center = center,
            style = Stroke(width = 2.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        )
        listOf(45.0, 135.0, 225.0, 315.0).forEach { deg ->
            val rad = Math.toRadians(deg)
            val rIn = maxRadius * 0.86f
            val rOut = maxRadius * 0.98f
            drawLine(
                color = HeadingColors.NeonRed,
                start = Offset(center.x + (cos(rad) * rIn).toFloat(), center.y + (sin(rad) * rIn).toFloat()),
                end = Offset(center.x + (cos(rad) * rOut).toFloat(), center.y + (sin(rad) * rOut).toFloat()),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    } else if (isScreenSharing) {
        val scanR = maxRadius * 0.96f
        drawCircle(
            color = HeadingColors.CyanBright.copy(alpha = 0.45f),
            radius = scanR,
            center = center,
            style = Stroke(width = 1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        )
        drawArc(
            color = HeadingColors.CyanBright,
            startAngle = sweepAngle,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = Offset(center.x - scanR, center.y - scanR),
            size = Size(scanR * 2f, scanR * 2f),
            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
        )
    } else if (isToolExecuting) {
        val toolR = maxRadius * 0.95f
        drawArc(
            color = HeadingColors.TelemetryGold,
            startAngle = -sweepAngle * 1.4f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(center.x - toolR, center.y - toolR),
            size = Size(toolR * 2f, toolR * 2f),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            color = HeadingColors.CyanGlow,
            startAngle = -sweepAngle * 1.4f + 180f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(center.x - toolR, center.y - toolR),
            size = Size(toolR * 2f, toolR * 2f),
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
        )
    } else if (isOffline) {
        drawCircle(
            color = HeadingColors.TelemetryGold.copy(alpha = 0.78f),
            radius = maxRadius * 0.95f,
            center = center,
            style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 14f)))
        )
    }
}

/**
 * Reference Image Arc Reactor Gold-Core Orb:
 * Concentric cyan dotted/dashed reticle rings, warm gold telemetry dashes,
 * 8 radial glowing reactor spokes, bright sapphire torus, and warm yellow-gold center plasma core.
 */
private fun DrawScope.drawArcReactorCore(
    accentColor: Color,
    outerAngle: Float,
    pulseScale: Float,
    levelBoost: Float,
    perf: HeadingPerformanceProfile,
    dashEffect: PathEffect
) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val maxRadius = size.minDimension / 2f
    val multiGlow = perf.enableMultiLayerGlow

    // Ambient blue outer bloom
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                HeadingColors.CyanGlow.copy(alpha = if (multiGlow) 0.42f else 0.25f),
                HeadingColors.CyanCore.copy(alpha = 0.20f),
                Color.Transparent
            ),
            center = center,
            radius = maxRadius
        ),
        radius = maxRadius,
        center = center
    )

    // Outer dotted reticle + 4 crosshair ticks
    rotate(degrees = outerAngle, pivot = center) {
        val outerR = maxRadius * 0.90f
        drawCircle(
            color = HeadingColors.CyanBright.copy(alpha = 0.55f),
            radius = outerR,
            center = center,
            style = Stroke(width = 1.6.dp.toPx(), pathEffect = dashEffect)
        )
        for (deg in 0 until 360 step (perf.orbDegreeStep * 3).coerceAtLeast(15)) {
            val rad = Math.toRadians(deg.toDouble())
            val isCrosshair = deg % 90 == 0
            val rIn = outerR * (if (isCrosshair) 0.88f else 0.96f)
            val rOut = outerR * (if (isCrosshair) 1.07f else 1.01f)
            drawLine(
                color = if (isCrosshair) HeadingColors.CyanBright else HeadingColors.CyanCore.copy(alpha = 0.5f),
                start = Offset(center.x + (cos(rad) * rIn).toFloat(), center.y + (sin(rad) * rIn).toFloat()),
                end = Offset(center.x + (cos(rad) * rOut).toFloat(), center.y + (sin(rad) * rOut).toFloat()),
                strokeWidth = if (isCrosshair) 2.dp.toPx() else 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }

    // Counter-rotating gold telemetry ring + radial luminous blocks
    rotate(degrees = -outerAngle * 1.15f, pivot = center) {
        val goldR = maxRadius * 0.77f
        drawCircle(
            color = HeadingColors.TelemetryGold.copy(alpha = 0.78f),
            radius = goldR,
            center = center,
            style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
        )
        for (idx in 0 until 8) {
            val deg = idx * 45.0
            val rad = Math.toRadians(deg)
            val blockR = goldR * 0.89f
            val bx = center.x + (cos(rad) * blockR).toFloat()
            val by = center.y + (sin(rad) * blockR).toFloat()
            drawCircle(color = HeadingColors.CyanGlow.copy(alpha = 0.92f), radius = 3.6.dp.toPx(), center = Offset(bx, by))
        }
    }

    // Mid-inner fine dotted calibration ring
    val innerRingR = maxRadius * 0.62f
    drawCircle(
        color = HeadingColors.CyanBright.copy(alpha = 0.62f),
        radius = innerRingR,
        center = center,
        style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 8f)))
    )

    // Illuminated cyan reactor ring + 8 radial capsule spokes
    val reactorRadius = (maxRadius * 0.53f * pulseScale) + levelBoost
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                HeadingColors.CyanGlow.copy(alpha = 0.42f),
                HeadingColors.CyanCore.copy(alpha = 0.68f),
                HeadingColors.CyanDeep.copy(alpha = 0.35f)
            ),
            center = center,
            radius = reactorRadius
        ),
        radius = reactorRadius,
        center = center
    )
    drawCircle(
        color = HeadingColors.CyanBright.copy(alpha = 0.94f),
        radius = reactorRadius,
        center = center,
        style = Stroke(width = 2.8.dp.toPx())
    )

    rotate(degrees = outerAngle * 0.35f, pivot = center) {
        for (i in 0 until 8) {
            val rad = Math.toRadians(i * 45.0)
            val s = Offset(center.x + (cos(rad) * (reactorRadius * 0.64f)).toFloat(), center.y + (sin(rad) * (reactorRadius * 0.64f)).toFloat())
            val e = Offset(center.x + (cos(rad) * (reactorRadius * 0.88f)).toFloat(), center.y + (sin(rad) * (reactorRadius * 0.88f)).toFloat())
            drawLine(color = Color.White.copy(alpha = 0.9f), start = s, end = e, strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
        }
    }

    // Warm golden plasma center core matching reference screenshot
    val goldCoreR = reactorRadius * 0.45f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White,
                HeadingColors.TelemetryGold,
                HeadingColors.TelemetryGold.copy(alpha = 0.55f),
                Color.Transparent
            ),
            center = center,
            radius = goldCoreR * 1.35f
        ),
        radius = goldCoreR * 1.35f,
        center = center
    )
    drawCircle(
        color = accentColor.copy(alpha = 0.65f),
        radius = goldCoreR,
        center = center,
        style = Stroke(width = 1.2.dp.toPx())
    )
}

private fun DrawScope.drawGlassHaloCore(
    accentColor: Color,
    outerAngle: Float,
    pulseScale: Float,
    levelBoost: Float,
    perf: HeadingPerformanceProfile
) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val maxRadius = size.minDimension / 2f

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accentColor.copy(alpha = 0.14f), Color.Transparent),
            center = center,
            radius = maxRadius * 0.96f
        ),
        radius = maxRadius * 0.96f,
        center = center
    )
    val rOuter = maxRadius * 0.80f * pulseScale
    drawCircle(color = HeadingColors.BorderCyanBright, radius = rOuter, center = center, style = Stroke(1.dp.toPx()))
    rotate(degrees = outerAngle * 0.45f, pivot = center) {
        val arcR = maxRadius * 0.72f
        drawArc(
            color = accentColor.copy(alpha = 0.85f),
            startAngle = -28f,
            sweepAngle = 92f,
            useCenter = false,
            topLeft = Offset(center.x - arcR, center.y - arcR),
            size = Size(arcR * 2f, arcR * 2f),
            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            color = HeadingColors.CyanGlow.copy(alpha = 0.45f),
            startAngle = 152f,
            sweepAngle = 92f,
            useCenter = false,
            topLeft = Offset(center.x - arcR, center.y - arcR),
            size = Size(arcR * 2f, arcR * 2f),
            style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
        )
    }
    val coreR = (maxRadius * 0.44f * pulseScale) + levelBoost
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(HeadingColors.SurfaceElevated, HeadingColors.CyanDeep.copy(alpha = 0.72f), HeadingColors.DeepNavy),
            center = Offset(center.x - coreR * 0.16f, center.y - coreR * 0.16f),
            radius = coreR
        ),
        radius = coreR,
        center = center
    )
    drawCircle(color = accentColor.copy(alpha = 0.85f), radius = coreR, center = center, style = Stroke(1.5.dp.toPx()))
    drawCircle(color = HeadingColors.CyanGlow.copy(alpha = 0.85f), radius = coreR * 0.18f, center = center)
}

private fun DrawScope.drawSonarMatrixCore(
    accentColor: Color,
    outerAngle: Float,
    pulseScale: Float,
    levelBoost: Float,
    perf: HeadingPerformanceProfile,
    dashEffect: PathEffect
) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val maxRadius = size.minDimension / 2f

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(HeadingColors.CyanCore.copy(alpha = 0.30f), Color.Transparent),
            center = center,
            radius = maxRadius
        ),
        radius = maxRadius,
        center = center
    )
    listOf(0.86f, 0.68f, 0.48f).forEachIndexed { idx, factor ->
        drawCircle(
            color = HeadingColors.CyanGlow.copy(alpha = 0.45f - idx * 0.08f),
            radius = maxRadius * factor,
            center = center,
            style = Stroke(width = 1.2.dp.toPx(), pathEffect = if (idx == 0) dashEffect else null)
        )
    }
    if (perf.enableMultiLayerGlow) {
        rotate(degrees = outerAngle, pivot = center) {
            val sweepR = maxRadius * 0.80f
            drawArc(
                color = HeadingColors.NeonGreen.copy(alpha = 0.78f),
                startAngle = 0f,
                sweepAngle = 64f,
                useCenter = false,
                topLeft = Offset(center.x - sweepR, center.y - sweepR),
                size = Size(sweepR * 2f, sweepR * 2f),
                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
    val coreR = (maxRadius * 0.36f * pulseScale) + levelBoost
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(HeadingColors.CyanBright, HeadingColors.CyanCore, HeadingColors.DeepNavy),
            center = center,
            radius = coreR
        ),
        radius = coreR,
        center = center
    )
    drawCircle(color = accentColor, radius = coreR, center = center, style = Stroke(2.dp.toPx()))
}
