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
import com.example.model.CloneHeroTheme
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
    val flameColor: Color = Color(0xFFFF8E1C),
    val openNoteColor: Color = FretOpen,
    val laneColors: List<Color> = LaneColors,
    val sustainColors: List<Color> = LaneColors,
    val highwayImagePath: String? = null,
    val spHighwayImagePath: String? = null,
    val sidebarLeftImagePath: String? = null,
    val sidebarRightImagePath: String? = null,
    val flameImagePath: String? = null,
    val noteImagePaths: List<String?> = List(5) { null },
    val hopoNoteImagePaths: List<String?> = List(5) { null },
    val tapNoteImagePaths: List<String?> = List(5) { null },
    val spNoteImagePaths: List<String?> = List(5) { null },
    val spHopoImagePaths: List<String?> = List(5) { null },
    val spTapImagePaths: List<String?> = List(5) { null },
    val openNoteImagePath: String? = null,
    val fretImagePaths: List<String?> = List(5) { null },
    val fretPressedImagePaths: List<String?> = List(5) { null },
    val backgroundImagePath: String? = null,
    val customThemeName: String? = null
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
        horizonFade = Color(0xFF07080F),
        flameColor = Color(0xFFFF9824)
    )
    VisualThemeId.GH3_CLASSIC -> VisualThemePalette(
        id = id,
        background = Color(0xFF050507),
        surface = Color(0xFF141418),
        surfaceHigh = Color(0xFF202026),
        surfaceBorder = Color(0xFF4A4E59),
        accent = Color(0xFFFF9D2E),
        accentSecondary = Color(0xFFFF4638),
        deckTop = Color(0xDC0B0C10),
        deckMid = Color(0xF208090C),
        deckBottom = Color(0xFC040406),
        railColor = Color(0xFFC8CED8), // Chrome metallic GH3 rails
        starPowerColor = Color(0xFF5CF2FF),
        spDeckTop = Color(0xDC082230),
        spDeckMid = Color(0xF0061724),
        spDeckBottom = Color(0xFC030B12),
        horizonFade = Color(0xFF050507),
        flameColor = Color(0xFFFF7D12),
        laneColors = listOf(
            Color(0xFF2AD94B),
            Color(0xFFFF2E3B),
            Color(0xFFFFDE2E),
            Color(0xFF2689FF),
            Color(0xFFFF881A)
        ),
        sustainColors = listOf(
            Color(0xFF39FF62),
            Color(0xFFFF4D58),
            Color(0xFFFFEA52),
            Color(0xFF52A8FF),
            Color(0xFFFFA040)
        )
    )
    VisualThemeId.GHWOR_STEEL -> VisualThemePalette(
        id = id,
        background = Color(0xFF07080B),
        surface = Color(0xFF151821),
        surfaceHigh = Color(0xFF222733),
        surfaceBorder = Color(0xFF5E697E),
        accent = Color(0xFFBBD6FF),
        accentSecondary = Color(0xFFFF7A2E),
        deckTop = Color(0xDC11141B),
        deckMid = Color(0xF00A0C11),
        deckBottom = Color(0xFC040507),
        railColor = Color(0xFFE0E6F0), // Brushed steel sidebars
        starPowerColor = Color(0xFF75F5FF),
        spDeckTop = Color(0xDC122C42),
        spDeckMid = Color(0xF00B1C2E),
        spDeckBottom = Color(0xFC040D18),
        horizonFade = Color(0xFF07080B),
        flameColor = Color(0xFFFF9B26),
        laneColors = listOf(
            Color(0xFF3AE86B),
            Color(0xFFF53649),
            Color(0xFFFFDF38),
            Color(0xFF2988FF),
            Color(0xFFFF821E)
        ),
        sustainColors = listOf(
            Color(0xFF59F584),
            Color(0xFFFF5968),
            Color(0xFFFFE969),
            Color(0xFF5AA8FF),
            Color(0xFFFFA052)
        )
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

fun resolveVisualThemePalette(
    baseId: VisualThemeId,
    customTheme: CloneHeroTheme?
): VisualThemePalette {
    val base = visualThemePalette(baseId)
    if (customTheme == null) return base
    val laneColors = customTheme.laneColorsArgb.map { Color(it) }
    val sustainColors = customTheme.sustainColorsArgb.map { Color(it) }
    val rawAccent = customTheme.accentArgb?.let { Color(it) } ?: base.accent
    val accent = ensureVibrantAccent(rawAccent, base.accent)
    val accentSecondary = customTheme.accentSecondaryArgb?.let { ensureVibrantAccent(Color(it), base.accentSecondary) }
        ?: customTheme.flameArgb?.let { ensureVibrantAccent(Color(it), base.accentSecondary) }
        ?: base.accentSecondary
    val starPower = customTheme.starPowerArgb?.let { ensureVibrantAccent(Color(it), base.starPowerColor) } ?: base.starPowerColor
    val rail = customTheme.railArgb?.let { Color(it) } ?: base.railColor
    val flame = customTheme.flameArgb?.let { ensureVibrantAccent(Color(it), base.flameColor) } ?: base.flameColor
    val openCol = customTheme.openNoteColorArgb?.let { Color(it) } ?: base.openNoteColor
    val deckTop = customTheme.deckTopArgb?.let { Color(it).copy(alpha = 0.90f) } ?: base.deckTop
    val deckBot = customTheme.deckBottomArgb?.let { Color(it).copy(alpha = 0.98f) } ?: base.deckBottom
    val bg = customTheme.backgroundArgb?.let { Color(it) } ?: base.background
    val surface = customTheme.surfaceArgb?.let { Color(it) }
        ?: customTheme.backgroundArgb?.let { lerpColor(Color(it), Color.White, 0.08f) }
        ?: base.surface
    val surfaceHigh = lerpColor(surface, Color.White, 0.07f)
    val surfaceBorder = lerpColor(surface, accent, 0.36f)
    val spDeckTop = customTheme.starPowerArgb?.let { lerpColor(Color(it), Color.Black, 0.65f).copy(alpha = 0.90f) } ?: base.spDeckTop
    val spDeckBot = customTheme.starPowerArgb?.let { lerpColor(Color(it), Color.Black, 0.85f).copy(alpha = 0.97f) } ?: base.spDeckBottom
    return base.copy(
        background = bg,
        surface = surface,
        surfaceHigh = surfaceHigh,
        surfaceBorder = surfaceBorder,
        horizonFade = bg,
        accent = accent,
        accentSecondary = accentSecondary,
        starPowerColor = starPower,
        railColor = rail,
        flameColor = flame,
        openNoteColor = openCol,
        deckTop = deckTop,
        deckMid = lerpColor(deckTop, deckBot, 0.5f).copy(alpha = 0.95f),
        deckBottom = deckBot,
        spDeckTop = spDeckTop,
        spDeckMid = lerpColor(spDeckTop, spDeckBot, 0.5f).copy(alpha = 0.94f),
        spDeckBottom = spDeckBot,
        laneColors = if (laneColors.size == 5) laneColors else base.laneColors,
        sustainColors = if (sustainColors.size == 5) sustainColors else base.sustainColors,
        highwayImagePath = customTheme.highwayImagePath,
        spHighwayImagePath = customTheme.spHighwayImagePath,
        sidebarLeftImagePath = customTheme.sidebarLeftImagePath,
        sidebarRightImagePath = customTheme.sidebarRightImagePath,
        flameImagePath = customTheme.flameImagePath,
        noteImagePaths = customTheme.noteImagePaths,
        hopoNoteImagePaths = customTheme.hopoNoteImagePaths,
        tapNoteImagePaths = customTheme.tapNoteImagePaths,
        spNoteImagePaths = customTheme.spNoteImagePaths,
        spHopoImagePaths = customTheme.spHopoImagePaths,
        spTapImagePaths = customTheme.spTapImagePaths,
        openNoteImagePath = customTheme.openNoteImagePath,
        fretImagePaths = customTheme.fretImagePaths,
        fretPressedImagePaths = customTheme.fretPressedImagePaths,
        backgroundImagePath = customTheme.backgroundImagePath,
        customThemeName = customTheme.name
    )
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    val f = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * f,
        green = a.green + (b.green - a.green) * f,
        blue = a.blue + (b.blue - a.blue) * f,
        alpha = a.alpha + (b.alpha - a.alpha) * f
    )
}

/**
 * Pure Kotlin saturation/brightness guard so dark or gray theme textures
 * never collapse the UI primary accent into an unreadable low-contrast tone.
 */
fun ensureVibrantAccent(candidate: Color, fallback: Color): Color {
    val maxC = maxOf(candidate.red, candidate.green, candidate.blue)
    val minC = minOf(candidate.red, candidate.green, candidate.blue)
    val sat = if (maxC <= 0.001f) 0f else (maxC - minC) / maxC
    val value = maxC
    return if (sat < 0.25f || value < 0.45f) fallback else candidate
}

@Composable
fun FretPulseTheme(
    visualThemeId: VisualThemeId = VisualThemeId.CYBER_NEON,
    activeCustomTheme: CloneHeroTheme? = null,
    content: @Composable () -> Unit
) {
    val palette = resolveVisualThemePalette(visualThemeId, activeCustomTheme)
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
