package com.videosplitter.core

/**
 * Stream copy (MediaExtractor -> MediaMuxer, no re-encode) can only start a clip on a video
 * key frame (sync sample); otherwise the first frames cannot be decoded. This moves every clip
 * boundary to the nearest key frame so clips stay back to back: no gap, no overlap.
 *
 * Exact cuts need re-encoding; the app uses that path whenever the resolution changes or an
 * overlay is drawn.
 */
object KeyframeSnapper {

    /** Nearest key frame to [timeUs]. [keyframesUs] must be sorted and non-empty. */
    fun nearest(keyframesUs: LongArray, timeUs: Long): Long {
        require(keyframesUs.isNotEmpty())
        var lo = 0
        var hi = keyframesUs.size - 1
        if (timeUs <= keyframesUs[lo]) return keyframesUs[lo]
        if (timeUs >= keyframesUs[hi]) return keyframesUs[hi]
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (keyframesUs[mid] <= timeUs) lo = mid else hi = mid
        }
        val a = keyframesUs[lo]
        val b = keyframesUs[hi]
        return if (timeUs - a <= b - timeUs) a else b
    }

    /** Last key frame at or before [timeUs] (or the first key frame). */
    fun atOrBefore(keyframesUs: LongArray, timeUs: Long): Long {
        require(keyframesUs.isNotEmpty())
        var result = keyframesUs[0]
        var lo = 0
        var hi = keyframesUs.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (keyframesUs[mid] <= timeUs) { result = keyframesUs[mid]; lo = mid + 1 } else hi = mid - 1
        }
        return result
    }

    /**
     * Snaps the start of every range to a key frame. A range end that is the start of the next
     * clip moves with it; the very end of the video stays where it is. Ranges that become empty
     * are dropped, and clips are renumbered.
     */
    fun snap(plans: List<ClipPlan>, keyframesUs: LongArray, durationUs: Long): List<ClipPlan> {
        if (keyframesUs.isEmpty()) return plans
        val sorted = keyframesUs.sortedArray()
        // Snap every distinct boundary once so shared boundaries stay identical.
        val boundaryMap = HashMap<Long, Long>()
        fun snapBoundary(t: Long): Long = boundaryMap.getOrPut(t) {
            when {
                t <= 0L -> atOrBefore(sorted, 0L).coerceAtLeast(0L)
                t >= durationUs -> durationUs
                else -> nearest(sorted, t)
            }
        }
        val out = ArrayList<ClipPlan>()
        for (plan in plans) {
            val ranges = plan.ranges.mapNotNull { r ->
                val s = snapBoundary(r.startUs)
                val e = snapBoundary(r.endUs)
                if (e > s) TimeRange(s, e) else null
            }
            if (ranges.isNotEmpty()) out += ClipPlan(out.size + 1, ranges)
        }
        return out
    }
}
