package heading.ai.ztra.ui.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.data.model.ConversationState
import heading.ai.ztra.ui.theme.HeadingColors
import kotlinx.coroutines.delay

/**
 * Animated Cyber-Jarvis boot Splash Screen shown on initial launch before Onboarding / Home.
 * Respects reducedMotion accessibility preference and provides an immediate tap-to-continue action.
 */
@Composable
fun AnimatedSplashScreen(
    reducedMotion: Boolean = false,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val alphaAnim = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val scaleAnim = remember { Animatable(if (reducedMotion) 1f else 0.86f) }

    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            alphaAnim.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
            scaleAnim.animateTo(1f, animationSpec = tween(540, easing = FastOutSlowInEasing))
            delay(650L)
        } else {
            delay(250L)
        }
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(HeadingColors.RadialCenter, HeadingColors.DeepNavy, HeadingColors.VoidBackground)
                )
            )
            .clickable(onClick = onFinished)
            .testTag("splash_screen")
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .alpha(alphaAnim.value)
                .scale(scaleAnim.value)
        ) {
            HeadingOrb(
                conversationState = ConversationState.IDLE,
                audioLevel = 0.25f,
                isOnline = true,
                reducedMotion = reducedMotion,
                size = 186.dp
            )
            Spacer(modifier = Modifier.height(22.dp))
            HeadingWordmark(
                titleLeft = "HEADING ",
                titleRight = "AI",
                subtitle = "NEURAL ASSISTANT CORE"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Online + On-Device Unified Engine",
                color = HeadingColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(24.dp))
            TextButton(
                onClick = onFinished,
                modifier = Modifier.testTag("splash_skip_btn")
            ) {
                Text(
                    text = "Enter Control Center",
                    color = HeadingColors.CyanBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
