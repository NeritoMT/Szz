package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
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
 * Zero-permission SAF importer for Clone Hero color profiles (.ini / .cfg / .json),
 * GHLarp theme folders (including `ghlarp/themes/` with nested `notes/`, `frets/`,
 * `sidebars/`, `flames/`, `highway/`, `background/` subfolders), and theme .zip packs.
 * Images are safely downscaled and stored in app-private storage.
 */
object CloneHeroThemeImporter {

    private const val THEMES_DIR = "themes"
    private const val META_FILE = "theme_meta.json"
    private const val MAX_HW_DIM_PX = 1024
    private const val MAX_BG_DIM_PX = 1600
    private const val MAX_SPRITE_DIM_PX = 384
    private const val MAX_TEXT_BYTES = 512 * 1024
    private const val MAX_IMG_BYTES = 14 * 1024 * 1024

    private val ASSET_SUBFOLDERS = setOf(
        "notes", "note", "gems", "gem", "hopo", "hopos", "tap", "taps", "open",
        "frets", "fret", "strikers", "striker", "strikeline", "receptors", "receptor", "buttons", "button",
        "sidebars", "sidebar", "rails", "rail", "borders", "border",
        "flames", "flame", "hitflames", "hit_flames", "sparks", "spark", "fire", "effects", "fx",
        "highway", "highways", "fretboard", "fretboards", "neck", "necks", "track", "tracks",
        "background", "backgrounds", "bg", "bgs", "stage", "stages", "backdrop", "wallpapers",
        "hud", "ui", "colors", "color", "gamecolors", "textures", "texture", "images", "image", "img",
        "assets", "asset", "sprites", "sprite", "5fret", "guitar", "sp", "starpower", "star_power", "overdrive", "sustain", "sustains"
    )

    private val CONTAINER_FOLDERS = setOf(
        "themes", "theme", "ghlarp", "custom", "clone hero", "clonehero", "mods", "packs", "gamecolors", "colors"
    )

    sealed class ImportResult {
        data class Success(val imported: List<CloneHeroTheme>, val messageEs: String) : ImportResult()
        data class Error(val messageEs: String) : ImportResult()
    }

    private data class VirtualAsset(
        val relPath: String, // lowercase-safe relative path from theme root (e.g. "notes/note_green.png")
        val fileName: String,
        val readBytes: () -> ByteArray?
    )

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
            lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") -> {
                importSingleImageAsTheme(context, uri, fileName)
            }
            lower.endsWith(".ini") || lower.endsWith(".cfg") || lower.endsWith(".json") || lower.endsWith(".txt") -> {
                importSingleConfig(context, uri, fileName)
            }
            else -> {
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
        val ext = when {
            fileName.lowercase().endsWith(".cfg") -> ".CFG"
            fileName.lowercase().endsWith(".json") -> ".JSON"
            else -> ".INI"
        }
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
        return ImportResult.Success(listOf(theme), buildImportMessageEs(listOf(theme)))
    }

    private fun importSingleImageAsTheme(context: Context, uri: Uri, fileName: String): ImportResult {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { readEntryBytes(it, MAX_IMG_BYTES) }
        }.getOrNull() ?: return ImportResult.Error("No se pudo leer la imagen.")

        val baseName = fileName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Tema Imagen" }
        val lower = fileName.lowercase()
        val id = hashId("img_$baseName")
        val dir = File(themesRoot(context), id).apply { deleteRecursively(); mkdirs() }
        val isHw = isHighwayFileName(lower, "")
        val hwPath = if (isHw) saveDownscaledImage(bytes, File(dir, "highway.jpg"), MAX_HW_DIM_PX, keepAlpha = true, pngTarget = File(dir, "highway.png")) else null
        val bgPath = if (!isHw) saveDownscaledImage(bytes, File(dir, "background.jpg"), MAX_BG_DIM_PX, keepAlpha = false, pngTarget = null) else null
        var theme = CloneHeroThemeParser.parse(
            text = "",
            fallbackName = baseName,
            themeId = id,
            sourceType = "GHLARP",
            highwayImagePath = hwPath,
            backgroundImagePath = bgPath,
            folderPath = dir.absolutePath
        )
        theme = enrichColorsFromTextures(theme)
        writeMetaJson(File(dir, META_FILE), theme)
        return ImportResult.Success(listOf(theme), buildImportMessageEs(listOf(theme)))
    }

    private fun importZip(context: Context, uri: Uri, zipName: String): ImportResult {
        val rootZipName = zipName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Tema Clone Hero" }
        val grouped = linkedMapOf<String, MutableList<VirtualAsset>>()

        runCatching {
            context.contentResolver.openInputStream(uri)?.use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val normPath = entry.name.replace('\\', '/').trimStart('/')
                            val base = normPath.substringAfterLast('/')
                            val lowerBase = base.lowercase()
                            val isRelevant = isConfigFileName(lowerBase) || isAnyImageName(lowerBase)
                            if (isRelevant && !normPath.startsWith("__MACOSX/")) {
                                val segments = normPath.split('/').dropLast(1)
                                val themeRootPath = resolveThemeRootSegments(segments)
                                val relStart = themeRootPath.size
                                val relPath = normPath.split('/').drop(relStart).joinToString("/")
                                val cap = if (isConfigFileName(lowerBase)) MAX_TEXT_BYTES else MAX_IMG_BYTES
                                val bytes = readEntryBytes(zis, cap)
                                if (bytes.isNotEmpty()) {
                                    val groupKey = themeRootPath.joinToString("/")
                                    grouped.getOrPut(groupKey) { mutableListOf() }
                                        .add(VirtualAsset(relPath, base) { bytes })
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

        if (grouped.isEmpty()) {
            return ImportResult.Error("El .zip no contiene archivos .ini/.cfg/.json ni texturas de tema.")
        }

        val imported = mutableListOf<CloneHeroTheme>()
        for ((groupKey, assets) in grouped) {
            val leaf = groupKey.substringAfterLast('/').replace('_', ' ').trim()
            if (leaf.equals("fallback", ignoreCase = true) && grouped.size > 1) continue
            val fallbackName = leaf.ifEmpty { rootZipName }

            // If this folder only contains multiple standalone color configs (e.g. gamecolors/*.cfg)
            val cfgAssets = assets.filter { isConfigFileName(it.fileName.lowercase()) }
            val imgAssets = assets.filter { isAnyImageName(it.fileName.lowercase()) }
            if (cfgAssets.size > 1 && imgAssets.isEmpty()) {
                for (cfg in cfgAssets) {
                    val text = cfg.readBytes()?.let { readTextLimited(it) } ?: continue
                    val base = cfg.fileName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { fallbackName }
                    val id = hashId("zip_cfg_${rootZipName}_${groupKey}_${cfg.fileName}")
                    val dir = File(themesRoot(context), id).apply { deleteRecursively(); mkdirs() }
                    val ext = configSourceType(cfg.fileName.lowercase())
                    val theme = CloneHeroThemeParser.parse(text, base, id, ext, folderPath = dir.absolutePath)
                    writeMetaJson(File(dir, META_FILE), theme)
                    imported.add(theme)
                }
            } else {
                val id = hashId("zip_${rootZipName}_$groupKey")
                val theme = buildThemeFromAssets(context, id, fallbackName, assets) ?: continue
                imported.add(theme)
            }
        }

        return if (imported.isNotEmpty()) {
            ImportResult.Success(imported, buildImportMessageEs(imported))
        } else {
            ImportResult.Error("No se encontraron temas válidos en el .zip.")
        }
    }

    /**
     * Given folder path segments above a file, trims trailing asset subfolders
     * (like `notes/`, `frets/`, `sidebars/`, `highway/`) so all assets belong
     * to the single parent theme folder!
     */
    private fun resolveThemeRootSegments(dirSegments: List<String>): List<String> {
        var end = dirSegments.size
        while (end > 0) {
            val seg = dirSegments[end - 1].lowercase().trim()
            if (seg in ASSET_SUBFOLDERS) {
                end--
            } else {
                break
            }
        }
        return dirSegments.take(end)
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

        val grouped = linkedMapOf<String, Pair<String, MutableList<VirtualAsset>>>()
        val seenDirs = mutableSetOf<String>()

        fun scan(dir: TreeNode, pathSegments: List<String>, depth: Int) {
            if (depth > 6) return
            if (!seenDirs.add(dir.documentId)) return
            val children = listTreeChildren(context, treeUri, dir.documentId)

            for (c in children) {
                if (c.isDirectory) {
                    val cname = c.name.lowercase().trim()
                    if (cname == "fallback" && depth > 0) continue
                    scan(c, pathSegments + c.name, depth + 1)
                } else {
                    val lower = c.name.lowercase()
                    if (!isConfigFileName(lower) && !isAnyImageName(lower)) continue
                    val rootSegs = resolveThemeRootSegments(pathSegments)
                    val themeKey = rootSegs.joinToString("/")
                    val themeName = rootSegs.lastOrNull()?.replace('_', ' ')?.trim().orEmpty()
                        .ifEmpty { rootNode.name.replace('_', ' ').trim().ifEmpty { "Tema Clone Hero" } }
                    val relSub = pathSegments.drop(rootSegs.size)
                    val relPath = (relSub + c.name).joinToString("/")
                    val cap = if (isConfigFileName(lower)) MAX_TEXT_BYTES else MAX_IMG_BYTES
                    val asset = VirtualAsset(relPath, c.name) {
                        runCatching {
                            context.contentResolver.openInputStream(c.uri)?.use { readEntryBytes(it, cap) }
                        }.getOrNull()
                    }
                    grouped.getOrPut(themeKey) { themeName to mutableListOf() }.second.add(asset)
                }
            }
        }
        scan(rootNode, emptyList(), 0)

        if (grouped.isEmpty()) {
            return ImportResult.Error("No se encontraron archivos .ini, .cfg, .json ni texturas de tema en esta carpeta.")
        }

        val imported = mutableListOf<CloneHeroTheme>()
        for ((themeKey, pair) in grouped) {
            val (folderName, assets) = pair
            val folderLower = themeKey.substringAfterLast('/').lowercase().trim()
            if (folderLower in CONTAINER_FOLDERS && assets.none { isAnyImageName(it.fileName.lowercase()) } && grouped.size > 1) {
                // Keep scanning configs inside container folder (e.g. gamecolors/) below
            }
            val cfgAssets = assets.filter { isConfigFileName(it.fileName.lowercase()) }
            val imgAssets = assets.filter { isAnyImageName(it.fileName.lowercase()) }

            if (cfgAssets.size > 1 && imgAssets.isEmpty()) {
                for (cfg in cfgAssets) {
                    val text = cfg.readBytes()?.let { readTextLimited(it) } ?: continue
                    val base = cfg.fileName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { folderName }
                    val id = hashId("cfg_${treeUri}_${themeKey}_${cfg.fileName}")
                    val dir = File(themesRoot(context), id).apply { deleteRecursively(); mkdirs() }
                    val ext = configSourceType(cfg.fileName.lowercase())
                    val theme = CloneHeroThemeParser.parse(text, base, id, ext, folderPath = dir.absolutePath)
                    writeMetaJson(File(dir, META_FILE), theme)
                    imported.add(theme)
                }
            } else {
                val id = hashId("dir_${treeUri}_$themeKey")
                val theme = buildThemeFromAssets(context, id, folderName, assets) ?: continue
                imported.add(theme)
            }
        }

        return if (imported.isNotEmpty()) {
            ImportResult.Success(imported, buildImportMessageEs(imported))
        } else {
            ImportResult.Error("No se pudieron importar temas desde esta carpeta.")
        }
    }

    private fun buildThemeFromAssets(
        context: Context,
        themeId: String,
        fallbackName: String,
        assets: List<VirtualAsset>
    ): CloneHeroTheme? {
        val configAsset = pickBestConfigAsset(assets)
        val hwAsset = assets.firstOrNull { isHighwayFileName(it.fileName.lowercase(), it.relPath.lowercase()) && !isSpHighwayFileName(it.fileName.lowercase()) }
        val spHwAsset = assets.firstOrNull { isSpHighwayFileName(it.fileName.lowercase()) }
        val bgAsset = assets.firstOrNull { isBackgroundFileName(it.fileName.lowercase(), it.relPath.lowercase()) }
        val sidebarLeftAsset = assets.firstOrNull { isSidebarLeftFileName(it.fileName.lowercase(), it.relPath.lowercase()) }
        val sidebarRightAsset = assets.firstOrNull { isSidebarRightFileName(it.fileName.lowercase(), it.relPath.lowercase()) }
            ?: sidebarLeftAsset
        val flameAsset = assets.firstOrNull { isFlameFileName(it.fileName.lowercase(), it.relPath.lowercase()) }
        val openNoteAsset = assets.firstOrNull { isOpenNoteFileName(it.fileName.lowercase()) }

        val noteAssets = Array<VirtualAsset?>(5) { null }
        val hopoAssets = Array<VirtualAsset?>(5) { null }
        val tapAssets = Array<VirtualAsset?>(5) { null }
        val fretAssets = Array<VirtualAsset?>(5) { null }
        val fretPressedAssets = Array<VirtualAsset?>(5) { null }

        for (asset in assets) {
            val lower = asset.fileName.lowercase()
            if (!isAnyImageName(lower)) continue
            val rel = asset.relPath.lowercase()
            val lane = detectLaneFromFileName(lower) ?: continue

            when {
                isHopoFileName(lower, rel) -> if (hopoAssets[lane] == null) hopoAssets[lane] = asset
                isTapFileName(lower, rel) -> if (tapAssets[lane] == null) tapAssets[lane] = asset
                isFretPressedFileName(lower, rel) -> if (fretPressedAssets[lane] == null) fretPressedAssets[lane] = asset
                isFretFileName(lower, rel) -> if (fretAssets[lane] == null) fretAssets[lane] = asset
                isNoteFileName(lower, rel) -> if (noteAssets[lane] == null) noteAssets[lane] = asset
            }
        }

        val hasAnything = configAsset != null || hwAsset != null || spHwAsset != null || bgAsset != null ||
            sidebarLeftAsset != null || flameAsset != null || openNoteAsset != null ||
            noteAssets.any { it != null } || hopoAssets.any { it != null } || tapAssets.any { it != null } ||
            fretAssets.any { it != null } || fretPressedAssets.any { it != null }
        if (!hasAnything) return null

        val dir = File(themesRoot(context), themeId).apply { deleteRecursively(); mkdirs() }

        val configText = configAsset?.readBytes()?.let { readTextLimited(it) }.orEmpty()
        val hwPath = hwAsset?.readBytes()?.let {
            saveDownscaledImage(it, File(dir, "highway.jpg"), MAX_HW_DIM_PX, keepAlpha = true, pngTarget = File(dir, "highway.png"))
        }
        val spHwPath = spHwAsset?.readBytes()?.let {
            saveDownscaledImage(it, File(dir, "sp_highway.jpg"), MAX_HW_DIM_PX, keepAlpha = true, pngTarget = File(dir, "sp_highway.png"))
        }
        val bgPath = bgAsset?.readBytes()?.let {
            saveDownscaledImage(it, File(dir, "background.jpg"), MAX_BG_DIM_PX, keepAlpha = false, pngTarget = null)
        }
        val sideLeftPath = sidebarLeftAsset?.readBytes()?.let {
            saveDownscaledImage(it, File(dir, "sidebar_left.png"), MAX_HW_DIM_PX, keepAlpha = true, pngTarget = File(dir, "sidebar_left.png"), forcePng = true)
        }
        val sideRightPath = if (sidebarRightAsset != null && sidebarRightAsset === sidebarLeftAsset) {
            sideLeftPath
        } else {
            sidebarRightAsset?.readBytes()?.let {
                saveDownscaledImage(it, File(dir, "sidebar_right.png"), MAX_HW_DIM_PX, keepAlpha = true, pngTarget = File(dir, "sidebar_right.png"), forcePng = true)
            }
        }
        val flamePath = flameAsset?.readBytes()?.let {
            saveDownscaledImage(it, File(dir, "flame.png"), MAX_SPRITE_DIM_PX, keepAlpha = true, pngTarget = File(dir, "flame.png"), forcePng = true)
        }
        val openNotePath = openNoteAsset?.readBytes()?.let {
            saveDownscaledImage(it, File(dir, "open_note.png"), MAX_HW_DIM_PX, keepAlpha = true, pngTarget = File(dir, "open_note.png"), forcePng = true)
        }

        val notePaths = noteAssets.mapIndexed { idx, a ->
            a?.readBytes()?.let { saveDownscaledImage(it, File(dir, "note_$idx.png"), MAX_SPRITE_DIM_PX, keepAlpha = true, pngTarget = File(dir, "note_$idx.png"), forcePng = true) }
        }
        val hopoPaths = hopoAssets.mapIndexed { idx, a ->
            a?.readBytes()?.let { saveDownscaledImage(it, File(dir, "hopo_$idx.png"), MAX_SPRITE_DIM_PX, keepAlpha = true, pngTarget = File(dir, "hopo_$idx.png"), forcePng = true) }
        }
        val tapPaths = tapAssets.mapIndexed { idx, a ->
            a?.readBytes()?.let { saveDownscaledImage(it, File(dir, "tap_$idx.png"), MAX_SPRITE_DIM_PX, keepAlpha = true, pngTarget = File(dir, "tap_$idx.png"), forcePng = true) }
        }
        val fretPaths = fretAssets.mapIndexed { idx, a ->
            a?.readBytes()?.let { saveDownscaledImage(it, File(dir, "fret_$idx.png"), MAX_SPRITE_DIM_PX, keepAlpha = true, pngTarget = File(dir, "fret_$idx.png"), forcePng = true) }
        }
        val fretPressedPaths = fretPressedAssets.mapIndexed { idx, a ->
            a?.readBytes()?.let { saveDownscaledImage(it, File(dir, "fret_press_$idx.png"), MAX_SPRITE_DIM_PX, keepAlpha = true, pngTarget = File(dir, "fret_press_$idx.png"), forcePng = true) }
        }

        val hasTexture = hwPath != null || spHwPath != null || bgPath != null || sideLeftPath != null ||
            flamePath != null || openNotePath != null || notePaths.any { it != null } || fretPaths.any { it != null }
        val srcType = when {
            hasTexture -> "GHLARP"
            configAsset != null -> configSourceType(configAsset.fileName.lowercase())
            else -> ".INI"
        }

        var theme = CloneHeroThemeParser.parse(
            text = configText,
            fallbackName = fallbackName,
            themeId = themeId,
            sourceType = srcType,
            highwayImagePath = hwPath,
            spHighwayImagePath = spHwPath,
            sidebarLeftImagePath = sideLeftPath,
            sidebarRightImagePath = sideRightPath,
            flameImagePath = flamePath,
            noteImagePaths = notePaths,
            hopoNoteImagePaths = hopoPaths,
            tapNoteImagePaths = tapPaths,
            openNoteImagePath = openNotePath,
            fretImagePaths = fretPaths,
            fretPressedImagePaths = fretPressedPaths,
            backgroundImagePath = bgPath,
            folderPath = dir.absolutePath
        )
        theme = enrichColorsFromTextures(theme)
        writeMetaJson(File(dir, META_FILE), theme)
        return theme
    }

    /**
     * Samples dominant/vibrant colors from imported PNG/JPG textures so even image-only
     * themes without explicit .ini colors unmistakably shift the highway, rails, flames,
     * and UI accent palette.
     */
    private fun enrichColorsFromTextures(theme: CloneHeroTheme): CloneHeroTheme {
        val deckTop = theme.deckTopArgb ?: theme.highwayImagePath?.let { sampleAverageColor(it, darkBias = true) }
        val deckBot = theme.deckBottomArgb ?: deckTop?.let { CloneHeroThemeParser.darkenArgb(it, 0.45f) }
        val railCol = theme.railArgb ?: theme.sidebarLeftImagePath?.let { sampleVibrantColor(it) }
        val flameCol = theme.flameArgb ?: theme.flameImagePath?.let { sampleVibrantColor(it) }
        val spCol = theme.starPowerArgb ?: theme.spHighwayImagePath?.let { sampleVibrantColor(it) }
        val bgCol = theme.backgroundArgb ?: theme.backgroundImagePath?.let { sampleAverageColor(it, darkBias = true) }
        val surfaceCol = theme.surfaceArgb ?: bgCol?.let { lightenSlightly(it, 1.35f) }
        val accentCol = theme.accentArgb
            ?: flameCol
            ?: theme.backgroundImagePath?.let { sampleVibrantColor(it) }
            ?: theme.highwayImagePath?.let { sampleVibrantColor(it) }
            ?: railCol

        val updatedLanes = theme.laneColorsArgb.toMutableList()
        if (!theme.hasExplicitColors) {
            for (i in 0..4) {
                val p = theme.noteImagePaths.getOrNull(i) ?: theme.fretImagePaths.getOrNull(i)
                if (p != null) {
                    sampleVibrantColor(p)?.let { updatedLanes[i] = it }
                }
            }
        }
        val updatedSustains = if (theme.hasExplicitColors) theme.sustainColorsArgb else updatedLanes.toList()

        return theme.copy(
            laneColorsArgb = updatedLanes,
            sustainColorsArgb = updatedSustains,
            deckTopArgb = deckTop,
            deckBottomArgb = deckBot,
            railArgb = railCol,
            flameArgb = flameCol,
            starPowerArgb = spCol,
            backgroundArgb = bgCol,
            surfaceArgb = surfaceCol,
            accentArgb = accentCol
        )
    }

    private fun sampleAverageColor(path: String, darkBias: Boolean): Long? = runCatching {
        val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
        val bmp = BitmapFactory.decodeFile(path, opts) ?: return null
        val stepX = maxOf(1, bmp.width / 24)
        val stepY = maxOf(1, bmp.height / 24)
        var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0L
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val px = bmp.getPixel(x, y)
                if (AndroidColor.alpha(px) > 100) {
                    rSum += AndroidColor.red(px)
                    gSum += AndroidColor.green(px)
                    bSum += AndroidColor.blue(px)
                    count++
                }
                x += stepX
            }
            y += stepY
        }
        bmp.recycle()
        if (count == 0L) return null
        val factor = if (darkBias) 0.55f else 1f
        val r = ((rSum / count) * factor).toLong().coerceIn(4L, 240L)
        val g = ((gSum / count) * factor).toLong().coerceIn(4L, 240L)
        val b = ((bSum / count) * factor).toLong().coerceIn(4L, 240L)
        (0xFFL shl 24) or (r shl 16) or (g shl 8) or b
    }.getOrNull()

    private fun sampleVibrantColor(path: String): Long? = runCatching {
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        val bmp = BitmapFactory.decodeFile(path, opts) ?: return null
        val hsv = FloatArray(3)
        var bestScore = -1f
        var bestColor: Int? = null
        val stepX = maxOf(1, bmp.width / 28)
        val stepY = maxOf(1, bmp.height / 28)
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val px = bmp.getPixel(x, y)
                val a = AndroidColor.alpha(px)
                if (a > 160) {
                    AndroidColor.colorToHSV(px, hsv)
                    val sat = hsv[1]
                    val valB = hsv[2]
                    if (valB > 0.25f) {
                        val score = sat * 1.4f + valB * 0.6f
                        if (score > bestScore) {
                            bestScore = score
                            bestColor = px
                        }
                    }
                }
                x += stepX
            }
            y += stepY
        }
        bmp.recycle()
        bestColor?.let { (0xFF000000L or (it.toLong() and 0x00FFFFFFL)) }
    }.getOrNull()

    private fun lightenSlightly(argb: Long, factor: Float): Long {
        val r = (((argb ushr 16) and 0xFFL) * factor + 10L).toLong().coerceIn(10L, 65L)
        val g = (((argb ushr 8) and 0xFFL) * factor + 10L).toLong().coerceIn(10L, 65L)
        val b = ((argb and 0xFFL) * factor + 12L).toLong().coerceIn(12L, 75L)
        return (0xFFL shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun buildImportMessageEs(imported: List<CloneHeroTheme>): String {
        if (imported.size == 1) {
            val t = imported.first()
            val feats = t.visualFeatureLabelsEs()
            return if (feats.isNotEmpty()) {
                "Tema aplicado: ${t.name} (${feats.joinToString(", ")})"
            } else {
                "Tema importado: ${t.name} (sin colores ni texturas detectados)"
            }
        }
        return "Temas importados: ${imported.size}"
    }

    private fun pickBestConfigAsset(assets: List<VirtualAsset>): VirtualAsset? {
        val preferred = listOf("theme.ini", "colors.ini", "config.ini", "settings.ini", "theme.json", "colors.json")
        for (p in preferred) {
            assets.firstOrNull { it.fileName.lowercase() == p }?.let { return it }
        }
        return assets.firstOrNull { isConfigFileName(it.fileName.lowercase()) }
    }

    private fun configSourceType(lowerName: String): String = when {
        lowerName.endsWith(".cfg") -> ".CFG"
        lowerName.endsWith(".json") -> ".JSON"
        else -> ".INI"
    }

    private fun isConfigFileName(lowerName: String): Boolean =
        lowerName.endsWith(".ini") || lowerName.endsWith(".cfg") || lowerName.endsWith(".json")

    private fun isAnyImageName(lowerName: String): Boolean =
        lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp")

    private fun isSpHighwayFileName(lowerName: String): Boolean {
        if (!isAnyImageName(lowerName)) return false
        return ("highway" in lowerName || "neck" in lowerName || "fretboard" in lowerName) &&
            ("sp" in lowerName || "starpower" in lowerName || "star_power" in lowerName || "overdrive" in lowerName)
    }

    private fun isHighwayFileName(lowerName: String, relPath: String): Boolean {
        if (!isAnyImageName(lowerName)) return false
        return lowerName.startsWith("highway") ||
            lowerName.startsWith("fretboard") ||
            lowerName.contains("neck") ||
            lowerName.startsWith("hw.") ||
            lowerName.startsWith("hw_") ||
            relPath.contains("/highway/") ||
            relPath.startsWith("highway/") ||
            relPath.contains("/fretboard/") ||
            relPath.startsWith("fretboard/")
    }

    private fun isBackgroundFileName(lowerName: String, relPath: String): Boolean {
        if (!isAnyImageName(lowerName)) return false
        return lowerName.startsWith("background") ||
            lowerName.startsWith("bg.") ||
            lowerName.startsWith("bg_") ||
            lowerName.startsWith("stage") ||
            lowerName.startsWith("backdrop") ||
            lowerName.startsWith("wallpaper") ||
            relPath.contains("/background/") ||
            relPath.startsWith("background/") ||
            relPath.contains("/backgrounds/") ||
            relPath.startsWith("backgrounds/")
    }

    private fun isSidebarLeftFileName(lowerName: String, relPath: String): Boolean {
        if (!isAnyImageName(lowerName)) return false
        if ("right" in lowerName) return false
        return "sidebar" in lowerName ||
            "rail" in lowerName ||
            relPath.contains("sidebar") ||
            relPath.contains("/rails/") ||
            relPath.startsWith("rails/")
    }

    private fun isSidebarRightFileName(lowerName: String, relPath: String): Boolean {
        if (!isAnyImageName(lowerName)) return false
        if ("left" in lowerName) return false
        return ("sidebar" in lowerName && "right" in lowerName) ||
            ("rail" in lowerName && "right" in lowerName)
    }

    private fun isFlameFileName(lowerName: String, relPath: String): Boolean {
        if (!isAnyImageName(lowerName)) return false
        return "flame" in lowerName ||
            "hitflame" in lowerName ||
            "hit_flame" in lowerName ||
            "fire" in lowerName ||
            relPath.contains("/flame") ||
            relPath.startsWith("flame")
    }

    private fun isOpenNoteFileName(lowerName: String): Boolean {
        if (!isAnyImageName(lowerName)) return false
        return lowerName.startsWith("open_note") ||
            lowerName.startsWith("open_hopo") ||
            lowerName.startsWith("note_open") ||
            lowerName == "open.png"
    }

    private fun detectLaneFromFileName(lowerName: String): Int? = when {
        "green" in lowerName -> 0
        "red" in lowerName -> 1
        "yellow" in lowerName -> 2
        "blue" in lowerName -> 3
        "orange" in lowerName -> 4
        else -> null
    }

    private fun isHopoFileName(lowerName: String, relPath: String): Boolean =
        "hopo" in lowerName || relPath.contains("/hopo")

    private fun isTapFileName(lowerName: String, relPath: String): Boolean =
        "tap_" in lowerName || "_tap" in lowerName || relPath.contains("/tap")

    private fun isFretPressedFileName(lowerName: String, relPath: String): Boolean {
        val isFret = isFretFileName(lowerName, relPath)
        return isFret && ("press" in lowerName || "lit" in lowerName || "active" in lowerName || "down" in lowerName || "hit" in lowerName)
    }

    private fun isFretFileName(lowerName: String, relPath: String): Boolean {
        if ("fretboard" in lowerName) return false
        return "fret_" in lowerName ||
            "button_" in lowerName ||
            "striker_" in lowerName ||
            "receptor_" in lowerName ||
            relPath.contains("/frets/") ||
            relPath.startsWith("frets/") ||
            relPath.contains("/strikers/") ||
            relPath.startsWith("strikers/") ||
            relPath.contains("/receptors/") ||
            relPath.startsWith("receptors/")
    }

    private fun isNoteFileName(lowerName: String, relPath: String): Boolean {
        if (isFretFileName(lowerName, relPath) || isFlameFileName(lowerName, relPath) || isOpenNoteFileName(lowerName)) return false
        return "note_" in lowerName ||
            "gem_" in lowerName ||
            relPath.contains("/notes/") ||
            relPath.startsWith("notes/") ||
            relPath.contains("/gems/") ||
            relPath.startsWith("gems/")
    }

    private fun saveDownscaledImage(
        rawBytes: ByteArray,
        jpgTarget: File,
        maxDimPx: Int,
        keepAlpha: Boolean,
        pngTarget: File?,
        forcePng: Boolean = false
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
            val saveAsPng = forcePng || (keepAlpha && pngTarget != null && bmp.hasAlpha())
            val outFile = if (saveAsPng && pngTarget != null) pngTarget else jpgTarget
            FileOutputStream(outFile).use { fos ->
                if (saveAsPng) bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                else bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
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
            theme.accentSecondaryArgb?.let { put("accentSecondary", it) }
            theme.starPowerArgb?.let { put("starPower", it) }
            theme.railArgb?.let { put("rail", it) }
            theme.flameArgb?.let { put("flame", it) }
            theme.deckTopArgb?.let { put("deckTop", it) }
            theme.deckBottomArgb?.let { put("deckBottom", it) }
            theme.backgroundArgb?.let { put("background", it) }
            theme.surfaceArgb?.let { put("surface", it) }
            theme.highwayImagePath?.let { put("highwayImagePath", it) }
            theme.spHighwayImagePath?.let { put("spHighwayImagePath", it) }
            theme.sidebarLeftImagePath?.let { put("sidebarLeftImagePath", it) }
            theme.sidebarRightImagePath?.let { put("sidebarRightImagePath", it) }
            theme.flameImagePath?.let { put("flameImagePath", it) }
            theme.openNoteImagePath?.let { put("openNoteImagePath", it) }
            theme.backgroundImagePath?.let { put("backgroundImagePath", it) }
            theme.folderPath?.let { put("folderPath", it) }
            theme.preferredGemStyle?.let { put("preferredGemStyle", it.name) }
            put("hasExplicitColors", theme.hasExplicitColors)
            put("noteImagePaths", JSONArray(theme.noteImagePaths.map { it ?: "" }))
            put("hopoNoteImagePaths", JSONArray(theme.hopoNoteImagePaths.map { it ?: "" }))
            put("tapNoteImagePaths", JSONArray(theme.tapNoteImagePaths.map { it ?: "" }))
            put("fretImagePaths", JSONArray(theme.fretImagePaths.map { it ?: "" }))
            put("fretPressedImagePaths", JSONArray(theme.fretPressedImagePaths.map { it ?: "" }))
        }
        file.writeText(obj.toString(), Charsets.UTF_8)
    }

    private fun readPathList(obj: JSONObject, key: String): List<String?> {
        val arr = obj.optJSONArray(key) ?: return List(5) { null }
        return List(5) { idx ->
            val p = if (idx < arr.length()) arr.optString(idx, "") else ""
            p.takeIf { it.isNotBlank() && File(it).exists() }
        }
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

        fun existingPath(key: String): String? =
            obj.optString(key, "").takeIf { it.isNotBlank() && File(it).exists() }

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
            accentSecondaryArgb = if (obj.has("accentSecondary")) obj.getLong("accentSecondary") else null,
            starPowerArgb = if (obj.has("starPower")) obj.getLong("starPower") else null,
            railArgb = if (obj.has("rail")) obj.getLong("rail") else null,
            flameArgb = if (obj.has("flame")) obj.getLong("flame") else null,
            deckTopArgb = if (obj.has("deckTop")) obj.getLong("deckTop") else null,
            deckBottomArgb = if (obj.has("deckBottom")) obj.getLong("deckBottom") else null,
            backgroundArgb = if (obj.has("background")) obj.getLong("background") else null,
            surfaceArgb = if (obj.has("surface")) obj.getLong("surface") else null,
            highwayImagePath = existingPath("highwayImagePath"),
            spHighwayImagePath = existingPath("spHighwayImagePath"),
            sidebarLeftImagePath = existingPath("sidebarLeftImagePath"),
            sidebarRightImagePath = existingPath("sidebarRightImagePath"),
            flameImagePath = existingPath("flameImagePath"),
            noteImagePaths = readPathList(obj, "noteImagePaths"),
            hopoNoteImagePaths = readPathList(obj, "hopoNoteImagePaths"),
            tapNoteImagePaths = readPathList(obj, "tapNoteImagePaths"),
            openNoteImagePath = existingPath("openNoteImagePath"),
            fretImagePaths = readPathList(obj, "fretImagePaths"),
            fretPressedImagePaths = readPathList(obj, "fretPressedImagePaths"),
            backgroundImagePath = existingPath("backgroundImagePath"),
            folderPath = folderPath,
            preferredGemStyle = gemStyle,
            hasExplicitColors = obj.optBoolean("hasExplicitColors", false)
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
