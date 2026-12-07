package com.videosplitter.app.engine

import android.content.Context
import android.media.AudioFormat as AndroidAudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import com.videosplitter.core.AudioFormat
import com.videosplitter.core.AudioMath
import com.videosplitter.core.Mp3Encoder
import com.videosplitter.core.PcmSegmenter
import com.videosplitter.core.PcmTools
import com.videosplitter.core.TimeRange
import com.videosplitter.core.WavHeader
import java.io.BufferedOutputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.cancellation.CancellationException

/**
 * "Video to Audio": decodes the audio track once with MediaCodec and writes it as MP3
 * (jump3r, pure Java LAME port), M4A (MediaCodec AAC encoder + MediaMuxer) or WAV (16-bit PCM),
 * either whole or cut into segments at exact sample positions.
 */
class AudioExtractEngine(private val context: Context) {

    private companion object {
        /** Writes go to storage in 256 KiB blocks instead of one small write per decoded chunk. */
        const val WRITE_BUFFER = 256 * 1024
    }

    /** Opens the output for segment [index] (0-based index into the segments list). */
    fun interface OutputOpener {
        fun open(index: Int): ParcelFileDescriptor
    }

    fun interface SegmentDone {
        fun onDone(index: Int)
    }

    fun extract(
        source: Uri,
        format: AudioFormat,
        kbps: Int,
        segments: List<TimeRange>,
        /** Segments already written by an earlier, interrupted run. */
        skip: Set<Int>,
        opener: OutputOpener,
        onSegmentDone: SegmentDone,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean,
    ) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        val writers = HashMap<Int, SegmentWriter>()
        try {
            extractor.setDataSource(context, source, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("This video has no audio track.")
            extractor.selectTrack(track)
            val inFormat = extractor.getTrackFormat(track)
            val mime = inFormat.getString(MediaFormat.KEY_MIME)!!
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                inFormat.setInteger(MediaFormat.KEY_PCM_ENCODING, AndroidAudioFormat.ENCODING_PCM_16BIT)
            }
            val dec = MediaCodec.createDecoderByType(mime)
            decoder = dec
            dec.configure(inFormat, null, null, 0)
            dec.start()

            val pending = segments.indices.filter { it !in skip }
            if (pending.isEmpty()) return
            val firstStart = segments[pending.first()].startUs
            if (firstStart > 0) extractor.seekTo(firstStart, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val endUs = segments[pending.last()].endUs
            val totalUs = (endUs - firstStart).coerceAtLeast(1)

            var sampleRate = if (inFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44_100
            var channels = if (inFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            var segmenter: PcmSegmenter? = null
            val pendingSegments = pending.map { segments[it] }

            fun makeSegmenter(): PcmSegmenter {
                val outCh = minOf(channels, 2)
                return PcmSegmenter(sampleRate, channels, pendingSegments, object : PcmSegmenter.Listener {
                    override fun onSegmentStart(index: Int) {
                        val real = pending[index]
                        writers[real] = when (format) {
                            AudioFormat.WAV -> WavWriter(opener.open(real), sampleRate, outCh)
                            AudioFormat.MP3 -> Mp3Writer(opener.open(real), sampleRate, outCh, kbps)
                            AudioFormat.M4A -> AacWriter(opener.open(real), sampleRate, outCh, kbps)
                        }
                    }

                    override fun onData(index: Int, pcm: ByteArray, offset: Int, length: Int) {
                        val w = writers[pending[index]] ?: return
                        var shorts = PcmTools.bytesToShorts(pcm, offset, length)
                        if (channels > 2) shorts = PcmTools.downmixToStereo(shorts, channels)
                        w.write(shorts)
                    }

                    override fun onSegmentEnd(index: Int) {
                        val real = pending[index]
                        writers.remove(real)?.finish()
                        onSegmentDone.onDone(real)
                    }
                })
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var chunk = ByteArray(64 * 1024)
            while (!outputDone) {
                if (isCancelled()) throw CancellationException("Cancelled")
                if (!inputDone) {
                    val inIndex = dec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buf = dec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(buf, 0)
                        val t = extractor.sampleTime
                        if (size < 0 || t > endUs + 200_000) {
                            dec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(inIndex, 0, size, t, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = dec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = dec.outputFormat
                        if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) != AndroidAudioFormat.ENCODING_PCM_16BIT
                        ) error("The decoder does not output 16-bit PCM on this phone.")
                    }
                    outIndex >= 0 -> {
                        if (info.size > 0) {
                            val seg = segmenter ?: makeSegmenter().also { segmenter = it }
                            val buf = dec.getOutputBuffer(outIndex)!!
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            if (chunk.size < info.size) chunk = ByteArray(info.size)
                            buf.get(chunk, 0, info.size)
                            seg.feed(chunk, 0, info.size, info.presentationTimeUs)
                            onProgress(((info.presentationTimeUs - firstStart).toFloat() / totalUs).coerceIn(0f, 1f))
                            if (seg.isComplete) outputDone = true
                        }
                        dec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            segmenter?.finish()
            onProgress(1f)
        } catch (e: Throwable) {
            writers.values.forEach { runCatching { it.abort() } }
            throw e
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    // ---------------------------------------------------------------- writers

    private interface SegmentWriter {
        fun write(samples: ShortArray)
        fun finish()
        fun abort()
    }

    /** 16-bit PCM WAV; the header is rewritten with the real sizes at the end. */
    private class WavWriter(private val pfd: ParcelFileDescriptor, private val rate: Int, private val ch: Int) : SegmentWriter {
        private val file = FileOutputStream(pfd.fileDescriptor)
        private val out = BufferedOutputStream(file, WRITE_BUFFER)
        private var dataBytes = 0L

        init { out.write(WavHeader.build(rate, ch, 16, 0)) }

        override fun write(samples: ShortArray) {
            val b = PcmTools.shortsToBytes(samples)
            out.write(b)
            dataBytes += b.size
        }

        override fun finish() {
            out.flush()
            val channel = file.channel
            channel.position(0)
            channel.write(ByteBuffer.wrap(WavHeader.build(rate, ch, 16, dataBytes)))
            out.close(); pfd.close()
        }

        override fun abort() { runCatching { out.close() }; runCatching { pfd.close() } }
    }

    private class Mp3Writer(private val pfd: ParcelFileDescriptor, rate: Int, ch: Int, kbps: Int) : SegmentWriter {
        private val out = BufferedOutputStream(FileOutputStream(pfd.fileDescriptor), WRITE_BUFFER)
        private val enc = Mp3Encoder(rate, ch, kbps)

        override fun write(samples: ShortArray) { out.write(enc.encode(samples)) }

        override fun finish() {
            out.write(enc.flush())
            enc.close(); out.close(); pfd.close()
        }

        override fun abort() { runCatching { enc.close() }; runCatching { out.close() }; runCatching { pfd.close() } }
    }

    /** AAC-LC in an MP4 (.m4a) container, MediaCodec encoder + MediaMuxer. */
    private class AacWriter(private val pfd: ParcelFileDescriptor, private val rate: Int, private val ch: Int, kbps: Int) : SegmentWriter {
        private val codec: MediaCodec
        private val muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        private var track = -1
        private var started = false
        private var framesIn = 0L
        private val info = MediaCodec.BufferInfo()

        init {
            val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, ch).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, AudioMath.aacBitrate(kbps, ch))
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
        }

        private var scratch = ByteBuffer.allocate(64 * 1024).order(ByteOrder.LITTLE_ENDIAN)

        override fun write(samples: ShortArray) {
            val total = samples.size * 2
            if (scratch.capacity() < total) scratch = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
            scratch.clear()
            scratch.asShortBuffer().put(samples)
            var offset = 0
            val arr = scratch.array()
            while (offset < total) {
                val inIndex = codec.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val buf = codec.getInputBuffer(inIndex)!!
                    buf.clear()
                    val n = minOf(buf.remaining(), total - offset)
                    buf.put(arr, offset, n)
                    val pts = framesIn * 1_000_000L / rate
                    codec.queueInputBuffer(inIndex, 0, n, pts, 0)
                    framesIn += n / (2 * ch)
                    offset += n
                }
                drain(false)
            }
        }

        private fun drain(endOfStream: Boolean) {
            while (true) {
                val idx = codec.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
                when {
                    idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                    idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start(); started = true
                    }
                    idx >= 0 -> {
                        val buf = codec.getOutputBuffer(idx)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && started) {
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            muxer.writeSampleData(track, buf, info)
                        }
                        codec.releaseOutputBuffer(idx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        override fun finish() {
            var queued = false
            while (!queued) {
                val inIndex = codec.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    codec.queueInputBuffer(inIndex, 0, 0, framesIn * 1_000_000L / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    queued = true
                } else drain(false)
            }
            drain(true)
            runCatching { codec.stop() }; codec.release()
            if (started) muxer.stop()
            muxer.release(); pfd.close()
        }

        override fun abort() {
            runCatching { codec.stop() }; runCatching { codec.release() }
            runCatching { if (started) muxer.stop() }; runCatching { muxer.release() }; runCatching { pfd.close() }
        }
    }
}
