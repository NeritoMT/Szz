package com.example

import com.example.chart.ChartParser
import com.example.chart.MidiParser
import com.example.chart.SongIniParser
import com.example.model.Difficulty
import com.example.model.NoteType
import com.example.model.TempoEvent
import com.example.model.TempoMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class ChartAndMidiParserTest {

    @Test
    fun songIniParser_readsCloneHeroFields() {
        val ini = """
            [song]
            name = Neon Thunder
            artist = "Volt Runners"
            charter = ChartMaster
            delay = 145
            song_length = 123000
        """.trimIndent()
        val parsed = SongIniParser.parse(ini)
        assertEquals("Neon Thunder", parsed.name)
        assertEquals("Volt Runners", parsed.artist)
        assertEquals("ChartMaster", parsed.charter)
        assertEquals(145L, parsed.delayMs)
        assertEquals(123000L, parsed.songLengthMs)
    }

    @Test
    fun tempoMap_convertsAcrossTempoChanges() {
        val map = TempoMap(
            resolution = 192,
            rawTempos = listOf(TempoEvent(0, 120.0), TempoEvent(192, 60.0)),
            rawTimeSigs = emptyList()
        )
        // 1 beat @ 120 BPM = 0.5s
        assertEquals(0.5, map.tickToSeconds(192), 0.0001)
        // +1 beat @ 60 BPM = +1.0s => 1.5s
        assertEquals(1.5, map.tickToSeconds(384), 0.0001)
    }

    @Test
    fun chartParser_handlesHoposTapOpenChordsAndStarPower() {
        val chart = """
            [Song]
            {
              Name = "Test Track"
              Offset = 0.1
              Resolution = 192
            }
            [SyncTrack]
            {
              0 = TS 4
              0 = B 120000
              768 = B 180000
            }
            [Events]
            {
              192 = E "section Verse"
            }
            [ExpertSingle]
            {
              0 = S 2 384
              0 = N 0 0
              48 = N 1 0
              96 = N 2 0
              96 = N 5 0
              144 = N 3 0
              144 = N 6 0
              384 = N 7 192
              576 = N 0 192
              576 = N 2 192
            }
        """.trimIndent()

        val parsed = ChartParser.parse(chart)
        assertEquals("Test Track", parsed.name)
        assertEquals(192, parsed.resolution)
        assertEquals(0.1, parsed.offsetSec, 0.0001)
        assertEquals(1, parsed.sections.size)
        assertEquals("Verse", parsed.sections[0].name)

        val notes = parsed.tracks[Difficulty.EXPERT]!!
        assertEquals(6, notes.size)
        assertEquals(NoteType.STRUM, notes[0].type) // first note
        assertEquals(NoteType.HOPO, notes[1].type)  // natural HOPO (delta 48 <= 65)
        assertEquals(NoteType.STRUM, notes[2].type) // forced N 5 inverted HOPO -> STRUM
        assertEquals(NoteType.TAP, notes[3].type)   // tap N 6
        assertTrue(notes[4].isOpen)                 // open N 7
        assertTrue(notes[5].isChord)                // G + Y chord
        assertTrue(notes[0].starPowerPhraseIndex >= 0)
        assertTrue(notes[3].isStarPowerPhraseEnd)
        assertFalse(notes[4].starPowerPhraseIndex >= 0)
    }

    @Test
    fun midiParser_readsPartGuitarNotesForcedAndStarPower() {
        val midi = buildSimpleGuitarMidi()
        val parsed = MidiParser.parse(midi)
        val expert = parsed.tracks[Difficulty.EXPERT]!!
        assertEquals(3, expert.size)
        assertEquals(NoteType.STRUM, expert[0].type)
        assertTrue(expert[0].hasLane(0))
        assertEquals(NoteType.HOPO, expert[1].type)  // forced HOPO via note 101
        assertEquals(NoteType.STRUM, expert[2].type) // forced Strum via note 102
        assertEquals(1, parsed.starPowerPhrases.size)
        assertTrue(expert[0].starPowerPhraseIndex >= 0)
    }

    private fun buildSimpleGuitarMidi(): ByteArray {
        val out = ByteArrayOutputStream()
        // Header MThd: format 1, 2 tracks, 480 ppq
        out.write("MThd".toByteArray(Charsets.ISO_8859_1))
        out.write(byteArrayOf(0, 0, 0, 6, 0, 1, 0, 2, 0x01, 0xE0.toByte()))

        // Track 0: tempo 120 BPM (500,000 us/qn)
        val t0 = ByteArrayOutputStream()
        t0.write(byteArrayOf(0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20))
        t0.write(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
        writeTrack(out, t0.toByteArray())

        // Track 1: PART GUITAR with SP (116), Expert G (96), forced HOPO (101) over R (97), forced Strum (102) over Y (98)
        val t1 = ByteArrayOutputStream()
        val name = "PART GUITAR".toByteArray(Charsets.UTF_8)
        t1.write(byteArrayOf(0x00, 0xFF.toByte(), 0x03, name.size.toByte()))
        t1.write(name)
        // tick 0: SP on (116), Expert G on (96)
        t1.write(byteArrayOf(0x00, 0x90.toByte(), 116, 100))
        t1.write(byteArrayOf(0x00, 0x90.toByte(), 96, 100))
        // tick 60: G off
        t1.write(byteArrayOf(60, 0x80.toByte(), 96, 0))
        // tick 480 (delta 420 = VLQ 0x83, 0x24): force HOPO on (101), R on (97)
        t1.write(byteArrayOf(0x83.toByte(), 0x24, 0x90.toByte(), 101, 100))
        t1.write(byteArrayOf(0x00, 0x90.toByte(), 97, 100))
        // tick 540 (delta 60): R off, force HOPO off
        t1.write(byteArrayOf(60, 0x80.toByte(), 97, 0))
        t1.write(byteArrayOf(0x00, 0x80.toByte(), 101, 0))
        // tick 600 (delta 60): force Strum on (102), Y on (98)
        t1.write(byteArrayOf(60, 0x90.toByte(), 102, 100))
        t1.write(byteArrayOf(0x00, 0x90.toByte(), 98, 100))
        // tick 660 (delta 60): Y off, force Strum off, SP off
        t1.write(byteArrayOf(60, 0x80.toByte(), 98, 0))
        t1.write(byteArrayOf(0x00, 0x80.toByte(), 102, 0))
        t1.write(byteArrayOf(0x00, 0x80.toByte(), 116, 0))
        // end of track
        t1.write(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
        writeTrack(out, t1.toByteArray())

        return out.toByteArray()
    }

    private fun writeTrack(out: ByteArrayOutputStream, data: ByteArray) {
        out.write("MTrk".toByteArray(Charsets.ISO_8859_1))
        val len = data.size
        out.write(
            byteArrayOf(
                ((len ushr 24) and 0xFF).toByte(),
                ((len ushr 16) and 0xFF).toByte(),
                ((len ushr 8) and 0xFF).toByte(),
                (len and 0xFF).toByte()
            )
        )
        out.write(data)
    }
}
