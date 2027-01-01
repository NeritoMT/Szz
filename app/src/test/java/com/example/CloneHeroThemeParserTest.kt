package com.example

import com.example.model.CloneHeroThemeParser
import com.example.model.GemStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CloneHeroThemeParserTest {

    @Test
    fun parsesHexFormatsAndTuples() {
        assertEquals(0xFF22E568L, CloneHeroThemeParser.parseColorArgb("#22E568"))
        assertEquals(0x80FF3B54L, CloneHeroThemeParser.parseColorArgb("#80FF3B54"))
        assertEquals(0xFF00AAFFL, CloneHeroThemeParser.parseColorArgb("0x00AAFF"))
        assertEquals(0xFFFFD84AL, CloneHeroThemeParser.parseColorArgb("FFD84A"))
        assertEquals(0xFFFF8000L, CloneHeroThemeParser.parseColorArgb("255, 128, 0"))
        assertEquals(0xFFFF7F00L, CloneHeroThemeParser.parseColorArgb("1.0 0.5 0.0"))
        assertNull(CloneHeroThemeParser.parseColorArgb("not-a-color"))
    }

    @Test
    fun parsesGuitarIniProfileAndIgnoresDrums() {
        val ini = """
            [theme]
            name = GH3: Old Glory
            [guitar]
            note_green = #00FF66 ; inline comment
            note_red = #FF2233
            note_yellow = #FFEE11
            note_blue = #2288FF
            note_orange = #FF7700
            sustain_green = #00CC44
            note_open = #CC44FF
            note_sp_active = #44EEFF
            striker_head_color = #CCCCCC
            flame_color = #FF9922
            highway_top = #141820
            highway_bottom = #06080C
            [drums]
            note_green = #111111
            note_red = #222222
        """.trimIndent()

        val theme = CloneHeroThemeParser.parse(
            text = ini,
            fallbackName = "Fallback",
            themeId = "test_gh3",
            sourceType = ".INI"
        )

        assertEquals("GH3: Old Glory", theme.name)
        assertEquals("GHLARP", theme.sourceType)
        assertEquals(GemStyle.GH_STYLE, theme.preferredGemStyle)
        assertEquals(0xFF00FF66L, theme.laneColorsArgb[0])
        assertEquals(0xFFFF2233L, theme.laneColorsArgb[1])
        assertEquals(0xFFFFEE11L, theme.laneColorsArgb[2])
        assertEquals(0xFF2288FFL, theme.laneColorsArgb[3])
        assertEquals(0xFFFF7700L, theme.laneColorsArgb[4])
        assertEquals(0xFF00CC44L, theme.sustainColorsArgb[0])
        assertEquals(0xFFFF2233L, theme.sustainColorsArgb[1]) // fallback to lane color
        assertEquals(0xFFCC44FFL, theme.openNoteColorArgb)
        assertEquals(0xFF44EEFFL, theme.starPowerArgb)
        assertEquals(0xFFCCCCCCL, theme.railArgb)
        assertEquals(0xFFFF9922L, theme.flameArgb)
        assertEquals(0xFF141820L, theme.deckTopArgb)
        assertEquals(0xFF06080CL, theme.deckBottomArgb)
    }

    @Test
    fun parsesCfgAndPreservesDefaultsForInvalidValues() {
        val cfg = """
            [colors]
            fret_1 = 0, 200, 100
            fret_2 = invalid_color
            note_style = diamond
        """.trimIndent()

        val theme = CloneHeroThemeParser.parse(
            text = cfg,
            fallbackName = "Mi Perfil",
            themeId = "cfg_1",
            sourceType = ".CFG"
        )

        assertEquals("Mi Perfil", theme.name)
        assertEquals(".CFG", theme.sourceType)
        assertEquals(GemStyle.DIAMOND, theme.preferredGemStyle)
        assertEquals(0xFF00C864L, theme.laneColorsArgb[0])
        assertEquals(0xFFFF3B54L, theme.laneColorsArgb[1]) // default preserved
    }

    @Test
    fun parsesJsonAndStrikerFallbackKeys() {
        val json = """
            {
              "name": "Cyber Pack",
              "striker_head_default_green": "#11EE77",
              "striker_head_default_red": "#EE2244",
              "background_color": "#0A0514",
              "flame_color": "#FF66AA",
              "sp_act_animation": "#33FFFF"
            }
        """.trimIndent()

        val theme = CloneHeroThemeParser.parse(
            text = json,
            fallbackName = "Fallback",
            themeId = "json_1",
            sourceType = ".JSON"
        )

        assertEquals("Cyber Pack", theme.name)
        assertEquals(0xFF11EE77L, theme.laneColorsArgb[0])
        assertEquals(0xFFEE2244L, theme.laneColorsArgb[1])
        assertEquals(0xFF0A0514L, theme.backgroundArgb)
        assertEquals(0xFFFF66AAL, theme.flameArgb)
        assertEquals(0xFF33FFFFL, theme.starPowerArgb)
        assertEquals(true, theme.hasExplicitColors)
        assertEquals(listOf("Colores"), theme.visualFeatureLabelsEs())
    }

    @Test
    fun appliesNamedPresetForTextureLessGhLarpThemes() {
        val theme = CloneHeroThemeParser.parse(
            text = "",
            fallbackName = "GHWoR Toxic",
            themeId = "toxic_1",
            sourceType = "GHLARP",
            highwayImagePath = "/tmp/hw.png",
            noteImagePaths = listOf("/tmp/g.png", null, null, null, null),
            sidebarLeftImagePath = "/tmp/sl.png",
            flameImagePath = "/tmp/fl.png"
        )

        assertEquals(true, theme.hasExplicitColors)
        assertEquals(0xFF66FF2EL, theme.accentArgb)
        assertEquals(0xFF66FF2EL, theme.flameArgb)
        assertEquals(listOf("Colores", "Mástil", "Gemas", "Rieles", "Llamas"), theme.visualFeatureLabelsEs())
    }
}
