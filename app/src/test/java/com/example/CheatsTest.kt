package com.example

import com.example.game.GameplaySession
import com.example.model.ChartNote
import com.example.model.CheatSettings
import com.example.model.NoteModifier
import com.example.model.NoteType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheatsTest {

    @Test
    fun mirrorLaneMaskFlipsOuterAndInnerLanesCorrectly() {
        assertEquals(1 shl 4, GameplaySession.mirrorLaneMask(1 shl 0)) // Green -> Orange
        assertEquals(1 shl 3, GameplaySession.mirrorLaneMask(1 shl 1)) // Red -> Blue
        assertEquals(1 shl 2, GameplaySession.mirrorLaneMask(1 shl 2)) // Yellow stays Yellow
        assertEquals(1 shl 1, GameplaySession.mirrorLaneMask(1 shl 3)) // Blue -> Red
        assertEquals(1 shl 0, GameplaySession.mirrorLaneMask(1 shl 4)) // Orange -> Green
        assertEquals((1 shl 4) or (1 shl 2), GameplaySession.mirrorLaneMask((1 shl 0) or (1 shl 2)))
    }

    @Test
    fun applyCheatsTransformsNoteTypesAndMirrorsSustains() {
        val sample = listOf(
            ChartNote(
                id = 0,
                tick = 0L,
                timeSec = 1.0,
                durationTicks = 192L,
                durationSec = 0.5,
                laneMask = (1 shl 0) or (1 shl 1),
                laneDurationsSec = floatArrayOf(0.5f, 0.2f, 0f, 0f, 0f),
                isOpen = false,
                type = NoteType.STRUM
            ),
            ChartNote(
                id = 1,
                tick = 192L,
                timeSec = 1.5,
                durationTicks = 0L,
                durationSec = 0.0,
                laneMask = 0,
                isOpen = true,
                type = NoteType.STRUM
            )
        )

        val cheats = CheatSettings(mirrorLanes = true, noteModifier = NoteModifier.ALL_TAPS)
        val out = GameplaySession.applyCheatsToNotes(sample, cheats)
        assertEquals((1 shl 4) or (1 shl 3), out[0].laneMask)
        assertEquals(0.5f, out[0].laneDurationsSec[4], 0.001f)
        assertEquals(0.2f, out[0].laneDurationsSec[3], 0.001f)
        assertEquals(NoteType.TAP, out[0].type)
        assertTrue(out[1].isOpen)
        assertEquals(NoteType.TAP, out[1].type)

        val hopoOnly = GameplaySession.applyCheatsToNotes(sample, CheatSettings(noteModifier = NoteModifier.ALL_HOPO))
        assertEquals(NoteType.HOPO, hopoOnly[0].type)

        val strumOnly = GameplaySession.applyCheatsToNotes(hopoOnly, CheatSettings(noteModifier = NoteModifier.ALL_STRUMS))
        assertEquals(NoteType.STRUM, strumOnly[0].type)
    }

    @Test
    fun cheatSettingsFlagsFairPlayScoreSaving() {
        assertFalse(CheatSettings().hasAnyActive)
        assertFalse(CheatSettings().isScoreAssisting)

        // Pure challenge modifiers keep high scores enabled
        assertTrue(CheatSettings(mirrorLanes = true).hasAnyActive)
        assertFalse(CheatSettings(mirrorLanes = true).isScoreAssisting)
        assertFalse(CheatSettings(noteModifier = NoteModifier.ALL_STRUMS).isScoreAssisting)
        assertFalse(CheatSettings(songSpeed = 1.25f).isScoreAssisting)

        // Score-assisting cheats pause high scores
        assertTrue(CheatSettings(autoplay = true).isScoreAssisting)
        assertTrue(CheatSettings(infiniteStarPower = true).isScoreAssisting)
        assertTrue(CheatSettings(wideWindow = true).isScoreAssisting)
        assertTrue(CheatSettings(noteModifier = NoteModifier.ALL_TAPS).isScoreAssisting)
        assertTrue(CheatSettings(songSpeed = 0.75f).isScoreAssisting)
    }
}
