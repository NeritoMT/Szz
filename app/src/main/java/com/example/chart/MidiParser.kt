package com.example.chart

import com.example.model.ChartFormat
import com.example.model.ChartNote
import com.example.model.Difficulty
import com.example.model.NoteType
import com.example.model.ParsedChart
import com.example.model.SectionEvent
import com.example.model.StarPowerPhrase
import com.example.model.TempoEvent
import com.example.model.TempoMap
import com.example.model.TimeSigEvent
import kotlin.math.max

/**
 * Pure Kotlin Standard MIDI File (SMF Type 0/1) parser for Clone Hero .mid charts.
 * Supports PART GUITAR, Easy(60)/Medium(72)/Hard(84)/Expert(96), forced HOPO (+5),
 * forced strum (+6), star power (116), Phase Shift open/tap SysEx, and multi-tempo maps.
 */
object MidiParser {

    private data class MidiNoteSpan(
        val pitch: Int,
        val startTick: Long,
        val endTick: Long
    )

    private data class RawSpan(
        val startTick: Long,
        val endTick: Long
    )

    private data class MidiTrackData(
        var name: String = "",
        val notes: MutableList<MidiNoteSpan> = mutableListOf(),
        val tempos: MutableList<TempoEvent> = mutableListOf(),
        val timeSigs: MutableList<TimeSigEvent> = mutableListOf(),
        val sections: MutableList<Pair<Long, String>> = mutableListOf(),
        val openSpansByDiff: MutableMap<Int, MutableList<RawSpan>> = mutableMapOf(),
        val tapSpans: MutableList<RawSpan> = mutableListOf()
    )

    private class ByteReader(val data: ByteArray, var pos: Int = 0, val end: Int = data.size) {
        fun remaining(): Int = end - pos
        fun readU8(): Int {
            if (pos >= end) return 0
            return data[pos++].toInt() and 0xFF
        }
        fun peekU8(): Int {
            if (pos >= end) return 0
            return data[pos].toInt() and 0xFF
        }
        fun readU16(): Int = (readU8() shl 8) or readU8()
        fun readU32(): Long {
            val b0 = readU8().toLong()
            val b1 = readU8().toLong()
            val b2 = readU8().toLong()
            val b3 = readU8().toLong()
            return (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
        }
        fun readAscii(len: Int): String {
            val safeLen = len.coerceIn(0, remaining())
            val s = String(data, pos, safeLen, Charsets.ISO_8859_1)
            pos += safeLen
            return s
        }
        fun readBytes(len: Int): ByteArray {
            val safeLen = len.coerceIn(0, remaining())
            val out = data.copyOfRange(pos, pos + safeLen)
            pos += safeLen
            return out
        }
        fun readVlq(): Long {
            var value = 0L
            for (i in 0 until 4) {
                val b = readU8()
                value = (value shl 7) or (b and 0x7F).toLong()
                if ((b and 0x80) == 0) break
            }
            return value
        }
    }

    fun parse(bytes: ByteArray): ParsedChart {
        val reader = ByteReader(bytes)
        val headerId = reader.readAscii(4)
        require(headerId == "MThd") { "Archivo MIDI inválido (falta MThd)." }
        val headerLen = reader.readU32().toInt()
        reader.readU16() // format 0 or 1
        val numTracks = reader.readU16()
        val division = reader.readU16()
        val ticksPerQuarter = if ((division and 0x8000) == 0 && division > 0) division else 480
        if (headerLen > 6) reader.pos += (headerLen - 6).coerceAtLeast(0)

        val tracksData = mutableListOf<MidiTrackData>()
        repeat(numTracks) {
            if (reader.remaining() < 8) return@repeat
            val chunkId = reader.readAscii(4)
            val chunkLen = reader.readU32().toInt().coerceIn(0, reader.remaining())
            val chunkEnd = reader.pos + chunkLen
            if (chunkId == "MTrk") {
                tracksData.add(parseTrack(ByteReader(bytes, reader.pos, chunkEnd)))
            }
            reader.pos = chunkEnd
        }

        val allTempos = tracksData.flatMap { it.tempos }
        val allTimeSigs = tracksData.flatMap { it.timeSigs }
        val tempoMap = TempoMap(ticksPerQuarter, allTempos, allTimeSigs)

        val guitarTrack = tracksData.firstOrNull { it.name.trim().equals("PART GUITAR", ignoreCase = true) }
            ?: tracksData.firstOrNull { it.name.contains("GUITAR", ignoreCase = true) && it.notes.isNotEmpty() }
            ?: tracksData.firstOrNull { it.notes.isNotEmpty() }

        val sections = tracksData.flatMap { it.sections }.mapNotNull { (tick, raw) ->
            val trimmed = raw.trim()
            val name = when {
                trimmed.startsWith("[section ", ignoreCase = true) && trimmed.endsWith("]") ->
                    trimmed.substring(9, trimmed.length - 1).trim()
                trimmed.startsWith("[prc_", ignoreCase = true) && trimmed.endsWith("]") ->
                    trimmed.substring(5, trimmed.length - 1).replace('_', ' ').trim()
                else -> null
            }
            if (!name.isNullOrEmpty()) SectionEvent(tick, tempoMap.tickToSeconds(tick), name) else null
        }.sortedBy { it.tick }

        val difficultyTracks = mutableMapOf<Difficulty, List<ChartNote>>()
        val spPhrases = mutableListOf<StarPowerPhrase>()
        var lastNoteSec = 0.0

        if (guitarTrack != null) {
            // Star power phrase note = 116
            guitarTrack.notes.filter { it.pitch == 116 }.forEach { span ->
                spPhrases.add(
                    StarPowerPhrase(
                        startTick = span.startTick,
                        endTick = max(span.startTick + 1L, span.endTick),
                        startSec = tempoMap.tickToSeconds(span.startTick),
                        endSec = tempoMap.tickToSeconds(max(span.startTick + 1L, span.endTick))
                    )
                )
            }
            val sortedSp = spPhrases.sortedBy { it.startTick }

            for (diff in Difficulty.entries) {
                val base = diff.midiBase
                val diffIdx = diff.ordinal
                val fretNotes = guitarTrack.notes.filter { it.pitch in base..(base + 4) }
                if (fretNotes.isEmpty()) continue

                val forceHopoSpans = guitarTrack.notes.filter { it.pitch == base + 5 }
                val forceStrumSpans = guitarTrack.notes.filter { it.pitch == base + 6 }
                val openSpans = guitarTrack.openSpansByDiff[diffIdx].orEmpty() +
                    guitarTrack.openSpansByDiff[0xFF].orEmpty()
                val tapSpans = guitarTrack.tapSpans

                val grouped = buildDifficultyNotes(
                    fretNotes = fretNotes,
                    basePitch = base,
                    forceHopoSpans = forceHopoSpans,
                    forceStrumSpans = forceStrumSpans,
                    openSpans = openSpans,
                    tapSpans = tapSpans,
                    spPhrases = sortedSp,
                    tempoMap = tempoMap,
                    resolution = ticksPerQuarter
                )

                if (grouped.isNotEmpty()) {
                    difficultyTracks[diff] = grouped
                    val endSec = grouped.maxOf { it.timeSec + it.durationSec }
                    if (endSec > lastNoteSec) lastNoteSec = endSec
                }
            }
        }

        val durationSec = max(10.0, lastNoteSec + 3.0)
        return ParsedChart(
            name = null,
            artist = null,
            charter = null,
            resolution = ticksPerQuarter,
            offsetSec = 0.0,
            format = ChartFormat.MID,
            tempoMap = tempoMap,
            beatLines = tempoMap.buildBeatLines(durationSec),
            sections = sections,
            starPowerPhrases = spPhrases.sortedBy { it.startTick },
            tracks = difficultyTracks,
            durationSec = durationSec
        )
    }

    private fun parseTrack(r: ByteReader): MidiTrackData {
        val track = MidiTrackData()
        var tick = 0L
        var runningStatus = 0
        val activeNotes = mutableMapOf<Int, MutableList<Long>>() // key = (ch shl 8) or pitch
        val activeOpen = mutableMapOf<Int, Long>()
        var activeTapStart: Long? = null

        while (r.remaining() > 0) {
            tick += r.readVlq()
            if (r.remaining() <= 0) break

            val first = r.peekU8()
            val status: Int
            if ((first and 0x80) != 0) {
                status = r.readU8()
                if (status < 0xF0) runningStatus = status
            } else {
                status = runningStatus
            }

            when {
                status == 0xFF -> {
                    val metaType = r.readU8()
                    val len = r.readVlq().toInt().coerceIn(0, r.remaining())
                    val payload = r.readBytes(len)
                    when (metaType) {
                        0x01 -> {
                            val text = String(payload, Charsets.UTF_8)
                            track.sections.add(tick to text)
                        }
                        0x03 -> {
                            track.name = String(payload, Charsets.UTF_8).trim()
                        }
                        0x51 -> if (payload.size >= 3) {
                            val usPerQuarter = ((payload[0].toInt() and 0xFF) shl 16) or
                                ((payload[1].toInt() and 0xFF) shl 8) or
                                (payload[2].toInt() and 0xFF)
                            if (usPerQuarter > 0) {
                                track.tempos.add(TempoEvent(tick, 60_000_000.0 / usPerQuarter))
                            }
                        }
                        0x58 -> if (payload.size >= 2) {
                            val num = payload[0].toInt() and 0xFF
                            val denomPow = payload[1].toInt() and 0xFF
                            val denom = 1 shl denomPow.coerceIn(0, 6)
                            track.timeSigs.add(TimeSigEvent(tick, max(1, num), max(1, denom)))
                        }
                        0x2F -> break
                    }
                }
                status == 0xF0 || status == 0xF7 -> {
                    val len = r.readVlq().toInt().coerceIn(0, r.remaining())
                    val payload = r.readBytes(len)
                    // Phase Shift / Clone Hero SysEx: "PS\0\0<diff><type><value>\xF7"
                    if (payload.size >= 7 &&
                        payload[0] == 0x50.toByte() &&
                        payload[1] == 0x53.toByte() &&
                        payload[2] == 0x00.toByte() &&
                        payload[3] == 0x00.toByte()
                    ) {
                        val diffByte = payload[4].toInt() and 0xFF
                        val syxType = payload[5].toInt() and 0xFF
                        val syxVal = payload[6].toInt() and 0xFF
                        if (syxType == 1) {
                            // Open note modifier
                            if (syxVal == 1) {
                                activeOpen[diffByte] = tick
                            } else {
                                val start = activeOpen.remove(diffByte)
                                if (start != null) {
                                    track.openSpansByDiff
                                        .getOrPut(diffByte) { mutableListOf() }
                                        .add(RawSpan(start, tick))
                                }
                            }
                        } else if (syxType == 4) {
                            // Tap note modifier
                            if (syxVal == 1) {
                                activeTapStart = tick
                            } else {
                                val start = activeTapStart
                                activeTapStart = null
                                if (start != null) {
                                    track.tapSpans.add(RawSpan(start, tick))
                                }
                            }
                        }
                    }
                }
                else -> {
                    val msgType = status and 0xF0
                    val channel = status and 0x0F
                    when (msgType) {
                        0x80 -> { // Note Off
                            val pitch = r.readU8()
                            r.readU8() // velocity
                            val key = (channel shl 8) or pitch
                            val starts = activeNotes[key]
                            if (!starts.isNullOrEmpty()) {
                                val startTick = starts.removeAt(0)
                                track.notes.add(MidiNoteSpan(pitch, startTick, max(startTick, tick)))
                            }
                        }
                        0x90 -> { // Note On (velocity 0 = Note Off)
                            val pitch = r.readU8()
                            val vel = r.readU8()
                            val key = (channel shl 8) or pitch
                            if (vel > 0) {
                                activeNotes.getOrPut(key) { mutableListOf() }.add(tick)
                            } else {
                                val starts = activeNotes[key]
                                if (!starts.isNullOrEmpty()) {
                                    val startTick = starts.removeAt(0)
                                    track.notes.add(MidiNoteSpan(pitch, startTick, max(startTick, tick)))
                                }
                            }
                        }
                        0xA0, 0xB0, 0xE0 -> {
                            r.readU8()
                            r.readU8()
                        }
                        0xC0, 0xD0 -> {
                            r.readU8()
                        }
                    }
                }
            }
        }
        return track
    }

    private fun isCovered(tick: Long, spans: List<MidiNoteSpan>): Boolean =
        spans.any { tick >= it.startTick && tick < it.endTick }

    private fun isCoveredRaw(tick: Long, spans: List<RawSpan>): Boolean =
        spans.any { tick >= it.startTick && tick < it.endTick }

    private fun buildDifficultyNotes(
        fretNotes: List<MidiNoteSpan>,
        basePitch: Int,
        forceHopoSpans: List<MidiNoteSpan>,
        forceStrumSpans: List<MidiNoteSpan>,
        openSpans: List<RawSpan>,
        tapSpans: List<RawSpan>,
        spPhrases: List<StarPowerPhrase>,
        tempoMap: TempoMap,
        resolution: Int
    ): List<ChartNote> {
        val byTick = fretNotes.groupBy { it.startTick }.toSortedMap()
        // Clone Hero MIDI HOPO threshold: ~1/12 note (resolution/3 + small tolerance)
        val hopoThresholdTicks = max(1L, (resolution.toLong() / 3L) + 1L)
        // Minimum sustain length in ticks for visual tail (1/12 note)
        val minSustainTicks = max(1L, resolution.toLong() / 3L)

        val result = mutableListOf<ChartNote>()
        var prevTick: Long? = null
        var prevMask: Int? = null
        var prevIsOpen = false
        var id = 0

        for ((tick, spans) in byTick) {
            val isOpen = isCoveredRaw(tick, openSpans)
            var laneMask = 0
            val laneDurationsTicks = LongArray(5)
            var maxDurTicks = 0L

            if (isOpen) {
                for (s in spans) {
                    val d = (s.endTick - s.startTick).coerceAtLeast(0L)
                    if (d > maxDurTicks) maxDurTicks = d
                }
            } else {
                for (s in spans) {
                    val lane = (s.pitch - basePitch).coerceIn(0, 4)
                    laneMask = laneMask or (1 shl lane)
                    val d = (s.endTick - s.startTick).coerceAtLeast(0L)
                    if (d > laneDurationsTicks[lane]) laneDurationsTicks[lane] = d
                    if (d > maxDurTicks) maxDurTicks = d
                }
            }

            if (maxDurTicks < minSustainTicks) {
                maxDurTicks = 0L
                for (i in 0..4) laneDurationsTicks[i] = 0L
            }

            val isChord = !isOpen && Integer.bitCount(laneMask) > 1
            val isDifferent = if (prevMask == null) {
                false
            } else if (isOpen || prevIsOpen) {
                isOpen != prevIsOpen
            } else {
                laneMask != prevMask
            }
            val delta = if (prevTick != null) tick - prevTick else Long.MAX_VALUE
            val naturalHopo = !isChord && prevTick != null && isDifferent && delta <= hopoThresholdTicks

            val forcedHopo = isCovered(tick, forceHopoSpans)
            val forcedStrum = isCovered(tick, forceStrumSpans)
            val isTap = isCoveredRaw(tick, tapSpans)

            val type = when {
                isTap -> NoteType.TAP
                forcedStrum -> NoteType.STRUM
                forcedHopo -> NoteType.HOPO
                naturalHopo -> NoteType.HOPO
                else -> NoteType.STRUM
            }

            val timeSec = tempoMap.tickToSeconds(tick)
            val durSec = if (maxDurTicks > 0L) {
                (tempoMap.tickToSeconds(tick + maxDurTicks) - timeSec).coerceAtLeast(0.0)
            } else 0.0

            val laneDurationsSec = FloatArray(5) { lane ->
                val d = laneDurationsTicks[lane]
                if (d >= minSustainTicks) {
                    (tempoMap.tickToSeconds(tick + d) - timeSec).coerceAtLeast(0.0).toFloat()
                } else 0f
            }

            val spIndex = spPhrases.indexOfFirst { tick >= it.startTick && tick < it.endTick }
            result.add(
                ChartNote(
                    id = id++,
                    tick = tick,
                    timeSec = timeSec,
                    durationTicks = maxDurTicks,
                    durationSec = durSec,
                    laneMask = if (isOpen) 0 else laneMask,
                    laneDurationsSec = laneDurationsSec,
                    isOpen = isOpen,
                    type = type,
                    starPowerPhraseIndex = spIndex
                )
            )
            prevTick = tick
            prevMask = laneMask
            prevIsOpen = isOpen
        }

        val lastByPhrase = mutableMapOf<Int, Int>()
        result.forEachIndexed { idx, note ->
            if (note.starPowerPhraseIndex >= 0) {
                lastByPhrase[note.starPowerPhraseIndex] = idx
            }
        }
        return result.mapIndexed { idx, note ->
            if (note.starPowerPhraseIndex >= 0 && lastByPhrase[note.starPowerPhraseIndex] == idx) {
                note.copy(isStarPowerPhraseEnd = true)
            } else {
                note
            }
        }
    }
}
