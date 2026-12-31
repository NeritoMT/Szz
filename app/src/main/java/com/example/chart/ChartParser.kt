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

object ChartParser {

    private data class RawChartNote(
        val tick: Long,
        val fret: Int,
        val durationTicks: Long
    )

    fun parse(content: String): ParsedChart {
        val clean = content.removePrefix("\uFEFF")
        val sectionsMap = mutableMapOf<String, MutableList<String>>()
        var currentSection: String? = null

        for (rawLine in clean.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line == "{") continue
            if (line == "}") {
                currentSection = null
                continue
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                currentSection = line.substring(1, line.length - 1).trim()
                sectionsMap.getOrPut(currentSection) { mutableListOf() }
                continue
            }
            currentSection?.let { sec ->
                sectionsMap.getOrPut(sec) { mutableListOf() }.add(line)
            }
        }

        // Parse [Song]
        val songProps = mutableMapOf<String, String>()
        sectionsMap.entries.firstOrNull { it.key.equals("Song", ignoreCase = true) }?.value?.forEach { line ->
            val eqIdx = line.indexOf('=')
            if (eqIdx > 0) {
                val k = line.substring(0, eqIdx).trim().lowercase()
                var v = line.substring(eqIdx + 1).trim()
                if (v.length >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
                    v = v.substring(1, v.length - 1)
                }
                songProps[k] = v
            }
        }
        val resolution = songProps["resolution"]?.toIntOrNull()?.coerceAtLeast(1) ?: 192
        val offsetSec = songProps["offset"]?.toDoubleOrNull() ?: 0.0

        // Parse [SyncTrack]
        val tempoEvents = mutableListOf<TempoEvent>()
        val timeSigEvents = mutableListOf<TimeSigEvent>()
        sectionsMap.entries.firstOrNull { it.key.equals("SyncTrack", ignoreCase = true) }?.value?.forEach { line ->
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) return@forEach
            val tick = line.substring(0, eqIdx).trim().toLongOrNull() ?: return@forEach
            val rhs = line.substring(eqIdx + 1).trim().split(Regex("\\s+"))
            if (rhs.size < 2) return@forEach
            when (rhs[0]) {
                "B" -> {
                    val milliBpm = rhs[1].toLongOrNull() ?: return@forEach
                    if (milliBpm > 0L) {
                        tempoEvents.add(TempoEvent(tick = tick, bpm = milliBpm / 1000.0))
                    }
                }
                "TS" -> {
                    val num = rhs[1].toIntOrNull() ?: return@forEach
                    val denomPow = rhs.getOrNull(2)?.toIntOrNull() ?: 2
                    val denom = 1 shl denomPow.coerceIn(0, 6)
                    timeSigEvents.add(TimeSigEvent(tick = tick, numerator = max(1, num), denominator = max(1, denom)))
                }
            }
        }
        val tempoMap = TempoMap(resolution, tempoEvents, timeSigEvents)

        // Parse [Events]
        val sectionEvents = mutableListOf<SectionEvent>()
        sectionsMap.entries.firstOrNull { it.key.equals("Events", ignoreCase = true) }?.value?.forEach { line ->
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) return@forEach
            val tick = line.substring(0, eqIdx).trim().toLongOrNull() ?: return@forEach
            val rhs = line.substring(eqIdx + 1).trim()
            if (rhs.startsWith("E ")) {
                var eventText = rhs.substring(2).trim()
                if (eventText.length >= 2 && eventText.startsWith("\"") && eventText.endsWith("\"")) {
                    eventText = eventText.substring(1, eventText.length - 1)
                }
                if (eventText.startsWith("section ", ignoreCase = true)) {
                    val name = eventText.substring(8).trim()
                    if (name.isNotEmpty()) {
                        sectionEvents.add(
                            SectionEvent(
                                tick = tick,
                                timeSec = tempoMap.tickToSeconds(tick),
                                name = name
                            )
                        )
                    }
                }
            }
        }

        // Parse difficulties
        val tracks = mutableMapOf<Difficulty, List<ChartNote>>()
        val starPowerByDiff = mutableListOf<StarPowerPhrase>()
        var lastNoteTimeSec = 0.0

        for (diff in Difficulty.entries) {
            val secLines = sectionsMap.entries
                .firstOrNull { it.key.equals(diff.chartSection, ignoreCase = true) }
                ?.value ?: continue

            val rawNotes = mutableListOf<RawChartNote>()
            val forcedTicks = mutableSetOf<Long>()
            val tapTicks = mutableSetOf<Long>()
            val spPhrases = mutableListOf<StarPowerPhrase>()

            for (line in secLines) {
                val eqIdx = line.indexOf('=')
                if (eqIdx <= 0) continue
                val tick = line.substring(0, eqIdx).trim().toLongOrNull() ?: continue
                val parts = line.substring(eqIdx + 1).trim().split(Regex("\\s+"))
                if (parts.size < 3) continue
                val kind = parts[0]
                val code = parts[1].toIntOrNull() ?: continue
                val length = parts[2].toLongOrNull()?.coerceAtLeast(0L) ?: 0L

                when (kind) {
                    "N" -> when (code) {
                        in 0..4 -> rawNotes.add(RawChartNote(tick, code, length))
                        5 -> forcedTicks.add(tick)
                        6 -> tapTicks.add(tick)
                        7 -> rawNotes.add(RawChartNote(tick, 7, length))
                    }
                    "S" -> if (code == 2) {
                        val endTick = tick + max(1L, length)
                        spPhrases.add(
                            StarPowerPhrase(
                                startTick = tick,
                                endTick = endTick,
                                startSec = tempoMap.tickToSeconds(tick),
                                endSec = tempoMap.tickToSeconds(endTick)
                            )
                        )
                    }
                }
            }

            if (starPowerByDiff.isEmpty() && spPhrases.isNotEmpty()) {
                starPowerByDiff.addAll(spPhrases)
            }

            val grouped = buildGroupedNotes(
                rawNotes = rawNotes,
                forcedTicks = forcedTicks,
                tapTicks = tapTicks,
                spPhrases = spPhrases.sortedBy { it.startTick },
                tempoMap = tempoMap,
                resolution = resolution
            )

            if (grouped.isNotEmpty()) {
                tracks[diff] = grouped
                val trackEnd = grouped.maxOf { it.timeSec + it.durationSec }
                if (trackEnd > lastNoteTimeSec) lastNoteTimeSec = trackEnd
            }
        }

        val durationSec = max(10.0, lastNoteTimeSec + 3.0)
        return ParsedChart(
            name = songProps["name"]?.takeIf { it.isNotBlank() },
            artist = songProps["artist"]?.takeIf { it.isNotBlank() },
            charter = songProps["charter"]?.takeIf { it.isNotBlank() },
            resolution = resolution,
            offsetSec = offsetSec,
            format = ChartFormat.CHART,
            tempoMap = tempoMap,
            beatLines = tempoMap.buildBeatLines(durationSec),
            sections = sectionEvents.sortedBy { it.tick },
            starPowerPhrases = starPowerByDiff.sortedBy { it.startTick },
            tracks = tracks,
            durationSec = durationSec
        )
    }

    private fun buildGroupedNotes(
        rawNotes: List<RawChartNote>,
        forcedTicks: Set<Long>,
        tapTicks: Set<Long>,
        spPhrases: List<StarPowerPhrase>,
        tempoMap: TempoMap,
        resolution: Int
    ): List<ChartNote> {
        if (rawNotes.isEmpty()) return emptyList()
        val byTick = rawNotes.groupBy { it.tick }.toSortedMap()
        // Standard Clone Hero / GH3 natural HOPO threshold: 65 ticks per 192 resolution (~1/12 note)
        val hopoThresholdTicks = max(1L, (65L * resolution.toLong()) / 192L)

        val result = mutableListOf<ChartNote>()
        var prevTick: Long? = null
        var prevMask: Int? = null
        var prevIsOpen = false
        var noteId = 0

        for ((tick, notesAtTick) in byTick) {
            val isOpen = notesAtTick.any { it.fret == 7 }
            var laneMask = 0
            val laneDurationsTicks = LongArray(5)
            var maxDurTicks = 0L

            if (isOpen) {
                for (n in notesAtTick) {
                    if (n.fret == 7 && n.durationTicks > maxDurTicks) {
                        maxDurTicks = n.durationTicks
                    }
                }
            } else {
                for (n in notesAtTick) {
                    if (n.fret in 0..4) {
                        laneMask = laneMask or (1 shl n.fret)
                        if (n.durationTicks > laneDurationsTicks[n.fret]) {
                            laneDurationsTicks[n.fret] = n.durationTicks
                        }
                        if (n.durationTicks > maxDurTicks) {
                            maxDurTicks = n.durationTicks
                        }
                    }
                }
                if (laneMask == 0) continue
            }

            val isChord = !isOpen && Integer.bitCount(laneMask) > 1
            val isDifferentFromPrev = if (prevMask == null) {
                false
            } else if (isOpen || prevIsOpen) {
                isOpen != prevIsOpen
            } else {
                laneMask != prevMask
            }

            val deltaTicks = if (prevTick != null) tick - prevTick else Long.MAX_VALUE
            val isNaturalHopo = !isChord && prevTick != null && isDifferentFromPrev && deltaTicks <= hopoThresholdTicks

            val isForced = forcedTicks.contains(tick)
            val isTap = tapTicks.contains(tick)

            val noteType = when {
                isTap -> NoteType.TAP
                isForced -> if (isNaturalHopo) NoteType.STRUM else NoteType.HOPO
                isNaturalHopo -> NoteType.HOPO
                else -> NoteType.STRUM
            }

            val timeSec = tempoMap.tickToSeconds(tick)
            val endSec = tempoMap.tickToSeconds(tick + maxDurTicks)
            val durSec = (endSec - timeSec).coerceAtLeast(0.0)
            val laneDurationsSec = FloatArray(5) { lane ->
                val d = laneDurationsTicks[lane]
                if (d > 0L) (tempoMap.tickToSeconds(tick + d) - timeSec).coerceAtLeast(0.0).toFloat() else 0f
            }

            val spIndex = spPhrases.indexOfFirst { tick >= it.startTick && tick < it.endTick }

            result.add(
                ChartNote(
                    id = noteId++,
                    tick = tick,
                    timeSec = timeSec,
                    durationTicks = maxDurTicks,
                    durationSec = durSec,
                    laneMask = if (isOpen) 0 else laneMask,
                    laneDurationsSec = laneDurationsSec,
                    isOpen = isOpen,
                    type = noteType,
                    starPowerPhraseIndex = spIndex
                )
            )

            prevTick = tick
            prevMask = laneMask
            prevIsOpen = isOpen
        }

        // Mark last note inside each Star Power phrase so completing it awards Star Power
        val lastIndexByPhrase = mutableMapOf<Int, Int>()
        result.forEachIndexed { idx, note ->
            if (note.starPowerPhraseIndex >= 0) {
                lastIndexByPhrase[note.starPowerPhraseIndex] = idx
            }
        }
        return result.mapIndexed { idx, note ->
            val isEnd = note.starPowerPhraseIndex >= 0 && lastIndexByPhrase[note.starPowerPhraseIndex] == idx
            if (isEnd) note.copy(isStarPowerPhraseEnd = true) else note
        }
    }
}
