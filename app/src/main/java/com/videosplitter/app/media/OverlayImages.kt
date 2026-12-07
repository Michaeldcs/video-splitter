package com.videosplitter.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Imports a photo or a transparent PNG logo picked from the gallery into app-private storage,
 * so the export worker can still read it later (the picker's Uri permission does not outlive
 * the process). The copy is downscaled (long side ≤ [MAX_SIDE]) and, for logos, saved as PNG so
 * the alpha channel is kept exactly.
 */
object OverlayImages {
    const val MAX_SIDE = 1920

    data class Imported(val path: String, val aspect: Float)

    private fun dir(context: Context) = File(context.filesDir, "overlays").apply { mkdirs() }

    suspend fun import(context: Context, uri: Uri, isLogo: Boolean): Imported? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@runCatching null

            // Photos from the camera are often stored sideways with an EXIF rotation tag.
            val degrees = resolver.openInputStream(uri)?.use { s ->
                when (ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
            if (degrees != 0f) {
                val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
                if (rotated !== bmp) bmp.recycle()
                bmp = rotated
            }
            val longSide = maxOf(bmp.width, bmp.height)
            if (longSide > MAX_SIDE) {
                val f = MAX_SIDE.toFloat() / longSide
                val scaled = Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt().coerceAtLeast(1), (bmp.height * f).toInt().coerceAtLeast(1), true)
                if (scaled !== bmp) bmp.recycle()
                bmp = scaled
            }

            // PNG keeps transparency (logos, stickers, photos with alpha); opaque photos go to JPEG to stay small.
            val keepAlpha = isLogo || bmp.hasAlpha()
            val file = File(dir(context), UUID.randomUUID().toString() + if (keepAlpha) ".png" else ".jpg")
            file.outputStream().buffered().use { out ->
                bmp.compress(if (keepAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, if (keepAlpha) 100 else 92, out)
            }
            val result = Imported(file.absolutePath, bmp.width.toFloat() / bmp.height)
            bmp.recycle()
            result
        }.getOrNull()
    }

    /** Removes imported images that no layer of any pending job uses any more. */
    fun prune(context: Context, inUse: Set<String>) {
        dir(context).listFiles()?.forEach { if (it.absolutePath !in inUse) it.delete() }
    }
}
