package com.example.chart

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.model.ChartFormat
import com.example.model.SongEntry
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Safely imports Clone Hero song packs (.zip or folder tree) into app-private storage.
 * Includes zip-slip path traversal checks and extraction size guardrails.
 */
object SongImporter {

    private const val MAX_EXTRACTED_BYTES = 250L * 1024L * 1024L // 250 MB safety cap
    private const val MAX_FILE_COUNT = 64
    private val AUDIO_EXTS = setOf("ogg", "mp3", "opus", "wav")
    private val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp")

    sealed class ImportResult {
        data class Success(val song: SongEntry) : ImportResult()
        data class Error(val messageEs: String) : ImportResult()
    }

    fun songsRootDir(context: Context): File =
        File(context.filesDir, "songs").also { it.mkdirs() }

    fun importZip(context: Context, uri: Uri): ImportResult {
        val songId = "zip_${UUID.randomUUID().toString().take(8)}"
        val destDir = File(songsRootDir(context), songId).apply { mkdirs() }
        val canonicalRoot = destDir.canonicalPath + File.separator

        return try {
            var totalBytes = 0L
            var fileCount = 0
            context.contentResolver.openInputStream(uri)?.use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            fileCount++
                            if (fileCount > MAX_FILE_COUNT) {
                                destDir.deleteRecursively()
                                return ImportResult.Error("El .zip contiene demasiados archivos.")
                            }
                            val sanitized = entry.name.replace('\\', '/')
                            if (sanitized.contains("__MACOSX/") || File(sanitized).name.startsWith(".")) {
                                zis.closeEntry()
                                entry = zis.nextEntry
                                continue
                            }
                            val outFile = File(destDir, sanitized)
                            if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                                destDir.deleteRecursively()
                                return ImportResult.Error("Ruta insegura detectada en el .zip.")
                            }
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { out ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    val n = zis.read(buf)
                                    if (n <= 0) break
                                    totalBytes += n
                                    if (totalBytes > MAX_EXTRACTED_BYTES) {
                                        destDir.deleteRecursively()
                                        return ImportResult.Error("El archivo .zip supera el tamaño máximo permitido (250 MB).")
                                    }
                                    out.write(buf, 0, n)
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: run {
                destDir.deleteRecursively()
                return ImportResult.Error("No se pudo abrir el archivo seleccionado.")
            }

            val entry = scanFolder(songId, destDir)
            if (entry == null) {
                destDir.deleteRecursively()
                ImportResult.Error("No se encontró notes.chart ni notes.mid dentro del .zip.")
            } else {
                ImportResult.Success(entry)
            }
        } catch (e: Exception) {
            destDir.deleteRecursively()
            ImportResult.Error("Error al importar .zip: ${e.message ?: "desconocido"}")
        }
    }

    fun importFolder(context: Context, treeUri: Uri): ImportResult {
        val songId = "dir_${UUID.randomUUID().toString().take(8)}"
        val destDir = File(songsRootDir(context), songId).apply { mkdirs() }
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            var copied = 0
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val childId = cursor.getString(0)
                    val displayName = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    val lower = displayName.lowercase()
                    val wanted = lower == "notes.chart" || lower == "notes.mid" ||
                        lower == "song.ini" || ext in AUDIO_EXTS || ext in IMAGE_EXTS
                    if (!wanted) continue

                    val safeName = File(displayName).name
                    val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    val outFile = File(destDir, safeName)
                    context.contentResolver.openInputStream(fileUri)?.use { input ->
                        FileOutputStream(outFile).use { output -> input.copyTo(output) }
                        copied++
                    }
                }
            }

            if (copied == 0) {
                destDir.deleteRecursively()
                return ImportResult.Error("La carpeta seleccionada no contiene archivos de Clone Hero.")
            }

            val entry = scanFolder(songId, destDir)
            if (entry == null) {
                destDir.deleteRecursively()
                ImportResult.Error("No se encontró notes.chart ni notes.mid en la carpeta.")
            } else {
                ImportResult.Success(entry)
            }
        } catch (e: Exception) {
            destDir.deleteRecursively()
            ImportResult.Error("Error al leer la carpeta: ${e.message ?: "desconocido"}")
        }
    }

    fun scanAllImported(context: Context): List<SongEntry> {
        val root = songsRootDir(context)
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            runCatching { scanFolder(dir.name, dir) }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    fun scanFolder(songId: String, dir: File): SongEntry? {
        val allFiles = dir.walkTopDown().filter { it.isFile }.toList()
        val chartFile = allFiles.firstOrNull { it.name.equals("notes.chart", ignoreCase = true) }
            ?: allFiles.firstOrNull { it.extension.equals("chart", ignoreCase = true) }
        val midFile = allFiles.firstOrNull { it.name.equals("notes.mid", ignoreCase = true) }
            ?: allFiles.firstOrNull { it.extension.equals("mid", ignoreCase = true) || it.extension.equals("midi", ignoreCase = true) }

        val targetChart = chartFile ?: midFile ?: return null
        val chartDir = targetChart.parentFile ?: dir
        val localFiles = chartDir.listFiles()?.filter { it.isFile } ?: allFiles

        val iniFile = localFiles.firstOrNull { it.name.equals("song.ini", ignoreCase = true) }
            ?: allFiles.firstOrNull { it.name.equals("song.ini", ignoreCase = true) }
        val ini = iniFile?.let { SongIniParser.parse(it.readText(Charsets.UTF_8)) }

        val parsed = if (targetChart.extension.equals("chart", ignoreCase = true)) {
            ChartParser.parse(targetChart.readText(Charsets.UTF_8))
        } else {
            MidiParser.parse(targetChart.readBytes())
        }

        val stems = mutableMapOf<String, String>()
        val knownStemOrder = listOf("song", "guitar", "rhythm", "bass", "drums", "drums_1", "drums_2", "drums_3", "drums_4", "keys", "vocals", "crowd")
        val audioFiles = localFiles.filter { it.extension.lowercase() in AUDIO_EXTS }
        for (audio in audioFiles) {
            val base = audio.nameWithoutExtension.lowercase()
            if (base in knownStemOrder) {
                stems[base] = audio.absolutePath
            }
        }
        if (stems.isEmpty() && audioFiles.isNotEmpty()) {
            stems["song"] = audioFiles.first().absolutePath
        }

        val coverFile = localFiles.firstOrNull {
            val base = it.nameWithoutExtension.lowercase()
            it.extension.lowercase() in IMAGE_EXTS && (base == "album" || base == "cover" || base == "art")
        }

        val name = ini?.name ?: parsed.name ?: chartDir.name.ifBlank { "Canción sin título" }
        val artist = ini?.artist ?: parsed.artist ?: "Artista desconocido"
        val charter = ini?.charter ?: parsed.charter ?: "Clone Hero"
        val durationSec = if ((ini?.songLengthMs ?: 0L) > 1000L) {
            maxOf(parsed.durationSec, ini!!.songLengthMs / 1000.0)
        } else {
            parsed.durationSec
        }

        return SongEntry(
            id = songId,
            name = name,
            artist = artist,
            charter = charter,
            format = if (targetChart.extension.equals("chart", ignoreCase = true)) ChartFormat.CHART else ChartFormat.MID,
            delayMs = ini?.delayMs ?: 0L,
            offsetSec = parsed.offsetSec,
            bpm = parsed.tempoMap.primaryBpm(),
            durationSec = durationSec,
            availableDifficulties = parsed.tracks.keys.sortedBy { it.ordinal },
            noteCounts = parsed.tracks.mapValues { it.value.size },
            audioStems = stems,
            folderPath = dir.absolutePath,
            chartFilePath = targetChart.absolutePath,
            coverFilePath = coverFile?.absolutePath,
            isBuiltIn = false
        )
    }

    fun deleteSong(song: SongEntry) {
        if (song.isBuiltIn || song.folderPath == null) return
        runCatching { File(song.folderPath).deleteRecursively() }
    }
}
