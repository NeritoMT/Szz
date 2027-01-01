package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.model.CloneHeroTheme
import com.example.model.CloneHeroThemeParser
import com.example.model.GemStyle
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Zero-permission SAF importer for Clone Hero color profiles (.ini / .cfg),
 * GHLarp theme folders (including parent `ghlarp/themes/` directories), and theme .zip packs.
 * Images (highway / background) are safely downscaled and stored in app-private storage.
 */
object CloneHeroThemeImporter {

    private const val THEMES_DIR = "themes"
    private const val META_FILE = "theme_meta.json"
    private const val MAX_HW_DIM_PX = 1024
    private const val MAX_BG_DIM_PX = 1600
    private const val MAX_TEXT_BYTES = 512 * 1024

    sealed class ImportResult {
        data class Success(val imported: List<CloneHeroTheme>, val messageEs: String) : ImportResult()
        data class Error(val messageEs: String) : ImportResult()
    }

    private fun themesRoot(context: Context): File =
        File(context.filesDir, THEMES_DIR).apply { mkdirs() }

    fun loadAllImported(context: Context): List<CloneHeroTheme> {
        val root = themesRoot(context)
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val meta = File(dir, META_FILE)
            if (!meta.exists()) return@mapNotNull null
            runCatching { readMetaJson(meta, dir.absolutePath) }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    fun deleteTheme(context: Context, themeId: String) {
        val dir = File(themesRoot(context), sanitizeId(themeId))
        if (dir.exists()) dir.deleteRecursively()
    }

    fun importFromDocument(context: Context, uri: Uri): ImportResult {
        val fileName = queryDisplayName(context, uri) ?: "tema_clone_hero"
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".zip") -> importZip(context, uri, fileName)
            lower.endsWith(".ini") || lower.endsWith(".cfg") || lower.endsWith(".txt") -> {
                importSingleConfig(context, uri, fileName)
            }
            else -> {
                // Attempt to detect zip magic bytes if extension was stripped by file manager
                val isZip = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val head = ByteArray(2)
                        stream.read(head) == 2 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()
                    } ?: false
                }.getOrDefault(false)
                if (isZip) importZip(context, uri, fileName)
                else importSingleConfig(context, uri, fileName)
            }
        }
    }

    private fun importSingleConfig(context: Context, uri: Uri, fileName: String): ImportResult {
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use { readTextLimited(it.readBytes()) }
        }.getOrNull()
        if (text.isNullOrBlank()) {
            return ImportResult.Error("No se pudo leer el archivo de tema.")
        }
        val baseName = fileName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Tema Clone Hero" }
        val ext = if (fileName.lowercase().endsWith(".cfg")) ".CFG" else ".INI"
        val id = hashId("single_$baseName")
        val dir = File(themesRoot(context), id).apply { deleteRecursively(); mkdirs() }
        val theme = CloneHeroThemeParser.parse(
            text = text,
            fallbackName = baseName,
            themeId = id,
            sourceType = ext,
            folderPath = dir.absolutePath
        )
        writeMetaJson(File(dir, META_FILE), theme)
        return ImportResult.Success(listOf(theme), "Tema importado: ${theme.name}")
    }

    private fun importZip(context: Context, uri: Uri, zipName: String): ImportResult {
        val groups = linkedMapOf<String, MutableMap<String, ByteArray>>()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val normPath = entry.name.replace('\\', '/').trimStart('/')
                            val base = normPath.substringAfterLast('/')
                            val lowerBase = base.lowercase()
                            val isConfig = lowerBase.endsWith(".ini") || lowerBase.endsWith(".cfg")
                            val isImage = isThemeImage(lowerBase)
                            if (isConfig || isImage) {
                                val folder = if ('/' in normPath) normPath.substringBeforeLast('/') else ""
                                val cap = if (isConfig) MAX_TEXT_BYTES else 12 * 1024 * 1024
                                val bytes = readEntryBytes(zis, cap)
                                if (bytes.isNotEmpty()) {
                                    groups.getOrPut(folder) { linkedMapOf() }[base] = bytes
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        }.onFailure {
            return ImportResult.Error("No se pudo abrir el paquete .zip del tema.")
        }

        if (groups.isEmpty()) {
            return ImportResult.Error("El archivo .zip no contiene perfiles .ini/.cfg ni texturas de tema.")
        }

        val imported = mutableListOf<CloneHeroTheme>()
        val rootZipName = zipName.substringBeforeLast('.').replace('_', ' ').trim()
        for ((folderKey, files) in groups) {
            // Skip GHLarp shared fallback folder when batch-importing a pack
            val folderLeaf = folderKey.substringAfterLast('/').ifEmpty { rootZipName }
            if (folderLeaf.equals("fallback", ignoreCase = true) && groups.size > 1) continue

            val configPair = pickBestConfigFile(files)
            val hwPair = pickBestHighwayFile(files)
            val bgPair = pickBestBackgroundFile(files)
            if (configPair == null && hwPair == null && bgPair == null) continue

            val id = hashId("zip_${rootZipName}_$folderKey")
            val dir = File(themesRoot(context), id).apply { deleteRecursively(); mkdirs() }
            val hwPath = hwPair?.second?.let { saveDownscaledImage(it, File(dir, "highway.jpg"), MAX_HW_DIM_PX, keepAlpha = true, pngTarget = File(dir, "highway.png")) }
            val bgPath = bgPair?.second?.let { saveDownscaledImage(it, File(dir, "background.jpg"), MAX_BG_DIM_PX, keepAlpha = false, pngTarget = null) }
            val configText = configPair?.second?.let { readTextLimited(it) }.orEmpty()
            val srcType = when {
                folderKey.contains("ghlarp", ignoreCase = true) || hwPath != null -> "GHLARP"
                configPair?.first?.lowercase()?.endsWith(".cfg") == true -> ".CFG"
                else -> ".INI"
            }
            val theme = CloneHeroThemeParser.parse(
                text = configText,
                fallbackName = folderLeaf.ifEmpty { "Tema Clone Hero" },
                themeId = id,
                sourceType = srcType,
                highwayImagePath = hwPath,
                backgroundImagePath = bgPath,
                folderPath = dir.absolutePath
            )
            writeMetaJson(File(dir, META_FILE), theme)
            imported.add(theme)
        }

        return if (imported.isNotEmpty()) {
            ImportResult.Success(
                imported,
                if (imported.size == 1) "Tema importado: ${imported.first().name}"
                else "Temas importados: ${imported.size}"
            )
        } else {
            ImportResult.Error("No se encontraron temas válidos en el .zip.")
        }
    }

    private data class TreeNode(
        val uri: Uri,
        val documentId: String,
        val name: String,
        val isDirectory: Boolean
    )

    private fun listTreeChildren(
        context: Context,
        treeUri: Uri,
        parentDocId: String
    ): List<TreeNode> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val result = mutableListOf<TreeNode>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) else null
                    if (docId.isNullOrBlank()) continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    result.add(TreeNode(docUri, docId, name, isDir))
                }
            }
        }
        return result
    }

    private fun queryTreeRootNode(context: Context, treeUri: Uri): TreeNode? {
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val rootName = queryDisplayName(context, rootUri).orEmpty()
        return TreeNode(rootUri, rootDocId, rootName, isDirectory = true)
    }

    fun importFromFolder(context: Context, treeUri: Uri): ImportResult {
        val rootNode = queryTreeRootNode(context, treeUri)
            ?: return ImportResult.Error("No se pudo acceder a la carpeta seleccionada.")

        val candidateFolders = mutableListOf<Pair<TreeNode, List<TreeNode>>>()
        val seenDirs = mutableSetOf<String>()

        fun scan(dir: TreeNode, depth: Int) {
            if (depth > 3) return
            if (!seenDirs.add(dir.documentId)) return
            val children = listTreeChildren(context, treeUri, dir.documentId)
            val filesOnly = children.filter { !it.isDirectory }
            val hasThemeFiles = filesOnly.any { f ->
                val n = f.name.lowercase()
                n.endsWith(".ini") || n.endsWith(".cfg") || isHighwayFileName(n) || isBackgroundFileName(n)
            }
            if (hasThemeFiles) {
                candidateFolders.add(dir to filesOnly)
            }
            for (c in children) {
                if (c.isDirectory) {
                    val cname = c.name.lowercase()
                    if (cname == "fallback" && depth > 0) continue
                    scan(c, depth + 1)
                }
            }
        }
        scan(rootNode, 0)

        if (candidateFolders.isEmpty()) {
            return ImportResult.Error("No se encontraron archivos .ini, .cfg ni texturas highway/background en esta carpeta.")
        }

        val imported = mutableListOf<CloneHeroTheme>()
        for ((folder, children) in candidateFolders) {
            val folderName = folder.name.replace('_', ' ').trim().ifEmpty { "Tema Clone Hero" }

            // Check if folder contains multiple standalone .ini/.cfg color profiles (e.g., Custom/Colors or ghlarp/gamecolors)
            val cfgFiles = children.filter {
                val n = it.name.lowercase()
                n.endsWith(".ini") || n.endsWith(".cfg")
            }
            val hwDoc = children.firstOrNull { isHighwayFileName(it.name.lowercase()) }
            val bgDoc = children.firstOrNull { isBackgroundFileName(it.name.lowercase()) }

            if (cfgFiles.size > 1 && hwDoc == null && bgDoc == null) {
                for (cfg in cfgFiles) {
                    val text = runCatching {
                        context.contentResolver.openInputStream(cfg.uri)?.use { readTextLimited(it.readBytes()) }
                    }.getOrNull() ?: continue
                    val base = cfg.name.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { folderName }
                    val id = hashId("cfg_${cfg.uri}")
                    val dir = File(themesRoot(context), id).apply { deleteRecursively(); mkdirs() }
                    val ext = if (cfg.name.lowercase().endsWith(".cfg")) ".CFG" else ".INI"
                    val theme = CloneHeroThemeParser.parse(text, base, id, ext, folderPath = dir.absolutePath)
                    writeMetaJson(File(dir, META_FILE), theme)
                    imported.add(theme)
                }
            } else {
                val configDoc = cfgFiles.firstOrNull {
                    val n = it.name.lowercase()
                    n == "theme.ini" || n == "colors.ini" || n == "config.ini"
                } ?: cfgFiles.firstOrNull()
                if (configDoc == null && hwDoc == null && bgDoc == null) continue

                val id = hashId("dir_${folder.uri}")
                val dir = File(themesRoot(context), id).apply { deleteRecursively(); mkdirs() }
                val configText = configDoc?.let { doc ->
                    runCatching {
                        context.contentResolver.openInputStream(doc.uri)?.use { readTextLimited(it.readBytes()) }
                    }.getOrNull()
                }.orEmpty()
                val hwPath = hwDoc?.let { doc ->
                    runCatching {
                        context.contentResolver.openInputStream(doc.uri)?.use { readEntryBytes(it, 12 * 1024 * 1024) }
                    }.getOrNull()?.let { bytes ->
                        saveDownscaledImage(bytes, File(dir, "highway.jpg"), MAX_HW_DIM_PX, keepAlpha = true, pngTarget = File(dir, "highway.png"))
                    }
                }
                val bgPath = bgDoc?.let { doc ->
                    runCatching {
                        context.contentResolver.openInputStream(doc.uri)?.use { readEntryBytes(it, 12 * 1024 * 1024) }
                    }.getOrNull()?.let { bytes ->
                        saveDownscaledImage(bytes, File(dir, "background.jpg"), MAX_BG_DIM_PX, keepAlpha = false, pngTarget = null)
                    }
                }
                val srcType = when {
                    hwPath != null || bgPath != null -> "GHLARP"
                    configDoc?.name?.lowercase()?.endsWith(".cfg") == true -> ".CFG"
                    else -> ".INI"
                }
                val theme = CloneHeroThemeParser.parse(
                    text = configText,
                    fallbackName = folderName,
                    themeId = id,
                    sourceType = srcType,
                    highwayImagePath = hwPath,
                    backgroundImagePath = bgPath,
                    folderPath = dir.absolutePath
                )
                writeMetaJson(File(dir, META_FILE), theme)
                imported.add(theme)
            }
        }

        return if (imported.isNotEmpty()) {
            ImportResult.Success(
                imported,
                if (imported.size == 1) "Tema importado: ${imported.first().name}"
                else "Temas importados: ${imported.size}"
            )
        } else {
            ImportResult.Error("No se pudieron importar temas desde esta carpeta.")
        }
    }

    private fun pickBestConfigFile(files: Map<String, ByteArray>): Pair<String, ByteArray>? {
        val preferred = listOf("theme.ini", "colors.ini", "config.ini", "settings.ini")
        for (p in preferred) {
            files.entries.firstOrNull { it.key.lowercase() == p }?.let { return it.toPair() }
        }
        return files.entries.firstOrNull {
            val l = it.key.lowercase()
            l.endsWith(".ini") || l.endsWith(".cfg")
        }?.toPair()
    }

    private fun pickBestHighwayFile(files: Map<String, ByteArray>): Pair<String, ByteArray>? =
        files.entries.firstOrNull { isHighwayFileName(it.key.lowercase()) }?.toPair()

    private fun pickBestBackgroundFile(files: Map<String, ByteArray>): Pair<String, ByteArray>? =
        files.entries.firstOrNull { isBackgroundFileName(it.key.lowercase()) }?.toPair()

    private fun isThemeImage(lowerName: String): Boolean =
        isHighwayFileName(lowerName) || isBackgroundFileName(lowerName)

    private fun isHighwayFileName(lowerName: String): Boolean {
        val isImg = lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp")
        return isImg && (lowerName.startsWith("highway") || lowerName.startsWith("fretboard") || lowerName.contains("neck"))
    }

    private fun isBackgroundFileName(lowerName: String): Boolean {
        val isImg = lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp")
        return isImg && (lowerName.startsWith("background") || lowerName.startsWith("bg.") || lowerName.startsWith("bg_") || lowerName.startsWith("stage"))
    }

    private fun saveDownscaledImage(
        rawBytes: ByteArray,
        jpgTarget: File,
        maxDimPx: Int,
        keepAlpha: Boolean,
        pngTarget: File?
    ): String? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDimPx) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null
            val saveAsPng = keepAlpha && pngTarget != null && bmp.hasAlpha()
            val outFile = if (saveAsPng) pngTarget!! else jpgTarget
            FileOutputStream(outFile).use { fos ->
                if (saveAsPng) bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                else bmp.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            bmp.recycle()
            outFile.absolutePath
        }.getOrNull()
    }

    private fun writeMetaJson(file: File, theme: CloneHeroTheme) {
        val obj = JSONObject().apply {
            put("id", theme.id)
            put("name", theme.name)
            put("sourceType", theme.sourceType)
            put("lanes", JSONArray(theme.laneColorsArgb))
            put("sustains", JSONArray(theme.sustainColorsArgb))
            theme.openNoteColorArgb?.let { put("openNote", it) }
            theme.accentArgb?.let { put("accent", it) }
            theme.starPowerArgb?.let { put("starPower", it) }
            theme.railArgb?.let { put("rail", it) }
            theme.flameArgb?.let { put("flame", it) }
            theme.deckTopArgb?.let { put("deckTop", it) }
            theme.deckBottomArgb?.let { put("deckBottom", it) }
            theme.highwayImagePath?.let { put("highwayImagePath", it) }
            theme.backgroundImagePath?.let { put("backgroundImagePath", it) }
            theme.folderPath?.let { put("folderPath", it) }
            theme.preferredGemStyle?.let { put("preferredGemStyle", it.name) }
        }
        file.writeText(obj.toString(), Charsets.UTF_8)
    }

    private fun readMetaJson(file: File, folderPath: String): CloneHeroTheme {
        val obj = JSONObject(file.readText(Charsets.UTF_8))
        val lanesArr = obj.optJSONArray("lanes")
        val lanes = if (lanesArr != null && lanesArr.length() == 5) {
            List(5) { lanesArr.getLong(it) }
        } else CloneHeroTheme.DEFAULT_LANE_COLORS_ARGB

        val susArr = obj.optJSONArray("sustains")
        val sustains = if (susArr != null && susArr.length() == 5) {
            List(5) { susArr.getLong(it) }
        } else lanes

        val hwPath = obj.optString("highwayImagePath", "").takeIf { it.isNotBlank() && File(it).exists() }
        val bgPath = obj.optString("backgroundImagePath", "").takeIf { it.isNotBlank() && File(it).exists() }
        val gemStyle = obj.optString("preferredGemStyle", "").takeIf { it.isNotBlank() }?.let {
            runCatching { GemStyle.valueOf(it) }.getOrNull()
        }

        return CloneHeroTheme(
            id = obj.getString("id"),
            name = obj.optString("name", "Tema Clone Hero"),
            sourceType = obj.optString("sourceType", "GHLARP"),
            laneColorsArgb = lanes,
            sustainColorsArgb = sustains,
            openNoteColorArgb = if (obj.has("openNote")) obj.getLong("openNote") else null,
            accentArgb = if (obj.has("accent")) obj.getLong("accent") else null,
            starPowerArgb = if (obj.has("starPower")) obj.getLong("starPower") else null,
            railArgb = if (obj.has("rail")) obj.getLong("rail") else null,
            flameArgb = if (obj.has("flame")) obj.getLong("flame") else null,
            deckTopArgb = if (obj.has("deckTop")) obj.getLong("deckTop") else null,
            deckBottomArgb = if (obj.has("deckBottom")) obj.getLong("deckBottom") else null,
            highwayImagePath = hwPath,
            backgroundImagePath = bgPath,
            folderPath = folderPath,
            preferredGemStyle = gemStyle
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun readTextLimited(bytes: ByteArray): String {
        val len = bytes.size.coerceAtMost(MAX_TEXT_BYTES)
        return String(bytes, 0, len, Charsets.UTF_8)
    }

    private fun readEntryBytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val n = input.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (n <= 0) break
            bos.write(buf, 0, n)
            total += n
        }
        return bos.toByteArray()
    }

    private fun hashId(seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        return "ch_" + digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private fun sanitizeId(id: String): String = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
}
