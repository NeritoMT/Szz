package com.example

import com.example.chart.SongImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SongImporterTest {

    @Test
    fun recursiveFolderDiscoveryFindsNestedSongsAndRespectsToggle() {
        val root = createTempDirectory("fretpulse_pack").toFile()
        try {
            val rockSong = File(root, "Rock/SongA").apply { mkdirs() }
            File(rockSong, "notes.chart").writeText("[Song]\n{ Resolution = 192 }")

            val metalSong = File(root, "Metal/Deep/SongB").apply { mkdirs() }
            File(metalSong, "notes.mid").writeBytes(byteArrayOf(0))

            val macJunk = File(root, "__MACOSX/SongJunk").apply { mkdirs() }
            File(macJunk, "notes.chart").writeText("ignore")

            val nestedFound = SongImporter.findLocalChartDirectories(root, scanSubfolders = true, maxDepth = 5)
            assertEquals(2, nestedFound.size)
            assertTrue(nestedFound.any { it.name == "SongA" })
            assertTrue(nestedFound.any { it.name == "SongB" })

            val shallowFound = SongImporter.findLocalChartDirectories(root, scanSubfolders = true, maxDepth = 2)
            assertEquals(1, shallowFound.size)
            assertEquals("SongA", shallowFound.first().name)

            val flatOnly = SongImporter.findLocalChartDirectories(root, scanSubfolders = false, maxDepth = 5)
            assertTrue(flatOnly.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun assetFilteringAndSignaturesRespectOptions() {
        assertTrue(SongImporter.isChartFileName("notes.chart"))
        assertTrue(SongImporter.isChartFileName("NOTES.MID"))
        assertTrue(SongImporter.isChartFileName("track.midi"))
        assertFalse(SongImporter.isChartFileName("song.ini"))

        assertTrue(SongImporter.isWantedAssetFile("guitar.ogg", includeCovers = false))
        assertTrue(SongImporter.isWantedAssetFile("song.ini", includeCovers = false))
        assertTrue(SongImporter.isWantedAssetFile("album.png", includeCovers = true))
        assertFalse(SongImporter.isWantedAssetFile("album.png", includeCovers = false))
        assertFalse(SongImporter.isWantedAssetFile("video.mp4", includeCovers = true))

        assertEquals(
            SongImporter.songSignature("  Voltaje Nocturno ", "Los Arcos"),
            SongImporter.songSignature("voltaje nocturno", "los arcos")
        )
    }
}
