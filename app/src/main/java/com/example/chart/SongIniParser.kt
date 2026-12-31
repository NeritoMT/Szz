package com.example.chart

import com.example.model.SongIniData

object SongIniParser {
    fun parse(content: String): SongIniData {
        val clean = content.removePrefix("\uFEFF")
        val map = mutableMapOf<String, String>()
        var inSongSection = true

        for (rawLine in clean.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith(";") || line.startsWith("#")) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                val sec = line.substring(1, line.length - 1).trim().lowercase()
                inSongSection = (sec == "song")
                continue
            }
            if (!inSongSection) continue
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue
            val key = line.substring(0, eqIdx).trim().lowercase()
            var value = line.substring(eqIdx + 1).trim()
            if (value.length >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                value = value.substring(1, value.length - 1)
            }
            map[key] = value
        }

        return SongIniData(
            name = map["name"]?.takeIf { it.isNotBlank() },
            artist = map["artist"]?.takeIf { it.isNotBlank() },
            charter = (map["charter"] ?: map["frets"])?.takeIf { it.isNotBlank() },
            album = map["album"]?.takeIf { it.isNotBlank() },
            genre = map["genre"]?.takeIf { it.isNotBlank() },
            delayMs = map["delay"]?.toDoubleOrNull()?.toLong() ?: 0L,
            songLengthMs = map["song_length"]?.toDoubleOrNull()?.toLong() ?: 0L,
            diffGuitar = map["diff_guitar"]?.toIntOrNull() ?: -1
        )
    }
}
