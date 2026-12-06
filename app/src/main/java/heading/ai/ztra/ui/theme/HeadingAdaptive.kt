package heading.ai.ztra.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import heading.ai.ztra.data.preferences.MotionIntensity

/**
 * Window width breakpoints aligning with Android Adaptive UI guidelines.
 */
enum class HeadingWindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

/**
 * Window height breakpoints for landscape phones, split screen, and foldables.
 */
enum class HeadingWindowHeightClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

/**
 * Automatic runtime performance classification for low-end, mid-range, and flagship devices.
 */
enum class DevicePerformanceTier {
    LOW,
    NORMAL,
    HIGH
}

@Immutable
data class HeadingPerformanceProfile(
    val tier: DevicePerformanceTier = DevicePerformanceTier.NORMAL,
    val motionIntensity: MotionIntensity = MotionIntensity.BALANCED,
    val isLowRamDevice: Boolean = false,
    val totalRamMb: Long = 4096L,
    val enableContinuousRotation: Boolean = true,
    val orbParticleCount: Int = 10,
    val orbDegreeStep: Int = 10,
    val enableMultiLayerGlow: Boolean = true,
    val starCount: Int = 12,
    val transitionDurationMs: Int = 240,
    val orbSpeedMultiplier: Float = 1.0f
)

@Immutable
data class HeadingLayoutSpec(
    val widthClass: HeadingWindowWidthClass = HeadingWindowWidthClass.COMPACT,
    val heightClass: HeadingWindowHeightClass = HeadingWindowHeightClass.MEDIUM,
    val windowWidth: Dp = 411.dp,
    val windowHeight: Dp = 891.dp,
    val fontScale: Float = 1.0f,
    val isSmallWidth: Boolean = false,
    val isLandscapeCompact: Boolean = false,
    val isLargeFontScale: Boolean = false,
    val useNavigationRail: Boolean = false,
    val useTwoPaneHome: Boolean = false,
    val useTwoColumnCards: Boolean = false,
    val horizontalPadding: Dp = 16.dp,
    val maxContentWidth: Dp = Dp.Unspecified,
    val hubGridColumns: Int = 2,
    val toolsGridColumns: Int = 3,
    val starterGridColumns: Int = 2
) {
    fun adaptiveOrbSize(): Dp = when {
        useTwoPaneHome && isLandscapeCompact -> (windowHeight * 0.46f).coerceIn(136.dp, 196.dp)
        useTwoPaneHome -> (windowHeight * 0.34f).coerceIn(190.dp, 260.dp)
        isSmallWidth -> 176.dp
        windowHeight < 640.dp -> 196.dp
        widthClass == HeadingWindowWidthClass.MEDIUM -> 228.dp
        else -> 240.dp
    }

    fun adaptiveHubOrbSize(): Dp = when {
        isLandscapeCompact -> 88.dp
        isSmallWidth -> 102.dp
        windowHeight < 640.dp -> 108.dp
        else -> 122.dp
    }
}

val LocalHeadingLayoutSpec = staticCompositionLocalOf { HeadingLayoutSpec() }
val LocalHeadingPerformanceProfile = staticCompositionLocalOf { HeadingPerformanceProfile() }

/**
 * Computes responsive layout parameters solely from available window constraints (`maxWidth`, `maxHeight`)
 * and current typography scale — never hardcoding device dimensions or screen pixels.
 */
@Composable
fun rememberHeadingLayoutSpec(
    maxWidth: Dp,
    maxHeight: Dp
): HeadingLayoutSpec {
    val fontScale = LocalDensity.current.fontScale
    return remember(maxWidth, maxHeight, fontScale) {
        val widthClass = when {
            maxWidth < 600.dp -> HeadingWindowWidthClass.COMPACT
            maxWidth < 840.dp -> HeadingWindowWidthClass.MEDIUM
            else -> HeadingWindowWidthClass.EXPANDED
        }
        val heightClass = when {
            maxHeight < 480.dp -> HeadingWindowHeightClass.COMPACT
            maxHeight < 900.dp -> HeadingWindowHeightClass.MEDIUM
            else -> HeadingWindowHeightClass.EXPANDED
        }
        val isSmallWidth = maxWidth < 360.dp
        val isLandscapeCompact = maxWidth >= 540.dp && maxHeight < 500.dp
        val isLargeFontScale = fontScale >= 1.25f
        val useNavRail = widthClass != HeadingWindowWidthClass.COMPACT || isLandscapeCompact
        val useTwoPaneHome = widthClass == HeadingWindowWidthClass.EXPANDED ||
            (isLandscapeCompact && maxWidth >= 560.dp)
        val useTwoColumnCards = widthClass == HeadingWindowWidthClass.EXPANDED && !isLargeFontScale

        val horizontalPadding = when {
            isSmallWidth -> 12.dp
            widthClass == HeadingWindowWidthClass.COMPACT -> 16.dp
            widthClass == HeadingWindowWidthClass.MEDIUM -> 22.dp
            else -> 28.dp
        }
        val maxContentWidth = when (widthClass) {
            HeadingWindowWidthClass.COMPACT -> Dp.Unspecified
            HeadingWindowWidthClass.MEDIUM -> 720.dp
            HeadingWindowWidthClass.EXPANDED -> 980.dp
        }
        val hubGridColumns = when {
            isLargeFontScale && widthClass == HeadingWindowWidthClass.COMPACT -> 2
            widthClass == HeadingWindowWidthClass.EXPANDED || isLandscapeCompact -> 4
            widthClass == HeadingWindowWidthClass.MEDIUM -> 3
            else -> 2
        }
        val toolsGridColumns = when {
            isSmallWidth || (isLargeFontScale && widthClass == HeadingWindowWidthClass.COMPACT) -> 2
            widthClass == HeadingWindowWidthClass.EXPANDED -> 5
            widthClass == HeadingWindowWidthClass.MEDIUM || isLandscapeCompact -> 4
            else -> 3
        }
        val starterGridColumns = when {
            widthClass == HeadingWindowWidthClass.EXPANDED && !isLargeFontScale -> 4
            isSmallWidth && isLargeFontScale -> 1
            else -> 2
        }

        HeadingLayoutSpec(
            widthClass = widthClass,
            heightClass = heightClass,
            windowWidth = maxWidth,
            windowHeight = maxHeight,
            fontScale = fontScale,
            isSmallWidth = isSmallWidth,
            isLandscapeCompact = isLandscapeCompact,
            isLargeFontScale = isLargeFontScale,
            useNavigationRail = useNavRail,
            useTwoPaneHome = useTwoPaneHome,
            useTwoColumnCards = useTwoColumnCards,
            horizontalPadding = horizontalPadding,
            maxContentWidth = maxContentWidth,
            hubGridColumns = hubGridColumns,
            toolsGridColumns = toolsGridColumns,
            starterGridColumns = starterGridColumns
        )
    }
}

/**
 * Automatically detects low-end, normal, and high-end Android hardware capabilities
 * without manual user configuration, honoring reduced-motion accessibility settings.
 */
@Composable
fun rememberHeadingPerformanceProfile(
    reducedMotion: Boolean,
    motionIntensity: MotionIntensity = if (reducedMotion) MotionIntensity.LOW else MotionIntensity.BALANCED
): HeadingPerformanceProfile {
    val context = LocalContext.current
    return remember(context, reducedMotion, motionIntensity) {
        detectDevicePerformanceProfile(context, reducedMotion, motionIntensity)
    }
}

fun detectDevicePerformanceProfile(
    context: Context,
    reducedMotion: Boolean,
    motionIntensity: MotionIntensity = if (reducedMotion) MotionIntensity.LOW else MotionIntensity.BALANCED
): HeadingPerformanceProfile {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    var isLowRam = false
    var totalRamMb = 4096L
    if (activityManager != null) {
        isLowRam = activityManager.isLowRamDevice
        activityManager.getMemoryInfo(memInfo)
        if (memInfo.totalMem > 0L) {
            totalRamMb = memInfo.totalMem / (1024L * 1024L)
        }
    }

    val tier = when {
        isLowRam || totalRamMb < 3072L -> DevicePerformanceTier.LOW
        totalRamMb >= 6144L && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> DevicePerformanceTier.HIGH
        else -> DevicePerformanceTier.NORMAL
    }

    val effectiveIntensity = if (reducedMotion) MotionIntensity.LOW else motionIntensity

    val base = when (tier) {
        DevicePerformanceTier.LOW -> HeadingPerformanceProfile(
            tier = tier,
            motionIntensity = effectiveIntensity,
            isLowRamDevice = isLowRam,
            totalRamMb = totalRamMb,
            enableContinuousRotation = effectiveIntensity != MotionIntensity.LOW && !isLowRam,
            orbParticleCount = 6,
            orbDegreeStep = 15,
            enableMultiLayerGlow = false,
            starCount = 6,
            transitionDurationMs = 140
        )
        DevicePerformanceTier.NORMAL -> HeadingPerformanceProfile(
            tier = tier,
            motionIntensity = effectiveIntensity,
            isLowRamDevice = isLowRam,
            totalRamMb = totalRamMb,
            enableContinuousRotation = effectiveIntensity != MotionIntensity.LOW,
            orbParticleCount = 10,
            orbDegreeStep = 10,
            enableMultiLayerGlow = true,
            starCount = 12,
            transitionDurationMs = 220
        )
        DevicePerformanceTier.HIGH -> HeadingPerformanceProfile(
            tier = tier,
            motionIntensity = effectiveIntensity,
            isLowRamDevice = isLowRam,
            totalRamMb = totalRamMb,
            enableContinuousRotation = effectiveIntensity != MotionIntensity.LOW,
            orbParticleCount = 12,
            orbDegreeStep = 5,
            enableMultiLayerGlow = true,
            starCount = 18,
            transitionDurationMs = 280
        )
    }

    return when (effectiveIntensity) {
        MotionIntensity.LOW -> base.copy(
            enableContinuousRotation = false,
            orbParticleCount = base.orbParticleCount.coerceAtMost(6),
            enableMultiLayerGlow = false,
            starCount = base.starCount.coerceAtMost(6),
            transitionDurationMs = 120,
            orbSpeedMultiplier = 0f
        )
        MotionIntensity.BALANCED -> base
        MotionIntensity.HIGH -> if (tier == DevicePerformanceTier.LOW) {
            base.copy(orbSpeedMultiplier = 1.15f)
        } else {
            base.copy(
                enableContinuousRotation = true,
                orbParticleCount = 12,
                orbDegreeStep = 5,
                enableMultiLayerGlow = true,
                starCount = 18,
                transitionDurationMs = 280,
                orbSpeedMultiplier = 1.35f
            )
        }
    }
}
