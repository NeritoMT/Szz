package com.example.model

import androidx.annotation.DrawableRes
import kotlin.math.max

enum class Difficulty(val labelEs: String, val shortCode: String, val chartSection: String, val midiBase: Int) {
    EASY("Fácil", "FÁC", "EasySingle", 60),
    MEDIUM("Medio", "MED", "MediumSingle", 72),
    HARD("Difícil", "DIF", "HardSingle", 84),
    EXPERT("Experto", "EXP", "ExpertSingle", 96)
}

enum class PlayMode(val labelEs: String) {
    TOUCH("Táctil"),
    CLASSIC("Clásico")
}

enum class ChartFormat {
    CHART,
    MID
}

enum class NoteType {
    STRUM,
    HOPO,
    TAP
}

enum class NoteModifier(val labelEs: String) {
    NONE("Normal"),
    ALL_TAPS("Solo Tap"),
    ALL_HOPO("Solo HOPO"),
    ALL_STRUMS("Solo Rasgueo")
}

enum class GemStyle(val labelEs: String) {
    GH_STYLE("GH / GHLarp"),
    DISC_3D("Disco 3D"),
    HEXAGON("Hexágono"),
    DIAMOND("Diamante"),
    CLASSIC("Clásico")
}

enum class VisualThemeId(val labelEs: String) {
    CYBER_NEON("Neón"),
    GH3_CLASSIC("GH3 Clásico"),
    GHWOR_STEEL("GHWoR Acero"),
    SYNTHWAVE("Synthwave"),
    EMERALD_MATRIX("Matriz"),
    INFERNO("Infierno"),
    ARCTIC_ICE("Ártico")
}

data class CheatSettings(
    val autoplay: Boolean = false,
    val infiniteStarPower: Boolean = false,
    val wideWindow: Boolean = false,
    val mirrorLanes: Boolean = false,
    val noteModifier: NoteModifier = NoteModifier.NONE,
    val songSpeed: Float = 1.0f
) {
    val hasAnyActive: Boolean
        get() = autoplay ||
            infiniteStarPower ||
            wideWindow ||
            mirrorLanes ||
            noteModifier != NoteModifier.NONE ||
            kotlin.math.abs(songSpeed - 1.0f) > 0.01f

    /** Score-assisting cheats pause personal high-score saving (Clone Hero fair-play rule). */
    val isScoreAssisting: Boolean
        get() = autoplay ||
            infiniteStarPower ||
            wideWindow ||
            noteModifier == NoteModifier.ALL_TAPS ||
            noteModifier == NoteModifier.ALL_HOPO ||
            songSpeed < 0.99f
}

enum class Judgment(val labelEs: String, val points: Int, val rockDelta: Float) {
    PERFECT("PERFECTO", 100, 0.028f),
    GOOD("BIEN", 65, 0.015f),
    OK("REGULAR", 30, 0.004f),
    MISS("FALLO", 0, -0.055f)
}

data class TempoEvent(
    val tick: Long,
    val bpm: Double,
    val timeSec: Double = 0.0
)

data class TimeSigEvent(
    val tick: Long,
    val numerator: Int,
    val denominator: Int = 4
)

data class SectionEvent(
    val tick: Long,
    val timeSec: Double,
    val name: String
)

data class StarPowerPhrase(
    val startTick: Long,
    val endTick: Long,
    val startSec: Double,
    val endSec: Double
)

data class BeatLine(
    val timeSec: Double,
    val isMeasure: Boolean
)

/**
 * Exact piecewise-linear conversion between musical ticks and seconds,
 * respecting all BPM changes in [SyncTrack] or MIDI meta tempo events.
 */
class TempoMap(
    val resolution: Int,
    rawTempos: List<TempoEvent>,
    rawTimeSigs: List<TimeSigEvent>
) {
    val tempos: List<TempoEvent>
    val timeSigs: List<TimeSigEvent>

    init {
        val sortedTempos = rawTempos
            .sortedBy { it.tick }
            .fold(mutableListOf<TempoEvent>()) { acc, ev ->
                if (acc.isNotEmpty() && acc.last().tick == ev.tick) {
                    acc[acc.lastIndex] = ev
                } else {
                    acc.add(ev)
                }
                acc
            }
        val withZero = if (sortedTempos.isEmpty() || sortedTempos.first().tick > 0L) {
            listOf(TempoEvent(0L, 120.0, 0.0)) + sortedTempos
        } else {
            sortedTempos
        }

        val resolved = mutableListOf<TempoEvent>()
        var currentSec = 0.0
        for (i in withZero.indices) {
            val ev = withZero[i]
            if (i > 0) {
                val prev = resolved.last()
                val deltaTicks = (ev.tick - prev.tick).coerceAtLeast(0L)
                val secPerTick = 60.0 / (prev.bpm.coerceAtLeast(1.0) * resolution.coerceAtLeast(1))
                currentSec += deltaTicks * secPerTick
            }
            resolved.add(ev.copy(timeSec = currentSec))
        }
        tempos = resolved

        val sortedTs = rawTimeSigs
            .sortedBy { it.tick }
            .fold(mutableListOf<TimeSigEvent>()) { acc, ev ->
                if (acc.isNotEmpty() && acc.last().tick == ev.tick) {
                    acc[acc.lastIndex] = ev
                } else {
                    acc.add(ev)
                }
                acc
            }
        timeSigs = if (sortedTs.isEmpty() || sortedTs.first().tick > 0L) {
            listOf(TimeSigEvent(0L, 4, 4)) + sortedTs
        } else {
            sortedTs
        }
    }

    fun tickToSeconds(tick: Long): Double {
        if (tick <= 0L) return 0.0
        var low = 0
        var high = tempos.lastIndex
        var idx = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (tempos[mid].tick <= tick) {
                idx = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        val seg = tempos[idx]
        val secPerTick = 60.0 / (seg.bpm.coerceAtLeast(1.0) * resolution.coerceAtLeast(1))
        return seg.timeSec + (tick - seg.tick) * secPerTick
    }

    fun secondsToTick(timeSec: Double): Long {
        if (timeSec <= 0.0) return 0L
        var low = 0
        var high = tempos.lastIndex
        var idx = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (tempos[mid].timeSec <= timeSec) {
                idx = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        val seg = tempos[idx]
        val ticksPerSec = (seg.bpm.coerceAtLeast(1.0) * resolution.coerceAtLeast(1)) / 60.0
        return seg.tick + ((timeSec - seg.timeSec) * ticksPerSec).toLong()
    }

    fun primaryBpm(): Double = tempos.firstOrNull()?.bpm ?: 120.0

    fun buildBeatLines(durationSec: Double): List<BeatLine> {
        val lines = mutableListOf<BeatLine>()
        val maxTick = secondsToTick(durationSec + 2.0)
        var tsIdx = 0
        var currentTick = 0L
        var beatInMeasure = 0
        while (currentTick <= maxTick) {
            while (tsIdx + 1 < timeSigs.size && timeSigs[tsIdx + 1].tick <= currentTick) {
                tsIdx++
                beatInMeasure = 0
            }
            val ts = timeSigs[tsIdx]
            val ticksPerBeat = max(1L, (resolution.toLong() * 4L) / max(1, ts.denominator))
            val timeSec = tickToSeconds(currentTick)
            lines.add(BeatLine(timeSec = timeSec, isMeasure = beatInMeasure == 0))
            beatInMeasure = (beatInMeasure + 1) % max(1, ts.numerator)
            currentTick += ticksPerBeat
            if (lines.size > 4000) break
        }
        return lines
    }
}

/**
 * Grouped note/chord event at a specific musical tick.
 * laneMask uses bits 0..4 for Green..Orange. When isOpen == true, laneMask is 0.
 */
data class ChartNote(
    val id: Int,
    val tick: Long,
    val timeSec: Double,
    val durationTicks: Long,
    val durationSec: Double,
    val laneMask: Int,
    val laneDurationsSec: FloatArray = FloatArray(5),
    val isOpen: Boolean = false,
    val type: NoteType = NoteType.STRUM,
    val starPowerPhraseIndex: Int = -1,
    val isStarPowerPhraseEnd: Boolean = false
) {
    val laneCount: Int
        get() = if (isOpen) 1 else Integer.bitCount(laneMask)

    val isChord: Boolean
        get() = !isOpen && laneCount > 1

    val hasSustain: Boolean
        get() = durationSec >= 0.08

    fun hasLane(lane: Int): Boolean = !isOpen && ((laneMask and (1 shl lane)) != 0)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChartNote) return false
        return id == other.id &&
            tick == other.tick &&
            laneMask == other.laneMask &&
            isOpen == other.isOpen &&
            type == other.type
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + tick.hashCode()
        result = 31 * result + laneMask
        result = 31 * result + isOpen.hashCode()
        result = 31 * result + type.hashCode()
        return result
    }
}

data class SongIniData(
    val name: String? = null,
    val artist: String? = null,
    val charter: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val delayMs: Long = 0L,
    val songLengthMs: Long = 0L,
    val diffGuitar: Int = -1
)

data class SongEntry(
    val id: String,
    val name: String,
    val artist: String,
    val charter: String,
    val format: ChartFormat,
    val delayMs: Long,
    val offsetSec: Double,
    val bpm: Double,
    val durationSec: Double,
    val availableDifficulties: List<Difficulty>,
    val noteCounts: Map<Difficulty, Int>,
    val audioStems: Map<String, String> = emptyMap(),
    val folderPath: String? = null,
    val chartFilePath: String? = null,
    @param:DrawableRes val coverResId: Int? = null,
    val coverFilePath: String? = null,
    val isBuiltIn: Boolean = false,
    val synthTrackId: String? = null
) {
    val totalOffsetSec: Double
        get() = offsetSec + (delayMs / 1000.0)
}

data class ParsedChart(
    val name: String?,
    val artist: String?,
    val charter: String?,
    val resolution: Int,
    val offsetSec: Double,
    val format: ChartFormat,
    val tempoMap: TempoMap,
    val beatLines: List<BeatLine>,
    val sections: List<SectionEvent>,
    val starPowerPhrases: List<StarPowerPhrase>,
    val tracks: Map<Difficulty, List<ChartNote>>,
    val durationSec: Double
)

data class SongBestRecord(
    val songId: String,
    val difficulty: Difficulty,
    val highScore: Int,
    val bestAccuracy: Float,
    val bestCombo: Int,
    val stars: Int,
    val fullCombo: Boolean
)

data class GameResult(
    val song: SongEntry,
    val difficulty: Difficulty,
    val playMode: PlayMode,
    val score: Int,
    val maxCombo: Int,
    val perfectCount: Int,
    val goodCount: Int,
    val okCount: Int,
    val missCount: Int,
    val accuracy: Float,
    val stars: Int,
    val fullCombo: Boolean,
    val failed: Boolean,
    val isNewHighScore: Boolean,
    val cheatsUsed: Boolean = false
)

data class KeyBindings(
    val fretCodes: List<Int>,
    val strumUpCode: Int,
    val strumDownCode: Int,
    val starPowerCode: Int,
    val pauseCode: Int
)

data class GameSettings(
    val playMode: PlayMode = PlayMode.TOUCH,
    val highwaySpeed: Float = 1.35f,
    val audioOffsetMs: Int = 0,
    val hitboxHeightFraction: Float = 0.28f,
    val hitboxSizeScale: Float = 1.0f,
    val hitboxOpacity: Float = 0.26f,
    val showHitboxBorders: Boolean = true,
    val noFail: Boolean = true,
    val masterVolume: Float = 0.9f,
    val songStemVolume: Float = 0.9f,
    val guitarStemVolume: Float = 1.0f,
    val drumsStemVolume: Float = 0.9f,
    val immersiveFullscreen: Boolean = true,
    val selectedDifficulty: Difficulty = Difficulty.MEDIUM,
    val scanSubfolders: Boolean = true,
    val skipDuplicates: Boolean = true,
    val importCovers: Boolean = true,
    val maxSubfolderDepth: Int = 5,
    val gemStyle: GemStyle = GemStyle.GH_STYLE,
    val visualTheme: VisualThemeId = VisualThemeId.CYBER_NEON,
    val activeCustomThemeId: String? = null,
    val customBackgroundPath: String? = null,
    val backgroundDim: Float = 0.68f,
    val applyBgToMenu: Boolean = true,
    val showHitFlames: Boolean = true,
    val showBeatLines: Boolean = true,
    val showHighwayBacking: Boolean = true,
    val showHighwayRails: Boolean = true,
    val showSustains: Boolean = true,
    val cheats: CheatSettings = CheatSettings(),
    val keyBindings: KeyBindings = defaultKeyBindings()
)

fun defaultKeyBindings(): KeyBindings = KeyBindings(
    fretCodes = listOf(
        android.view.KeyEvent.KEYCODE_A,
        android.view.KeyEvent.KEYCODE_S,
        android.view.KeyEvent.KEYCODE_D,
        android.view.KeyEvent.KEYCODE_F,
        android.view.KeyEvent.KEYCODE_G
    ),
    strumUpCode = android.view.KeyEvent.KEYCODE_DPAD_UP,
    strumDownCode = android.view.KeyEvent.KEYCODE_DPAD_DOWN,
    starPowerCode = android.view.KeyEvent.KEYCODE_SPACE,
    pauseCode = android.view.KeyEvent.KEYCODE_P
)
