package com.videosplitter.app.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Video frames for thumbnails and the filmstrip, via MediaMetadataRetriever.
 * Results are cached in memory; one retriever per source is reused while frames are requested.
 */
object Thumbnails {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val lock = Mutex()
    private var retrieverUri: Uri? = null
    private var retriever: MediaMetadataRetriever? = null

    fun cached(uri: Uri, timeUs: Long, widthPx: Int): Bitmap? = cache.get(key(uri, timeUs, widthPx))

    private fun key(uri: Uri, timeUs: Long, widthPx: Int) = "$uri@${timeUs / 100_000}@$widthPx"

    /** A frame near [timeUs], scaled to about [widthPx] wide. */
    suspend fun frame(context: Context, uri: Uri, timeUs: Long, widthPx: Int = 320): Bitmap? {
        val k = key(uri, timeUs, widthPx)
        cache.get(k)?.let { return it }
        return withContext(Dispatchers.IO) {
            lock.withLock {
                cache.get(k)?.let { return@withLock it }
                val bmp = runCatching {
                    val r = retrieverFor(context, uri)
                    val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: widthPx
                        val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: widthPx
                        val scale = widthPx.toFloat() / maxOf(1, maxOf(w, h))
                        r.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            maxOf(16, (w * scale).toInt()), maxOf(16, (h * scale).toInt()))
                    } else r.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    raw
                }.getOrNull()
                if (bmp != null) cache.put(k, bmp)
                bmp
            }
        }
    }

    /** Thumbnail of a finished clip or any media Uri. */
    suspend fun ofFile(context: Context, uri: Uri, widthPx: Int = 256): Bitmap? {
        val k = "file:$uri@$widthPx"
        cache.get(k)?.let { return it }
        return withContext(Dispatchers.IO) {
            val bmp = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content" && uri.authority == "media") {
                    context.contentResolver.loadThumbnail(uri, Size(widthPx, widthPx * 9 / 16), null)
                } else {
                    MediaMetadataRetriever().run {
                        try {
                            setDataSource(context, uri)
                            getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        } finally { release() }
                    }
                }
            }.getOrNull()
            if (bmp != null) cache.put(k, bmp)
            bmp
        }
    }

    private fun retrieverFor(context: Context, uri: Uri): MediaMetadataRetriever {
        if (retrieverUri == uri) retriever?.let { return it }
        runCatching { retriever?.release() }
        val r = MediaMetadataRetriever()
        r.setDataSource(context, uri)
        retriever = r
        retrieverUri = uri
        return r
    }
}
