package com.example

import com.example.model.GameSettings
import com.example.model.GemStyle
import com.example.model.VisualThemeId
import com.example.ui.theme.visualThemePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleSettingsTest {

    @Test
    fun defaultsUseGhStyleGemsAndCyberNeonTheme() {
        val settings = GameSettings()
        assertEquals(GemStyle.GH_STYLE, settings.gemStyle)
        assertEquals(VisualThemeId.CYBER_NEON, settings.visualTheme)
        assertNull(settings.customBackgroundPath)
        assertNull(settings.activeCustomThemeId)
        assertEquals(0.68f, settings.backgroundDim, 0.001f)
        assertTrue(settings.applyBgToMenu)
        assertTrue(settings.showHitFlames)
        assertTrue(settings.showBeatLines)
        assertTrue(settings.showHighwayBacking)
        assertTrue(settings.showHighwayRails)
        assertTrue(settings.showSustains)
    }

    @Test
    fun everyVisualThemeReturnsDistinctPaletteWithFiveLanes() {
        val palettes = VisualThemeId.entries.map { visualThemePalette(it) }
        assertEquals(7, palettes.size)
        palettes.forEach { p ->
            assertEquals(5, p.laneColors.size)
            assertEquals(5, p.sustainColors.size)
        }
        val distinctAccents = palettes.map { it.accent }.toSet()
        assertEquals(palettes.size, distinctAccents.size)
    }

    @Test
    fun allGemStylesExposeSpanishLabels() {
        assertEquals(5, GemStyle.entries.size)
        GemStyle.entries.forEach { style ->
            assertTrue(style.labelEs.isNotBlank())
        }
    }

    @Test
    fun ensureVibrantAccentRejectsGrayAndDarkColors() {
        val fallback = androidx.compose.ui.graphics.Color(0xFF00E5FF)
        val gray = androidx.compose.ui.graphics.Color(0xFF6E7175)
        val dark = androidx.compose.ui.graphics.Color(0xFF1A2230)
        val vividBlue = androidx.compose.ui.graphics.Color(0xFF2288FF)
        assertEquals(fallback, com.example.ui.theme.ensureVibrantAccent(gray, fallback))
        assertEquals(fallback, com.example.ui.theme.ensureVibrantAccent(dark, fallback))
        assertEquals(vividBlue, com.example.ui.theme.ensureVibrantAccent(vividBlue, fallback))
    }
}
