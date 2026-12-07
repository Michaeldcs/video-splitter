package com.videosplitter.app.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.videosplitter.core.OutputNaming
import java.io.File

/**
 * A file being written into the public Movies / Music folders.
 * Android 10+: a pending MediaStore entry (no storage permission needed).
 * Android 8-9: a plain file (WRITE_EXTERNAL_STORAGE), shared through FileProvider.
 */
class OutputHandle internal constructor(
    private val context: Context,
    /** Content Uri that other apps can open (MediaStore or FileProvider). */
    val uri: Uri,
    private val legacyFile: File?,
    private val mimeType: String,
) {
    fun openForWrite(): ParcelFileDescriptor =
        if (legacyFile != null) {
            ParcelFileDescriptor.open(
                legacyFile,
                ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE,
            )
        } else {
            context.contentResolver.openFileDescriptor(uri, "rw") ?: error("Cannot open output $uri")
        }

    /** Makes the file visible in the gallery and returns its size in bytes. */
    fun publish(): Long {
        if (legacyFile != null) {
            MediaScannerConnection.scanFile(context, arrayOf(legacyFile.absolutePath), arrayOf(mimeType), null)
            return legacyFile.length()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val v = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            context.contentResolver.update(uri, v, null, null)
        }
        return runCatching { context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L }.getOrDefault(0L)
    }

    fun delete() {
        runCatching {
            if (legacyFile != null) legacyFile.delete() else context.contentResolver.delete(uri, null, null)
        }
    }
}

object OutputStore {

    fun createVideo(context: Context, folder: String, fileName: String): OutputHandle =
        create(context, folder, fileName, "video/mp4", isAudio = false)

    fun createAudio(context: Context, folder: String, fileName: String, mimeType: String): OutputHandle =
        create(context, folder, fileName, mimeType, isAudio = true)

    private fun create(context: Context, folder: String, fileName: String, mime: String, isAudio: Boolean): OutputHandle {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isAudio) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val relative = if (isAudio) OutputNaming.audioRelativePath(folder) else OutputNaming.videoRelativePath(folder)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(collection, values) ?: error("Could not create $fileName")
            return OutputHandle(context, uri, null, mime)
        }
        @Suppress("DEPRECATION")
        val base = Environment.getExternalStoragePublicDirectory(if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES)
        val dir = File(File(base, OutputNaming.APP_FOLDER), folder).apply { mkdirs() }
        val file = File(dir, fileName)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        return OutputHandle(context, uri, file, mime)
    }

    /** Human-readable place where the files end up, for the UI. */
    fun describeLocation(isAudio: Boolean, folder: String): String =
        if (isAudio) OutputNaming.audioRelativePath(folder) else OutputNaming.videoRelativePath(folder)
}

/** Copies a finished temporary file (from the re-encoder) into this output. */
fun OutputHandle.copyFileInto(file: java.io.File) {
    openForWrite().use { pfd ->
        java.io.FileOutputStream(pfd.fileDescriptor).use { out ->
            file.inputStream().use { it.copyTo(out, 256 * 1024) }
            out.flush()
        }
    }
}
