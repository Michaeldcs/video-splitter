package com.videosplitter.core

/** Helpers for 16-bit little-endian interleaved PCM, the decoder's default output. */
object PcmTools {

    fun bytesToShorts(src: ByteArray, offset: Int, length: Int): ShortArray {
        val n = length / 2
        val out = ShortArray(n)
        var j = offset
        for (i in 0 until n) {
            out[i] = ((src[j].toInt() and 0xFF) or (src[j + 1].toInt() shl 8)).toShort()
            j += 2
        }
        return out
    }

    fun shortsToBytes(src: ShortArray, count: Int = src.size): ByteArray {
        val out = ByteArray(count * 2)
        for (i in 0 until count) {
            val v = src[i].toInt()
            out[2 * i] = (v and 0xFF).toByte()
            out[2 * i + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return out
    }

    /**
     * Downmix to at most 2 channels: mono and stereo pass through; for more channels the
     * first two are the front left/right and every other channel is mixed equally into both.
     */
    fun downmixToStereo(samples: ShortArray, channels: Int): ShortArray {
        if (channels <= 2) return samples
        val frames = samples.size / channels
        val out = ShortArray(frames * 2)
        for (f in 0 until frames) {
            val base = f * channels
            var l = samples[base].toInt()
            var r = samples[base + 1].toInt()
            var extra = 0
            for (c in 2 until channels) extra += samples[base + c]
            val share = extra / (channels - 2) / 2
            l = (l * 0.7 + share).toInt()
            r = (r * 0.7 + share).toInt()
            out[2 * f] = l.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            out[2 * f + 1] = r.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /** Microseconds -> frame index at [sampleRate]. */
    fun usToFrames(us: Long, sampleRate: Int): Long = us * sampleRate / 1_000_000L
}

/**
 * Routes a continuous PCM stream into consecutive segment files, cutting at exact sample
 * boundaries. Feed decoded chunks with their presentation time; the listener receives each
 * segment's start, data and end.
 */
class PcmSegmenter(
    private val sampleRate: Int,
    private val channels: Int,
    segments: List<TimeRange>,
    private val listener: Listener,
) {
    interface Listener {
        fun onSegmentStart(index: Int)
        fun onData(index: Int, pcm: ByteArray, offset: Int, length: Int)
        fun onSegmentEnd(index: Int)
    }

    private val frameBytes = channels * 2
    private val boundsFrames: List<LongRange> = segments.map {
        PcmTools.usToFrames(it.startUs, sampleRate) until PcmTools.usToFrames(it.endUs, sampleRate)
    }
    private var current = -1
    var finishedSegments = 0
        private set

    private val done = BooleanArray(segments.size)

    /** Feed one chunk whose first frame is at [ptsUs]. */
    fun feed(pcm: ByteArray, offset: Int, length: Int, ptsUs: Long) {
        val frames = length / frameBytes
        var frame = PcmTools.usToFrames(ptsUs, sampleRate)
        var pos = 0 // frames consumed in this chunk
        while (pos < frames) {
            val segIdx = boundsFrames.indices.firstOrNull { !done[it] && frame in boundsFrames[it] }
            if (segIdx == null) {
                // In a gap, inside an already written segment, or past the end: skip ahead.
                closeCurrent()
                val next = boundsFrames.indices.firstOrNull { !done[it] && boundsFrames[it].first > frame } ?: return
                val skip = minOf(boundsFrames[next].first - frame, (frames - pos).toLong()).toInt()
                pos += skip; frame += skip
                continue
            }
            val range = boundsFrames[segIdx]
            if (segIdx != current) {
                closeCurrent()
                current = segIdx
                listener.onSegmentStart(segIdx)
            }
            val take = minOf(range.last + 1 - frame, (frames - pos).toLong()).toInt()
            listener.onData(segIdx, pcm, offset + pos * frameBytes, take * frameBytes)
            pos += take; frame += take
            if (frame > range.last) closeCurrent()
        }
    }

    /** True once every segment has been closed. */
    val isComplete: Boolean get() = done.all { it }

    /** Call at end of stream. */
    fun finish() = closeCurrent()

    private fun closeCurrent() {
        if (current >= 0) {
            done[current] = true
            listener.onSegmentEnd(current)
            finishedSegments++
            current = -1
        }
    }
}
