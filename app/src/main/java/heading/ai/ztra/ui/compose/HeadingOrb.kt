package heading.ai.ztra.ui.compose

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.ui.theme.DevicePerformanceTier
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.HeadingOrbStyle
import heading.ai.ztra.ui.theme.LocalHeadingPerformanceProfile
import heading.ai.ztra.ui.theme.LocalHeadingUiStyle
import kotlin.math.cos
import kotlin.math.sin

private val ORB_NODE_ANGLES = doubleArrayOf(12.0, 48.0, 84.0, 126.0, 162.0, 198.0, 236.0, 272.0, 308.0, 344.0, 95.0, 275.0)
private val ORB_NODE_RADII = floatArrayOf(0.66f, 0.42f, 0.72f, 0.50f, 0.74f, 0.36f, 0.64f, 0.46f, 0.70f, 0.54f, 0.22f, 0.24f)
private val CARDINAL_DEGREES = floatArrayOf(0f, 90f, 180f, 270f)

enum class HeadingOrbState(val label: String) {
    IDLE("IDLE"),
    LISTENING("LISTENING"),
    THINKING("THINKING"),
    SPEAKING("SPEAKING"),
    OFFLINE("OFFLINE"),
    SCREEN_SHARING("SCREEN SHARING"),
    TOOL_EXECUTION("TOOL EXECUTION"),
    ERROR("ERROR")
}

fun resolveOrbState(
    conversationState: ConversationState,
    isOnline: Boolean,
    hasError: Boolean,
    isScreenSharing: Boolean,
    isToolExecuting: Boolean
): HeadingOrbState = when {
    hasError -> HeadingOrbState.ERROR
    isScreenSharing -> HeadingOrbState.SCREEN_SHARING
    isToolExecuting -> HeadingOrbState.TOOL_EXECUTION
    conversationState == ConversationState.LISTENING -> HeadingOrbState.LISTENING
    conversationState == ConversationState.THINKING -> HeadingOrbState.THINKING
    conversationState == ConversationState.SPEAKING -> HeadingOrbState.SPEAKING
    !isOnline -> HeadingOrbState.OFFLINE
    else -> HeadingOrbState.IDLE
}

/**
 * Master Reference Image 2 Centerpiece: Electric Neural Constellation Plasma Sphere
 * surrounded by multi-layer HUD arc-reactor telemetry rings & cardinal specular flares.
 * Reacts strictly to real Assistant Core state (all 8 blueprint states) and hardware tier.
 */
@Composable
fun HeadingOrb(
    conversationState: ConversationState,
    audioLevel: Float,
    isOnline: Boolean,
    hasError: Boolean = false,
    isScreenSharing: Boolean = false,
    isToolExecuting: Boolean = false,
    reducedMotion: Boolean = false,
    size: Dp = 224.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val perf = LocalHeadingPerformanceProfile.current
    val orbStyle = LocalHeadingUiStyle.current.orbStyle
    val orbState = resolveOrbState(
        conversationState = conversationState,
        isOnline = isOnline,
        hasError = hasError,
        isScreenSharing = isScreenSharing,
        isToolExecuting = isToolExecuting
    )
    val staticMode = reducedMotion || !perf.enableContinuousRotation
    val infiniteTransition = rememberInfiniteTransition(label = "HeadingOrbMotion")
    val outerAngle by if (staticMode) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val baseDuration = when (orbState) {
            HeadingOrbState.ERROR -> 3400
            HeadingOrbState.TOOL_EXECUTION -> 3800
            HeadingOrbState.THINKING -> 4800
            HeadingOrbState.SCREEN_SHARING -> 5600
            HeadingOrbState.SPEAKING -> 6800
            HeadingOrbState.LISTENING -> 9000
            HeadingOrbState.OFFLINE -> 22000
            HeadingOrbState.IDLE -> 18000
        }
        val duration = (baseDuration / perf.orbSpeedMultiplier.coerceIn(0.6f, 1.8f)).toInt().coerceAtLeast(1800)
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(animation = tween(durationMillis = duration, easing = LinearEasing)),
            label = "OuterArcAngle"
        )
    }

    val pulseScale by if (reducedMotion || perf.tier == DevicePerformanceTier.LOW) {
        remember { mutableFloatStateOf(1f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.045f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "PulseScale"
        )
    }

    val clampedLevel = audioLevel.coerceIn(0f, 1f)
    val accentColor = when (orbState) {
        HeadingOrbState.ERROR -> HeadingColors.NeonRed
        HeadingOrbState.OFFLINE -> HeadingColors.CyanCore.copy(alpha = 0.65f)
        HeadingOrbState.SPEAKING -> HeadingColors.CyanBright
        HeadingOrbState.LISTENING -> HeadingColors.NeonGreen
        HeadingOrbState.THINKING -> HeadingColors.TelemetryGold
        HeadingOrbState.SCREEN_SHARING -> HeadingColors.CyanBright
        HeadingOrbState.TOOL_EXECUTION -> HeadingColors.TelemetryGold
        HeadingOrbState.IDLE -> HeadingColors.CyanGlow
    }

    val clickableModifier = if (onClick != null) {
        Modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Toggle voice session", onClick = onClick)
    } else {
        Modifier
    }

    val nodeCount = perf.orbParticleCount.coerceIn(4, ORB_NODE_ANGLES.size)
    val degreeStep = perf.orbDegreeStep.coerceAtLeast(5)
    val multiGlow = perf.enableMultiLayerGlow
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .then(clickableModifier)
            .testTag("heading_orb")
            .semantics {
                contentDescription = "HEADING Neural Core status: ${orbState.label}"
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxRadius = this.size.minDimension / 2f
            val levelBoost = if (staticMode) 0f else clampedLevel * (maxRadius * 0.06f)
            val showOfflineRing = orbState == HeadingOrbState.OFFLINE

            if (orbStyle != HeadingOrbStyle.NEURAL_PLASMA) {
                drawAlternateOrbStyle(
                    orbStyle = orbStyle,
                    accentColor = accentColor,
                    outerAngle = outerAngle,
                    pulseScale = pulseScale,
                    levelBoost = levelBoost,
                    perf = perf,
                    dashEffect = dashEffect
                )
                drawOrbStatusOverlay(
                    isOffline = showOfflineRing,
                    hasError = orbState == HeadingOrbState.ERROR,
                    isScreenSharing = orbState == HeadingOrbState.SCREEN_SHARING,
                    isToolExecuting = orbState == HeadingOrbState.TOOL_EXECUTION,
                    sweepAngle = outerAngle
                )
                return@Canvas
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (multiGlow) 0.36f else 0.24f),
                        HeadingColors.CyanDeep.copy(alpha = 0.22f),
                        HeadingColors.CyanCore.copy(alpha = 0.07f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius
                ),
                radius = maxRadius,
                center = center
            )

            // 2. Outermost fine technical perimeter + cardinal star flares
            val perimeterRadius = maxRadius * 0.94f
            drawCircle(
                color = accentColor.copy(alpha = 0.36f),
                radius = perimeterRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            if (multiGlow) {
                CARDINAL_DEGREES.forEach { deg ->
                    val rad = Math.toRadians(deg.toDouble())
                    val fx = center.x + (cos(rad) * (maxRadius * 0.88f)).toFloat()
                    val fy = center.y + (sin(rad) * (maxRadius * 0.88f)).toFloat()
                    val flarePos = Offset(fx, fy)
                    val isVerticalAxis = deg == 90f || deg == 270f
                    val flareRadius = if (isVerticalAxis) 15.dp.toPx() else 11.dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.95f), accentColor.copy(alpha = 0.65f), Color.Transparent),
                            center = flarePos,
                            radius = flareRadius
                        ),
                        radius = flareRadius,
                        center = flarePos
                    )
                    val hRay = if (isVerticalAxis) 14.dp.toPx() else 9.dp.toPx()
                    val vRay = if (isVerticalAxis) 10.dp.toPx() else 12.dp.toPx()
                    drawLine(Color.White.copy(alpha = 0.92f), Offset(fx - hRay, fy), Offset(fx + hRay, fy), 1.6.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = 0.92f), Offset(fx, fy - vRay), Offset(fx, fy + vRay), 1.6.dp.toPx(), StrokeCap.Round)
                    drawCircle(Color.White, radius = 2.4.dp.toPx(), center = flarePos)
                }
            }

            // 3. Outer rotating arc-reactor calibration shroud
            rotate(degrees = outerAngle, pivot = center) {
                val outerArcRadius = maxRadius * 0.86f
                drawCircle(
                    color = accentColor.copy(alpha = 0.42f),
                    radius = outerArcRadius,
                    center = center,
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = dashEffect
                    )
                )

                val arcSize = Size(outerArcRadius * 2f, outerArcRadius * 2f)
                val arcTopLeft = Offset(center.x - outerArcRadius, center.y - outerArcRadius)
                listOf(-38f, 142f).forEach { start ->
                    drawArc(
                        color = accentColor.copy(alpha = 0.95f), startAngle = start, sweepAngle = 78f,
                        useCenter = false, topLeft = arcTopLeft, size = arcSize,
                        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                val innerTick = maxRadius * 0.72f
                val outerTick = maxRadius * 0.81f
                for (deg in 0 until 360 step degreeStep) {
                    val rad = Math.toRadians(deg.toDouble())
                    val major = deg % 30 == 0
                    val mid = deg % 15 == 0
                    val tickInner = if (major) innerTick - 2.dp.toPx() else innerTick
                    drawLine(
                        color = accentColor.copy(alpha = when { major -> 0.88f; mid -> 0.52f; else -> 0.22f }),
                        start = Offset(center.x + (cos(rad) * tickInner).toFloat(), center.y + (sin(rad) * tickInner).toFloat()),
                        end = Offset(center.x + (cos(rad) * outerTick).toFloat(), center.y + (sin(rad) * outerTick).toFloat()),
                        strokeWidth = if (major) 2.dp.toPx() else 0.9.dp.toPx()
                    )
                }
            }

            // 4. Counter-rotating mid telemetry arcs
            rotate(degrees = -outerAngle * 1.4f, pivot = center) {
                val midRadius = maxRadius * 0.65f
                val midTopLeft = Offset(center.x - midRadius, center.y - midRadius)
                val midSize = Size(midRadius * 2f, midRadius * 2f)
                listOf(10f, 130f, 250f).forEach { angle ->
                    drawArc(
                        color = HeadingColors.CyanBright.copy(alpha = 0.82f),
                        startAngle = angle,
                        sweepAngle = 72f,
                        useCenter = false,
                        topLeft = midTopLeft,
                        size = midSize,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                drawCircle(
                    color = accentColor.copy(alpha = 0.28f),
                    radius = midRadius * 0.91f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // 5. Electric plasma sphere core (deep sapphire body + luminous cyan rim)
            val coreRadius = (maxRadius * 0.48f * pulseScale) + levelBoost
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        HeadingColors.CyanBright.copy(alpha = 0.95f),
                        accentColor,
                        HeadingColors.CyanDeep,
                        Color(0xFF001D5C)
                    ),
                    center = Offset(center.x - coreRadius * 0.14f, center.y - coreRadius * 0.14f),
                    radius = coreRadius
                ),
                radius = coreRadius,
                center = center
            )

            // 6. Scaled neural constellation mesh inside core
            val nodes = List(nodeCount) { idx ->
                val rad = Math.toRadians(ORB_NODE_ANGLES[idx] + if (staticMode) 0.0 else outerAngle * 0.22)
                val r = coreRadius * ORB_NODE_RADII[idx]
                Offset(center.x + (cos(rad) * r).toFloat(), center.y + (sin(rad) * r).toFloat())
            }
            for (i in 0 until nodeCount) {
                val next = nodes[(i + 1) % nodeCount]
                drawLine(Color.White.copy(alpha = 0.34f), nodes[i], next, strokeWidth = 0.9.dp.toPx())
                if (multiGlow) {
                    val cross = nodes[(i + 3) % nodeCount]
                    drawLine(HeadingColors.CyanBright.copy(alpha = 0.28f), nodes[i], cross, strokeWidth = 0.8.dp.toPx())
                }
                drawCircle(Color.White.copy(alpha = 0.9f), radius = 1.8.dp.toPx(), center = nodes[i])
            }

            // 7. Signature double S-wave plasma filament across core (Image 2 hero mark)
            val primaryFilament = Path().apply {
                val r = coreRadius * 0.84f
                moveTo(center.x - r, center.y + r * 0.22f)
                cubicTo(center.x - r * 0.24f, center.y - r * 0.78f, center.x + r * 0.24f, center.y + r * 0.78f, center.x + r, center.y - r * 0.22f)
            }
            if (multiGlow) {
                val secondaryFilament = Path().apply {
                    val r = coreRadius * 0.78f
                    moveTo(center.x - r * 0.92f, center.y - r * 0.14f)
                    cubicTo(center.x - r * 0.18f, center.y + r * 0.56f, center.x + r * 0.18f, center.y - r * 0.56f, center.x + r * 0.92f, center.y + r * 0.14f)
                }
                drawPath(primaryFilament, accentColor.copy(alpha = 0.65f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
                drawPath(secondaryFilament, HeadingColors.CyanBright.copy(alpha = 0.48f), style = Stroke(3.2.dp.toPx(), cap = StrokeCap.Round))
            }
            drawPath(primaryFilament, Color.White.copy(alpha = 0.96f), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))

            // Crisp plasma sphere rim glow
            drawCircle(color = HeadingColors.CyanBright.copy(alpha = 0.92f), radius = coreRadius, center = center, style = Stroke(width = 2.4.dp.toPx()))
            drawOrbStatusOverlay(
                isOffline = showOfflineRing,
                hasError = orbState == HeadingOrbState.ERROR,
                isScreenSharing = orbState == HeadingOrbState.SCREEN_SHARING,
                isToolExecuting = orbState == HeadingOrbState.TOOL_EXECUTION,
                sweepAngle = outerAngle
            )
        }
    }
}

/**
 * Tilted dual-ring orbital sphere for HEADING HUB header (Reference Image 1 col 3 row 1).
 */
@Composable
fun HeadingHubOrb(
    size: Dp = 148.dp,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val perf = LocalHeadingPerformanceProfile.current
    val staticMode = reducedMotion || !perf.enableContinuousRotation
    val infiniteTransition = rememberInfiniteTransition(label = "HubOrb")
    val spin by if (staticMode) {
        remember { mutableFloatStateOf(0f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
            label = "HubSpin"
        )
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val r = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(HeadingColors.CyanGlow.copy(alpha = 0.34f), HeadingColors.CyanDeep.copy(alpha = 0.14f), Color.Transparent),
                    center = c,
                    radius = r
                ),
                radius = r,
                center = c
            )
            rotate(degrees = 18f, pivot = c) {
                drawOval(
                    color = HeadingColors.CyanBright.copy(alpha = 0.72f),
                    topLeft = Offset(c.x - r * 0.96f, c.y - r * 0.32f),
                    size = Size(r * 1.92f, r * 0.64f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
            rotate(degrees = -18f, pivot = c) {
                drawOval(
                    color = HeadingColors.CyanCore.copy(alpha = 0.62f),
                    topLeft = Offset(c.x - r * 0.90f, c.y - r * 0.26f),
                    size = Size(r * 1.80f, r * 0.52f),
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
            val core = r * 0.48f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(HeadingColors.CyanBright, HeadingColors.CyanCore, HeadingColors.CyanDeep),
                    center = Offset(c.x - core * 0.16f, c.y - core * 0.16f),
                    radius = core
                ),
                radius = core,
                center = c
            )
            val filament = Path().apply {
                val fr = core * 0.78f
                moveTo(c.x - fr, c.y + fr * 0.2f)
                cubicTo(c.x - fr * 0.2f, c.y - fr * 0.7f, c.x + fr * 0.2f, c.y + fr * 0.7f, c.x + fr, c.y - fr * 0.2f)
            }
            drawPath(filament, Color.White.copy(alpha = 0.92f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            rotate(degrees = spin, pivot = c) {
                drawCircle(
                    color = HeadingColors.CyanBright.copy(alpha = 0.85f),
                    radius = core + 5.dp.toPx(),
                    center = c,
                    style = Stroke(width = 1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
                )
            }
        }
    }
}

/**
 * Glowing waveform microphone core for Voice Center (Reference Image 1 col 2 row 2 & Image 2 Panel 5).
 */
@Composable
fun HeadingMicWaveGraphic(
    isListening: Boolean,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val perf = LocalHeadingPerformanceProfile.current
    Box(
        modifier = modifier
            .size(width = 264.dp, height = 148.dp)
            .clickable(onClick = onClick)
            .testTag("voice_center_mic_orb"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = (this.size.minDimension * 0.37f).coerceAtMost(56.dp.toPx())
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(HeadingColors.CyanGlow.copy(alpha = 0.36f), HeadingColors.CyanDeep.copy(alpha = 0.16f), Color.Transparent),
                    center = c,
                    radius = radius * 1.5f
                ),
                radius = radius * 1.5f,
                center = c
            )
            drawCircle(color = HeadingColors.CyanBright, radius = radius, center = c, style = Stroke(width = 2.4.dp.toPx()))
            if (perf.enableMultiLayerGlow) {
                drawCircle(color = HeadingColors.CyanCore.copy(alpha = 0.45f), radius = radius * 0.84f, center = c, style = Stroke(width = 1.4.dp.toPx()))
                drawCircle(
                    color = HeadingColors.CyanGlow.copy(alpha = 0.35f),
                    radius = radius * 1.15f,
                    center = c,
                    style = Stroke(width = 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
                )
            }

            val bars = listOf(0.32f, 0.60f, 0.92f, 1.0f, 0.74f, 0.48f, 0.26f)
            val boost = if (isListening) 0.55f + audioLevel.coerceIn(0f, 1f) * 0.75f else 0.58f
            bars.forEachIndexed { i, h ->
                val halfH = 19.dp.toPx() * h * boost + 4.dp.toPx()
                val offset = radius + 12.dp.toPx() + i * 7.2.dp.toPx()
                if (c.x - offset > 4.dp.toPx()) {
                    drawLine(HeadingColors.CyanBright, Offset(c.x - offset, c.y - halfH), Offset(c.x - offset, c.y + halfH), 3.2.dp.toPx(), StrokeCap.Round)
                    drawLine(HeadingColors.CyanBright, Offset(c.x + offset, c.y - halfH), Offset(c.x + offset, c.y + halfH), 3.2.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        Icon(
            imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicOff,
            contentDescription = "Tap to speak or listen",
            tint = Color.White,
            modifier = Modifier.size(34.dp)
        )
    }
}
