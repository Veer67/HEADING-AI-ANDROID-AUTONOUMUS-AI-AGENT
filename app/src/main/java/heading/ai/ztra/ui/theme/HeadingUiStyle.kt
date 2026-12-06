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
        displayName = "Navy Precision",
        badge = "Default • Calm",
        recommendation = "Best for Everyday Professional Focus",
        summary = "Restrained dark navy surfaces, 1dp hairline borders, clean typography & calm cyan accents.",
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
            if (raw.isNullOrBlank()) return OBSIDIAN_GLASS_MINIMAL
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: OBSIDIAN_GLASS_MINIMAL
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
    voidBackground = Color(0xFF040A17),
    deepNavy = Color(0xFF091428),
    radialCenter = Color(0xFF0E2142),
    surfaceCard = Color(0xF20D1A30),
    surfaceElevated = Color(0xF713233E),
    surfaceDock = Color(0xFA071020),
    cyanCore = Color(0xFF0EA5E9),
    cyanGlow = Color(0xFF38BDF8),
    cyanBright = Color(0xFFBAE6FD),
    cyanDeep = Color(0xFF0284C7),
    neonGreen = Color(0xFF10B981),
    neonRed = Color(0xFFF43F5E),
    telemetryGold = Color(0xFFF59E0B),
    borderCyan = Color(0x6638BDF8),
    borderCyanBright = Color(0xAA7DD3FC),
    borderInnerHairline = Color(0x2A7DD3FC),
    textPrimary = Color(0xFFF8FAFC),
    textMuted = Color(0xFF94A3B8),
    textSubtle = Color(0xFF64748B)
)

private val ObsidianMinimalPalette = HeadingColorPalette(
    voidBackground = Color(0xFF070D18),
    deepNavy = Color(0xFF0B1322),
    radialCenter = Color(0xFF101D33),
    surfaceCard = Color(0xFF0F1829),
    surfaceElevated = Color(0xFF152238),
    surfaceDock = Color(0xFF0A111E),
    cyanCore = Color(0xFF0EA5E9),
    cyanGlow = Color(0xFF38BDF8),
    cyanBright = Color(0xFFE0F2FE),
    cyanDeep = Color(0xFF0369A1),
    neonGreen = Color(0xFF10B981),
    neonRed = Color(0xFFF43F5E),
    telemetryGold = Color(0xFFF59E0B),
    borderCyan = Color(0xFF1F304D),
    borderCyanBright = Color(0xFF2B466F),
    borderInnerHairline = Color(0x1E38BDF8),
    textPrimary = Color(0xFFF1F5F9),
    textMuted = Color(0xFF94A3B8),
    textSubtle = Color(0xFF64748B)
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
    var activeStyle: HeadingUiStyle by mutableStateOf(HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL)
        private set

    var activePalette: HeadingColorPalette by mutableStateOf(ObsidianMinimalPalette)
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

val LocalHeadingUiStyle = staticCompositionLocalOf { HeadingUiStyle.OBSIDIAN_GLASS_MINIMAL }
