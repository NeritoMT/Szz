package com.example.audio

import com.example.R
import com.example.chart.ChartParser
import com.example.model.ChartFormat
import com.example.model.ChartNote
import com.example.model.Difficulty
import com.example.model.ParsedChart
import com.example.model.SongEntry
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Provides three original, hand-authored playable songs built with real Clone Hero .chart syntax
 * parsed through ChartParser, plus multi-stem PCM audio synthesized directly from the chart
 * and tempo map so note-to-audio alignment is sample-accurate.
 */
object BuiltInSongLibrary {

    const val SAMPLE_RATE = 22050

    data class BuiltInSpec(
        val id: String,
        val name: String,
        val artist: String,
        val charter: String,
        val coverResId: Int,
        val bpmPrimary: Int,
        val baseMidiRoot: Int,
        val style: String,
        val chartText: String
    )

    private val specs: List<BuiltInSpec> by lazy {
        listOf(
            buildVoltajeNocturno(),
            buildSobrecarga(),
            buildBrasasDelSolo()
        )
    }

    fun entries(): List<SongEntry> = specs.map { spec ->
        val parsed = ChartParser.parse(spec.chartText)
        SongEntry(
            id = spec.id,
            name = spec.name,
            artist = spec.artist,
            charter = spec.charter,
            format = ChartFormat.CHART,
            delayMs = 0L,
            offsetSec = parsed.offsetSec,
            bpm = parsed.tempoMap.primaryBpm(),
            durationSec = parsed.durationSec,
            availableDifficulties = parsed.tracks.keys.sortedBy { it.ordinal },
            noteCounts = parsed.tracks.mapValues { it.value.size },
            audioStems = mapOf("song" to "synth://${spec.id}/backing", "guitar" to "synth://${spec.id}/guitar"),
            coverResId = spec.coverResId,
            isBuiltIn = true,
            synthTrackId = spec.id
        )
    }

    fun getChart(songId: String): ParsedChart? {
        val spec = specs.firstOrNull { it.id == songId } ?: return null
        return ChartParser.parse(spec.chartText)
    }

    data class SynthesizedStems(
        val backingPcm: ShortArray,
        val guitarPcm: ShortArray,
        val sampleRate: Int
    )

    fun synthesizeStems(songId: String): SynthesizedStems? {
        val spec = specs.firstOrNull { it.id == songId } ?: return null
        val chart = ChartParser.parse(spec.chartText)
        val totalSamples = ((chart.durationSec + 1.0) * SAMPLE_RATE).toInt().coerceAtLeast(SAMPLE_RATE * 10)
        val backing = FloatArray(totalSamples)
        val guitar = FloatArray(totalSamples)
        val rng = Random(spec.id.hashCode())

        val scaleOffsets = when (spec.style) {
            "synth" -> intArrayOf(0, 3, 5, 7, 10, 12, 15, 17) // Minor pentatonic + octave
            "rock" -> intArrayOf(0, 2, 3, 5, 7, 10, 12, 14)  // Aeolian rock
            else -> intArrayOf(0, 1, 3, 5, 7, 8, 10, 12)     // Phrygian metal feel
        }

        // 1. Drums & Bass driven by the exact beat lines in tempoMap
        val beatLines = chart.beatLines
        var beatIdx = 0
        for (beat in beatLines) {
            if (beat.timeSec < 0.0 || beat.timeSec > chart.durationSec - 1.5) continue
            val samplePos = (beat.timeSec * SAMPLE_RATE).toInt()
            if (samplePos >= totalSamples) break

            val isBarStart = beat.isMeasure
            val beatInBar = beatIdx % 4

            // Kick on 1 & 3 (and extra on metal)
            if (beatInBar == 0 || beatInBar == 2 || (spec.style == "metal" && beatInBar == 1)) {
                mixKick(backing, samplePos, if (isBarStart) 0.55f else 0.44f)
            }
            // Snare on 2 & 4
            if (beatInBar == 1 || beatInBar == 3) {
                mixSnare(backing, samplePos, 0.34f, rng)
            }
            // Hi-hat on beats + off-beat 8th note
            mixHiHat(backing, samplePos, 0.12f, rng)
            val nextBeatTime = beatLines.getOrNull(beatIdx + 1)?.timeSec ?: (beat.timeSec + 0.5)
            val halfBeatPos = ((beat.timeSec + (nextBeatTime - beat.timeSec) * 0.5) * SAMPLE_RATE).toInt()
            if (halfBeatPos in 0 until totalSamples) {
                mixHiHat(backing, halfBeatPos, if (spec.style == "synth") 0.14f else 0.09f, rng)
                if (spec.style == "metal" && beatInBar == 3) {
                    mixKick(backing, halfBeatPos, 0.36f)
                }
            }

            // Driving bass note following chord progression per bar
            val barIndex = beatIdx / 4
            val rootShift = when (barIndex % 4) {
                0 -> 0
                1 -> -4 // VI
                2 -> -2 // VII
                else -> if (spec.style == "metal") 1 else 3 // III / II
            }
            val bassFreq = midiToFreq(spec.baseMidiRoot - 24 + rootShift)
            val noteLenSec = (nextBeatTime - beat.timeSec).coerceIn(0.15, 0.65)
            mixBass(backing, samplePos, bassFreq, noteLenSec * 0.88, 0.32f)
            if (halfBeatPos in 0 until totalSamples && spec.style != "synth") {
                mixBass(backing, halfBeatPos, bassFreq * if (beatInBar == 3) 1.122f else 1.0f, noteLenSec * 0.42, 0.24f)
            } else if (halfBeatPos in 0 until totalSamples) {
                mixBass(backing, halfBeatPos, bassFreq * 2.0f, noteLenSec * 0.38, 0.16f)
            }

            beatIdx++
        }

        // 2. Lead Guitar stem directly from the Expert track notes (so every note heard is a note played!)
        val leadTrack: List<ChartNote> = chart.tracks[Difficulty.EXPERT]
            ?: chart.tracks[Difficulty.HARD]
            ?: chart.tracks[Difficulty.MEDIUM]
            ?: emptyList()

        for (note in leadTrack) {
            val startSample = (note.timeSec * SAMPLE_RATE).toInt()
            if (startSample !in 0 until totalSamples) continue
            val sustainSec = if (note.durationSec > 0.05) note.durationSec else 0.22
            val barIndex = (note.tick / (chart.resolution * 4)).toInt()
            val barShift = when (barIndex % 4) {
                0 -> 0
                1 -> -2
                2 -> -1
                else -> 1
            }

            if (note.isOpen) {
                val freq = midiToFreq(spec.baseMidiRoot - 12 + barShift)
                mixGuitarTone(guitar, startSample, freq, sustainSec.coerceAtLeast(0.24), 0.36f, drive = 4.2f)
                mixGuitarTone(guitar, startSample, freq * 1.498f, sustainSec.coerceAtLeast(0.24), 0.22f, drive = 3.8f)
            } else {
                var activeCount = 0
                for (lane in 0..4) {
                    if (note.hasLane(lane)) activeCount++
                }
                val gainPerNote = (0.34f / activeCount.coerceAtLeast(1))
                for (lane in 0..4) {
                    if (!note.hasLane(lane)) continue
                    val degree = (lane + (if (barIndex % 8 >= 4) 1 else 0)).coerceIn(0, scaleOffsets.lastIndex)
                    val midi = spec.baseMidiRoot + scaleOffsets[degree] + (if (spec.style == "synth" && lane >= 3) 0 else 0)
                    val freq = midiToFreq(midi)
                    val dur = if (note.laneDurationsSec[lane] > 0.05f) {
                        note.laneDurationsSec[lane].toDouble()
                    } else {
                        sustainSec
                    }
                    mixGuitarTone(
                        buffer = guitar,
                        startSample = startSample,
                        freq = freq,
                        durationSec = dur.coerceIn(0.14, 1.8),
                        gain = gainPerNote,
                        drive = if (spec.style == "metal") 4.6f else 3.2f
                    )
                    if (activeCount > 1) {
                        mixGuitarTone(guitar, startSample, freq * 1.498f, dur.coerceIn(0.14, 1.6), gainPerNote * 0.45f, drive = 3.2f)
                    }
                }
            }
        }

        val backingOut = ShortArray(totalSamples) { i ->
            (tanh(backing[i] * 1.1f) * 28000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        val guitarOut = ShortArray(totalSamples) { i ->
            (tanh(guitar[i] * 1.15f) * 26000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return SynthesizedStems(backingOut, guitarOut, SAMPLE_RATE)
    }

    private fun midiToFreq(midi: Int): Float =
        (440.0 * Math.pow(2.0, (midi - 69) / 12.0)).toFloat()

    private fun mixKick(buf: FloatArray, start: Int, gain: Float) {
        val len = (SAMPLE_RATE * 0.22).toInt()
        var phase = 0.0
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 48.0 + 115.0 * exp(-t * 24.0)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = exp(-t * 14.0).toFloat()
            buf[idx] += (sin(phase).toFloat() * env * gain)
        }
    }

    private fun mixSnare(buf: FloatArray, start: Int, gain: Float, rng: Random) {
        val len = (SAMPLE_RATE * 0.16).toInt()
        var phase = 0.0
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val envNoise = exp(-t * 22.0).toFloat()
            val envBody = exp(-t * 32.0).toFloat()
            phase += 2.0 * PI * 185.0 / SAMPLE_RATE
            val noise = (rng.nextFloat() * 2f - 1f) * envNoise * 0.65f
            val body = sin(phase).toFloat() * envBody * 0.55f
            buf[idx] += (noise + body) * gain
        }
    }

    private fun mixHiHat(buf: FloatArray, start: Int, gain: Float, rng: Random) {
        val len = (SAMPLE_RATE * 0.055).toInt()
        var last = 0f
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 58.0).toFloat()
            val white = rng.nextFloat() * 2f - 1f
            val hp = white - last * 0.85f
            last = white
            buf[idx] += hp * env * gain
        }
    }

    private fun mixBass(buf: FloatArray, start: Int, freq: Float, durSec: Double, gain: Float) {
        val len = (durSec * SAMPLE_RATE).toInt()
        var phase = 0.0
        for (i in 0 until len) {
            val idx = start + i
            if (idx >= buf.size) break
            val t = i.toDouble() / SAMPLE_RATE
            phase += freq / SAMPLE_RATE
            val saw = ((phase - phase.toInt()) * 2.0 - 1.0).toFloat()
            val sub = sin(2.0 * PI * phase).toFloat()
            val atk = (i / (SAMPLE_RATE * 0.008)).coerceAtMost(1.0).toFloat()
            val rel = ((len - i) / (SAMPLE_RATE * 0.035)).coerceIn(0.0, 1.0).toFloat()
            val env = atk * rel * exp(-t * 1.8).toFloat()
            buf[idx] += (sub * 0.65f + saw * 0.35f) * env * gain
        }
    }

    private fun mixGuitarTone(
        buffer: FloatArray,
        startSample: Int,
        freq: Float,
        durationSec: Double,
        gain: Float,
        drive: Float
    ) {
        val len = (durationSec * SAMPLE_RATE).toInt()
        var phase = 0.0
        for (i in 0 until len) {
            val idx = startSample + i
            if (idx >= buffer.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val vib = if (t > 0.14) 1.0 + 0.004 * sin(2.0 * PI * 5.2 * t) else 1.0
            phase += (freq * vib) / SAMPLE_RATE
            val f = phase - phase.toInt()
            val saw = (f * 2.0 - 1.0).toFloat()
            val sq = if (f < 0.38) 1f else -1f
            val raw = saw * 0.58f + sq * 0.42f
            val dist = tanh(raw * drive)
            val atk = (i / (SAMPLE_RATE * 0.005)).coerceAtMost(1.0).toFloat()
            val rel = ((len - i) / (SAMPLE_RATE * 0.045)).coerceIn(0.0, 1.0).toFloat()
            val decay = (0.45f + 0.55f * exp(-t * 2.4).toFloat())
            buffer[idx] += dist * atk * rel * decay * gain
        }
    }

    // --- Hand-crafted .chart generators parsed by ChartParser ---

    private fun buildVoltajeNocturno(): BuiltInSpec {
        val sb = StringBuilder()
        sb.appendLine("[Song]")
        sb.appendLine("{")
        sb.appendLine("  Name = \"Voltaje Nocturno\"")
        sb.appendLine("  Artist = \"Los Arcos Eléctricos\"")
        sb.appendLine("  Charter = \"FretPulse Studio\"")
        sb.appendLine("  Offset = 0")
        sb.appendLine("  Resolution = 192")
        sb.appendLine("}")
        sb.appendLine("[SyncTrack]")
        sb.appendLine("{")
        sb.appendLine("  0 = TS 4")
        sb.appendLine("  0 = B 118000")
        sb.appendLine("  15360 = B 124000")
        sb.appendLine("}")
        sb.appendLine("[Events]")
        sb.appendLine("{")
        sb.appendLine("  1536 = E \"section Intro\"")
        sb.appendLine("  4608 = E \"section Verso 1\"")
        sb.appendLine("  9216 = E \"section Estribillo\"")
        sb.appendLine("  15360 = E \"section Puente\"")
        sb.appendLine("  19968 = E \"section Final\"")
        sb.appendLine("}")

        // Build all 4 difficulties (total 28 bars = 21504 ticks @ 118->124 BPM ≈ 43 sec)
        val res = 192
        val startTick = res * 8 // 2-bar count-in
        val expert = mutableListOf<String>()
        val hard = mutableListOf<String>()
        val medium = mutableListOf<String>()
        val easy = mutableListOf<String>()

        // Star power phrases
        val spBars = listOf(8, 16, 22)
        spBars.forEach { b ->
            val t = startTick + b * res * 4
            val s = "  $t = S 2 ${res * 8}"
            expert.add(s); hard.add(s); medium.add(s); easy.add(s)
        }

        val melodyPattern = intArrayOf(0, 2, 3, 2, 4, 3, 2, 1)
        for (bar in 0 until 24) {
            val base = startTick + bar * res * 4
            val isChorus = bar in 8..15 || bar >= 20
            val isBridge = bar in 16..19

            when {
                isBridge -> {
                    // Big open note + sustain chords
                    expert.add("  $base = N 7 192")
                    hard.add("  $base = N 7 192")
                    medium.add("  $base = N 0 384")
                    easy.add("  $base = N 0 384")

                    expert.add("  ${base + 384} = N 0 300")
                    expert.add("  ${base + 384} = N 2 300")
                    hard.add("  ${base + 384} = N 0 300")
                    hard.add("  ${base + 384} = N 2 300")
                    medium.add("  ${base + 384} = N 2 300")
                    easy.add("  ${base + 384} = N 1 300")
                }
                isChorus -> {
                    // Chords + HOPO run
                    expert.add("  $base = N 0 192")
                    expert.add("  $base = N 2 192")
                    hard.add("  $base = N 0 192")
                    hard.add("  $base = N 2 192")
                    medium.add("  $base = N 0 192")
                    easy.add("  $base = N 0 192")

                    val frets = listOf(1, 2, 3, 4, 3, 2)
                    frets.forEachIndexed { idx, f ->
                        val t = base + 256 + idx * 64 // fast natural HOPO
                        expert.add("  $t = N $f 0")
                        if (bar % 2 == 1) expert.add("  $t = N 6 0") // Tap notes in second chorus bar
                    }
                    hard.add("  ${base + 288} = N 2 0")
                    hard.add("  ${base + 384} = N 3 0")
                    hard.add("  ${base + 480} = N 2 0")
                    hard.add("  ${base + 576} = N 1 180")
                    medium.add("  ${base + 384} = N 2 0")
                    medium.add("  ${base + 576} = N 3 180")
                    easy.add("  ${base + 384} = N 1 0")
                    easy.add("  ${base + 576} = N 2 0")
                }
                else -> {
                    for (step in 0 until 4) {
                        val t = base + step * res
                        val f = melodyPattern[(bar * 2 + step) % melodyPattern.size]
                        val sustain = if (step == 3) 260 else 0
                        expert.add("  $t = N $f $sustain")
                        if (step % 2 == 0) {
                            expert.add("  ${t + 96} = N ${(f + 1) % 5} 0")
                        }
                        hard.add("  $t = N ${f.coerceAtMost(3)} $sustain")
                        if (step == 0 || step == 2) {
                            medium.add("  $t = N ${f.coerceAtMost(3)} $sustain")
                            easy.add("  $t = N ${f.coerceAtMost(2)} $sustain")
                        }
                    }
                }
            }
        }

        appendDiffSection(sb, "ExpertSingle", expert)
        appendDiffSection(sb, "HardSingle", hard)
        appendDiffSection(sb, "MediumSingle", medium)
        appendDiffSection(sb, "EasySingle", easy)

        return BuiltInSpec(
            id = "builtin_voltaje_nocturno",
            name = "Voltaje Nocturno",
            artist = "Los Arcos Eléctricos",
            charter = "FretPulse Studio",
            coverResId = R.drawable.img_cover_neon_riff_1798689823499,
            bpmPrimary = 118,
            baseMidiRoot = 64,
            style = "synth",
            chartText = sb.toString()
        )
    }

    private fun buildSobrecarga(): BuiltInSpec {
        val sb = StringBuilder()
        sb.appendLine("[Song]")
        sb.appendLine("{")
        sb.appendLine("  Name = \"Sobrecarga\"")
        sb.appendLine("  Artist = \"Circuito Cero\"")
        sb.appendLine("  Charter = \"FretPulse Studio\"")
        sb.appendLine("  Offset = 0")
        sb.appendLine("  Resolution = 192")
        sb.appendLine("}")
        sb.appendLine("[SyncTrack]")
        sb.appendLine("{")
        sb.appendLine("  0 = TS 4")
        sb.appendLine("  0 = B 138000")
        sb.appendLine("  13824 = B 146000")
        sb.appendLine("}")
        sb.appendLine("[Events]")
        sb.appendLine("{")
        sb.appendLine("  1536 = E \"section Riff Principal\"")
        sb.appendLine("  7680 = E \"section Pre-Coro\"")
        sb.appendLine("  13824 = E \"section Sobrecarga\"")
        sb.appendLine("  19968 = E \"section Outro\"")
        sb.appendLine("}")

        val res = 192
        val startTick = res * 8
        val expert = mutableListOf<String>()
        val hard = mutableListOf<String>()
        val medium = mutableListOf<String>()
        val easy = mutableListOf<String>()

        listOf(4, 12, 20).forEach { b ->
            val t = startTick + b * res * 4
            val s = "  $t = S 2 ${res * 8}"
            expert.add(s); hard.add(s); medium.add(s); easy.add(s)
        }

        for (bar in 0 until 26) {
            val base = startTick + bar * res * 4
            val openRiff = bar % 4 == 0
            val powerChord = bar % 4 == 3
            val isFast = bar in 14..21

            if (openRiff) {
                expert.add("  $base = N 7 0")
                expert.add("  ${base + 96} = N 0 0")
                expert.add("  ${base + 192} = N 7 0")
                expert.add("  ${base + 288} = N 2 0")
                expert.add("  ${base + 384} = N 3 220")
                expert.add("  ${base + 672} = N 4 0")

                hard.add("  $base = N 7 0")
                hard.add("  ${base + 192} = N 0 0")
                hard.add("  ${base + 384} = N 2 220")
                hard.add("  ${base + 672} = N 3 0")

                medium.add("  $base = N 0 0")
                medium.add("  ${base + 384} = N 2 220")
                easy.add("  $base = N 0 180")
                easy.add("  ${base + 384} = N 1 180")
            } else if (powerChord) {
                // Big chords
                val pairs = listOf(0 to 2, 1 to 3, 2 to 4)
                pairs.forEachIndexed { i, (a, b) ->
                    val t = base + i * 256
                    val dur = if (i == 2) 192 else 120
                    expert.add("  $t = N $a $dur")
                    expert.add("  $t = N $b $dur")
                    hard.add("  $t = N ${a.coerceAtMost(2)} $dur")
                    hard.add("  $t = N ${b.coerceAtMost(3)} $dur")
                    if (i != 1) {
                        medium.add("  $t = N ${a.coerceAtMost(2)} $dur")
                        easy.add("  $t = N ${i.coerceAtMost(2)} $dur")
                    }
                }
            } else {
                val count = if (isFast) 12 else 8
                val stepTicks = (res * 4) / count
                for (i in 0 until count) {
                    val t = base + i * stepTicks
                    val lane = when ((i + bar) % 6) {
                        0 -> 0; 1 -> 1; 2 -> 2; 3 -> 3; 4 -> 4; else -> 2
                    }
                    expert.add("  $t = N $lane 0")
                    if (isFast && i % 3 == 2) expert.add("  $t = N 6 0") // Tap notes
                    if (i % 2 == 0) {
                        hard.add("  $t = N ${lane.coerceAtMost(3)} 0")
                    }
                    if (i % 3 == 0) {
                        medium.add("  $t = N ${lane.coerceAtMost(3)} 0")
                    }
                    if (i % 4 == 0) {
                        easy.add("  $t = N ${lane.coerceAtMost(2)} 0")
                    }
                }
            }
        }

        appendDiffSection(sb, "ExpertSingle", expert)
        appendDiffSection(sb, "HardSingle", hard)
        appendDiffSection(sb, "MediumSingle", medium)
        appendDiffSection(sb, "EasySingle", easy)

        return BuiltInSpec(
            id = "builtin_sobrecarga",
            name = "Sobrecarga",
            artist = "Circuito Cero",
            charter = "FretPulse Studio",
            coverResId = R.drawable.img_cover_overdrive_1798689824251,
            bpmPrimary = 138,
            baseMidiRoot = 62,
            style = "rock",
            chartText = sb.toString()
        )
    }

    private fun buildBrasasDelSolo(): BuiltInSpec {
        val sb = StringBuilder()
        sb.appendLine("[Song]")
        sb.appendLine("{")
        sb.appendLine("  Name = \"Brasas del Solo\"")
        sb.appendLine("  Artist = \"Válvula Roja\"")
        sb.appendLine("  Charter = \"FretPulse Studio\"")
        sb.appendLine("  Offset = 0")
        sb.appendLine("  Resolution = 192")
        sb.appendLine("}")
        sb.appendLine("[SyncTrack]")
        sb.appendLine("{")
        sb.appendLine("  0 = TS 4")
        sb.appendLine("  0 = B 160000")
        sb.appendLine("  9216 = B 172000")
        sb.appendLine("  16896 = B 160000")
        sb.appendLine("}")
        sb.appendLine("[Events]")
        sb.appendLine("{")
        sb.appendLine("  1536 = E \"section Introducción\"")
        sb.appendLine("  4608 = E \"section Riff Doble Bombo\"")
        sb.appendLine("  9216 = E \"section Solo Ígneo\"")
        sb.appendLine("  16896 = E \"section Descenso Final\"")
        sb.appendLine("}")

        val res = 192
        val startTick = res * 8
        val expert = mutableListOf<String>()
        val hard = mutableListOf<String>()
        val medium = mutableListOf<String>()
        val easy = mutableListOf<String>()

        listOf(5, 11, 17).forEach { b ->
            val t = startTick + b * res * 4
            val s = "  $t = S 2 ${res * 8}"
            expert.add(s); hard.add(s); medium.add(s); easy.add(s)
        }

        for (bar in 0 until 24) {
            val base = startTick + bar * res * 4
            val isSolo = bar in 10..17

            if (isSolo) {
                // Fast shred taps & zig-zags
                val shred = intArrayOf(0, 2, 4, 2, 1, 3, 4, 3, 2, 1, 0, 2, 3, 4, 3, 1)
                for (i in shred.indices) {
                    val t = base + i * 48
                    expert.add("  $t = N ${shred[i]} 0")
                    if (bar % 2 == 0) expert.add("  $t = N 6 0")
                    if (i % 2 == 0) hard.add("  $t = N ${shred[i].coerceAtMost(3)} 0")
                    if (i % 4 == 0) medium.add("  $t = N ${shred[i].coerceAtMost(3)} 0")
                    if (i % 8 == 0) easy.add("  $t = N ${shred[i].coerceAtMost(2)} 0")
                }
            } else {
                // Galloping metal open notes + heavy chords
                for (i in 0 until 8) {
                    val t = base + i * 96
                    when (i) {
                        0 -> {
                            expert.add("  $t = N 7 0")
                            hard.add("  $t = N 7 0")
                            medium.add("  $t = N 0 0")
                            easy.add("  $t = N 0 0")
                        }
                        3, 7 -> {
                            val a = (bar + i) % 3
                            expert.add("  $t = N $a 140")
                            expert.add("  $t = N ${a + 2} 140")
                            hard.add("  $t = N $a 140")
                            hard.add("  $t = N ${a + 1} 140")
                            if (i == 3) {
                                medium.add("  $t = N $a 140")
                                easy.add("  $t = N ${(bar) % 3} 140")
                            }
                        }
                        else -> {
                            expert.add("  $t = N ${(i + bar) % 5} 0")
                            if (i % 2 == 0) hard.add("  $t = N ${(i + bar) % 4} 0")
                        }
                    }
                }
            }
        }

        appendDiffSection(sb, "ExpertSingle", expert)
        appendDiffSection(sb, "HardSingle", hard)
        appendDiffSection(sb, "MediumSingle", medium)
        appendDiffSection(sb, "EasySingle", easy)

        return BuiltInSpec(
            id = "builtin_brasas_del_solo",
            name = "Brasas del Solo",
            artist = "Válvula Roja",
            charter = "FretPulse Studio",
            coverResId = R.drawable.img_cover_ember_solo_1798689823858,
            bpmPrimary = 160,
            baseMidiRoot = 60,
            style = "metal",
            chartText = sb.toString()
        )
    }

    private fun appendDiffSection(sb: StringBuilder, name: String, lines: List<String>) {
        sb.appendLine("[$name]")
        sb.appendLine("{")
        lines.forEach { sb.appendLine(it) }
        sb.appendLine("}")
    }
}
