package com.example.game

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.Color
import com.example.model.BeatLine
import com.example.model.ChartNote
import com.example.model.CheatSettings
import com.example.model.Difficulty
import com.example.model.GameResult
import com.example.model.GameSettings
import com.example.model.Judgment
import com.example.model.NoteModifier
import com.example.model.NoteType
import com.example.model.ParsedChart
import com.example.model.PlayMode
import com.example.model.SectionEvent
import com.example.model.SongEntry
import com.example.ui.theme.FretBlue
import com.example.ui.theme.FretGreen
import com.example.ui.theme.FretOpen
import com.example.ui.theme.FretOrange
import com.example.ui.theme.FretRed
import com.example.ui.theme.FretYellow
import com.example.ui.theme.StarPowerCyan
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class Particle(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 1f,
    var radius: Float = 4f,
    var color: Color = Color.White
)

class GameplaySession(
    val song: SongEntry,
    val chart: ParsedChart,
    val difficulty: Difficulty,
    private val rawNotes: List<ChartNote>,
    var settings: GameSettings
) {
    var notes: List<ChartNote> = applyCheatsToNotes(rawNotes, settings.cheats)
        private set

    companion object {
        const val PERFECT_WINDOW_SEC = 0.055
        const val GOOD_WINDOW_SEC = 0.105
        const val OK_WINDOW_SEC = 0.145
        const val MISS_AFTER_SEC = 0.155
        const val NOTE_STATE_PENDING = 0
        const val NOTE_STATE_HIT = 1
        const val NOTE_STATE_MISSED = 2
        private const val PARTICLE_POOL_SIZE = 128

        fun mirrorLaneMask(mask: Int): Int {
            var out = 0
            for (lane in 0..4) {
                if ((mask and (1 shl lane)) != 0) {
                    out = out or (1 shl (4 - lane))
                }
            }
            return out
        }

        fun applyCheatsToNotes(source: List<ChartNote>, cheats: CheatSettings): List<ChartNote> {
            val needMirror = cheats.mirrorLanes
            val mod = cheats.noteModifier
            if (!needMirror && mod == NoteModifier.NONE) return source

            return source.map { n ->
                val newMask = if (needMirror && !n.isOpen) mirrorLaneMask(n.laneMask) else n.laneMask
                val newDurs = if (needMirror && !n.isOpen) {
                    FloatArray(5) { i -> n.laneDurationsSec[4 - i] }
                } else {
                    n.laneDurationsSec
                }
                val newType = when (mod) {
                    NoteModifier.NONE -> n.type
                    NoteModifier.ALL_TAPS -> NoteType.TAP
                    NoteModifier.ALL_HOPO -> NoteType.HOPO
                    NoteModifier.ALL_STRUMS -> NoteType.STRUM
                }
                n.copy(laneMask = newMask, laneDurationsSec = newDurs, type = newType)
            }
        }
    }

    val noteStates = IntArray(notes.size)
    val noteHeld = BooleanArray(notes.size)
    val noteSustainFinished = BooleanArray(notes.size)
    private val chordHitMask = IntArray(notes.size)
    private val phraseFailed = mutableSetOf<Int>()

    // Frame trigger consumed only by Canvas draw lambda for zero-overhead 60+ FPS rendering
    val frameTick = mutableLongStateOf(0L)

    var songTimeSec: Double = 0.0
    var chartTimeSec: Double = 0.0
    var durationSec: Double = chart.durationSec
    var isPaused: Boolean = false
    var isFinished: Boolean = false
    var isFailed: Boolean = false

    // Gameplay metrics
    var score: Int = 0
    var combo: Int = 0
    var maxCombo: Int = 0
    var rockMeter: Float = 0.62f // 0..1
    var starPower: Float = 0.0f  // 0..1
    var isStarPowerActive: Boolean = false
    var perfectCount: Int = 0
    var goodCount: Int = 0
    var okCount: Int = 0
    var missCount: Int = 0
    var cheatsUsed: Boolean = settings.cheats.isScoreAssisting

    private val windowScale: Double
        get() = if (settings.cheats.wideWindow) 1.65 else 1.0

    private val perfectWindow: Double get() = PERFECT_WINDOW_SEC * windowScale
    private val goodWindow: Double get() = GOOD_WINDOW_SEC * windowScale
    private val okWindow: Double get() = OK_WINDOW_SEC * windowScale
    private val missAfter: Double get() = MISS_AFTER_SEC * windowScale

    private val autoplayLaneUntil = DoubleArray(5) { -1.0 }

    // Live input state
    val lanePressed = BooleanArray(5)
    val laneFlash = FloatArray(5) // 0..1 hit burst glow per lane
    var openFlash: Float = 0f
    var strumFlash: Float = 0f
    var lastHitNoteTime: Double = -10.0
    var lastCenterX: Float = 600f
    var lastHitY: Float = 500f
    var lastLaneWidthAtHit: Float = 120f

    // Feedback popups
    @Volatile var lastJudgment: Judgment? = null
    @Volatile var lastJudgmentTimeSec: Double = -10.0
    @Volatile var judgmentSeq: Int = 0
    var lastTimingDeltaMs: Int = 0
    var currentSectionName: String = ""
    var sectionBannerTimeSec: Double = -10.0
    var spBurstTimeSec: Double = -10.0

    // Pre-allocated fixed particle pool: immune to ConcurrentModificationException and GC spikes
    val particles: Array<Particle> = Array(PARTICLE_POOL_SIZE) { Particle() }
    private var particleWriteIdx = 0
    private val rng = Random(42)

    private var scanStartIdx = 0
    private var nextSectionIdx = 0
    private var lastSustainTickTime = 0.0

    val beatLines: List<BeatLine> = chart.beatLines
    val sections: List<SectionEvent> = chart.sections

    val baseMultiplier: Int
        get() = when {
            combo >= 30 -> 4
            combo >= 20 -> 3
            combo >= 10 -> 2
            else -> 1
        }

    val effectiveMultiplier: Int
        get() = baseMultiplier * if (isStarPowerActive) 2 else 1

    val totalJudged: Int
        get() = perfectCount + goodCount + okCount + missCount

    val accuracy: Float
        get() {
            val total = totalJudged
            if (total == 0) return 100f
            val weighted = (perfectCount * 1.0f) + (goodCount * 0.72f) + (okCount * 0.35f)
            return ((weighted / total) * 100f).coerceIn(0f, 100f)
        }

    val hasGuitarError: Boolean
        get() = lastJudgment == Judgment.MISS && (chartTimeSec - lastJudgmentTimeSec) < 0.45

    private fun laneColor(lane: Int): Color = when (lane) {
        0 -> FretGreen
        1 -> FretRed
        2 -> FretYellow
        3 -> FretBlue
        4 -> FretOrange
        else -> FretOpen
    }

    fun applyLiveSettings(newSettings: GameSettings) {
        val prevMirror = settings.cheats.mirrorLanes
        val prevMod = settings.cheats.noteModifier
        settings = newSettings
        if (newSettings.cheats.isScoreAssisting) {
            cheatsUsed = true
        }
        if (prevMirror != newSettings.cheats.mirrorLanes || prevMod != newSettings.cheats.noteModifier) {
            notes = applyCheatsToNotes(rawNotes, newSettings.cheats)
        }
    }

    fun reset(newSettings: GameSettings) {
        settings = newSettings
        notes = applyCheatsToNotes(rawNotes, newSettings.cheats)
        noteStates.fill(NOTE_STATE_PENDING)
        noteHeld.fill(false)
        noteSustainFinished.fill(false)
        chordHitMask.fill(0)
        phraseFailed.clear()
        for (i in particles.indices) particles[i].active = false
        particleWriteIdx = 0
        lanePressed.fill(false)
        laneFlash.fill(0f)
        autoplayLaneUntil.fill(-1.0)
        openFlash = 0f
        strumFlash = 0f
        lastHitNoteTime = -10.0
        songTimeSec = 0.0
        chartTimeSec = 0.0
        isPaused = false
        isFinished = false
        isFailed = false
        score = 0
        combo = 0
        maxCombo = 0
        rockMeter = 0.62f
        starPower = if (newSettings.cheats.infiniteStarPower) 1.0f else 0.0f
        isStarPowerActive = newSettings.cheats.infiniteStarPower
        perfectCount = 0
        goodCount = 0
        okCount = 0
        missCount = 0
        cheatsUsed = newSettings.cheats.isScoreAssisting
        lastJudgment = null
        lastJudgmentTimeSec = -10.0
        judgmentSeq = 0
        currentSectionName = ""
        sectionBannerTimeSec = -10.0
        scanStartIdx = 0
        nextSectionIdx = 0
        lastSustainTickTime = 0.0
        frameTick.longValue++
    }

    fun advance(rawAudioTimeSec: Double, dtSec: Float) {
        songTimeSec = rawAudioTimeSec
        val offsetTotal = song.totalOffsetSec + (settings.audioOffsetMs / 1000.0)
        chartTimeSec = rawAudioTimeSec - offsetTotal

        // Update section banner
        while (nextSectionIdx < sections.size && sections[nextSectionIdx].timeSec <= chartTimeSec) {
            currentSectionName = sections[nextSectionIdx].name
            sectionBannerTimeSec = chartTimeSec
            nextSectionIdx++
        }

        // Decay flashes
        val decay = dtSec * 4.5f
        for (i in 0..4) {
            if (laneFlash[i] > 0f) laneFlash[i] = (laneFlash[i] - decay).coerceAtLeast(0f)
        }
        if (openFlash > 0f) openFlash = (openFlash - decay).coerceAtLeast(0f)
        if (strumFlash > 0f) strumFlash = (strumFlash - dtSec * 6.0f).coerceAtLeast(0f)

        // Update fixed particle pool
        for (i in particles.indices) {
            val p = particles[i]
            if (!p.active) continue
            p.life -= dtSec
            if (p.life <= 0f) {
                p.active = false
            } else {
                p.x += p.vx * dtSec
                p.y += p.vy * dtSec
                p.vy += 650f * dtSec
            }
        }

        if (settings.cheats.isScoreAssisting) {
            cheatsUsed = true
        }

        // Star power cheat or normal drain
        if (settings.cheats.infiniteStarPower) {
            starPower = 1.0f
            isStarPowerActive = true
        } else if (isStarPowerActive) {
            starPower = (starPower - dtSec / 9.5f).coerceAtLeast(0f)
            if (starPower <= 0f) {
                isStarPowerActive = false
            }
        }

        val autoplay = settings.cheats.autoplay
        if (autoplay) {
            for (l in 0..4) {
                if (autoplayLaneUntil[l] >= 0.0 && chartTimeSec > autoplayLaneUntil[l]) {
                    lanePressed[l] = false
                    autoplayLaneUntil[l] = -1.0
                }
            }
        }

        // Process sustains & missed notes
        val sustainDelta = (rawAudioTimeSec - lastSustainTickTime).coerceIn(0.0, 0.1)
        if (sustainDelta > 0.0) lastSustainTickTime = rawAudioTimeSec

        while (scanStartIdx < notes.size && notes[scanStartIdx].timeSec + notes[scanStartIdx].durationSec + 0.5 < chartTimeSec) {
            val n = notes[scanStartIdx]
            if (noteStates[scanStartIdx] == NOTE_STATE_PENDING) {
                if (autoplay) {
                    completeHit(scanStartIdx, 0.0, lastCenterX, lastHitY, lastLaneWidthAtHit)
                } else {
                    registerMiss(scanStartIdx)
                }
            }
            noteHeld[scanStartIdx] = false
            scanStartIdx++
        }

        var idx = scanStartIdx
        while (idx < notes.size) {
            val n = notes[idx]
            if (n.timeSec > chartTimeSec + 0.5) break
            val state = noteStates[idx]
            if (autoplay && state == NOTE_STATE_PENDING && chartTimeSec >= n.timeSec) {
                if (n.isOpen) {
                    strumFlash = 1f
                } else {
                    val holdUntil = n.timeSec + n.durationSec.coerceAtLeast(0.09)
                    for (l in 0..4) {
                        if (n.hasLane(l)) {
                            lanePressed[l] = true
                            autoplayLaneUntil[l] = maxOf(autoplayLaneUntil[l], holdUntil)
                        }
                    }
                }
                completeHit(idx, 0.0, lastCenterX, lastHitY, lastLaneWidthAtHit)
            } else if (!autoplay && state == NOTE_STATE_PENDING && chartTimeSec - n.timeSec > missAfter) {
                registerMiss(idx)
            } else if (state == NOTE_STATE_HIT && noteHeld[idx] && n.hasSustain) {
                val endTime = n.timeSec + n.durationSec
                val stillHolding = if (n.isOpen || autoplay) {
                    true
                } else {
                    isMaskHeld(n.laneMask)
                }
                if (!stillHolding || chartTimeSec >= endTime) {
                    noteHeld[idx] = false
                    if (chartTimeSec >= endTime) {
                        noteSustainFinished[idx] = true
                    }
                } else {
                    score += ((sustainDelta * 90.0) * effectiveMultiplier).toInt()
                    if (n.starPowerPhraseIndex >= 0 && !isStarPowerActive) {
                        starPower = (starPower + (sustainDelta.toFloat() * 0.06f)).coerceAtMost(1f)
                    }
                }
            }
            idx++
        }

        if (!settings.noFail && !autoplay && rockMeter <= 0.0f && !isFailed) {
            isFailed = true
        }

        frameTick.longValue++
    }

    fun onLaneDown(lane: Int, hitLineX: Float, hitLineY: Float, laneWidthAtHit: Float) {
        if (lane !in 0..4 || isPaused || isFinished || isFailed) return
        lanePressed[lane] = true
        if (settings.playMode == PlayMode.TOUCH) {
            attemptTouchHit(lane, hitLineX, hitLineY, laneWidthAtHit)
        } else {
            // Classic mode: tapping fret can automatically hit eligible HOPO/Tap notes
            attemptHopoOrTapAutoHit(lane, hitLineX, hitLineY, laneWidthAtHit)
        }
    }

    fun onLaneUp(lane: Int) {
        if (lane !in 0..4) return
        lanePressed[lane] = false
    }

    fun setPressedMask(mask: Int, hitLineX: Float, hitLineY: Float, laneWidthAtHit: Float) {
        for (lane in 0..4) {
            val nowPressed = (mask and (1 shl lane)) != 0
            if (nowPressed && !lanePressed[lane]) {
                onLaneDown(lane, hitLineX, hitLineY, laneWidthAtHit)
            } else if (!nowPressed && lanePressed[lane]) {
                onLaneUp(lane)
            }
        }
    }

    fun onOpenTap(hitLineX: Float, hitLineY: Float, highwayWidthAtHit: Float) {
        if (isPaused || isFinished || isFailed) return
        strumFlash = 1f
        val idx = findClosestPendingNote(filter = { it.isOpen })
        if (idx >= 0) {
            val note = notes[idx]
            val delta = abs(note.timeSec - chartTimeSec)
            if (delta <= okWindow) {
                completeHit(idx, note.timeSec - chartTimeSec, hitLineX, hitLineY, highwayWidthAtHit / 5f)
            }
        }
    }

    fun onStrum(hitLineX: Float, hitLineY: Float, laneWidthAtHit: Float) {
        if (isPaused || isFinished || isFailed) return
        strumFlash = 1f
        val heldMask = currentHeldMask()
        var bestIdx = -1
        var bestAbsDelta = Double.MAX_VALUE

        var idx = scanStartIdx
        while (idx < notes.size) {
            val n = notes[idx]
            if (n.timeSec > chartTimeSec + okWindow) break
            if (noteStates[idx] == NOTE_STATE_PENDING) {
                val d = abs(n.timeSec - chartTimeSec)
                if (d <= okWindow && d < bestAbsDelta) {
                    val matches = if (n.isOpen) {
                        heldMask == 0
                    } else if (n.isChord) {
                        heldMask == n.laneMask
                    } else {
                        // Authentic GH rule: highest held fret matches single notes (e.g., G+R hits R)
                        heldMask != 0 && Integer.highestOneBit(heldMask) == n.laneMask
                    }
                    if (matches) {
                        bestAbsDelta = d
                        bestIdx = idx
                    }
                }
            }
            idx++
        }

        if (bestIdx >= 0) {
            val n = notes[bestIdx]
            completeHit(bestIdx, n.timeSec - chartTimeSec, hitLineX, hitLineY, laneWidthAtHit)
        } else {
            // Overstrum penalizes combo gently
            combo = 0
            rockMeter = (rockMeter - 0.03f).coerceIn(0f, 1f)
            lastJudgment = Judgment.MISS
            lastJudgmentTimeSec = chartTimeSec
            judgmentSeq++
        }
    }

    fun activateStarPower(): Boolean {
        if (isStarPowerActive || starPower < 0.5f || isPaused || isFinished || isFailed) return false
        isStarPowerActive = true
        spBurstTimeSec = chartTimeSec
        rockMeter = (rockMeter + 0.12f).coerceAtMost(1f)
        return true
    }

    private fun attemptTouchHit(lane: Int, hitLineX: Float, hitLineY: Float, laneWidthAtHit: Float) {
        var bestIdx = -1
        var bestAbsDelta = Double.MAX_VALUE

        var idx = scanStartIdx
        while (idx < notes.size) {
            val n = notes[idx]
            if (n.timeSec > chartTimeSec + okWindow) break
            if (noteStates[idx] == NOTE_STATE_PENDING) {
                val d = abs(n.timeSec - chartTimeSec)
                val matches = n.isOpen || n.hasLane(lane)
                if (matches && d <= okWindow && d < bestAbsDelta) {
                    bestAbsDelta = d
                    bestIdx = idx
                }
            }
            idx++
        }

        if (bestIdx < 0) return
        val note = notes[bestIdx]
        if (note.isOpen || !note.isChord) {
            completeHit(bestIdx, note.timeSec - chartTimeSec, hitLineX, hitLineY, laneWidthAtHit)
        } else {
            // Multi-touch chord: accept once all lanes of the chord are either held or tapped within the chord window
            chordHitMask[bestIdx] = chordHitMask[bestIdx] or (1 shl lane)
            val combined = chordHitMask[bestIdx] or currentHeldMask()
            if ((combined and note.laneMask) == note.laneMask) {
                completeHit(bestIdx, note.timeSec - chartTimeSec, hitLineX, hitLineY, laneWidthAtHit)
            } else {
                // Visual press feedback while second thumb arrives
                laneFlash[lane] = 0.65f
            }
        }
    }

    private fun attemptHopoOrTapAutoHit(lane: Int, hitLineX: Float, hitLineY: Float, laneWidthAtHit: Float) {
        val heldMask = currentHeldMask()
        var idx = scanStartIdx
        while (idx < notes.size) {
            val n = notes[idx]
            if (n.timeSec > chartTimeSec + okWindow) break
            if (noteStates[idx] == NOTE_STATE_PENDING && !n.isOpen && !n.isChord) {
                val eligible = n.type == NoteType.TAP || (n.type == NoteType.HOPO && combo > 0)
                val d = abs(n.timeSec - chartTimeSec)
                if (eligible && d <= okWindow && n.hasLane(lane) && (heldMask == n.laneMask || (heldMask and n.laneMask) != 0)) {
                    completeHit(idx, n.timeSec - chartTimeSec, hitLineX, hitLineY, laneWidthAtHit)
                    return
                }
            }
            idx++
        }
    }

    private fun completeHit(idx: Int, signedDeltaSec: Double, hitLineX: Float, hitLineY: Float, laneWidthAtHit: Float) {
        val note = notes[idx]
        val absDelta = abs(signedDeltaSec)
        val judgment = when {
            absDelta <= perfectWindow -> Judgment.PERFECT
            absDelta <= goodWindow -> Judgment.GOOD
            else -> Judgment.OK
        }

        noteStates[idx] = NOTE_STATE_HIT
        if (note.hasSustain) {
            noteHeld[idx] = true
        }
        combo++
        if (combo > maxCombo) maxCombo = combo
        score += judgment.points * effectiveMultiplier
        rockMeter = (rockMeter + judgment.rockDelta).coerceIn(0f, 1f)

        when (judgment) {
            Judgment.PERFECT -> perfectCount++
            Judgment.GOOD -> goodCount++
            Judgment.OK -> okCount++
            Judgment.MISS -> missCount++
        }

        // Star power phrase completion bonus
        if (note.isStarPowerPhraseEnd && note.starPowerPhraseIndex >= 0 && note.starPowerPhraseIndex !in phraseFailed) {
            starPower = (starPower + 0.28f).coerceAtMost(1f)
            spBurstTimeSec = chartTimeSec
        }

        lastJudgment = judgment
        lastJudgmentTimeSec = chartTimeSec
        judgmentSeq++
        lastTimingDeltaMs = (signedDeltaSec * 1000.0).toInt()
        lastHitNoteTime = chartTimeSec

        // Flashes + hit particles
        val isSpColor = isStarPowerActive || note.starPowerPhraseIndex >= 0
        if (note.isOpen) {
            openFlash = 1f
            spawnParticles(hitLineX, hitLineY, if (isSpColor) StarPowerCyan else FretOpen, 14)
        } else {
            for (lane in 0..4) {
                if (note.hasLane(lane)) {
                    laneFlash[lane] = 1f
                    val px = hitLineX + (lane - 2f) * laneWidthAtHit
                    spawnParticles(px, hitLineY, if (isSpColor) StarPowerCyan else laneColor(lane), 10)
                }
            }
        }
    }

    private fun registerMiss(idx: Int) {
        val note = notes[idx]
        noteStates[idx] = NOTE_STATE_MISSED
        noteHeld[idx] = false
        combo = 0
        missCount++
        rockMeter = (rockMeter + Judgment.MISS.rockDelta).coerceIn(0f, 1f)
        if (note.starPowerPhraseIndex >= 0) {
            phraseFailed.add(note.starPowerPhraseIndex)
        }
        lastJudgment = Judgment.MISS
        lastJudgmentTimeSec = chartTimeSec
        judgmentSeq++
    }

    private fun findClosestPendingNote(filter: (ChartNote) -> Boolean): Int {
        var bestIdx = -1
        var bestAbs = Double.MAX_VALUE
        var idx = scanStartIdx
        while (idx < notes.size) {
            val n = notes[idx]
            if (n.timeSec > chartTimeSec + okWindow) break
            if (noteStates[idx] == NOTE_STATE_PENDING && filter(n)) {
                val d = abs(n.timeSec - chartTimeSec)
                if (d < bestAbs) {
                    bestAbs = d
                    bestIdx = idx
                }
            }
            idx++
        }
        return bestIdx
    }

    private fun currentHeldMask(): Int {
        var mask = 0
        for (i in 0..4) {
            if (lanePressed[i]) mask = mask or (1 shl i)
        }
        return mask
    }

    private fun isMaskHeld(mask: Int): Boolean {
        for (i in 0..4) {
            if ((mask and (1 shl i)) != 0 && lanePressed[i]) return true
        }
        return false
    }

    private fun spawnParticles(cx: Float, cy: Float, color: Color, count: Int) {
        if (!cx.isFinite() || !cy.isFinite()) return
        repeat(count) {
            val p = particles[particleWriteIdx]
            particleWriteIdx = (particleWriteIdx + 1) % particles.size
            val angle = -Math.PI * (0.1 + rng.nextDouble() * 0.8)
            val speed = 160f + rng.nextFloat() * 340f
            val life = 0.28f + rng.nextFloat() * 0.26f
            p.x = cx + (rng.nextFloat() - 0.5f) * 18f
            p.y = cy
            p.vx = (cos(angle) * speed).toFloat()
            p.vy = (sin(angle) * speed).toFloat() - 60f
            p.life = life
            p.maxLife = life
            p.radius = 3.5f + rng.nextFloat() * 5.5f
            p.color = color
            p.active = true
        }
    }

    fun buildResult(isNewHighScore: Boolean): GameResult {
        val acc = accuracy
        val stars = when {
            isFailed -> 0
            acc >= 97f -> 5
            acc >= 90f -> 4
            acc >= 80f -> 3
            acc >= 68f -> 2
            else -> 1
        }
        return GameResult(
            song = song,
            difficulty = difficulty,
            playMode = settings.playMode,
            score = score,
            maxCombo = maxCombo,
            perfectCount = perfectCount,
            goodCount = goodCount,
            okCount = okCount,
            missCount = missCount,
            accuracy = acc,
            stars = stars,
            fullCombo = !isFailed && missCount == 0 && notes.isNotEmpty(),
            failed = isFailed,
            isNewHighScore = isNewHighScore,
            cheatsUsed = cheatsUsed
        )
    }

    /** First note index that is still near or ahead of the lookbehind window for fast rendering. */
    fun firstVisibleNoteIndex(lookBehindSec: Double): Int {
        val target = chartTimeSec - lookBehindSec
        var low = 0
        var high = notes.size
        while (low < high) {
            val mid = (low + high) ushr 1
            val n = notes[mid]
            if (n.timeSec + n.durationSec < target) low = mid + 1 else high = mid
        }
        return low
    }
}
