package heading.ai.ztra.ui.agent

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Custom animated futuristic Cyber Robo HUD mascot view for HEADING.
 * Features orbital telemetry rings, radial remaining-task progress arc,
 * vertical hover motion, expressive blinking/scanning cyber eyes,
 * audio-reactive equalizer mouth, and a live remaining-count pill badge.
 */
class HeadingRoboView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = context.resources.displayMetrics.density

    var visualMode: RoboVisualMode = RoboVisualMode.IDLE
        private set
    var progressFraction: Float = 0f
        private set
    var remainingCount: Int = 0
        private set
    var badgeText: String = ""
        private set
    var reducedMotion: Boolean = false
        private set

    private var targetAudioLevel: Float = 0f
    private var smoothedAudioLevel: Float = 0f

    // Continuous animation clock (seconds-like accumulator)
    private var animPhase: Float = 0f
    private var lastFrameMs: Long = 0L
    private var shockwaveProgress: Float = 1f
    private var loopAnimator: ValueAnimator? = null

    private var accentColor: Int = Color.parseColor("#00D8FF")
    private var secondaryColor: Int = Color.parseColor("#38BDF8")

    private val ringRect = RectF()
    private val innerRingRect = RectF()
    private val headRect = RectF()
    private val visorRect = RectF()
    private val eyeLeftRect = RectF()
    private val eyeRightRect = RectF()
    private val scannerRect = RectF()
    private val pillRect = RectF()
    private val happyEyePath = Path()
    private val headPath = Path()

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val progressTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#2A3B54")
    }
    private val progressArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val headFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val headBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val visorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#020917")
    }
    private val visorRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val scannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val shockwavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#020814")
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#03101E")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    private var cachedShellShaderHeight = -1f
    private var cachedShellTop = 0f

    fun updateVisualState(
        uiState: RoboHudUiState,
        audioLevel: Float,
        isReducedMotion: Boolean
    ) {
        val modeChanged = this.visualMode != uiState.mode
        this.visualMode = uiState.mode
        this.progressFraction = uiState.progressFraction.coerceIn(0f, 1f)
        this.remainingCount = uiState.remainingCount
        this.badgeText = uiState.badgeText
        this.targetAudioLevel = audioLevel.coerceIn(0f, 1f)
        this.reducedMotion = isReducedMotion

        accentColor = try {
            Color.parseColor(uiState.accentHex)
        } catch (_: Exception) {
            Color.parseColor("#00D8FF")
        }
        secondaryColor = when (uiState.mode) {
            RoboVisualMode.TASK_COMPLETED -> Color.parseColor("#34D399")
            RoboVisualMode.TASK_ERROR -> Color.parseColor("#F87171")
            RoboVisualMode.TASK_PAUSED, RoboVisualMode.TASK_NEEDS_USER -> Color.parseColor("#FBBF24")
            RoboVisualMode.STANDBY -> Color.parseColor("#64748B")
            else -> Color.parseColor("#6FE3FF")
        }

        if (modeChanged && !reducedMotion) {
            triggerPulse()
        }

        syncAnimatorLifecycle()
        if (reducedMotion) {
            smoothedAudioLevel = targetAudioLevel
            animPhase = 0f
            shockwaveProgress = 1f
        }
        invalidate()
    }

    fun triggerPulse() {
        if (reducedMotion) return
        shockwaveProgress = 0f
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncAnimatorLifecycle()
    }

    override fun onDetachedFromWindow() {
        stopAnimator()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        syncAnimatorLifecycle()
    }

    private fun syncAnimatorLifecycle() {
        val shouldAnimate = isAttachedToWindow &&
            visibility == VISIBLE &&
            !reducedMotion &&
            visualMode != RoboVisualMode.IDLE

        if (shouldAnimate) {
            if (loopAnimator == null) {
                lastFrameMs = System.currentTimeMillis()
                loopAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 1000L
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.RESTART
                    interpolator = LinearInterpolator()
                    addUpdateListener {
                        val now = System.currentTimeMillis()
                        val dt = ((now - lastFrameMs).coerceIn(1L, 64L)) / 1000f
                        lastFrameMs = now

                        val speedMultiplier = when (visualMode) {
                            RoboVisualMode.THINKING, RoboVisualMode.TASK_RUNNING -> 1.35f
                            RoboVisualMode.SPEAKING -> 1.5f
                            RoboVisualMode.STANDBY -> 0.45f
                            else -> 1.0f
                        }
                        animPhase += dt * speedMultiplier
                        if (animPhase > 10_000f) animPhase -= 10_000f

                        smoothedAudioLevel += (targetAudioLevel - smoothedAudioLevel) * min(1f, dt * 14f)
                        if (shockwaveProgress < 1f) {
                            shockwaveProgress = min(1f, shockwaveProgress + dt * 1.9f)
                        }
                        invalidate()
                    }
                    start()
                }
            }
        } else {
            stopAnimator()
        }
    }

    private fun stopAnimator() {
        loopAnimator?.cancel()
        loopAnimator = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w * 0.5f
        val cy = h * 0.5f
        val minDim = min(w, h)
        val strokeUnit = max(1.4f, minDim * 0.032f)

        // Subtle vertical hover & audio aura boost
        val hoverOffset = if (reducedMotion) {
            0f
        } else {
            val amp = minDim * if (visualMode == RoboVisualMode.STANDBY) 0.018f else 0.032f
            sin(animPhase * 2.5f) * amp
        }

        val audioBoost = smoothedAudioLevel * (minDim * 0.06f)

        // 1. Ambient Holographic Aura
        val auraRadius = minDim * 0.43f + audioBoost
        glowPaint.color = withAlpha(accentColor, if (visualMode == RoboVisualMode.STANDBY) 28 else 52)
        canvas.drawCircle(cx, cy, auraRadius, glowPaint)

        // Shockwave ripple on tap/state shift
        if (shockwaveProgress < 1f && !reducedMotion) {
            val waveR = minDim * (0.28f + shockwaveProgress * 0.21f)
            shockwavePaint.strokeWidth = strokeUnit * (1.5f - shockwaveProgress * 0.8f)
            shockwavePaint.color = withAlpha(accentColor, ((1f - shockwaveProgress) * 180).toInt().coerceIn(0, 255))
            canvas.drawCircle(cx, cy, waveR, shockwavePaint)
        }

        // 2. Orbital Telemetry Rings + Task Progress Radial Arc
        val outerR = minDim * 0.44f
        ringRect.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)

        // Background track ring
        progressTrackPaint.strokeWidth = strokeUnit * 1.15f
        canvas.drawArc(ringRect, 0f, 360f, false, progressTrackPaint)

        // Rotating dashed cyber ring
        val dashLen = outerR * 0.38f
        val gapLen = outerR * 0.24f
        outerRingPaint.strokeWidth = strokeUnit * 0.72f
        outerRingPaint.color = withAlpha(secondaryColor, if (visualMode == RoboVisualMode.STANDBY) 95 else 155)
        outerRingPaint.pathEffect = DashPathEffect(floatArrayOf(dashLen, gapLen), 0f)
        val outerAngle = if (reducedMotion) 18f else (animPhase * 42f) % 360f
        canvas.save()
        canvas.rotate(outerAngle, cx, cy)
        canvas.drawOval(ringRect, outerRingPaint)
        canvas.restore()

        // Inner counter-rotating orbital ring
        val innerR = minDim * 0.375f
        innerRingRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
        innerRingPaint.strokeWidth = strokeUnit * 0.52f
        innerRingPaint.color = withAlpha(accentColor, 110)
        val innerAngle = if (reducedMotion) -25f else -(animPhase * 68f) % 360f
        canvas.save()
        canvas.rotate(innerAngle, cx, cy)
        canvas.drawArc(innerRingRect, 15f, 110f, false, innerRingPaint)
        canvas.drawArc(innerRingRect, 195f, 110f, false, innerRingPaint)
        canvas.restore()

        // Active Radial Task Completion Arc
        val sweep = when {
            visualMode == RoboVisualMode.TASK_COMPLETED -> 360f
            progressFraction > 0f -> (progressFraction * 360f).coerceIn(14f, 360f)
            visualMode == RoboVisualMode.TASK_RUNNING -> 54f
            else -> 0f
        }
        if (sweep > 0f) {
            progressArcPaint.strokeWidth = strokeUnit * 1.45f
            progressArcPaint.color = accentColor
            val startAngle = if (progressFraction <= 0f && !reducedMotion) {
                -90f + (animPhase * 140f) % 360f
            } else {
                -90f
            }
            canvas.drawArc(ringRect, startAngle, sweep, false, progressArcPaint)
        }

        // 3. Floating Cyber Robo Chassis & Head
        val headCy = cy + hoverOffset + minDim * 0.025f
        val headW = minDim * 0.50f
        val headH = minDim * 0.40f
        val headCorner = headH * 0.34f
        headRect.set(cx - headW * 0.5f, headCy - headH * 0.5f, cx + headW * 0.5f, headCy + headH * 0.5f)

        // Antenna stalk + glowing energy tip
        val antennaBaseY = headRect.top
        val antennaTipY = antennaBaseY - minDim * 0.115f
        headBorderPaint.strokeWidth = strokeUnit * 0.9f
        headBorderPaint.color = withAlpha(secondaryColor, 220)
        canvas.drawLine(cx, antennaBaseY, cx, antennaTipY + minDim * 0.028f, headBorderPaint)

        val beaconPulse = if (reducedMotion) 1f else (0.82f + 0.28f * sin(animPhase * 5.2f))
        val beaconR = minDim * 0.036f * beaconPulse
        glowPaint.color = withAlpha(accentColor, 110)
        canvas.drawCircle(cx, antennaTipY, beaconR * 1.9f, glowPaint)
        glowPaint.color = accentColor
        canvas.drawCircle(cx, antennaTipY, beaconR, glowPaint)

        // Side ear thruster / audio pods
        val earW = minDim * 0.055f
        val earH = headH * 0.42f + audioBoost * 0.35f
        val earTop = headCy - earH * 0.5f
        glowPaint.color = withAlpha(accentColor, 210)
        canvas.drawRoundRect(
            headRect.left - earW * 0.85f, earTop,
            headRect.left + earW * 0.15f, earTop + earH,
            earW * 0.45f, earW * 0.45f, glowPaint
        )
        canvas.drawRoundRect(
            headRect.right - earW * 0.15f, earTop,
            headRect.right + earW * 0.85f, earTop + earH,
            earW * 0.45f, earW * 0.45f, glowPaint
        )

        // Head armor gradient shell
        if (cachedShellShaderHeight != headRect.height() || cachedShellTop != headRect.top) {
            cachedShellShaderHeight = headRect.height()
            cachedShellTop = headRect.top
            headFillPaint.shader = LinearGradient(
                headRect.left, headRect.top,
                headRect.left, headRect.bottom,
                Color.parseColor("#1E293B"),
                Color.parseColor("#0B1324"),
                Shader.TileMode.CLAMP
            )
        }
        headPath.reset()
        headPath.addRoundRect(headRect, headCorner, headCorner, Path.Direction.CW)
        canvas.drawPath(headPath, headFillPaint)

        headBorderPaint.strokeWidth = strokeUnit * 0.85f
        headBorderPaint.color = withAlpha(accentColor, 200)
        canvas.drawPath(headPath, headBorderPaint)

        // 4. OLED Face Visor
        val padX = headW * 0.11f
        val padTop = headH * 0.16f
        val padBot = headH * 0.14f
        visorRect.set(headRect.left + padX, headRect.top + padTop, headRect.right - padX, headRect.bottom - padBot)
        val visorRadius = visorRect.height() * 0.30f
        canvas.drawRoundRect(visorRect, visorRadius, visorRadius, visorPaint)
        visorRimPaint.strokeWidth = strokeUnit * 0.45f
        visorRimPaint.color = withAlpha(accentColor, 115)
        canvas.drawRoundRect(visorRect, visorRadius, visorRadius, visorRimPaint)

        // 5. Cyber Eyes + Scanner Beam + Audio Equalizer Mouth
        drawRoboFace(canvas, visorRect, strokeUnit)

        // 6. Bottom-Right Remaining Badge Pill
        if (badgeText.isNotBlank()) {
            drawBadgePill(canvas, w, h, minDim, strokeUnit)
        }
    }

    private fun drawRoboFace(canvas: Canvas, visor: RectF, strokeUnit: Float) {
        val vCx = visor.centerX()
        val eyeCy = visor.top + visor.height() * 0.40f
        val eyeOffsetX = visor.width() * 0.22f
        val eyeW = visor.width() * 0.165f
        val eyeBaseH = visor.height() * 0.26f

        // Periodic natural blink cycle (~every 3.8s)
        val blinkPhase = if (reducedMotion) 1f else (animPhase % 3.8f)
        val isBlinking = !reducedMotion &&
            visualMode != RoboVisualMode.TASK_COMPLETED &&
            visualMode != RoboVisualMode.STANDBY &&
            blinkPhase in 3.58f..3.74f

        val eyeScaleY = when {
            visualMode == RoboVisualMode.STANDBY -> 0.24f
            isBlinking -> 0.18f
            visualMode == RoboVisualMode.TASK_PAUSED || visualMode == RoboVisualMode.TASK_NEEDS_USER -> 0.62f
            else -> 1f
        }

        val scanShiftX = if (
            !reducedMotion &&
            (visualMode == RoboVisualMode.THINKING || visualMode == RoboVisualMode.TASK_RUNNING)
        ) {
            sin(animPhase * 4.4f) * (visor.width() * 0.055f)
        } else {
            0f
        }

        // Thinking / Task Running visor scanner sweep
        if (!reducedMotion && (visualMode == RoboVisualMode.THINKING || visualMode == RoboVisualMode.TASK_RUNNING)) {
            val sweepNorm = ((sin(animPhase * 3.6f) + 1f) * 0.5f)
            val beamW = visor.width() * 0.24f
            val beamX = visor.left + sweepNorm * (visor.width() - beamW)
            scannerRect.set(beamX, visor.top + strokeUnit, beamX + beamW, visor.bottom - strokeUnit)
            scannerPaint.color = withAlpha(accentColor, 44)
            canvas.drawRoundRect(scannerRect, beamW * 0.5f, beamW * 0.5f, scannerPaint)
        }

        eyePaint.color = accentColor

        if (visualMode == RoboVisualMode.TASK_COMPLETED) {
            // Happy upward cyber crescents (^  ^)
            eyePaint.style = Paint.Style.STROKE
            eyePaint.strokeWidth = strokeUnit * 1.15f
            val rX = eyeW * 0.58f
            val rY = eyeBaseH * 0.42f
            for (dir in listOf(-1f, 1f)) {
                val ex = vCx + dir * eyeOffsetX
                happyEyePath.reset()
                happyEyePath.moveTo(ex - rX, eyeCy + rY * 0.35f)
                happyEyePath.quadTo(ex, eyeCy - rY * 1.1f, ex + rX, eyeCy + rY * 0.35f)
                canvas.drawPath(happyEyePath, eyePaint)
            }
            eyePaint.style = Paint.Style.FILL
        } else {
            val halfH = max(strokeUnit * 0.7f, (eyeBaseH * eyeScaleY) * 0.5f)
            val halfW = eyeW * 0.5f
            val r = halfW * 0.7f

            eyeLeftRect.set(
                vCx - eyeOffsetX + scanShiftX - halfW, eyeCy - halfH,
                vCx - eyeOffsetX + scanShiftX + halfW, eyeCy + halfH
            )
            eyeRightRect.set(
                vCx + eyeOffsetX + scanShiftX - halfW, eyeCy - halfH,
                vCx + eyeOffsetX + scanShiftX + halfW, eyeCy + halfH
            )
            canvas.drawRoundRect(eyeLeftRect, r, r, eyePaint)
            canvas.drawRoundRect(eyeRightRect, r, r, eyePaint)

            // Tiny bright pupil glint when awake
            if (!isBlinking && visualMode != RoboVisualMode.STANDBY) {
                glowPaint.color = Color.WHITE
                val glintR = max(1f, halfW * 0.24f)
                canvas.drawCircle(eyeLeftRect.centerX() - glintR * 0.4f, eyeLeftRect.centerY() - glintR * 0.4f, glintR, glowPaint)
                canvas.drawCircle(eyeRightRect.centerX() - glintR * 0.4f, eyeRightRect.centerY() - glintR * 0.4f, glintR, glowPaint)
            }
        }

        // Mouth Equalizer Bars (5 cyber bars near bottom of visor)
        val mouthCy = visor.top + visor.height() * 0.76f
        val mouthWidth = visor.width() * 0.44f
        val barCount = 5
        val barSpacing = mouthWidth / barCount
        val barW = barSpacing * 0.55f
        val activeMouth = visualMode == RoboVisualMode.SPEAKING ||
            visualMode == RoboVisualMode.LISTENING ||
            visualMode == RoboVisualMode.TASK_RUNNING

        for (i in 0 until barCount) {
            val barCx = (vCx - mouthWidth * 0.5f) + (i + 0.5f) * barSpacing
            val phaseOffset = i * 1.15f
            val weight = if (!activeMouth || reducedMotion) {
                if (visualMode == RoboVisualMode.TASK_COMPLETED) 0.45f else 0.22f
            } else {
                val baseWave = 0.28f + 0.28f * ((sin(animPhase * 9f + phaseOffset) + 1f) * 0.5f)
                val voiceBoost = smoothedAudioLevel * (0.55f + 0.45f * absWave(animPhase * 12f + phaseOffset))
                (baseWave + voiceBoost).coerceIn(0.20f, 1.0f)
            }
            val barH = max(strokeUnit * 0.9f, visor.height() * 0.20f * weight)
            glowPaint.color = withAlpha(secondaryColor, if (visualMode == RoboVisualMode.STANDBY) 130 else 235)
            canvas.drawRoundRect(
                barCx - barW * 0.5f, mouthCy - barH * 0.5f,
                barCx + barW * 0.5f, mouthCy + barH * 0.5f,
                barW * 0.5f, barW * 0.5f, glowPaint
            )
        }
    }

    private fun drawBadgePill(canvas: Canvas, w: Float, h: Float, minDim: Float, strokeUnit: Float) {
        val text = badgeText.take(4)
        val textSize = max(9f * density, minDim * 0.175f)
        pillTextPaint.textSize = textSize
        val textW = pillTextPaint.measureText(text)
        val pillH = max(textSize * 1.38f, minDim * 0.27f)
        val pillW = max(pillH, textW + pillH * 0.55f)
        val right = w - strokeUnit * 0.6f
        val bottom = h - strokeUnit * 0.6f
        pillRect.set(right - pillW, bottom - pillH, right, bottom)

        pillBgPaint.color = accentColor
        pillBorderPaint.strokeWidth = strokeUnit * 0.85f
        val r = pillH * 0.5f
        canvas.drawRoundRect(pillRect, r, r, pillBgPaint)
        canvas.drawRoundRect(pillRect, r, r, pillBorderPaint)

        val fm = pillTextPaint.fontMetrics
        val baseline = pillRect.centerY() - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, pillRect.centerX(), baseline, pillTextPaint)
    }

    private fun absWave(rad: Float): Float {
        val s = sin(rad)
        return if (s < 0f) -s else s
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(
            alpha.coerceIn(0, 255),
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        )
    }
}
