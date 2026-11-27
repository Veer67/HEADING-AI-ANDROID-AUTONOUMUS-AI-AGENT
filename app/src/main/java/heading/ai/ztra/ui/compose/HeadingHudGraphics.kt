package heading.ai.ztra.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import heading.ai.ztra.ui.theme.HeadingBackdropPattern
import heading.ai.ztra.ui.theme.HeadingColors
import heading.ai.ztra.ui.theme.LocalHeadingPerformanceProfile
import heading.ai.ztra.ui.theme.LocalHeadingUiStyle

private val CYBER_STAR_COORDS = listOf(
    0.08f to 0.09f, 0.12f to 0.14f, 0.28f to 0.08f, 0.52f to 0.06f, 0.74f to 0.11f, 0.89f to 0.18f,
    0.09f to 0.38f, 0.21f to 0.29f, 0.91f to 0.42f, 0.82f to 0.31f, 0.16f to 0.64f, 0.84f to 0.69f,
    0.22f to 0.86f, 0.38f to 0.91f, 0.67f to 0.88f, 0.78f to 0.84f, 0.45f to 0.24f, 0.58f to 0.76f
)

@Composable
fun HeadingCyberGridBackground(modifier: Modifier = Modifier) {
    val perf = LocalHeadingPerformanceProfile.current
    val pattern = LocalHeadingUiStyle.current.backdropPattern
    val paletteKey = HeadingColors.CyanCore
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val traceColor = paletteKey.copy(alpha = 0.14f)
                val dotColor = HeadingColors.CyanBright.copy(alpha = 0.36f)
                val gridColor = HeadingColors.CyanCore.copy(alpha = 0.075f)
                val visibleStars = CYBER_STAR_COORDS.take(perf.starCount.coerceAtMost(CYBER_STAR_COORDS.size))
                val step = 28.dp.toPx()
                val topTraces = listOf(
                    listOf(Offset(0f, h * 0.11f), Offset(w * 0.11f, h * 0.11f), Offset(w * 0.18f, h * 0.16f), Offset(w * 0.26f, h * 0.16f)),
                    listOf(Offset(w, h * 0.12f), Offset(w * 0.88f, h * 0.12f), Offset(w * 0.81f, h * 0.17f), Offset(w * 0.73f, h * 0.17f)),
                    listOf(Offset(0f, h * 0.82f), Offset(w * 0.14f, h * 0.82f), Offset(w * 0.22f, h * 0.77f)),
                    listOf(Offset(w, h * 0.81f), Offset(w * 0.85f, h * 0.81f), Offset(w * 0.78f, h * 0.76f))
                )
                val inset = 5.dp.toPx()
                val bevel = 16.dp.toPx()
                val bezelPath = Path().apply {
                    moveTo(inset + bevel, inset)
                    lineTo(w - inset - bevel, inset)
                    lineTo(w - inset, inset + bevel)
                    lineTo(w - inset, h - inset - bevel)
                    lineTo(w - inset - bevel, h - inset)
                    lineTo(inset + bevel, h - inset)
                    lineTo(inset, h - inset - bevel)
                    lineTo(inset, inset + bevel)
                    close()
                }
                val outerStroke = Stroke(width = 4.dp.toPx())
                val innerStroke = Stroke(width = 1.2.dp.toPx())
                val traceStroke = 1.1.dp.toPx()
                val dotRadius = 2.2.dp.toPx()
                val starR1 = 1.6.dp.toPx()
                val starR2 = 1.1.dp.toPx()

                onDrawBehind {
                    when (pattern) {
                        HeadingBackdropPattern.TACTICAL_GRID, HeadingBackdropPattern.MATRIX_RADAR -> {
                            var x = step
                            while (x < w) {
                                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 0.8.dp.toPx())
                                x += step
                            }
                            var y = step
                            while (y < h) {
                                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 0.8.dp.toPx())
                                y += step
                            }
                            if (pattern == HeadingBackdropPattern.MATRIX_RADAR) {
                                drawRect(color = HeadingColors.BorderCyan.copy(alpha = 0.28f), style = Stroke(1.dp.toPx()))
                            }
                        }
                        HeadingBackdropPattern.AMBIENT_MINIMAL -> Unit
                        HeadingBackdropPattern.CIRCUIT_BEZEL -> {
                            visibleStars.forEachIndexed { idx, (sx, sy) ->
                                val r = if (idx % 3 == 0) starR1 else starR2
                                drawCircle(
                                    HeadingColors.CyanBright.copy(alpha = if (idx % 2 == 0) 0.38f else 0.22f),
                                    radius = r,
                                    center = Offset(w * sx, h * sy)
                                )
                            }
                            topTraces.forEach { pts ->
                                for (i in 0 until pts.size - 1) {
                                    drawLine(traceColor, pts[i], pts[i + 1], strokeWidth = traceStroke)
                                }
                                drawCircle(dotColor, radius = dotRadius, center = pts.last())
                            }
                            if (perf.enableMultiLayerGlow) {
                                drawPath(path = bezelPath, color = HeadingColors.CyanCore.copy(alpha = 0.24f), style = outerStroke)
                            }
                            drawPath(path = bezelPath, color = HeadingColors.CyanGlow.copy(alpha = 0.72f), style = innerStroke)
                        }
                    }
                }
            }
    )
}

/**
 * Cybernetic neural brain + horizon pulse waveform graphic for Memory Center (Image 1 col 5 row 2).
 */
@Composable
fun HeadingBrainGraphic(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 260.dp, height = 122.dp)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(HeadingColors.CyanGlow.copy(alpha = 0.42f), HeadingColors.CyanDeep.copy(alpha = 0.16f), Color.Transparent),
                center = c,
                radius = 66.dp.toPx()
            ),
            radius = 66.dp.toPx(),
            center = c
        )

        // Glowing horizon pulse lines flanking brain
        val barOffsets = listOf(-92f, -84f, -76f, -68f, 68f, 76f, 84f, 92f)
        val barHeights = listOf(5f, 10f, 16f, 9f, 9f, 16f, 10f, 5f)
        drawLine(
            color = HeadingColors.CyanCore.copy(alpha = 0.5f),
            start = Offset(10.dp.toPx(), c.y),
            end = Offset(this.size.width - 10.dp.toPx(), c.y),
            strokeWidth = 1.6.dp.toPx()
        )
        barOffsets.forEachIndexed { i, xOff ->
            val x = c.x + xOff.dp.toPx()
            val h = barHeights[i].dp.toPx()
            drawLine(HeadingColors.CyanBright.copy(alpha = 0.85f), Offset(x, c.y - h), Offset(x, c.y + h), 2.4.dp.toPx(), StrokeCap.Round)
        }

        // Dual brain hemisphere silhouette + inner circuit mesh
        val rx = 46.dp.toPx()
        val ry = 34.dp.toPx()
        drawOval(
            color = HeadingColors.CyanBright,
            topLeft = Offset(c.x - rx, c.y - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(width = 2.4.dp.toPx())
        )
        drawOval(
            color = HeadingColors.CyanCore.copy(alpha = 0.45f),
            topLeft = Offset(c.x - rx * 0.82f, c.y - ry * 0.80f),
            size = Size(rx * 1.64f, ry * 1.60f),
            style = Stroke(width = 1.2.dp.toPx())
        )
        drawLine(
            color = HeadingColors.CyanBright.copy(alpha = 0.8f),
            start = Offset(c.x, c.y - ry + 4.dp.toPx()),
            end = Offset(c.x, c.y + ry - 4.dp.toPx()),
            strokeWidth = 1.8.dp.toPx()
        )
        val pts = listOf(
            Offset(c.x - 28.dp.toPx(), c.y - 10.dp.toPx()),
            Offset(c.x - 16.dp.toPx(), c.y + 14.dp.toPx()),
            Offset(c.x - 10.dp.toPx(), c.y - 18.dp.toPx()),
            Offset(c.x + 12.dp.toPx(), c.y - 16.dp.toPx()),
            Offset(c.x + 28.dp.toPx(), c.y + 8.dp.toPx()),
            Offset(c.x + 16.dp.toPx(), c.y + 17.dp.toPx())
        )
        pts.forEachIndexed { idx, p ->
            drawLine(HeadingColors.CyanGlow.copy(alpha = 0.62f), p, pts[(idx + 1) % pts.size], 1.2.dp.toPx())
            drawLine(HeadingColors.CyanBright.copy(alpha = 0.35f), p, pts[(idx + 2) % pts.size], 0.9.dp.toPx())
            drawCircle(Color.White, 2.5.dp.toPx(), p)
        }
    }
}

/**
 * Glowing HUD eye reticle graphic for Screen Awareness (Image 1 col 3 row 3).
 */
@Composable
fun HeadingEyeGraphic(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 236.dp, height = 136.dp)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val glowColor = if (isActive) HeadingColors.NeonGreen else HeadingColors.CyanGlow
        drawCircle(
            brush = Brush.radialGradient(listOf(glowColor.copy(alpha = 0.42f), HeadingColors.CyanDeep.copy(alpha = 0.16f), Color.Transparent), c, 72.dp.toPx()),
            radius = 72.dp.toPx(),
            center = c
        )
        val eyeW = 56.dp.toPx()
        val eyeH = 29.dp.toPx()
        val eyePath = Path().apply {
            moveTo(c.x - eyeW, c.y)
            quadraticTo(c.x, c.y - eyeH * 1.42f, c.x + eyeW, c.y)
            quadraticTo(c.x, c.y + eyeH * 1.42f, c.x - eyeW, c.y)
            close()
        }
        drawPath(eyePath, color = glowColor.copy(alpha = 0.28f), style = Stroke(width = 7.dp.toPx()))
        drawPath(eyePath, color = glowColor, style = Stroke(width = 2.6.dp.toPx()))
        drawCircle(color = HeadingColors.CyanBright, radius = 17.dp.toPx(), center = c, style = Stroke(width = 2.2.dp.toPx()))
        drawCircle(
            color = glowColor.copy(alpha = 0.55f),
            radius = 23.dp.toPx(),
            center = c,
            style = Stroke(width = 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        )
        drawCircle(color = Color.White, radius = 7.dp.toPx(), center = c)

        val bw = 72.dp.toPx()
        val bh = 42.dp.toPx()
        val arm = 18.dp.toPx()
        listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f).forEach { (sx, sy) ->
            val corner = Offset(c.x + sx * bw, c.y + sy * bh)
            drawLine(glowColor, corner, Offset(corner.x - sx * arm, corner.y), 2.8.dp.toPx(), StrokeCap.Round)
            drawLine(glowColor, corner, Offset(corner.x, corner.y - sy * arm), 2.8.dp.toPx(), StrokeCap.Round)
        }
    }
}

/**
 * Compact 36dp neural orb badge matching Reference Image 1 & 2 top header & chat avatar.
 */
@Composable
fun HeadingMiniOrb(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(HeadingColors.CyanBright, HeadingColors.CyanGlow, HeadingColors.CyanDeep, HeadingColors.DeepNavy)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val r = this.size.minDimension / 2f
            drawCircle(
                color = HeadingColors.CyanBright.copy(alpha = 0.92f),
                radius = r - 1.5.dp.toPx(),
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawCircle(
                color = HeadingColors.CyanGlow.copy(alpha = 0.55f),
                radius = r * 0.74f,
                style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
            )
            val sPath = Path().apply {
                val sr = r * 0.58f
                moveTo(c.x - sr, c.y + sr * 0.22f)
                cubicTo(c.x - sr * 0.2f, c.y - sr * 0.72f, c.x + sr * 0.2f, c.y + sr * 0.72f, c.x + sr, c.y - sr * 0.22f)
            }
            drawPath(sPath, Color.White.copy(alpha = 0.94f), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/**
 * Custom geometric AI provider emblems matching Reference Image 1 (AI Models & AI Providers screens).
 */
@Composable
fun ProviderBrandBadge(
    providerId: String,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    val accent = when (providerId.lowercase()) {
        "gemini" -> Color(0xFF38BDF8)
        "openai" -> Color(0xFFE2E8F0)
        "claude" -> Color(0xFFFF9B3D)
        "deepseek" -> Color(0xFF4D9EFF)
        "qwen" -> Color(0xFFA78BFA)
        "mistral" -> Color(0xFFFF6B2B)
        "openrouter" -> Color(0xFF9AF5FF)
        else -> HeadingColors.CyanBright
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF06162E))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val r = this.size.minDimension / 2f
            when (providerId.lowercase()) {
                "gemini" -> {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(Color(0xFFEC4899), Color(0xFF38BDF8), Color(0xFF6366F1), Color(0xFFEC4899)),
                            center = c
                        ),
                        radius = r * 0.78f,
                        style = Stroke(width = 3.2.dp.toPx())
                    )
                    drawArc(Color(0xFF06162E), -20f, 55f, false, Offset(c.x - r * 0.78f, c.y - r * 0.78f), Size(r * 1.56f, r * 1.56f), style = Stroke(4.dp.toPx()))
                    drawCircle(Color(0xFF38BDF8), r * 0.22f, c)
                }
                "openai" -> {
                    for (i in 0 until 6) {
                        val a = Math.toRadians((i * 60).toDouble())
                        val p = Offset(c.x + (kotlin.math.cos(a) * r * 0.36f).toFloat(), c.y + (kotlin.math.sin(a) * r * 0.36f).toFloat())
                        drawCircle(accent, r * 0.30f, p, style = Stroke(1.3.dp.toPx()))
                    }
                }
                "claude" -> {
                    for (i in 0 until 10) {
                        val a = Math.toRadians((i * 36).toDouble())
                        val p2 = Offset(c.x + (kotlin.math.cos(a) * r * 0.70f).toFloat(), c.y + (kotlin.math.sin(a) * r * 0.70f).toFloat())
                        drawLine(accent, c, p2, 1.8.dp.toPx(), StrokeCap.Round)
                    }
                }
                "deepseek" -> {
                    drawCircle(accent.copy(alpha = 0.22f), r * 0.78f, c)
                    val path = Path().apply {
                        moveTo(c.x - r * 0.56f, c.y + r * 0.15f)
                        quadraticTo(c.x, c.y - r * 0.65f, c.x + r * 0.56f, c.y + r * 0.12f)
                        quadraticTo(c.x, c.y + r * 0.55f, c.x - r * 0.56f, c.y + r * 0.15f)
                        close()
                    }
                    drawPath(path, accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
                "qwen" -> {
                    val star = Path().apply {
                        val s = r * 0.68f
                        moveTo(c.x, c.y - s)
                        lineTo(c.x + s * 0.26f, c.y - s * 0.26f)
                        lineTo(c.x + s, c.y)
                        lineTo(c.x + s * 0.26f, c.y + s * 0.26f)
                        lineTo(c.x, c.y + s)
                        lineTo(c.x - s * 0.26f, c.y + s * 0.26f)
                        lineTo(c.x - s, c.y)
                        lineTo(c.x - s * 0.26f, c.y - s * 0.26f)
                        close()
                    }
                    drawPath(star, accent)
                    drawCircle(Color.White, r * 0.16f, c)
                }
                "mistral" -> {
                    val barH = r * 0.22f
                    drawRect(Color(0xFFFFD000), Offset(c.x - r * 0.54f, c.y - r * 0.48f), Size(r * 0.42f, barH))
                    drawRect(Color(0xFFFFD000), Offset(c.x + r * 0.12f, c.y - r * 0.48f), Size(r * 0.42f, barH))
                    drawRect(Color(0xFFFF8800), Offset(c.x - r * 0.54f, c.y - r * 0.14f), Size(r * 1.08f, barH))
                    drawRect(Color(0xFFFF4500), Offset(c.x - r * 0.54f, c.y + r * 0.20f), Size(r * 0.34f, barH * 1.1f))
                    drawRect(Color(0xFFFF4500), Offset(c.x + r * 0.20f, c.y + r * 0.20f), Size(r * 0.34f, barH * 1.1f))
                }
                else -> {
                    drawCircle(accent, r * 0.64f, c, style = Stroke(2.2.dp.toPx()))
                    drawLine(accent, Offset(c.x - r * 0.22f, c.y - r * 0.26f), Offset(c.x + r * 0.24f, c.y), 2.dp.toPx(), StrokeCap.Round)
                    drawLine(accent, Offset(c.x + r * 0.24f, c.y), Offset(c.x - r * 0.22f, c.y + r * 0.26f), 2.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}
