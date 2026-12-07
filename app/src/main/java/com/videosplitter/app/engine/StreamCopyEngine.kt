package com.videosplitter.app.engine

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.videosplitter.core.TimeRange
import java.io.FileDescriptor
import com.videosplitter.core.Parallelism
import java.nio.ByteBuffer
import kotlin.coroutines.cancellation.CancellationException

/**
 * Lossless, fast clip writer: copies the compressed samples of the video and audio tracks from
 * MediaExtractor into a new MP4 with MediaMuxer, without decoding (the mechanism the study
 * report found in the original app for "Original" resolution).
 *
 * The plan given to it should have its boundaries on key frames (see KeyframeSnapper): a clip
 * starts at a key frame and the video part of a range ends right before the next key frame at
 * or after the range end, which is where the next clip starts, so nothing is lost or repeated.
 */
class StreamCopyEngine(private val context: Context) {

    class UnsupportedForCopy(message: String, cause: Throwable? = null) : Exception(message, cause)

    /**
     * Writes [ranges] (one, or two for a joined cut) back to back into [output].
     * [onProgress] receives 0..1. Throws [UnsupportedForCopy] if the tracks cannot be put in MP4
     * as they are, so the caller can fall back to re-encoding.
     */
    @SuppressLint("WrongConstant")
    fun writeClip(
        source: Uri,
        ranges: List<TimeRange>,
        output: FileDescriptor,
        rotation: Int,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean,
    ) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            extractor.setDataSource(context, source, null)
            // Map source tracks -> muxer tracks (video + audio only; subtitles/metadata are skipped).
            val trackMap = HashMap<Int, Int>()
            var videoTrack = -1
            var maxInput = 1 shl 20
            val m = try {
                MediaMuxer(output, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            } catch (e: Exception) {
                throw UnsupportedForCopy("Cannot create MP4 output", e)
            }
            muxer = m
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                val isVideo = mime.startsWith("video/")
                val isAudio = mime.startsWith("audio/")
                if (!isVideo && !isAudio) continue
                if (isVideo && videoTrack >= 0) continue // keep the first video track only
                val outIndex = try {
                    m.addTrack(format)
                } catch (e: Exception) {
                    throw UnsupportedForCopy("Track $mime cannot be copied into MP4", e)
                }
                extractor.selectTrack(i)
                trackMap[i] = outIndex
                if (isVideo) videoTrack = i
                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    maxInput = maxOf(maxInput, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                }
            }
            if (trackMap.isEmpty()) throw UnsupportedForCopy("No audio or video track")
            if (rotation != 0) m.setOrientationHint(rotation)
            m.start()
            muxerStarted = true

            // One reusable direct buffer sized from the tracks' max sample size: the clip is streamed
            // sample by sample, the video is never loaded into memory.
            var buffer = ByteBuffer.allocateDirect(Parallelism.sampleBufferBytes(listOf(maxInput)))
            val info = MediaCodec.BufferInfo()
            val totalUs = ranges.sumOf { it.durationUs }.coerceAtLeast(1)
            var writtenUs = 0L
            var outputCursorUs = 0L // where the next range starts in the output timeline

            for (range in ranges) {
                extractor.seekTo(range.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                // Base time of this range = first video key frame we land on (or the first sample).
                var baseUs = -1L
                var lastOutUs = outputCursorUs
                val finished = HashSet<Int>()
                while (finished.size < trackMap.size) {
                    if (isCancelled()) throw CancellationException("Cancelled")
                    val track = extractor.sampleTrackIndex
                    if (track < 0) break // end of stream
                    val out = trackMap[track]
                    if (out == null || track in finished) {
                        extractor.advance(); continue
                    }
                    val pts = extractor.sampleTime
                    val flags = extractor.sampleFlags
                    val isSync = flags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                    if (baseUs < 0) {
                        if (videoTrack >= 0 && track != videoTrack) {
                            // Audio before the first video key frame is dropped to keep A/V in sync.
                            extractor.advance(); continue
                        }
                        baseUs = pts
                    }
                    val endReached = if (track == videoTrack) isSync && pts >= range.endUs && pts > baseUs
                    else pts >= range.endUs
                    if (endReached) {
                        finished += track
                        extractor.advance(); continue
                    }
                    if (pts < baseUs) { // audio slightly before the key frame, or B-frames referencing the previous GOP
                        extractor.advance(); continue
                    }
                    val size = try {
                        extractor.readSampleData(buffer, 0)
                    } catch (e: IllegalArgumentException) {
                        // A sample larger than the buffer (bogus max-input-size): grow once and retry.
                        buffer = ByteBuffer.allocateDirect(buffer.capacity() * 4)
                        extractor.readSampleData(buffer, 0)
                    }
                    if (size < 0) break
                    val outPts = pts - baseUs + outputCursorUs
                    info.set(0, size, outPts, if (isSync) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    m.writeSampleData(out, buffer, info)
                    if (outPts > lastOutUs) lastOutUs = outPts
                    if (track == videoTrack || videoTrack < 0) {
                        onProgress(((writtenUs + (pts - range.startUs).coerceAtLeast(0)).toFloat() / totalUs).coerceIn(0f, 1f))
                    }
                    extractor.advance()
                }
                writtenUs += range.durationUs
                // Next range continues ~one frame after the last written sample.
                outputCursorUs = lastOutUs + 33_333
            }
            onProgress(1f)
        } finally {
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }
}
