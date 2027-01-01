package com.example.model

/**
 * Represents an imported Clone Hero (.ini color profile), GameColors (.cfg),
 * or GHLarp theme package (colors + optional highway, SP highway, sidebar/rail,
 * flame, note/gem, fret/receptor, and background textures).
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
    val accentSecondaryArgb: Long? = null,
    val starPowerArgb: Long? = null,
    val railArgb: Long? = null,
    val flameArgb: Long? = null,
    val deckTopArgb: Long? = null,
    val deckBottomArgb: Long? = null,
    val backgroundArgb: Long? = null,
    val surfaceArgb: Long? = null,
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
    val folderPath: String? = null,
    val preferredGemStyle: GemStyle? = null,
    val hasExplicitColors: Boolean = false
) {
    val hasCustomHighway: Boolean
        get() = !highwayImagePath.isNullOrBlank()

    val hasCustomSpHighway: Boolean
        get() = !spHighwayImagePath.isNullOrBlank()

    val hasCustomRails: Boolean
        get() = !sidebarLeftImagePath.isNullOrBlank() || !sidebarRightImagePath.isNullOrBlank()

    val hasCustomFlame: Boolean
        get() = !flameImagePath.isNullOrBlank()

    val hasCustomNotes: Boolean
        get() = noteImagePaths.any { !it.isNullOrBlank() } ||
            hopoNoteImagePaths.any { !it.isNullOrBlank() } ||
            tapNoteImagePaths.any { !it.isNullOrBlank() } ||
            spNoteImagePaths.any { !it.isNullOrBlank() } ||
            !openNoteImagePath.isNullOrBlank()

    val hasCustomFrets: Boolean
        get() = fretImagePaths.any { !it.isNullOrBlank() } ||
            fretPressedImagePaths.any { !it.isNullOrBlank() }

    val hasCustomBackground: Boolean
        get() = !backgroundImagePath.isNullOrBlank()

    /** Human-readable Spanish summary of the visual overrides present in this theme. */
    fun visualFeatureLabelsEs(): List<String> = buildList {
        if (hasExplicitColors || backgroundArgb != null || accentArgb != null) add("Colores")
        if (hasCustomHighway) add("Mástil")
        if (hasCustomSpHighway) add("Mástil SP")
        if (hasCustomNotes) add("Gemas")
        if (hasCustomFrets) add("Frets")
        if (hasCustomRails) add("Rieles")
        if (hasCustomFlame) add("Llamas")
        if (hasCustomBackground) add("Fondo")
    }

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
 * JSON theme manifests, and GHLarp theme config files.
 */
object CloneHeroThemeParser {

    fun parse(
        text: String,
        fallbackName: String,
        themeId: String,
        sourceType: String = ".INI",
        highwayImagePath: String? = null,
        spHighwayImagePath: String? = null,
        sidebarLeftImagePath: String? = null,
        sidebarRightImagePath: String? = null,
        flameImagePath: String? = null,
        noteImagePaths: List<String?> = List(5) { null },
        hopoNoteImagePaths: List<String?> = List(5) { null },
        tapNoteImagePaths: List<String?> = List(5) { null },
        spNoteImagePaths: List<String?> = List(5) { null },
        spHopoImagePaths: List<String?> = List(5) { null },
        spTapImagePaths: List<String?> = List(5) { null },
        openNoteImagePath: String? = null,
        fretImagePaths: List<String?> = List(5) { null },
        fretPressedImagePaths: List<String?> = List(5) { null },
        backgroundImagePath: String? = null,
        folderPath: String? = null
    ): CloneHeroTheme {
        val lanes = CloneHeroTheme.DEFAULT_LANE_COLORS_ARGB.toMutableList()
        val laneAssigned = BooleanArray(5)
        val strikerLanes = arrayOfNulls<Long>(5)
        val sustains = arrayOfNulls<Long>(5)
        var openNote: Long? = null
        var accent: Long? = null
        var accentSecondary: Long? = null
        var starPower: Long? = null
        var rail: Long? = null
        var flame: Long? = null
        var deckTop: Long? = null
        var deckBottom: Long? = null
        var background: Long? = null
        var surface: Long? = null
        var parsedName: String? = null
        var preferredGemStyle: GemStyle? = null
        var explicitColorCount = 0

        var section = ""
        text.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim().removePrefix("\uFEFF")
            if (trimmed.isEmpty() ||
                trimmed.startsWith(";") ||
                trimmed.startsWith("#") ||
                trimmed.startsWith("//") ||
                trimmed == "{" ||
                trimmed == "}" ||
                trimmed == "},"
            ) {
                return@forEach
            }
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                section = trimmed.substring(1, trimmed.length - 1).trim().lowercase()
                return@forEach
            }
            val eqIdx = trimmed.indexOf('=')
            val sepIdx = if (eqIdx >= 0) eqIdx else trimmed.indexOf(':')
            if (sepIdx <= 0) return@forEach

            val key = trimmed.substring(0, sepIdx)
                .trim()
                .trim('"', '\'', ',')
                .lowercase()
                .replace('-', '_')
            // Remove inline ';' or '//' comments without breaking '#RRGGBB' hex strings
            val rawValue = trimmed.substring(sepIdx + 1)
                .substringBefore(";")
                .substringBefore("//")
                .trim()
                .trimEnd(',')
                .trim()
                .trim('"', '\'')
            if (key.isEmpty() || rawValue.isEmpty()) return@forEach

            if (key == "name" || key == "theme_name" || key == "profile_name" || key == "display_name") {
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

            // Skip drum/keys/6-fret sections so they don't overwrite 5-fret guitar lanes
            if (section.contains("drum") || (section.contains("ghl") && section.contains("6"))) {
                return@forEach
            }

            val color = parseColorArgb(rawValue) ?: return@forEach
            when {
                // Note / fret colors (Clone Hero .ini + GHLarp + GameColors .cfg + JSON aliases)
                matchesLane(key, "green", "1") && !key.contains("sustain") && !key.contains("sp") -> {
                    lanes[0] = color; laneAssigned[0] = true; explicitColorCount++
                }
                matchesLane(key, "red", "2") && !key.contains("sustain") && !key.contains("sp") -> {
                    lanes[1] = color; laneAssigned[1] = true; explicitColorCount++
                }
                matchesLane(key, "yellow", "3") && !key.contains("sustain") && !key.contains("sp") -> {
                    lanes[2] = color; laneAssigned[2] = true; explicitColorCount++
                }
                matchesLane(key, "blue", "4") && !key.contains("sustain") && !key.contains("sp") -> {
                    lanes[3] = color; laneAssigned[3] = true; explicitColorCount++
                }
                matchesLane(key, "orange", "5") && !key.contains("sustain") && !key.contains("sp") -> {
                    lanes[4] = color; laneAssigned[4] = true; explicitColorCount++
                }

                // Rails / Sidebars / Strikeline base
                key.contains("rail") || key.contains("sidebar") || key == "striker_base" || key == "striker_head_color" -> {
                    if (rail == null) rail = color
                    explicitColorCount++
                }

                // Clone Hero striker_head_default_* / striker_cover_* fallback lane colors
                key.startsWith("striker_head_") || key.startsWith("striker_cover_") || key.startsWith("striker_light_") -> {
                    val idx = laneIndexFromKey(key)
                    if (idx != null) {
                        strikerLanes[idx] = strikerLanes[idx] ?: color
                        explicitColorCount++
                    } else if (rail == null) {
                        rail = color
                        explicitColorCount++
                    }
                }

                // Sustain colors
                key.contains("sustain") && (key.contains("green") || key.endsWith("_1")) -> {
                    sustains[0] = color; explicitColorCount++
                }
                key.contains("sustain") && (key.contains("red") || key.endsWith("_2")) -> {
                    sustains[1] = color; explicitColorCount++
                }
                key.contains("sustain") && (key.contains("yellow") || key.endsWith("_3")) -> {
                    sustains[2] = color; explicitColorCount++
                }
                key.contains("sustain") && (key.contains("blue") || key.endsWith("_4")) -> {
                    sustains[3] = color; explicitColorCount++
                }
                key.contains("sustain") && (key.contains("orange") || key.endsWith("_5")) -> {
                    sustains[4] = color; explicitColorCount++
                }

                // Open notes
                key.contains("open") && (key.contains("note") || key.contains("sustain") || key.contains("fret")) -> {
                    if (openNote == null) openNote = color
                    explicitColorCount++
                }

                // Star power / Overdrive
                key.contains("sp_bar") ||
                    key.contains("sp_active") ||
                    key.contains("sp_act_") ||
                    key.contains("sp_phrase") ||
                    key.contains("combo_sp") ||
                    key.contains("note_sp") ||
                    key.contains("general_sp") ||
                    key.contains("starpower") ||
                    key.contains("star_power") ||
                    key.contains("overdrive") -> {
                    if (starPower == null) starPower = color
                    explicitColorCount++
                }

                // Hit flames / sparks
                key.contains("flame") || key.contains("spark") || key.contains("fire") || key.contains("hold_spark") -> {
                    if (flame == null) flame = color
                    explicitColorCount++
                }

                // Secondary accent / combo colors
                key == "accent_secondary" || key == "secondary" || key == "combo_four" || key == "combo_three" -> {
                    if (accentSecondary == null) accentSecondary = color
                    explicitColorCount++
                }

                // Accent / UI highlight
                key.contains("accent") || key.contains("primary") || key.contains("hud_color") || key.contains("multiplier") || key == "combo_two" -> {
                    if (accent == null) accent = color
                    explicitColorCount++
                }

                // Background / surface
                key == "background" || key == "background_color" || key == "bg_color" || key == "menu_bg" -> {
                    background = color; explicitColorCount++
                }
                key == "surface" || key == "surface_color" || key == "panel_color" || key == "hud_bg" -> {
                    surface = color; explicitColorCount++
                }

                // Highway deck tint
                key.contains("highway_top") || key.contains("deck_top") || key.contains("neck_top") -> {
                    deckTop = color; explicitColorCount++
                }
                key.contains("highway_bottom") || key.contains("deck_bottom") || key.contains("neck_bottom") -> {
                    deckBottom = color; explicitColorCount++
                }
                key == "highway_color" || key == "highway_bg" || key == "deck_color" || key == "neck_color" -> {
                    if (deckTop == null) deckTop = color
                    if (deckBottom == null) deckBottom = darkenArgb(color, 0.45f)
                    explicitColorCount++
                }
            }
        }

        // Fill unassigned lanes from striker_* or sustain_* colors if present
        for (i in 0..4) {
            if (!laneAssigned[i]) {
                val alt = strikerLanes[i] ?: sustains[i]
                if (alt != null) lanes[i] = alt
            }
        }

        val resolvedName = (parsedName ?: fallbackName).trim().ifEmpty { "Tema Clone Hero" }
        val isGhLarp = sourceType.equals("GHLARP", ignoreCase = true) ||
            resolvedName.let {
                it.contains("gh3", ignoreCase = true) ||
                    it.contains("ghwor", ignoreCase = true) ||
                    it.contains("gh5", ignoreCase = true) ||
                    it.contains("gh2", ignoreCase = true) ||
                    it.contains("ghm", ignoreCase = true) ||
                    it.contains("ghvh", ignoreCase = true) ||
                    it.contains("ghlarp", ignoreCase = true) ||
                    it.contains("metallica", ignoreCase = true) ||
                    it.contains("rb3", ignoreCase = true) ||
                    it.contains("old glory", ignoreCase = true) ||
                    it.contains("stealth", ignoreCase = true) ||
                    it.contains("toxic", ignoreCase = true) ||
                    it.contains("platinum", ignoreCase = true) ||
                    it.contains("moonlight", ignoreCase = true)
            }

        // Apply recognizable preset tinting for well-known GHLarp/GH themes when no explicit colors exist
        val preset = if (explicitColorCount == 0) namedPresetFor(resolvedName) else null

        val finalLanes = preset?.lanes ?: lanes
        val finalSustains = List(5) { idx -> sustains[idx] ?: finalLanes[idx] }
        val finalAccent = accent ?: preset?.accent ?: starPower ?: if (explicitColorCount > 0) finalLanes[3] else null
        val finalAccentSec = accentSecondary ?: preset?.accentSecondary
        val finalSp = starPower ?: preset?.starPower
        val finalRail = rail ?: preset?.rail
        val finalFlame = flame ?: preset?.flame
        val finalDeckTop = deckTop ?: preset?.deckTop
        val finalDeckBot = deckBottom ?: preset?.deckBottom
        val finalBg = background ?: preset?.background
        val finalSurface = surface ?: preset?.surface

        return CloneHeroTheme(
            id = themeId,
            name = resolvedName,
            sourceType = if (isGhLarp && sourceType != ".CFG") "GHLARP" else sourceType,
            laneColorsArgb = finalLanes,
            sustainColorsArgb = finalSustains,
            openNoteColorArgb = openNote ?: preset?.openNote,
            accentArgb = finalAccent,
            accentSecondaryArgb = finalAccentSec,
            starPowerArgb = finalSp,
            railArgb = finalRail,
            flameArgb = finalFlame,
            deckTopArgb = finalDeckTop,
            deckBottomArgb = finalDeckBot,
            backgroundArgb = finalBg,
            surfaceArgb = finalSurface,
            highwayImagePath = highwayImagePath,
            spHighwayImagePath = spHighwayImagePath,
            sidebarLeftImagePath = sidebarLeftImagePath,
            sidebarRightImagePath = sidebarRightImagePath,
            flameImagePath = flameImagePath,
            noteImagePaths = noteImagePaths,
            hopoNoteImagePaths = hopoNoteImagePaths,
            tapNoteImagePaths = tapNoteImagePaths,
            spNoteImagePaths = spNoteImagePaths,
            spHopoImagePaths = spHopoImagePaths,
            spTapImagePaths = spTapImagePaths,
            openNoteImagePath = openNoteImagePath,
            fretImagePaths = fretImagePaths,
            fretPressedImagePaths = fretPressedImagePaths,
            backgroundImagePath = backgroundImagePath,
            folderPath = folderPath,
            preferredGemStyle = preferredGemStyle ?: if (isGhLarp) GemStyle.GH_STYLE else null,
            hasExplicitColors = explicitColorCount > 0 || preset != null
        )
    }

    private data class NamedPreset(
        val lanes: List<Long>? = null,
        val openNote: Long? = null,
        val accent: Long? = null,
        val accentSecondary: Long? = null,
        val starPower: Long? = null,
        val rail: Long? = null,
        val flame: Long? = null,
        val deckTop: Long? = null,
        val deckBottom: Long? = null,
        val background: Long? = null,
        val surface: Long? = null
    )

    private fun namedPresetFor(name: String): NamedPreset? {
        val n = name.lowercase()
        return when {
            "toxic" in n -> NamedPreset(
                accent = 0xFF66FF2EL, accentSecondary = 0xFFB8FF00L, starPower = 0xFFCCFF44L,
                rail = 0xFF7BFF2EL, flame = 0xFF66FF2EL,
                deckTop = 0xFF0E1D09L, deckBottom = 0xFF050B03L, background = 0xFF060E04L, surface = 0xFF10200AL
            )
            "stealth" in n -> NamedPreset(
                accent = 0xFF8C96A8L, accentSecondary = 0xFF4F5969L, starPower = 0xFFB6D8FFL,
                rail = 0xFF3E4552L, flame = 0xFFFF9638L,
                deckTop = 0xFF0B0C0FL, deckBottom = 0xFF030304L, background = 0xFF030304L, surface = 0xFF101116L
            )
            "platinum" in n -> NamedPreset(
                accent = 0xFFD9E6F7L, accentSecondary = 0xFF78B4FFL, starPower = 0xFFFFFFFFL,
                rail = 0xFFE6EEF9L, flame = 0xFFAAD8FFL,
                deckTop = 0xFF1C222EL, deckBottom = 0xFF0B0D14L, background = 0xFF070A10L, surface = 0xFF151B26L
            )
            "moonlight" in n -> NamedPreset(
                accent = 0xFF7FA6FFL, accentSecondary = 0xFFC29BFFL, starPower = 0xFFBBE8FFL,
                rail = 0xFF9EBAFFL, flame = 0xFF72A0FFL,
                deckTop = 0xFF0D1428L, deckBottom = 0xFF050814L, background = 0xFF050712L, surface = 0xFF101730L
            )
            "mtndew" in n || "mtn dew" in n || "pitch black" in n -> NamedPreset(
                accent = 0xFF9A3BFFL, accentSecondary = 0xFF3DFF88L, starPower = 0xFF3DFFA6L,
                rail = 0xFF7A2EE0L, flame = 0xFFA044FFL,
                deckTop = 0xFF12081FL, deckBottom = 0xFF06020BL, background = 0xFF05020AL, surface = 0xFF160B26L
            )
            "old glory" in n || "gh3" in n -> NamedPreset(
                lanes = listOf(0xFF26D947L, 0xFFFF2B38L, 0xFFFFDF2BL, 0xFF2288FFL, 0xFFFF861AL),
                accent = 0xFFFF9A28L, accentSecondary = 0xFFFF3B30L, starPower = 0xFF5CF2FFL,
                rail = 0xFFD2D8E2L, flame = 0xFFFF7A12L,
                deckTop = 0xFF161318L, deckBottom = 0xFF060508L, background = 0xFF060508L, surface = 0xFF18151BL
            )
            "ghwor" in n || "warriors" in n -> NamedPreset(
                accent = 0xFFC2D7FFL, accentSecondary = 0xFFFF6E24L, starPower = 0xFF78F6FFL,
                rail = 0xFFE3E9F4L, flame = 0xFFFF8E1CL,
                deckTop = 0xFF131720L, deckBottom = 0xFF05060AL, background = 0xFF06080CL, surface = 0xFF151924L
            )
            "ghm" in n || "metallica" in n -> NamedPreset(
                accent = 0xFFFF4626L, accentSecondary = 0xFFFFB224L, starPower = 0xFF66E8FFL,
                rail = 0xFFB0442AL, flame = 0xFFFF5E14L,
                deckTop = 0xFF1C0C08L, deckBottom = 0xFF080302L, background = 0xFF090302L, surface = 0xFF1E0D09L
            )
            "rb3" in n || "rock band" in n -> NamedPreset(
                lanes = listOf(0xFF28E05AL, 0xFFFF3344L, 0xFFFFE233L, 0xFF2A8AFFL, 0xFFFF8E22L),
                accent = 0xFF4AD5FFL, accentSecondary = 0xFFFFC845L, starPower = 0xFFFFF0A8L,
                rail = 0xFFE0E4EBL, flame = 0xFFFFB833L,
                deckTop = 0xFF141822L, deckBottom = 0xFF07090EL, background = 0xFF07090FL, surface = 0xFF161B26L
            )
            "gh5" in n || "band hero" in n -> NamedPreset(
                accent = 0xFF42C8FFL, accentSecondary = 0xFFFF8E2BL, starPower = 0xFF6BF6FFL,
                rail = 0xFFBFC6D4L, flame = 0xFFFFA024L,
                deckTop = 0xFF151B28L, deckBottom = 0xFF080A12L, background = 0xFF070A12L, surface = 0xFF161D2CL
            )
            else -> null
        }
    }

    private fun laneIndexFromKey(key: String): Int? = when {
        key.contains("green") || key.endsWith("_1") -> 0
        key.contains("red") || key.endsWith("_2") -> 1
        key.contains("yellow") || key.endsWith("_3") -> 2
        key.contains("blue") || key.endsWith("_4") -> 3
        key.contains("orange") || key.endsWith("_5") -> 4
        else -> null
    }

    private fun matchesLane(key: String, colorName: String, indexStr: String): Boolean {
        if (key == "note_$colorName" || key == "note_anim_$colorName" || key == colorName) return true
        if (key == "note_$indexStr" || key == "fret_$indexStr" || key == "gem_$indexStr") return true
        if (key == "fret_$colorName" || key == "gem_$colorName") return true
        if (key == "fret_${indexStr}_color" || key == "note_${indexStr}_color") return true
        if (key == "${colorName}_note" || key == "${colorName}_fret" || key == "${colorName}_gem") return true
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

    fun darkenArgb(argb: Long, factor: Float): Long {
        val a = (argb ushr 24) and 0xFFL
        val r = (((argb ushr 16) and 0xFFL) * factor).toLong().coerceIn(0L, 255L)
        val g = (((argb ushr 8) and 0xFFL) * factor).toLong().coerceIn(0L, 255L)
        val b = ((argb and 0xFFL) * factor).toLong().coerceIn(0L, 255L)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
