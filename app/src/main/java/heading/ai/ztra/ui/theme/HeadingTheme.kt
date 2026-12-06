package heading.ai.ztra.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import heading.ai.ztra.R

/**
 * HEADING AI Multi-Style Futuristic HUD Design System.
 * Dynamically adapts colors, shapes, orb styles, and backdrops to the user-selected HeadingUiStyle.
 */
object HeadingColors {
    val VoidBackground: Color get() = HeadingThemeRegistry.activePalette.voidBackground
    val DeepNavy: Color get() = HeadingThemeRegistry.activePalette.deepNavy
    val RadialCenter: Color get() = HeadingThemeRegistry.activePalette.radialCenter
    val SurfaceCard: Color get() = HeadingThemeRegistry.activePalette.surfaceCard
    val SurfaceElevated: Color get() = HeadingThemeRegistry.activePalette.surfaceElevated
    val SurfaceDock: Color get() = HeadingThemeRegistry.activePalette.surfaceDock

    val CyanCore: Color get() = HeadingThemeRegistry.activePalette.cyanCore
    val CyanGlow: Color get() = HeadingThemeRegistry.activePalette.cyanGlow
    val CyanBright: Color get() = HeadingThemeRegistry.activePalette.cyanBright
    val CyanDeep: Color get() = HeadingThemeRegistry.activePalette.cyanDeep

    val NeonGreen: Color get() = HeadingThemeRegistry.activePalette.neonGreen
    val NeonRed: Color get() = HeadingThemeRegistry.activePalette.neonRed
    val TelemetryGold: Color get() = HeadingThemeRegistry.activePalette.telemetryGold

    val BorderCyan: Color get() = HeadingThemeRegistry.activePalette.borderCyan
    val BorderCyanBright: Color get() = HeadingThemeRegistry.activePalette.borderCyanBright
    val BorderInnerHairline: Color get() = HeadingThemeRegistry.activePalette.borderInnerHairline

    val TextPrimary: Color get() = HeadingThemeRegistry.activePalette.textPrimary
    val TextMuted: Color get() = HeadingThemeRegistry.activePalette.textMuted
    val TextSubtle: Color get() = HeadingThemeRegistry.activePalette.textSubtle
}

object HeadingBrushes {
    val PrimaryCtaGradient: Brush
        get() = if (HeadingThemeRegistry.activeStyle == HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL) {
            Brush.horizontalGradient(
                colors = listOf(HeadingColors.CyanDeep, HeadingColors.CyanCore)
            )
        } else {
            Brush.horizontalGradient(
                colors = listOf(
                    HeadingColors.CyanDeep,
                    HeadingColors.CyanCore,
                    HeadingColors.CyanGlow,
                    HeadingColors.CyanCore
                )
            )
        }

    val CardBackgroundGradient: Brush
        get() = if (HeadingThemeRegistry.activeStyle == HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL) {
            Brush.verticalGradient(
                colors = listOf(HeadingColors.SurfaceCard, HeadingColors.SurfaceCard)
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    HeadingColors.SurfaceElevated.copy(alpha = 0.94f),
                    HeadingColors.SurfaceCard.copy(alpha = 0.96f),
                    HeadingColors.DeepNavy.copy(alpha = 0.98f)
                )
            )
        }

    val HudBorderGradient: Brush
        get() = Brush.linearGradient(
            colors = listOf(
                HeadingColors.CyanBright,
                HeadingColors.CyanCore,
                HeadingColors.CyanDeep.copy(alpha = 0.88f),
                HeadingColors.CyanGlow
            )
        )

    val ScreenBackgroundGradient: Brush
        get() = Brush.radialGradient(
            colors = listOf(
                HeadingColors.RadialCenter,
                HeadingColors.DeepNavy,
                HeadingColors.VoidBackground
            )
        )
}

fun HeadingHudShape(chamferDp: Dp = 12.dp): CornerBasedShape =
    if (HeadingThemeRegistry.activeStyle.useCutCorners) {
        val sized = if (HeadingThemeRegistry.activeStyle == HeadingUiStyle.QUANTUM_EMERALD_PRO) {
            (chamferDp.value * 0.65f).coerceAtLeast(5f).dp
        } else {
            chamferDp
        }
        CutCornerShape(sized)
    } else {
        val radius = if (HeadingThemeRegistry.activeStyle == HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL) {
            (chamferDp.value * 1.15f).coerceAtLeast(10f).dp
        } else {
            (chamferDp.value * 1.18f).coerceAtLeast(9f).dp
        }
        RoundedCornerShape(radius)
    }

private val DisplayFont = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

private val BodyFont = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

private fun buildColorScheme(p: HeadingColorPalette) = darkColorScheme(
    primary = p.cyanCore,
    onPrimary = p.voidBackground,
    primaryContainer = p.surfaceElevated,
    onPrimaryContainer = p.cyanBright,
    secondary = p.cyanGlow,
    onSecondary = p.voidBackground,
    secondaryContainer = p.deepNavy,
    onSecondaryContainer = p.textPrimary,
    tertiary = p.telemetryGold,
    background = p.voidBackground,
    onBackground = p.textPrimary,
    surface = p.deepNavy,
    onSurface = p.textPrimary,
    surfaceVariant = p.surfaceCard,
    onSurfaceVariant = p.textMuted,
    outline = p.borderCyan,
    error = p.neonRed
)

private fun buildTypography(p: HeadingColorPalette) = Typography(
    headlineMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.2.sp,
        color = p.textPrimary
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.1.sp,
        color = p.textPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = p.textPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = p.textPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = p.textMuted
    ),
    labelMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp,
        color = p.cyanBright
    )
)

@Composable
fun HeadingMaterialTheme(
    uiStyle: HeadingUiStyle = HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL,
    content: @Composable () -> Unit
) {
    HeadingThemeRegistry.applyStyle(uiStyle)
    val palette = HeadingThemeRegistry.paletteFor(uiStyle)
    val colorScheme = remember(uiStyle) { buildColorScheme(palette) }
    val typography = remember(uiStyle) { buildTypography(palette) }
    val shapes = remember(uiStyle) {
        Shapes(
            small = HeadingHudShape(8.dp),
            medium = HeadingHudShape(12.dp),
            large = HeadingHudShape(14.dp)
        )
    }

    CompositionLocalProvider(LocalHeadingUiStyle provides uiStyle) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
