package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.CheatSettings
import com.example.model.Difficulty
import com.example.model.GameSettings
import com.example.model.GemStyle
import com.example.model.KeyBindings
import com.example.model.NoteModifier
import com.example.model.PlayMode
import com.example.model.SongBestRecord
import com.example.model.VisualThemeId
import com.example.model.defaultKeyBindings
import org.json.JSONArray
import org.json.JSONObject

class LocalPreferencesStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("fretpulse_prefs", Context.MODE_PRIVATE)

    fun loadSettings(): GameSettings {
        val defaults = GameSettings()
        val defKeys = defaultKeyBindings()
        val frets = listOf(
            prefs.getInt("key_fret_0", defKeys.fretCodes[0]),
            prefs.getInt("key_fret_1", defKeys.fretCodes[1]),
            prefs.getInt("key_fret_2", defKeys.fretCodes[2]),
            prefs.getInt("key_fret_3", defKeys.fretCodes[3]),
            prefs.getInt("key_fret_4", defKeys.fretCodes[4])
        )
        return GameSettings(
            playMode = runCatching {
                PlayMode.valueOf(prefs.getString("play_mode", defaults.playMode.name) ?: defaults.playMode.name)
            }.getOrDefault(defaults.playMode),
            highwaySpeed = prefs.getFloat("highway_speed", defaults.highwaySpeed).coerceIn(0.8f, 2.5f),
            audioOffsetMs = prefs.getInt("audio_offset_ms", defaults.audioOffsetMs).coerceIn(-300, 300),
            hitboxHeightFraction = prefs.getFloat("hitbox_height", defaults.hitboxHeightFraction).coerceIn(0.18f, 0.48f),
            hitboxSizeScale = prefs.getFloat("hitbox_size", defaults.hitboxSizeScale).coerceIn(0.75f, 1.3f),
            hitboxOpacity = prefs.getFloat("hitbox_opacity", defaults.hitboxOpacity).coerceIn(0f, 0.85f),
            showHitboxBorders = prefs.getBoolean("hitbox_borders", defaults.showHitboxBorders),
            noFail = prefs.getBoolean("no_fail", defaults.noFail),
            masterVolume = prefs.getFloat("vol_master", defaults.masterVolume).coerceIn(0f, 1f),
            songStemVolume = prefs.getFloat("vol_song", defaults.songStemVolume).coerceIn(0f, 1f),
            guitarStemVolume = prefs.getFloat("vol_guitar", defaults.guitarStemVolume).coerceIn(0f, 1f),
            drumsStemVolume = prefs.getFloat("vol_drums", defaults.drumsStemVolume).coerceIn(0f, 1f),
            immersiveFullscreen = prefs.getBoolean("immersive", defaults.immersiveFullscreen),
            selectedDifficulty = runCatching {
                Difficulty.valueOf(prefs.getString("selected_diff", defaults.selectedDifficulty.name) ?: defaults.selectedDifficulty.name)
            }.getOrDefault(defaults.selectedDifficulty),
            scanSubfolders = prefs.getBoolean("import_scan_subfolders", defaults.scanSubfolders),
            skipDuplicates = prefs.getBoolean("import_skip_duplicates", defaults.skipDuplicates),
            importCovers = prefs.getBoolean("import_covers", defaults.importCovers),
            maxSubfolderDepth = prefs.getInt("import_max_depth", defaults.maxSubfolderDepth).coerceIn(1, 8),
            gemStyle = runCatching {
                GemStyle.valueOf(prefs.getString("gem_style", defaults.gemStyle.name) ?: defaults.gemStyle.name)
            }.getOrDefault(defaults.gemStyle),
            visualTheme = runCatching {
                VisualThemeId.valueOf(prefs.getString("visual_theme", defaults.visualTheme.name) ?: defaults.visualTheme.name)
            }.getOrDefault(defaults.visualTheme),
            activeCustomThemeId = prefs.getString("active_custom_theme_id", null)?.takeIf { it.isNotBlank() },
            customBackgroundPath = prefs.getString("custom_bg_path", null)?.takeIf { it.isNotBlank() },
            backgroundDim = prefs.getFloat("bg_dim", defaults.backgroundDim).coerceIn(0.2f, 0.92f),
            applyBgToMenu = prefs.getBoolean("bg_apply_menu", defaults.applyBgToMenu),
            showHitFlames = prefs.getBoolean("part_hit_flames", defaults.showHitFlames),
            showBeatLines = prefs.getBoolean("part_beat_lines", defaults.showBeatLines),
            showHighwayBacking = prefs.getBoolean("part_hw_backing", defaults.showHighwayBacking),
            showHighwayRails = prefs.getBoolean("part_hw_rails", defaults.showHighwayRails),
            showSustains = prefs.getBoolean("part_sustains", defaults.showSustains),
            cheats = CheatSettings(
                autoplay = prefs.getBoolean("cheat_autoplay", false),
                infiniteStarPower = prefs.getBoolean("cheat_inf_sp", false),
                wideWindow = prefs.getBoolean("cheat_wide_window", false),
                mirrorLanes = prefs.getBoolean("cheat_mirror", false),
                noteModifier = runCatching {
                    NoteModifier.valueOf(prefs.getString("cheat_note_mod", NoteModifier.NONE.name) ?: NoteModifier.NONE.name)
                }.getOrDefault(NoteModifier.NONE),
                songSpeed = prefs.getFloat("cheat_song_speed", 1.0f).coerceIn(0.5f, 1.5f)
            ),
            keyBindings = KeyBindings(
                fretCodes = frets,
                strumUpCode = prefs.getInt("key_strum_up", defKeys.strumUpCode),
                strumDownCode = prefs.getInt("key_strum_down", defKeys.strumDownCode),
                starPowerCode = prefs.getInt("key_star_power", defKeys.starPowerCode),
                pauseCode = prefs.getInt("key_pause", defKeys.pauseCode)
            )
        )
    }

    fun saveSettings(s: GameSettings) {
        prefs.edit().apply {
            putString("play_mode", s.playMode.name)
            putFloat("highway_speed", s.highwaySpeed)
            putInt("audio_offset_ms", s.audioOffsetMs)
            putFloat("hitbox_height", s.hitboxHeightFraction)
            putFloat("hitbox_size", s.hitboxSizeScale)
            putFloat("hitbox_opacity", s.hitboxOpacity)
            putBoolean("hitbox_borders", s.showHitboxBorders)
            putBoolean("no_fail", s.noFail)
            putFloat("vol_master", s.masterVolume)
            putFloat("vol_song", s.songStemVolume)
            putFloat("vol_guitar", s.guitarStemVolume)
            putFloat("vol_drums", s.drumsStemVolume)
            putBoolean("immersive", s.immersiveFullscreen)
            putString("selected_diff", s.selectedDifficulty.name)
            putBoolean("import_scan_subfolders", s.scanSubfolders)
            putBoolean("import_skip_duplicates", s.skipDuplicates)
            putBoolean("import_covers", s.importCovers)
            putInt("import_max_depth", s.maxSubfolderDepth.coerceIn(1, 8))
            putString("gem_style", s.gemStyle.name)
            putString("visual_theme", s.visualTheme.name)
            if (s.activeCustomThemeId.isNullOrBlank()) {
                remove("active_custom_theme_id")
            } else {
                putString("active_custom_theme_id", s.activeCustomThemeId)
            }
            if (s.customBackgroundPath.isNullOrBlank()) {
                remove("custom_bg_path")
            } else {
                putString("custom_bg_path", s.customBackgroundPath)
            }
            putFloat("bg_dim", s.backgroundDim.coerceIn(0.2f, 0.92f))
            putBoolean("bg_apply_menu", s.applyBgToMenu)
            putBoolean("part_hit_flames", s.showHitFlames)
            putBoolean("part_beat_lines", s.showBeatLines)
            putBoolean("part_hw_backing", s.showHighwayBacking)
            putBoolean("part_hw_rails", s.showHighwayRails)
            putBoolean("part_sustains", s.showSustains)
            putBoolean("cheat_autoplay", s.cheats.autoplay)
            putBoolean("cheat_inf_sp", s.cheats.infiniteStarPower)
            putBoolean("cheat_wide_window", s.cheats.wideWindow)
            putBoolean("cheat_mirror", s.cheats.mirrorLanes)
            putString("cheat_note_mod", s.cheats.noteModifier.name)
            putFloat("cheat_song_speed", s.cheats.songSpeed.coerceIn(0.5f, 1.5f))
            s.keyBindings.fretCodes.forEachIndexed { idx, code -> putInt("key_fret_$idx", code) }
            putInt("key_strum_up", s.keyBindings.strumUpCode)
            putInt("key_strum_down", s.keyBindings.strumDownCode)
            putInt("key_star_power", s.keyBindings.starPowerCode)
            putInt("key_pause", s.keyBindings.pauseCode)
            apply()
        }
    }

    fun loadBestRecords(): Map<String, SongBestRecord> {
        val raw = prefs.getString("best_records_json", null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val map = mutableMapOf<String, SongBestRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val songId = obj.getString("songId")
                val diff = Difficulty.valueOf(obj.getString("difficulty"))
                val rec = SongBestRecord(
                    songId = songId,
                    difficulty = diff,
                    highScore = obj.getInt("highScore"),
                    bestAccuracy = obj.getDouble("bestAccuracy").toFloat(),
                    bestCombo = obj.getInt("bestCombo"),
                    stars = obj.getInt("stars"),
                    fullCombo = obj.getBoolean("fullCombo")
                )
                map[recordKey(songId, diff)] = rec
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun saveBestRecord(record: SongBestRecord): Boolean {
        val current = loadBestRecords().toMutableMap()
        val key = recordKey(record.songId, record.difficulty)
        val existing = current[key]
        val isNewBest = existing == null || record.highScore > existing.highScore
        val merged = if (existing == null) {
            record
        } else {
            SongBestRecord(
                songId = record.songId,
                difficulty = record.difficulty,
                highScore = maxOf(existing.highScore, record.highScore),
                bestAccuracy = maxOf(existing.bestAccuracy, record.bestAccuracy),
                bestCombo = maxOf(existing.bestCombo, record.bestCombo),
                stars = maxOf(existing.stars, record.stars),
                fullCombo = existing.fullCombo || record.fullCombo
            )
        }
        current[key] = merged
        val arr = JSONArray()
        current.values.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("songId", r.songId)
                    put("difficulty", r.difficulty.name)
                    put("highScore", r.highScore)
                    put("bestAccuracy", r.bestAccuracy.toDouble())
                    put("bestCombo", r.bestCombo)
                    put("stars", r.stars)
                    put("fullCombo", r.fullCombo)
                }
            )
        }
        prefs.edit().apply {
            putString("best_records_json", arr.toString())
            apply()
        }
        return isNewBest
    }

    private fun recordKey(songId: String, difficulty: Difficulty): String = "${songId}__${difficulty.name}"
}
