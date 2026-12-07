package com.videosplitter.app.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns

/** What the app needs to know about a source video. */
data class VideoInfo(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val durationUs: Long,
    /** Coded size of the video track. */
    val width: Int,
    val height: Int,
    /** Clockwise rotation from the container (0/90/180/270). */
    val rotation: Int,
    val hasAudio: Boolean,
    val hasVideo: Boolean,
    val audioSampleRate: Int,
    val audioChannels: Int,
    val frameRate: Double,
) {
    /** Size as it is displayed (width and height swapped for 90/270). */
    val displayWidth: Int get() = if (rotation % 180 == 0) width else height
    val displayHeight: Int get() = if (rotation % 180 == 0) height else width
}

object VideoProbe {

    fun probe(context: Context, uri: Uri): VideoInfo {
        var name = uri.lastPathSegment ?: "Video"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        }
        if (size <= 0) {
            size = runCatching { context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L }.getOrDefault(0L)
        }

        var durationUs = 0L
        var width = 0
        var height = 0
        var rotation = 0
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, uri)
            durationUs = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000L
            width = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            rotation = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        } catch (_: Exception) {
        } finally {
            runCatching { mmr.release() }
        }

        var hasAudio = false
        var hasVideo = false
        var sampleRate = 44_100
        var channels = 2
        var fps = 30.0
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, uri, null)
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/") && !hasAudio) {
                    hasAudio = true
                    if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (durationUs == 0L && f.containsKey(MediaFormat.KEY_DURATION)) durationUs = f.getLong(MediaFormat.KEY_DURATION)
                } else if (mime.startsWith("video/") && !hasVideo) {
                    hasVideo = true
                    if (f.containsKey(MediaFormat.KEY_DURATION)) durationUs = maxOf(durationUs, f.getLong(MediaFormat.KEY_DURATION))
                    if (width == 0 && f.containsKey(MediaFormat.KEY_WIDTH)) width = f.getInteger(MediaFormat.KEY_WIDTH)
                    if (height == 0 && f.containsKey(MediaFormat.KEY_HEIGHT)) height = f.getInteger(MediaFormat.KEY_HEIGHT)
                    if (f.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = runCatching { f.getInteger(MediaFormat.KEY_FRAME_RATE).toDouble() }
                            .getOrElse { runCatching { f.getFloat(MediaFormat.KEY_FRAME_RATE).toDouble() }.getOrDefault(30.0) }
                    }
                    if (rotation == 0 && f.containsKey(MediaFormat.KEY_ROTATION)) rotation = f.getInteger(MediaFormat.KEY_ROTATION)
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { ex.release() }
        }
        return VideoInfo(uri, name, size, durationUs, width, height, ((rotation % 360) + 360) % 360,
            hasAudio, hasVideo, sampleRate, channels, if (fps in 1.0..240.0) fps else 30.0)
    }

    /**
     * Presentation times of all video key frames (sync samples). Only sample headers are read,
     * which is fast for MP4 because the index is in the file header.
     */
    fun keyframes(context: Context, uri: Uri): LongArray {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, uri, null)
            val track = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return LongArray(0)
            ex.selectTrack(track)
            ex.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val out = ArrayList<Long>()
            while (true) {
                val t = ex.sampleTime
                if (t < 0) break
                if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) out += t
                if (!ex.advance()) break
            }
            return out.toLongArray().also { it.sort() }
        } catch (_: Exception) {
            return LongArray(0)
        } finally {
            runCatching { ex.release() }
        }
    }
}
