package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.ui.theme.VisualThemePalette
import java.io.File

/**
 * Holds decoded Compose ImageBitmaps for the currently active Clone Hero / GHLarp / CloneZones theme.
 * Decoded once per theme switch so gameplay Canvas rendering stays strictly allocation-free at 60+ FPS.
 */
data class ThemeBitmaps(
    val highway: ImageBitmap? = null,
    val spHighway: ImageBitmap? = null,
    val sidebarLeft: ImageBitmap? = null,
    val sidebarRight: ImageBitmap? = null,
    val flame: ImageBitmap? = null,
    val openNote: ImageBitmap? = null,
    val notes: List<ImageBitmap?> = List(5) { null },
    val hopoNotes: List<ImageBitmap?> = List(5) { null },
    val tapNotes: List<ImageBitmap?> = List(5) { null },
    val spNotes: List<ImageBitmap?> = List(5) { null },
    val spHopoNotes: List<ImageBitmap?> = List(5) { null },
    val spTapNotes: List<ImageBitmap?> = List(5) { null },
    val frets: List<ImageBitmap?> = List(5) { null },
    val fretsPressed: List<ImageBitmap?> = List(5) { null }
)

private fun decodeThemeBitmap(path: String?): ImageBitmap? {
    if (path.isNullOrBlank()) return null
    return runCatching {
        val f = File(path)
        if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
    }.getOrNull()
}

@Composable
fun rememberThemeBitmaps(palette: VisualThemePalette): ThemeBitmaps {
    return remember(
        palette.highwayImagePath,
        palette.spHighwayImagePath,
        palette.sidebarLeftImagePath,
        palette.sidebarRightImagePath,
        palette.flameImagePath,
        palette.openNoteImagePath,
        palette.noteImagePaths,
        palette.hopoNoteImagePaths,
        palette.tapNoteImagePaths,
        palette.spNoteImagePaths,
        palette.spHopoImagePaths,
        palette.spTapImagePaths,
        palette.fretImagePaths,
        palette.fretPressedImagePaths
    ) {
        ThemeBitmaps(
            highway = decodeThemeBitmap(palette.highwayImagePath),
            spHighway = decodeThemeBitmap(palette.spHighwayImagePath),
            sidebarLeft = decodeThemeBitmap(palette.sidebarLeftImagePath),
            sidebarRight = decodeThemeBitmap(palette.sidebarRightImagePath),
            flame = decodeThemeBitmap(palette.flameImagePath),
            openNote = decodeThemeBitmap(palette.openNoteImagePath),
            notes = palette.noteImagePaths.map(::decodeThemeBitmap),
            hopoNotes = palette.hopoNoteImagePaths.map(::decodeThemeBitmap),
            tapNotes = palette.tapNoteImagePaths.map(::decodeThemeBitmap),
            spNotes = palette.spNoteImagePaths.map(::decodeThemeBitmap),
            spHopoNotes = palette.spHopoImagePaths.map(::decodeThemeBitmap),
            spTapNotes = palette.spTapImagePaths.map(::decodeThemeBitmap),
            frets = palette.fretImagePaths.map(::decodeThemeBitmap),
            fretsPressed = palette.fretPressedImagePaths.map(::decodeThemeBitmap)
        )
    }
}
