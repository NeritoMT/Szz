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
    fun defaultsUseDisc3DGemsAndCyberNeonTheme() {
        val settings = GameSettings()
        assertEquals(GemStyle.DISC_3D, settings.gemStyle)
        assertEquals(VisualThemeId.CYBER_NEON, settings.visualTheme)
        assertNull(settings.customBackgroundPath)
        assertEquals(0.68f, settings.backgroundDim, 0.001f)
        assertTrue(settings.applyBgToMenu)
    }

    @Test
    fun everyVisualThemeReturnsDistinctPaletteWithFiveLanes() {
        val palettes = VisualThemeId.entries.map { visualThemePalette(it) }
        assertEquals(5, palettes.size)
        palettes.forEach { p ->
            assertEquals(5, p.laneColors.size)
        }
        val distinctAccents = palettes.map { it.accent }.toSet()
        assertEquals(palettes.size, distinctAccents.size)
    }

    @Test
    fun allGemStylesExposeSpanishLabels() {
        assertEquals(4, GemStyle.entries.size)
        GemStyle.entries.forEach { style ->
            assertTrue(style.labelEs.isNotBlank())
        }
    }
}
