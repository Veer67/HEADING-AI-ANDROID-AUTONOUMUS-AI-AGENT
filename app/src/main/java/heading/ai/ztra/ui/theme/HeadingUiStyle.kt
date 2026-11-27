package heading.ai.ztra.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class HeadingBackdropPattern {
    CIRCUIT_BEZEL,
    TACTICAL_GRID,
    AMBIENT_MINIMAL,
    MATRIX_RADAR
}

enum class HeadingOrbStyle {
    ARC_REACTOR_GOLD,
    NEURAL_PLASMA,
    GLASS_HALO,
    SONAR_MATRIX
}

enum class HeadingUiStyle(
    val displayName: String,
    val badge: String,
    val recommendation: String,
    val summary: String,
    val useCutCorners: Boolean,
    val useFloatingCenterMicDock: Boolean,
    val backdropPattern: HeadingBackdropPattern,
    val orbStyle: HeadingOrbStyle
) {
    ARC_REACTOR_TACTICAL(
        displayName = "Arc Reactor Tactical",
        badge = "New Redesign",
        recommendation = "Best for Clean Everyday HUD",
        summary = "Dark grid backdrop, warm gold + cyan Arc Reactor core, rounded glass cards & center-mic dock.",
        useCutCorners = false,
        useFloatingCenterMicDock = true,
        backdropPattern = HeadingBackdropPattern.TACTICAL_GRID,
        orbStyle = HeadingOrbStyle.ARC_REACTOR_GOLD
    ),
    CYBER_JARVIS_HUD(
        displayName = "Cybernetic JARVIS 14",
        badge = "Classic Reference",
        recommendation = "Best for Sci-Fi Command Center",
        summary = "45° chamfered octagonal HUD frames, PCB traces, sapphire constellation orb & 4-tab neon bar.",
        useCutCorners = true,
        useFloatingCenterMicDock = false,
        backdropPattern = HeadingBackdropPattern.CIRCUIT_BEZEL,
        orbStyle = HeadingOrbStyle.NEURAL_PLASMA
    ),
    OBSIDIAN_GLASS_MINIMAL(
        displayName = "Obsidian Neural Glass",
        badge = "Minimal • Battery Smart",
        recommendation = "Best for Low-End & Long Reading",
        summary = "Calm obsidian slate with frosted glass borders, ice-indigo accents & low visual clutter.",
        useCutCorners = false,
        useFloatingCenterMicDock = false,
        backdropPattern = HeadingBackdropPattern.AMBIENT_MINIMAL,
        orbStyle = HeadingOrbStyle.GLASS_HALO
    ),
    QUANTUM_EMERALD_PRO(
        displayName = "Quantum Matrix Pro",
        badge = "Developer • Ubuntu",
        recommendation = "Best for Terminal & Ubuntu Control",
        summary = "Carbon-emerald radar matrix, sharp technical bevels & high-contrast mint telemetry badges.",
        useCutCorners = true,
        useFloatingCenterMicDock = false,
        backdropPattern = HeadingBackdropPattern.MATRIX_RADAR,
        orbStyle = HeadingOrbStyle.SONAR_MATRIX
    );

    companion object {
        fun fromKey(raw: String?): HeadingUiStyle {
            if (raw.isNullOrBlank()) return CYBER_JARVIS_HUD
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: CYBER_JARVIS_HUD
        }
    }
}

@Immutable
data class HeadingColorPalette(
    val voidBackground: Color,
    val deepNavy: Color,
    val radialCenter: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val surfaceDock: Color,
    val cyanCore: Color,
    val cyanGlow: Color,
    val cyanBright: Color,
    val cyanDeep: Color,
    val neonGreen: Color,
    val neonRed: Color,
    val telemetryGold: Color,
    val borderCyan: Color,
    val borderCyanBright: Color,
    val borderInnerHairline: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val textSubtle: Color
)

private val ArcReactorPalette = HeadingColorPalette(
    voidBackground = Color(0xFF020810),
    deepNavy = Color(0xFF051322),
    radialCenter = Color(0xFF0A2A48),
    surfaceCard = Color(0xE008192C),
    surfaceElevated = Color(0xEB0E2945),
    surfaceDock = Color(0xF504101D),
    cyanCore = Color(0xFF00B8FF),
    cyanGlow = Color(0xFF2CE6FF),
    cyanBright = Color(0xFFA8F6FF),
    cyanDeep = Color(0xFF0057C2),
    neonGreen = Color(0xFF19F09E),
    neonRed = Color(0xFFFF5277),
    telemetryGold = Color(0xFFFFCA45),
    borderCyan = Color(0x881DC8FF),
    borderCyanBright = Color(0xEE66EEFF),
    borderInnerHairline = Color(0x3D8AEFFF),
    textPrimary = Color(0xFFF3FAFF),
    textMuted = Color(0xFF9AC0E0),
    textSubtle = Color(0xFF6187AA)
)

private val CyberJarvisPalette = HeadingColorPalette(
    voidBackground = Color(0xFF020817),
    deepNavy = Color(0xFF061329),
    radialCenter = Color(0xFF0A2D5C),
    surfaceCard = Color(0xE6071A35),
    surfaceElevated = Color(0xF00B264C),
    surfaceDock = Color(0xF5041024),
    cyanCore = Color(0xFF00D9FF),
    cyanGlow = Color(0xFF55E9FF),
    cyanBright = Color(0xFFA6F5FF),
    cyanDeep = Color(0xFF087CFF),
    neonGreen = Color(0xFF00E89A),
    neonRed = Color(0xFFFF526B),
    telemetryGold = Color(0xFFFFB547),
    borderCyan = Color(0x9900D9FF),
    borderCyanBright = Color(0xF255E9FF),
    borderInnerHairline = Color(0x4555E9FF),
    textPrimary = Color(0xFFF4FAFF),
    textMuted = Color(0xFFA7C3DF),
    textSubtle = Color(0xFF6488AC)
)

private val ObsidianMinimalPalette = HeadingColorPalette(
    voidBackground = Color(0xFF07090F),
    deepNavy = Color(0xFF0E1320),
    radialCenter = Color(0xFF182238),
    surfaceCard = Color(0xE6111827),
    surfaceElevated = Color(0xEE19243A),
    surfaceDock = Color(0xF50B101B),
    cyanCore = Color(0xFF5A9CFF),
    cyanGlow = Color(0xFF7AE2FF),
    cyanBright = Color(0xFFC5F2FF),
    cyanDeep = Color(0xFF3956C7),
    neonGreen = Color(0xFF34E89E),
    neonRed = Color(0xFFFF6482),
    telemetryGold = Color(0xFFF6C468),
    borderCyan = Color(0x6E6C9EFF),
    borderCyanBright = Color(0xCC90D8FF),
    borderInnerHairline = Color(0x30A6D2FF),
    textPrimary = Color(0xFFF5F8FF),
    textMuted = Color(0xFFA7B7D4),
    textSubtle = Color(0xFF6B7D9E)
)

private val QuantumEmeraldPalette = HeadingColorPalette(
    voidBackground = Color(0xFF020B08),
    deepNavy = Color(0xFF051A13),
    radialCenter = Color(0xFF0B3626),
    surfaceCard = Color(0xE3061F17),
    surfaceElevated = Color(0xEB0B2D21),
    surfaceDock = Color(0xF503120D),
    cyanCore = Color(0xFF00D09C),
    cyanGlow = Color(0xFF1FFFB8),
    cyanBright = Color(0xFF9EFFDF),
    cyanDeep = Color(0xFF007B5E),
    neonGreen = Color(0xFF39FF88),
    neonRed = Color(0xFFFF5978),
    telemetryGold = Color(0xFFFFC14D),
    borderCyan = Color(0x9400E0A8),
    borderCyanBright = Color(0xF05EFFCE),
    borderInnerHairline = Color(0x4075FFD6),
    textPrimary = Color(0xFFEDFFF8),
    textMuted = Color(0xFF93D4BC),
    textSubtle = Color(0xFF56947E)
)

object HeadingThemeRegistry {
    var activeStyle: HeadingUiStyle by mutableStateOf(HeadingUiStyle.CYBER_JARVIS_HUD)
        private set

    var activePalette: HeadingColorPalette by mutableStateOf(CyberJarvisPalette)
        private set

    fun paletteFor(style: HeadingUiStyle): HeadingColorPalette = when (style) {
        HeadingUiStyle.ARC_REACTOR_TACTICAL -> ArcReactorPalette
        HeadingUiStyle.CYBER_JARVIS_HUD -> CyberJarvisPalette
        HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL -> ObsidianMinimalPalette
        HeadingUiStyle.QUANTUM_EMERALD_PRO -> QuantumEmeraldPalette
    }

    fun applyStyle(style: HeadingUiStyle) {
        if (activeStyle != style) {
            activeStyle = style
            activePalette = paletteFor(style)
        }
    }
}

val LocalHeadingUiStyle = staticCompositionLocalOf { HeadingUiStyle.CYBER_JARVIS_HUD }
