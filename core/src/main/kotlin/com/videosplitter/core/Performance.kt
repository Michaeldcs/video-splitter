package com.videosplitter.core

/**
 * How many clips to write at the same time.
 *
 * Stream copy (no re-encode) is I/O-bound and every clip has its own MediaExtractor/MediaMuxer
 * reading only its part of the file, so a few clips can run in parallel safely.
 * Re-encoding uses the phone's hardware video encoder, of which there are only one or two
 * instances, so it stays one clip at a time.
 */
object Parallelism {
    const val MAX_COPY_WORKERS = 3

    fun streamCopyWorkers(cpuCores: Int, clipsLeft: Int, lowRamDevice: Boolean = false): Int {
        if (clipsLeft <= 1) return 1
        val byCpu = (cpuCores / 2).coerceIn(1, MAX_COPY_WORKERS)
        val cap = if (lowRamDevice) 1 else byCpu
        return minOf(cap, clipsLeft)
    }

    fun reencodeWorkers(): Int = 1

    /**
     * Read buffer for stream copy: the track's own max sample size when known, else 1 MiB,
     * capped at 16 MiB. Only one sample is in memory at a time: the video is never loaded whole.
     */
    fun sampleBufferBytes(maxInputSizes: List<Int>): Int {
        val known = maxInputSizes.filter { it > 0 }.maxOrNull() ?: (1 shl 20)
        return known.coerceIn(64 * 1024, 16 shl 20)
    }
}

/** Progress of several clips running at once, for the notification and the folder list. */
class ParallelProgress(private val totalClips: Int, alreadyDone: Int = 0) {
    private val running = HashMap<Int, Float>()
    var done: Int = alreadyDone
        private set

    @Synchronized fun update(clipIndex: Int, fraction: Float) { running[clipIndex] = fraction.coerceIn(0f, 1f) }

    @Synchronized fun complete(clipIndex: Int) { running.remove(clipIndex); done++ }

    @Synchronized fun abandon(clipIndex: Int) { running.remove(clipIndex) }

    /** Sum of the fractions of the clips in progress (0..number running). */
    @Synchronized fun inFlight(): Float = running.values.sum()

    /** Overall 0..1. */
    @Synchronized fun fraction(): Float = if (totalClips <= 0) 0f else ((done + running.values.sum()) / totalClips).coerceIn(0f, 1f)

    /** Average progress of the running clips, shown as "current clip" progress. */
    @Synchronized fun currentFraction(): Float = if (running.isEmpty()) 0f else running.values.sum() / running.size
}
