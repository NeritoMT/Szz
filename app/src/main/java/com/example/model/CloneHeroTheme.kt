package com.example.model

/**
 * Represents an imported Clone Hero (.ini color profile), GameColors (.cfg),
 * or GHLarp theme package (colors + optional highway/background textures).
 * Colors are stored as ARGB Longs so the model & parser run cleanly in JVM tests.
 */
data class CloneHeroTheme(
    val id: String,
    val name: String,
    val sourceType: String = "GHLARP",
    val laneColorsArgb: List<Long> = DEFAULT_LANE_COLORS_ARGB,
    val sustainColorsArgb: List<Long> = DEFAULT_LANE_COLORS_ARGB,
    val openNoteColorArgb: Long? = null,
    val accentArgb: Long? = null,
    val starPowerArgb: Long? = null,
    val railArgb: Long? = null,
    val flameArgb: Long? = null,
    val deckTopArgb: Long? = null,
    val deckBottomArgb: Long? = null,
    val highwayImagePath: String? = null,
    val backgroundImagePath: String? = null,
    val folderPath: String? = null,
    val preferredGemStyle: GemStyle? = null
) {
    val hasCustomHighway: Boolean
        get() = !highwayImagePath.isNullOrBlank()

    val hasCustomBackground: Boolean
        get() = !backgroundImagePath.isNullOrBlank()

    companion object {
        val DEFAULT_LANE_COLORS_ARGB = listOf(
            0xFF22E568L, // Green
            0xFFFF3B54L, // Red
            0xFFFFD84AL, // Yellow
            0xFF2D9CFFL, // Blue
            0xFFFF8826L  // Orange
        )
    }
}

/**
 * Pure Kotlin parser for Clone Hero color profile .ini files, v23 .cfg GameColors,
 * and GHLarp theme config files.
 */
object CloneHeroThemeParser {

    fun parse(
        text: String,
        fallbackName: String,
        themeId: String,
        sourceType: String = ".INI",
        highwayImagePath: String? = null,
        backgroundImagePath: String? = null,
        folderPath: String? = null
    ): CloneHeroTheme {
        val lanes = CloneHeroTheme.DEFAULT_LANE_COLORS_ARGB.toMutableList()
        val sustains = MutableList<Long?>(5) { null }
        var openNote: Long? = null
        var accent: Long? = null
        var starPower: Long? = null
        var rail: Long? = null
        var flame: Long? = null
        var deckTop: Long? = null
        var deckBottom: Long? = null
        var parsedName: String? = null
        var preferredGemStyle: GemStyle? = null

        var section = ""
        text.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim().removePrefix("\uFEFF")
            if (trimmed.isEmpty() || trimmed.startsWith(";") || trimmed.startsWith("#") || trimmed.startsWith("//")) {
                return@forEach
            }
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                section = trimmed.substring(1, trimmed.length - 1).trim().lowercase()
                return@forEach
            }
            val eqIdx = trimmed.indexOf('=')
            val sepIdx = if (eqIdx >= 0) eqIdx else trimmed.indexOf(':')
            if (sepIdx <= 0) return@forEach

            val key = trimmed.substring(0, sepIdx).trim().lowercase()
            // Remove inline ';' or '//' comments without breaking '#RRGGBB' hex strings
            val rawValue = trimmed.substring(sepIdx + 1)
                .substringBefore(";")
                .substringBefore("//")
                .trim()
                .trim('"', '\'')
            if (rawValue.isEmpty()) return@forEach

            if (key == "name" || key == "theme_name" || key == "profile_name") {
                if (parsedName == null && rawValue.isNotBlank()) parsedName = rawValue
                return@forEach
            }
            if (key == "gem_style" || key == "note_style") {
                preferredGemStyle = when (rawValue.lowercase()) {
                    "gh", "gh3", "ghwor", "ghlarp", "puck" -> GemStyle.GH_STYLE
                    "disc", "disc_3d", "3d" -> GemStyle.DISC_3D
                    "hex", "hexagon" -> GemStyle.HEXAGON
                    "diamond", "crystal" -> GemStyle.DIAMOND
                    "classic", "oval" -> GemStyle.CLASSIC
                    else -> null
                }
                return@forEach
            }

            // Skip drum/keys sections so they don't overwrite 5-fret guitar lanes
            if (section.contains("drum") || section.contains("ghl") && section.contains("6")) {
                return@forEach
            }

            val color = parseColorArgb(rawValue) ?: return@forEach
            when {
                // Note / fret colors (Clone Hero .ini + GHLarp + GameColors .cfg aliases)
                matchesLane(key, "green", "1", "fret_green", "gem_green") && !key.contains("sustain") && !key.contains("sp") -> lanes[0] = color
                matchesLane(key, "red", "2", "fret_red", "gem_red") && !key.contains("sustain") && !key.contains("sp") -> lanes[1] = color
                matchesLane(key, "yellow", "3", "fret_yellow", "gem_yellow") && !key.contains("sustain") && !key.contains("sp") -> lanes[2] = color
                matchesLane(key, "blue", "4", "fret_blue", "gem_blue") && !key.contains("sustain") && !key.contains("sp") -> lanes[3] = color
                matchesLane(key, "orange", "5", "fret_orange", "gem_orange") && !key.contains("sustain") && !key.contains("sp") -> lanes[4] = color

                // Sustain colors
                key.contains("sustain") && (key.contains("green") || key.endsWith("_1")) -> sustains[0] = color
                key.contains("sustain") && (key.contains("red") || key.endsWith("_2")) -> sustains[1] = color
                key.contains("sustain") && (key.contains("yellow") || key.endsWith("_3")) -> sustains[2] = color
                key.contains("sustain") && (key.contains("blue") || key.endsWith("_4")) -> sustains[3] = color
                key.contains("sustain") && (key.contains("orange") || key.endsWith("_5")) -> sustains[4] = color

                // Open notes
                key.contains("open") && (key.contains("note") || key.contains("sustain") || key.contains("fret")) -> {
                    if (openNote == null) openNote = color
                }

                // Star power / Overdrive
                key.contains("sp_bar") ||
                    key.contains("sp_active") ||
                    key.contains("combo_sp") ||
                    key.contains("note_sp") ||
                    key.contains("starpower") ||
                    key.contains("star_power") ||
                    key.contains("overdrive") -> {
                    if (starPower == null) starPower = color
                }

                // Rails / Sidebars / Strikeline base
                key.contains("rail") || key.contains("sidebar") || key.contains("striker_head") -> {
                    if (rail == null) rail = color
                }

                // Hit flames / sparks
                key.contains("flame") || key.contains("spark") || key.contains("fire") -> {
                    if (flame == null) flame = color
                }

                // Accent / UI highlight
                key.contains("accent") || key.contains("primary") || key.contains("hud_color") || key.contains("multiplier") -> {
                    if (accent == null) accent = color
                }

                // Highway deck tint
                key.contains("highway_top") || key.contains("deck_top") -> deckTop = color
                key.contains("highway_bottom") || key.contains("deck_bottom") -> deckBottom = color
                key == "highway_color" || key == "highway_bg" || key == "deck_color" -> {
                    if (deckTop == null) deckTop = color
                    if (deckBottom == null) deckBottom = darkenArgb(color, 0.45f)
                }
            }
        }

        val resolvedSustains = List(5) { idx -> sustains[idx] ?: lanes[idx] }
        val resolvedAccent = accent ?: starPower ?: lanes[3]
        val isGhLarp = sourceType.equals("GHLARP", ignoreCase = true) ||
            (parsedName ?: fallbackName).let {
                it.contains("gh3", ignoreCase = true) ||
                    it.contains("ghwor", ignoreCase = true) ||
                    it.contains("gh5", ignoreCase = true) ||
                    it.contains("gh2", ignoreCase = true) ||
                    it.contains("ghlarp", ignoreCase = true)
            }

        return CloneHeroTheme(
            id = themeId,
            name = (parsedName ?: fallbackName).trim().ifEmpty { "Tema Clone Hero" },
            sourceType = if (isGhLarp && sourceType != ".CFG") "GHLARP" else sourceType,
            laneColorsArgb = lanes,
            sustainColorsArgb = resolvedSustains,
            openNoteColorArgb = openNote,
            accentArgb = resolvedAccent,
            starPowerArgb = starPower,
            railArgb = rail,
            flameArgb = flame,
            deckTopArgb = deckTop,
            deckBottomArgb = deckBottom,
            highwayImagePath = highwayImagePath,
            backgroundImagePath = backgroundImagePath,
            folderPath = folderPath,
            preferredGemStyle = preferredGemStyle ?: if (isGhLarp) GemStyle.GH_STYLE else null
        )
    }

    private fun matchesLane(key: String, colorName: String, indexStr: String, vararg extraPrefixes: String): Boolean {
        if (key == "note_$colorName" || key == "note_anim_$colorName" || key == colorName) return true
        if (key == "note_$indexStr" || key == "fret_$indexStr" || key == "gem_$indexStr") return true
        if (key == "${colorName}_note" || key == "${colorName}_fret" || key == "${colorName}_gem") return true
        if (extraPrefixes.any { key == it }) return true
        return key.startsWith("note_${colorName}_") && !key.contains("sp")
    }

    /**
     * Parses #RRGGBB, #AARRGGBB, RRGGBB, 0xRRGGBB, or comma/space-separated RGB(A) values.
     */
    fun parseColorArgb(raw: String): Long? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null

        // Hex forms: #RRGGBB, #AARRGGBB, 0xRRGGBB, RRGGBB
        val hexCandidate = when {
            cleaned.startsWith("#") -> cleaned.substring(1)
            cleaned.startsWith("0x", ignoreCase = true) -> cleaned.substring(2)
            else -> cleaned
        }
        if (hexCandidate.matches(Regex("^[0-9a-fA-F]{6}$"))) {
            return (0xFF000000L or hexCandidate.toLong(16))
        }
        if (hexCandidate.matches(Regex("^[0-9a-fA-F]{8}$"))) {
            return hexCandidate.toLong(16) and 0xFFFFFFFFL
        }

        // Numeric RGB or RGBA tuples: "255, 128, 0" or "1.0 0.5 0.0"
        val parts = cleaned.split(Regex("[,\\s]+")).filter { it.isNotBlank() }
        if (parts.size in 3..4) {
            val nums = parts.mapNotNull { it.toFloatOrNull() }
            if (nums.size == parts.size) {
                val isNormalized = nums.all { it in 0f..1f } && parts.any { it.contains('.') }
                fun toByte(v: Float): Long = if (isNormalized) {
                    (v.coerceIn(0f, 1f) * 255f).toLong()
                } else {
                    v.coerceIn(0f, 255f).toLong()
                }
                val r = toByte(nums[0])
                val g = toByte(nums[1])
                val b = toByte(nums[2])
                val a = if (nums.size == 4) toByte(nums[3]) else 0xFFL
                return (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return null
    }

    private fun darkenArgb(argb: Long, factor: Float): Long {
        val a = (argb ushr 24) and 0xFFL
        val r = (((argb ushr 16) and 0xFFL) * factor).toLong().coerceIn(0L, 255L)
        val g = (((argb ushr 8) and 0xFFL) * factor).toLong().coerceIn(0L, 255L)
        val b = ((argb and 0xFFL) * factor).toLong().coerceIn(0L, 255L)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
