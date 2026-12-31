package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Safely copies and downscales a user-picked image from Android's zero-permission
 * Photo Picker into app-private storage so custom backgrounds load fast offline
 * with zero storage permissions and low memory usage.
 */
object BackgroundImageStore {

    private const val MAX_DIM_PX = 1600
    private const val BG_DIR = "backgrounds"

    private fun bgDir(context: Context): File =
        File(context.filesDir, BG_DIR).apply { mkdirs() }

    fun saveFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            // Pass 1: read image dimensions only
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > MAX_DIM_PX) {
                sampleSize *= 2
            }

            // Pass 2: decode safely downsampled bitmap
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val dir = bgDir(context)
            val uniqueName = "custom_stage_bg_${System.currentTimeMillis()}.jpg"
            val outFile = File(dir, uniqueName)
            // Write to a sibling temp file and swap cleanly so old background isn't corrupted on error
            val tempFile = File(dir, "$uniqueName.tmp")
            FileOutputStream(tempFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            decoded.recycle()
            if (!tempFile.renameTo(outFile)) {
                tempFile.copyTo(outFile, overwrite = true)
                tempFile.delete()
            }
            // Remove older background files after the new one is safely in place
            dir.listFiles()?.forEach { f ->
                if (f.absolutePath != outFile.absolutePath) f.delete()
            }
            outFile.absolutePath
        }.getOrNull()
    }

    fun clear(context: Context) {
        runCatching {
            bgDir(context).listFiles()?.forEach { it.delete() }
        }
    }
}
