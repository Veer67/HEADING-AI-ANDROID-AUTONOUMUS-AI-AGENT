package heading.ai.ztra.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.preferences.NetworkMode
import heading.ai.ztra.ui.theme.HeadingColors

/**
 * Original geometric glowing "H" brand badge matching HEADING AI futuristic identity.
 */
@Composable
fun HeadingBrandLogoMark(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(HeadingColors.CyanCore.copy(alpha = 0.28f), HeadingColors.DeepNavy)
                )
            )
            .border(1.3.dp, HeadingColors.CyanBright.copy(alpha = 0.85f), shape)
    ) {
        Text(
            text = "H",
            color = HeadingColors.CyanBright,
            fontSize = (size.value * 0.56f).sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.5.sp
        )
    }
}

/**
 * Real-amplitude horizontal equalizer waveform synced strictly to live [audioLevel].
 * Renders a calm, restrained baseline when idle and expands only with actual mic/playback audio.
 */
@Composable
fun HeadingAudioWaveformStrip(
    audioLevel: Float,
    active: Boolean,
    reducedMotion: Boolean,
    barCount: Int = 27,
    height: Dp = 34.dp,
    modifier: Modifier = Modifier
) {
    val clampedLevel = audioLevel.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .testTag("heading_audio_waveform")
    ) {
        val midY = size.height / 2f
        val barWidth = 2.6.dp.toPx()
        val gap = (size.width - barCount * barWidth) / (barCount - 1).coerceAtLeast(1)
        val centerIdx = barCount / 2f
        val activeScale = when {
            !active -> 0.14f
            reducedMotion -> 0.45f
            else -> (0.28f + clampedLevel * 0.72f).coerceIn(0.22f, 1f)
        }
        drawLine(
            color = HeadingColors.CyanCore.copy(alpha = if (active) 0.45f else 0.22f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )
        for (i in 0 until barCount) {
            val distNorm = 1f - (kotlin.math.abs(i - centerIdx) / centerIdx).coerceIn(0f, 1f)
            val ripple = if (active) 0.55f + 0.45f * kotlin.math.sin((i * 0.85f) + clampedLevel * 4f) else 0.5f
            val halfBar = (size.height * 0.44f * distNorm * activeScale * ripple).coerceAtLeast(2.dp.toPx())
            val x = i * (barWidth + gap) + barWidth / 2f
            val color = if (active) HeadingColors.CyanBright else HeadingColors.CyanCore.copy(alpha = 0.55f)
            drawLine(
                color = color,
                start = Offset(x, midY - halfBar),
                end = Offset(x, midY + halfBar),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Dual segmented Online / Offline pill bar matching Panel 1 header mode selector.
 */
@Composable
fun OnlineOfflineModeBar(
    isOnline: Boolean,
    networkMode: NetworkMode,
    activeProviderLabel: String,
    onSelectOnline: () -> Unit,
    onSelectOffline: () -> Unit,
    onOpenProviders: () -> Unit,
    modifier: Modifier = Modifier
) {
    val offlineActive = networkMode == NetworkMode.OFFLINE_ONLY || !isOnline
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = {
                if (offlineActive) {
                    onSelectOnline()
                } else {
                    onOpenProviders()
                }
            },
            color = if (!offlineActive) HeadingColors.CyanCore.copy(alpha = 0.22f) else HeadingColors.SurfaceCard,
            border = BorderStroke(
                1.2.dp,
                if (!offlineActive) HeadingColors.CyanBright else HeadingColors.BorderCyan
            ),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .weight(1.25f)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("home_mode_online_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(if (!offlineActive) HeadingColors.NeonGreen else HeadingColors.TextSubtle, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Cloud,
                        contentDescription = null,
                        tint = if (!offlineActive) HeadingColors.CyanBright else HeadingColors.TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = if (offlineActive) "Tap for Online" else "Online AI",
                            color = HeadingColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = activeProviderLabel.substringBefore("•").trim().ifBlank { "Cloud AI" },
                            color = HeadingColors.CyanBright,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Switch AI provider",
                    tint = HeadingColors.CyanBright,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Surface(
            onClick = onSelectOffline,
            color = if (offlineActive) HeadingColors.TelemetryGold.copy(alpha = 0.20f) else HeadingColors.SurfaceCard,
            border = BorderStroke(
                1.2.dp,
                if (offlineActive) HeadingColors.TelemetryGold else HeadingColors.BorderCyan
            ),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .weight(0.9f)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("home_mode_offline_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = if (offlineActive) HeadingColors.TelemetryGold else HeadingColors.TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (networkMode == NetworkMode.OFFLINE_ONLY) "Offline On" else "Offline",
                    color = if (offlineActive) HeadingColors.TelemetryGold else HeadingColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun HomeQuickActionRow(
    onOpenChat: () -> Unit,
    onStartMic: () -> Unit,
    onOpenVoiceScreen: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onOpenChat,
            shape = CircleShape,
            color = HeadingColors.SurfaceCard,
            border = BorderStroke(1.2.dp, HeadingColors.BorderCyan),
            modifier = Modifier.size(48.dp).testTag("home_action_keyboard")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Default.Keyboard,
                    contentDescription = "Type in Chat",
                    tint = HeadingColors.CyanBright,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Surface(
            onClick = onStartMic,
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.6.dp, HeadingColors.CyanBright),
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(HeadingColors.CyanBright, HeadingColors.CyanCore, HeadingColors.CyanDeep)))
                .testTag("home_action_mic_core")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Default.Mic,
                    contentDescription = "Live Mic Overlay",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Surface(
            onClick = onOpenVoiceScreen,
            shape = CircleShape,
            color = HeadingColors.SurfaceCard,
            border = BorderStroke(1.2.dp, HeadingColors.BorderCyan),
            modifier = Modifier.size(48.dp).testTag("home_action_voice_screen")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Default.GraphicEq,
                    contentDescription = "Full Voice Screen",
                    tint = HeadingColors.CyanBright,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
internal fun HomeActiveStatusCard(
    isOnline: Boolean,
    isSessionActive: Boolean,
    activeProviderLabel: String,
    onClick: () -> Unit
) {
    HudCard(
        borderColor = HeadingColors.BorderCyan,
        chamferDp = 12,
        verticalPadding = 9.dp,
        onClick = onClick,
        modifier = Modifier.testTag("home_active_status_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                HeadingBrandLogoMark(size = 28.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = when {
                            isSessionActive -> "Gemini Live Active"
                            !isOnline -> "Offline Runtime Standby"
                            else -> "${activeProviderLabel.substringBefore("•").trim()} Ready"
                        },
                        color = HeadingColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isSessionActive) "Real-time voice conversation" else "Tap to open dedicated Voice Assistant",
                        color = HeadingColors.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = HeadingColors.CyanBright
            )
        }
    }
}

