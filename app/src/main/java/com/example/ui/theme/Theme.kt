package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.VisualThemeId

data class VisualThemePalette(
    val id: VisualThemeId,
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceBorder: Color,
    val accent: Color,
    val accentSecondary: Color,
    val deckTop: Color,
    val deckMid: Color,
    val deckBottom: Color,
    val railColor: Color,
    val starPowerColor: Color,
    val spDeckTop: Color,
    val spDeckMid: Color,
    val spDeckBottom: Color,
    val horizonFade: Color,
    val laneColors: List<Color> = LaneColors
)

fun visualThemePalette(id: VisualThemeId): VisualThemePalette = when (id) {
    VisualThemeId.CYBER_NEON -> VisualThemePalette(
        id = id,
        background = ObsidianBg,
        surface = StageSurface,
        surfaceHigh = StageSurfaceHigh,
        surfaceBorder = StageSurfaceBorder,
        accent = ElectricCyan,
        accentSecondary = NeonMagenta,
        deckTop = Color(0xD90D1020),
        deckMid = Color(0xF00B0D18),
        deckBottom = Color(0xFA06070F),
        railColor = Color(0xFF4F608F),
        starPowerColor = StarPowerCyan,
        spDeckTop = Color(0xD9062436),
        spDeckMid = Color(0xF007182B),
        spDeckBottom = Color(0xFA030B17),
        horizonFade = Color(0xFF07080F)
    )
    VisualThemeId.SYNTHWAVE -> VisualThemePalette(
        id = id,
        background = Color(0xFF0E051B),
        surface = Color(0xFF1A0D2E),
        surfaceHigh = Color(0xFF281545),
        surfaceBorder = Color(0xFF512A7A),
        accent = Color(0xFFFF4DC4),
        accentSecondary = Color(0xFFFFB830),
        deckTop = Color(0xDC220D3B),
        deckMid = Color(0xF0150728),
        deckBottom = Color(0xFA0A0314),
        railColor = Color(0xFFE156B8),
        starPowerColor = Color(0xFF5CF4FF),
        spDeckTop = Color(0xDC112B4A),
        spDeckMid = Color(0xF00C1C38),
        spDeckBottom = Color(0xFA050B1C),
        horizonFade = Color(0xFF0E051B)
    )
    VisualThemeId.EMERALD_MATRIX -> VisualThemePalette(
        id = id,
        background = Color(0xFF040D09),
        surface = Color(0xFF091A12),
        surfaceHigh = Color(0xFF102A1D),
        surfaceBorder = Color(0xFF1E5238),
        accent = Color(0xFF2EF58A),
        accentSecondary = Color(0xFFA8FF3E),
        deckTop = Color(0xDC082115),
        deckMid = Color(0xF005160E),
        deckBottom = Color(0xFA020A06),
        railColor = Color(0xFF2BD67B),
        starPowerColor = Color(0xFFA8FF3E),
        spDeckTop = Color(0xDC1A2E0A),
        spDeckMid = Color(0xF0101F06),
        spDeckBottom = Color(0xFA060E03),
        horizonFade = Color(0xFF040D09)
    )
    VisualThemeId.INFERNO -> VisualThemePalette(
        id = id,
        background = Color(0xFF120605),
        surface = Color(0xFF220E0B),
        surfaceHigh = Color(0xFF331510),
        surfaceBorder = Color(0xFF6B2A1E),
        accent = Color(0xFFFF6B1A),
        accentSecondary = Color(0xFFFFD23F),
        deckTop = Color(0xDC2C100B),
        deckMid = Color(0xF01A0906),
        deckBottom = Color(0xFA0B0302),
        railColor = Color(0xFFFF6B1A),
        starPowerColor = Color(0xFFFFDF5A),
        spDeckTop = Color(0xDC362406),
        spDeckMid = Color(0xF0241804),
        spDeckBottom = Color(0xFA100A02),
        horizonFade = Color(0xFF120605)
    )
    VisualThemeId.ARCTIC_ICE -> VisualThemePalette(
        id = id,
        background = Color(0xFF050C18),
        surface = Color(0xFF0C1A2E),
        surfaceHigh = Color(0xFF152844),
        surfaceBorder = Color(0xFF2D5380),
        accent = Color(0xFF6CE0FF),
        accentSecondary = Color(0xFFD9F5FF),
        deckTop = Color(0xDC0E2440),
        deckMid = Color(0xF009182C),
        deckBottom = Color(0xFA040A14),
        railColor = Color(0xFF8DE4FF),
        starPowerColor = Color(0xFFFFFFFF),
        spDeckTop = Color(0xDC1C3D5C),
        spDeckMid = Color(0xF0122A42),
        spDeckBottom = Color(0xFA081422),
        horizonFade = Color(0xFF050C18)
    )
}

val LocalVisualTheme = staticCompositionLocalOf { visualThemePalette(VisualThemeId.CYBER_NEON) }

private val FretPulseShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun FretPulseTheme(
    visualThemeId: VisualThemeId = VisualThemeId.CYBER_NEON,
    content: @Composable () -> Unit
) {
    val palette = visualThemePalette(visualThemeId)
    val colorScheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.background,
        primaryContainer = palette.accent.copy(alpha = 0.22f),
        onPrimaryContainer = TextPrimary,
        secondary = FretGreen,
        onSecondary = palette.background,
        secondaryContainer = palette.surfaceHigh,
        onSecondaryContainer = TextPrimary,
        tertiary = palette.accentSecondary,
        onTertiary = palette.background,
        background = palette.background,
        onBackground = TextPrimary,
        surface = palette.surface,
        onSurface = TextPrimary,
        surfaceVariant = palette.surfaceHigh,
        onSurfaceVariant = TextSecondary,
        outline = palette.surfaceBorder,
        error = JudgeMiss,
        onError = TextPrimary
    )

    CompositionLocalProvider(LocalVisualTheme provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = FretPulseShapes,
            content = content
        )
    }
}
