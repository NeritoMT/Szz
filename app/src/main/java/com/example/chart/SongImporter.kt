package com.example.chart

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.model.ChartFormat
import com.example.model.GameSettings
import com.example.model.SongEntry
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Safely imports Clone Hero song packs (.zip packs or recursive folder trees) into
 * app-private storage using Android's zero-permission Storage Access Framework (SAF).
 * Supports nested subfolders (e.g. a root "Songs" folder with 96+ tracks), duplicate
 * skipping, live progress reporting, cancellation, and zip-slip protection.
 */
object SongImporter {

    private const val MAX_SINGLE_FILE_BYTES = 150L * 1024L * 1024L // 150 MB per file safety cap
    private const val MAX_PACK_EXTRACTED_BYTES = 2048L * 1024L * 1024L // 2 GB per .zip pack cap
    private const val MAX_PACK_FILE_COUNT = 2500
    private const val MAX_SONGS_PER_BATCH = 500
    private const val COPY_BUFFER_BYTES = 32 * 1024

    private val AUDIO_EXTS = setOf("ogg", "mp3", "opus", "wav")
    private val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp")

    data class ImportOptions(
        val scanSubfolders: Boolean = true,
        val skipDuplicates: Boolean = true,
        val importCovers: Boolean = true,
        val maxSubfolderDepth: Int = 5
    ) {
        companion object {
            fun fromSettings(s: GameSettings) = ImportOptions(
                scanSubfolders = s.scanSubfolders,
                skipDuplicates = s.skipDuplicates,
                importCovers = s.importCovers,
                maxSubfolderDepth = s.maxSubfolderDepth.coerceIn(1, 8)
            )
        }
    }

    data class ImportProgress(
        val messageEs: String,
        val current: Int = 0,
        val total: Int = 0
    )

    sealed class BatchImportResult {
        data class Success(
            val imported: List<SongEntry>,
            val skippedCount: Int,
            val failedCount: Int,
            val cancelled: Boolean = false
        ) : BatchImportResult()

        data class Error(val messageEs: String) : BatchImportResult()
    }

    private data class RemoteFile(
        val docId: String,
        val name: String
    )

    private data class DiscoveredSongFolder(
        val docId: String,
        val displayName: String,
        val files: List<RemoteFile>
    )

    fun songsRootDir(context: Context): File =
        File(context.filesDir, "songs").also { it.mkdirs() }

    internal fun isChartFileName(name: String): Boolean {
        val lower = name.lowercase()
        return lower == "notes.chart" || lower == "notes.mid" ||
            lower.endsWith(".chart") || lower.endsWith(".mid") || lower.endsWith(".midi")
    }

    internal fun isWantedAssetFile(name: String, includeCovers: Boolean): Boolean {
        val lower = name.lowercase()
        if (lower == "notes.chart" || lower == "notes.mid" || lower == "song.ini") return true
        val ext = lower.substringAfterLast('.', "")
        if (ext == "chart" || ext == "mid" || ext == "midi") return true
        if (ext in AUDIO_EXTS) return true
        if (includeCovers && ext in IMAGE_EXTS) return true
        return false
    }

    internal fun songSignature(name: String, artist: String): String =
        "${name.trim().lowercase()}|${artist.trim().lowercase()}"

    private fun stableId(prefix: String, key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hex = digest.take(5).joinToString("") { "%02x".format(it) }
        return "${prefix}_$hex"
    }

    fun importZip(
        context: Context,
        uri: Uri,
        options: ImportOptions = ImportOptions(),
        existingSongs: List<SongEntry> = emptyList(),
        isCancelled: () -> Boolean = { false },
        onProgress: (ImportProgress) -> Unit = {}
    ): BatchImportResult {
        val stageDir = File(context.cacheDir, "zip_stage_${UUID.randomUUID().toString().take(8)}").apply { mkdirs() }
        val canonicalStage = stageDir.canonicalPath + File.separator

        return try {
            onProgress(ImportProgress("Extrayendo paquete .zip..."))
            var totalBytes = 0L
            var fileCount = 0
            context.contentResolver.openInputStream(uri)?.use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (isCancelled()) break
                        if (!entry.isDirectory) {
                            val sanitized = entry.name.replace('\\', '/')
                            val fileName = File(sanitized).name
                            if (sanitized.contains("__MACOSX/") || fileName.startsWith(".")) {
                                zis.closeEntry()
                                entry = zis.nextEntry
                                continue
                            }
                            if (!isWantedAssetFile(fileName, options.importCovers)) {
                                zis.closeEntry()
                                entry = zis.nextEntry
                                continue
                            }
                            fileCount++
                            if (fileCount > MAX_PACK_FILE_COUNT) {
                                return BatchImportResult.Error("El .zip contiene demasiados archivos (máx. $MAX_PACK_FILE_COUNT).")
                            }
                            val outFile = File(stageDir, sanitized)
                            if (!outFile.canonicalPath.startsWith(canonicalStage)) {
                                return BatchImportResult.Error("Ruta insegura detectada en el .zip.")
                            }
                            outFile.parentFile?.mkdirs()
                            var fileBytes = 0L
                            FileOutputStream(outFile).use { out ->
                                val buf = ByteArray(COPY_BUFFER_BYTES)
                                while (true) {
                                    val n = zis.read(buf)
                                    if (n <= 0) break
                                    fileBytes += n
                                    totalBytes += n
                                    if (fileBytes > MAX_SINGLE_FILE_BYTES) {
                                        return BatchImportResult.Error("Un archivo dentro del .zip supera 150 MB.")
                                    }
                                    if (totalBytes > MAX_PACK_EXTRACTED_BYTES) {
                                        return BatchImportResult.Error("El .zip supera el tamaño máximo permitido (2 GB).")
                                    }
                                    out.write(buf, 0, n)
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: return BatchImportResult.Error("No se pudo abrir el archivo seleccionado.")

            // Find all distinct directories containing a chart file
            val songDirs = findLocalChartDirectories(stageDir, options.scanSubfolders, options.maxSubfolderDepth)
            if (songDirs.isEmpty()) {
                return BatchImportResult.Error("No se encontró notes.chart ni notes.mid dentro del .zip.")
            }

            val root = songsRootDir(context)
            val existingSignatures = existingSongs
                .filter { !it.isBuiltIn }
                .map { songSignature(it.name, it.artist) }
                .toMutableSet()
            val imported = mutableListOf<SongEntry>()
            var skipped = 0
            var failed = 0
            val limitedDirs = songDirs.take(MAX_SONGS_PER_BATCH)

            for ((idx, srcDir) in limitedDirs.withIndex()) {
                if (isCancelled()) {
                    return BatchImportResult.Success(imported, skipped, failed, cancelled = true)
                }
                val relName = srcDir.relativeTo(stageDir).path.ifBlank { srcDir.name }
                onProgress(ImportProgress("Importando ${idx + 1}/${limitedDirs.size}: $relName", idx + 1, limitedDirs.size))

                val peekEntry = runCatching { scanFolder("peek", srcDir) }.getOrNull()
                if (peekEntry == null) {
                    failed++
                    continue
                }
                val sig = songSignature(peekEntry.name, peekEntry.artist)
                if (options.skipDuplicates && sig in existingSignatures) {
                    skipped++
                    continue
                }

                val songId = stableId("zip", "$sig|${srcDir.name}")
                val destDir = File(root, songId)
                val finalDir = if (destDir.exists() && options.skipDuplicates) {
                    skipped++
                    continue
                } else {
                    if (destDir.exists()) destDir.deleteRecursively()
                    destDir.mkdirs()
                    destDir
                }

                val copiedOk = runCatching {
                    srcDir.listFiles()?.filter { it.isFile }?.forEach { f ->
                        if (isWantedAssetFile(f.name, options.importCovers)) {
                            f.copyTo(File(finalDir, f.name), overwrite = true)
                        }
                    }
                    true
                }.getOrDefault(false)

                if (!copiedOk) {
                    finalDir.deleteRecursively()
                    failed++
                    continue
                }

                val entry = runCatching { scanFolder(songId, finalDir) }.getOrNull()
                if (entry == null) {
                    finalDir.deleteRecursively()
                    failed++
                } else {
                    existingSignatures.add(sig)
                    imported.add(entry)
                }
            }

            if (imported.isEmpty() && skipped == 0) {
                BatchImportResult.Error("No se pudieron importar canciones válidas desde el .zip.")
            } else {
                BatchImportResult.Success(imported, skipped, failed, cancelled = isCancelled())
            }
        } catch (e: Exception) {
            BatchImportResult.Error("Error al importar .zip: ${e.message ?: "desconocido"}")
        } finally {
            stageDir.deleteRecursively()
        }
    }

    internal fun findLocalChartDirectories(
        rootDir: File,
        scanSubfolders: Boolean,
        maxDepth: Int
    ): List<File> {
        val result = mutableListOf<File>()
        val allowedDepth = if (scanSubfolders) maxDepth.coerceIn(1, 8) else 0

        fun visit(dir: File, depth: Int) {
            if (result.size >= MAX_SONGS_PER_BATCH) return
            val children = dir.listFiles() ?: return
            val hasChart = children.any { it.isFile && isChartFileName(it.name) }
            if (hasChart) {
                result.add(dir)
            }
            if (depth < allowedDepth) {
                val subDirs = children
                    .filter { it.isDirectory && !it.name.startsWith(".") && it.name != "__MACOSX" }
                    .sortedBy { it.name.lowercase() }
                for (sub in subDirs) {
                    visit(sub, depth + 1)
                }
            }
        }

        visit(rootDir, 0)
        return result
    }

    fun importFolder(
        context: Context,
        treeUri: Uri,
        options: ImportOptions = ImportOptions(),
        existingSongs: List<SongEntry> = emptyList(),
        isCancelled: () -> Boolean = { false },
        onProgress: (ImportProgress) -> Unit = {}
    ): BatchImportResult {
        return try {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val discovered = mutableListOf<DiscoveredSongFolder>()
            val visitedDocIds = HashSet<String>()
            val maxDepth = if (options.scanSubfolders) options.maxSubfolderDepth.coerceIn(1, 8) else 0

            val dirProjection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )

            var lastScanReportMs = 0L
            fun walkTree(docId: String, folderName: String, depth: Int) {
                if (isCancelled() || discovered.size >= MAX_SONGS_PER_BATCH) return
                if (!visitedDocIds.add(docId)) return

                val nowMs = System.currentTimeMillis()
                if (nowMs - lastScanReportMs > 180L) {
                    lastScanReportMs = nowMs
                    val foundText = if (discovered.isEmpty()) "Explorando..." else "${discovered.size} canciones encontradas"
                    onProgress(ImportProgress("Buscando en subcarpetas ($folderName) · $foundText"))
                }

                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                val files = mutableListOf<RemoteFile>()
                val subDirs = mutableListOf<Pair<String, String>>()

                context.contentResolver.query(childrenUri, dirProjection, null, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        if (isCancelled()) return
                        val childId = cursor.getString(0) ?: continue
                        val displayName = cursor.getString(1) ?: continue
                        val mime = cursor.getString(2) ?: ""
                        if (displayName.startsWith(".") || displayName.equals("__MACOSX", ignoreCase = true)) continue

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (depth < maxDepth) {
                                subDirs.add(childId to displayName)
                            }
                        } else if (isWantedAssetFile(displayName, options.importCovers)) {
                            files.add(RemoteFile(childId, displayName))
                        }
                    }
                }

                if (files.any { isChartFileName(it.name) }) {
                    discovered.add(DiscoveredSongFolder(docId, folderName, files))
                }

                if (depth < maxDepth) {
                    subDirs.sortBy { it.second.lowercase() }
                    for ((subId, subName) in subDirs) {
                        walkTree(subId, subName, depth + 1)
                        if (isCancelled() || discovered.size >= MAX_SONGS_PER_BATCH) return
                    }
                }
            }

            val rootLabel = rootDocId.substringAfterLast('/').substringAfterLast(':').ifBlank { "Carpeta" }
            walkTree(rootDocId, rootLabel, 0)

            if (isCancelled() && discovered.isEmpty()) {
                return BatchImportResult.Error("Importación cancelada.")
            }

            if (discovered.isEmpty()) {
                val hint = if (options.scanSubfolders) {
                    "No se encontró notes.chart ni notes.mid en la carpeta ni en sus subcarpetas."
                } else {
                    "No se encontró notes.chart ni notes.mid en esta carpeta. Activa \"Leer subcarpetas\" en Opciones."
                }
                return BatchImportResult.Error(hint)
            }

            val root = songsRootDir(context)
            val existingSignatures = existingSongs
                .filter { !it.isBuiltIn }
                .map { songSignature(it.name, it.artist) }
                .toMutableSet()

            val imported = mutableListOf<SongEntry>()
            var skipped = 0
            var failed = 0
            val total = discovered.size

            for ((idx, remoteSong) in discovered.withIndex()) {
                if (isCancelled()) {
                    return BatchImportResult.Success(imported, skipped, failed, cancelled = true)
                }

                onProgress(
                    ImportProgress(
                        messageEs = "Importando ${idx + 1}/$total: ${remoteSong.displayName}",
                        current = idx + 1,
                        total = total
                    )
                )

                val songId = stableId("dir", remoteSong.docId)
                val destDir = File(root, songId)

                // Fast O(1) duplicate skip before copying audio stems
                if (options.skipDuplicates && destDir.exists() && destDir.listFiles()?.isNotEmpty() == true) {
                    skipped++
                    continue
                }

                // Also peek song.ini first to skip duplicates imported under another ID/zip
                if (options.skipDuplicates) {
                    val iniRemote = remoteSong.files.firstOrNull { it.name.equals("song.ini", ignoreCase = true) }
                    if (iniRemote != null) {
                        val iniText = runCatching {
                            val iniUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, iniRemote.docId)
                            context.contentResolver.openInputStream(iniUri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        }.getOrNull()
                        if (iniText != null) {
                            val ini = runCatching { SongIniParser.parse(iniText) }.getOrNull()
                            val n = ini?.name
                            val a = ini?.artist
                            if (!n.isNullOrBlank() && !a.isNullOrBlank()) {
                                val sig = songSignature(n, a)
                                if (sig in existingSignatures) {
                                    skipped++
                                    continue
                                }
                            }
                        }
                    }
                }

                if (destDir.exists()) destDir.deleteRecursively()
                destDir.mkdirs()

                var copied = 0
                val copyOk = runCatching {
                    val buf = ByteArray(COPY_BUFFER_BYTES)
                    for (rf in remoteSong.files) {
                        if (isCancelled()) break
                        val safeName = File(rf.name).name
                        val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rf.docId)
                        val outFile = File(destDir, safeName)
                        var bytesCopied = 0L
                        context.contentResolver.openInputStream(fileUri)?.use { input ->
                            FileOutputStream(outFile).use { output ->
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    bytesCopied += n
                                    if (bytesCopied > MAX_SINGLE_FILE_BYTES) {
                                        throw IllegalStateException("Archivo demasiado grande (>150 MB)")
                                    }
                                    output.write(buf, 0, n)
                                }
                            }
                            copied++
                        }
                    }
                    true
                }.getOrDefault(false)

                if (isCancelled()) {
                    destDir.deleteRecursively()
                    return BatchImportResult.Success(imported, skipped, failed, cancelled = true)
                }

                if (!copyOk || copied == 0) {
                    destDir.deleteRecursively()
                    failed++
                    continue
                }

                val entry = runCatching { scanFolder(songId, destDir) }.getOrNull()
                if (entry == null) {
                    destDir.deleteRecursively()
                    failed++
                } else {
                    val sig = songSignature(entry.name, entry.artist)
                    if (options.skipDuplicates && sig in existingSignatures) {
                        destDir.deleteRecursively()
                        skipped++
                    } else {
                        existingSignatures.add(sig)
                        imported.add(entry)
                    }
                }
            }

            if (imported.isEmpty() && skipped == 0) {
                BatchImportResult.Error("No se pudieron importar canciones válidas desde la carpeta.")
            } else {
                BatchImportResult.Success(imported, skipped, failed, cancelled = isCancelled())
            }
        } catch (e: Exception) {
            BatchImportResult.Error("Error al leer la carpeta: ${e.message ?: "desconocido"}")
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

    fun deleteAllImported(context: Context): Int {
        val dirs = songsRootDir(context).listFiles()?.filter { it.isDirectory } ?: return 0
        var count = 0
        for (dir in dirs) {
            if (runCatching { dir.deleteRecursively() }.getOrDefault(false)) count++
        }
        return count
    }
}
